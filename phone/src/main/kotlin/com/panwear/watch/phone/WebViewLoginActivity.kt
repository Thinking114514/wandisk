package com.panwear.watch.phone

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * 应用内 WebView 打开百度手机版登录页，登录成功后从 CookieManager 捕获
 * BDUSS / STOKEN（.baidu.com 域 cookie），通过 setResult 返回给主界面。
 *
 * 抓取策略（v1.2 修复「登录后不立即出凭证」）：
 *  - 多个百度域合并读取 cookie，避免单域 path/域差异漏读；
 *  - 抓到 BDUSS 后不立即 finish，给 STOKEN 一段宽限期（它常晚于 BDUSS 下发）；
 *  - 轮询 + 页面加载完成双重触发，最长 5 分钟；
 *  - 顶部「我登录好了」按钮可跳过宽限期立即抓取返回，避免等待感；
 *  - 全流程写 PhoneLog，只记 cookie 键名不记值，便于排查。
 */
class WebViewLoginActivity : ComponentActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private var captured = false
    private var polls = 0
    private var bdussSeenAt = 0L
    private var lastLoggedHost: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PhoneLog.d(this, "=== 登录页 onCreate ===")
        PhoneLog.d(this, "LOGIN_URL host=${Uri.parse(PhoneProtocol.LOGIN_URL).host}")
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = Color(0xFF050505))) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.fillMaxSize().statusBarsPadding()) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(getString(R.string.webview_login_title), style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.weight(1f))
                            // 手动兜底：登录完成后点一下立即抓取并返回，不必等自动轮询/宽限期。
                            TextButton(onClick = { captureNow(force = true) }) {
                                Text(getString(R.string.login_done_capture))
                            }
                            TextButton(onClick = {
                                PhoneLog.d(this@WebViewLoginActivity, "用户点「取消」，退出登录页")
                                finish()
                            }) { Text(getString(R.string.cancel)) }
                        }
                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.userAgentString = PhoneProtocol.UA_PHONE
                                    CookieManager.getInstance().setAcceptCookie(true)
                                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                    PhoneLog.d(this@WebViewLoginActivity, "WebView 已创建，允许第三方 Cookie")
                                    webViewClient = object : WebViewClient() {
                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            val host = url?.let { runCatching { Uri.parse(it).host }.getOrNull() }
                                            if (host != null && host != lastLoggedHost) {
                                                lastLoggedHost = host
                                                PhoneLog.d(this@WebViewLoginActivity, "页面加载完成 host=$host")
                                            }
                                            if (!captured) checkCookies()
                                        }
                                    }
                                    PhoneLog.d(this@WebViewLoginActivity, "loadUrl 发起")
                                    loadUrl(PhoneProtocol.LOGIN_URL)
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }

    private val poll = object : Runnable {
        override fun run() {
            if (!captured && polls < 600) { // 最长轮询 5 分钟
                polls++
                checkCookies()
                handler.postDelayed(this, 500)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        handler.removeCallbacks(poll)
        handler.post(poll)
        PhoneLog.d(this, "onResume：cookie 轮询已启动")
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(poll)
        PhoneLog.d(this, "onPause：cookie 轮询已暂停")
    }

    /** 合并多个百度域的 cookie；返回 键→值，只在本类内部使用，不写日志。 */
    private fun readCookies(): Map<String, String> {
        val cm = CookieManager.getInstance()
        val merged = LinkedHashMap<String, String>()
        for (url in COOKIE_DOMAINS) {
            val raw = cm.getCookie(url) ?: continue
            for (seg in raw.split(';')) {
                val part = seg.trim()
                val eq = part.indexOf('=')
                if (eq <= 0) continue
                val key = part.substring(0, eq)
                val value = part.substring(eq + 1)
                // 已存在的键不覆盖（优先保留首次读到的值，通常来自主域）
                if (!merged.containsKey(key) && value.isNotBlank()) merged[key] = value
            }
        }
        return merged
    }

    /**
     * 检查 cookie。
     * 抓到 BDUSS 后给 STOKEN 一段宽限期（STOKEN 常晚于 BDUSS 由后续请求下发），
     * 期间继续轮询；拿到 STOKEN 或超过宽限期即返回。force=true（手动按钮）跳过宽限期。
     */
    private fun checkCookies(force: Boolean = false) {
        if (captured) return
        val cookies = readCookies()
        val bduss = cookies["BDUSS"]
        val stoken = cookies["STOKEN"]
        if (bduss.isNullOrBlank()) return

        if (bdussSeenAt == 0L) {
            bdussSeenAt = System.currentTimeMillis()
            PhoneLog.d(this, "抓到 BDUSS（键名列表=${cookies.keys.joinToString()}），等待 STOKEN…")
        }
        val waited = System.currentTimeMillis() - bdussSeenAt
        val hasStoken = !stoken.isNullOrBlank()
        if (!force && !hasStoken && waited < STOKEN_GRACE_MS) {
            return // 继续等 STOKEN
        }
        if (hasStoken) PhoneLog.d(this, "STOKEN 已就位（等待 ${waited}ms）")
        else PhoneLog.d(this, "STOKEN 宽限 ${STOKEN_GRACE_MS}ms 到期，按纯 BDUSS 返回（force=$force）")
        deliver(bduss, stoken)
    }

    /** 手动「我登录好了」：立即按当前 cookie 抓取并返回。 */
    private fun captureNow(force: Boolean) {
        PhoneLog.d(this, "手动触发抓取（force=$force）")
        val cookies = readCookies()
        val bduss = cookies["BDUSS"]
        if (bduss.isNullOrBlank()) {
            PhoneLog.d(this, "手动抓取失败：未读到 BDUSS（键名列表=${cookies.keys.joinToString()}）")
            android.widget.Toast.makeText(this, getString(R.string.capture_not_ready), android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val stoken = cookies["STOKEN"]
        PhoneLog.d(this, "手动抓取成功：BDUSS 有，STOKEN ${if (stoken.isNullOrBlank()) "无" else "有"}")
        deliver(bduss, stoken)
    }

    private fun deliver(bduss: String, stoken: String?) {
        if (captured) return
        captured = true
        handler.removeCallbacks(poll)
        PhoneLog.d(this, "setResult 返回主界面：BDUSS 有，STOKEN ${if (stoken.isNullOrBlank()) "无" else "有"}")
        setResult(
            RESULT_OK,
            Intent().putExtra(PhoneProtocol.EXTRA_BDUSS, bduss).putExtra(PhoneProtocol.EXTRA_STOKEN, stoken),
        )
        finish()
    }

    private companion object {
        // BDUSS/STOKEN 是 .baidu.com 域，但不同页面的 path 归属可能不同，多域合并更稳。
        val COOKIE_DOMAINS = listOf(
            "https://pan.baidu.com",
            "https://yun.baidu.com",
            "https://passport.baidu.com",
            "https://wappass.baidu.com",
            "https://www.baidu.com",
        )
        const val STOKEN_GRACE_MS = 2500L
    }
}
