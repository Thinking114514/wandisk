package com.panwear.watch.ui.login

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.panwear.watch.data.local.TokenStore
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * 手表独立登录：直接在手表上打开百度登录页（WebView），登录成功后从
 * Cookie 中捕获 BDUSS / STOKEN 并加密保存，全程不需要手机伴侣 App。
 *
 * 说明：
 *  - BDUSS 等同账号控制权，仅写入 TokenStore（EncryptedSharedPreferences 加密落盘）。
 *  - WebView 由系统 android.webkit 提供，不依赖任何 Google 服务。
 *  - 手表屏幕小，页面按桌面 UA 缩放渲染；输入可用手表键盘或语音。
 */
@AndroidEntryPoint
class WatchWebLoginActivity : ComponentActivity() {

    @Inject lateinit var tokenStore: TokenStore

    private var saved = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ctx = this

        val progress = ProgressBar(ctx)
        val web = WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.userAgentString =
                "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) " +
                    "Chrome/120.0 Mobile Safari/537.36"
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    // 只允许百度系域名，防止跳出到任意页面。
                    val host = request.url.host ?: return true
                    return !host.endsWith("baidu.com")
                }

                override fun onPageFinished(view: WebView, url: String) {
                    super.onPageFinished(view, url)
                    tryCaptureCredentials()
                }
            }
        }

        val root = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        root.addView(progress, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 24,
        ))
        root.addView(web, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT,
        ))
        setContentView(root)

        CookieManager.getInstance().setAcceptCookie(true)
        web.loadUrl(LOGIN_URL)
    }

    /** 页面每次加载完成后检查 Cookie，出现 BDUSS 即视为登录成功。 */
    private fun tryCaptureCredentials() {
        if (saved) return
        val cookie = runCatching {
            CookieManager.getInstance().getCookie("https://pan.baidu.com/")
        }.getOrNull() ?: return
        val bduss = cookie.param("BDUSS") ?: return
        val stoken = cookie.param("STOKEN")
        saved = true
        tokenStore.saveCookie(bduss, stoken)
        Toast.makeText(this, "登录成功，凭证已加密保存", Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun String.param(key: String): String? =
        split(";").map { it.trim() }
            .firstOrNull { it.startsWith("$key=") }
            ?.substringAfter('=')?.takeIf { it.isNotBlank() }

    private companion object {
        // 百度账号登录页，登录成功后跳回网盘域（BDUSS/STOKEN 落在该域 Cookie 中）。
        const val LOGIN_URL =
            "https://passport.baidu.com/v2/?login&tpl=mn&u=https%3A%2F%2Fpan.baidu.com%2F"
    }
}
