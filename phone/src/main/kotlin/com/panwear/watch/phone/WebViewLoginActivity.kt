package com.panwear.watch.phone

import android.content.Intent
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
 * 用 wappass 登录页 + 手机 UA，尽量拿到 STOKEN；网页登录若只下发 BDUSS，
 * 主界面会提示用户手动补 STOKEN。
 */
class WebViewLoginActivity : ComponentActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private var captured = false
    private var polls = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
                            TextButton(onClick = { finish() }) { Text(getString(R.string.cancel)) }
                        }
                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.userAgentString = PhoneProtocol.UA_PHONE
                                    CookieManager.getInstance().setAcceptCookie(true)
                                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                    webViewClient = object : WebViewClient() {
                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            if (!captured) checkCookies()
                                        }
                                    }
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
        handler.post(poll)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(poll)
    }

    private fun checkCookies() {
        val raw = CookieManager.getInstance().getCookie("https://pan.baidu.com") ?: return
        val parts = raw.split(';').map { it.trim() }
        val bduss = parts.firstOrNull { it.startsWith("BDUSS=") }?.substringAfter('=')
        if (bduss.isNullOrBlank()) return
        captured = true
        handler.removeCallbacks(poll)
        val stoken = parts.firstOrNull { it.startsWith("STOKEN=") }?.substringAfter('=')
        setResult(
            RESULT_OK,
            Intent().putExtra(PhoneProtocol.EXTRA_BDUSS, bduss).putExtra(PhoneProtocol.EXTRA_STOKEN, stoken),
        )
        finish()
    }
}
