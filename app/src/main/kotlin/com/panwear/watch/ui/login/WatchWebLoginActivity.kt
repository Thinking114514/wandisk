package com.panwear.watch.ui.login

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.panwear.watch.data.local.TokenStore
import dagger.hilt.android.AndroidEntryPoint
import java.io.File
import javax.inject.Inject

/**
 * 手表独立登录（v2）：使用百度官方「手机版登录页」，
 * 原生支持 手机号 + 短信验证码 登录（也支持账号密码）。
 * 登录成功后从 Cookie 捕获 BDUSS / STOKEN 加密保存，全程无需手机伴侣 App。
 *
 * 健壮性设计（修复旧版"闪一下就退出"）：
 *  - WebView 初始化失败 / 页面加载失败 / 渲染进程崩溃时，错误原因直接显示在页面上，
 *    不再静默关闭；同时写入 filesDir/crash.txt 便于反馈。
 *  - 登录成功才自动关闭（延迟 1.5s 让用户看到成功提示）。
 *  - 手表屏幕小：按手机版页面渲染，输入手机号 / 短信验证码即可完成登录。
 */
@AndroidEntryPoint
class WatchWebLoginActivity : ComponentActivity() {

    @Inject lateinit var tokenStore: TokenStore

    private var saved = false
    private var web: WebView? = null
    private lateinit var root: LinearLayout
    private lateinit var progressBar: ProgressBar
    private lateinit var statusView: TextView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        progressBar = ProgressBar(this).apply {
            visibility = ViewGroup.GONE
        }
        statusView = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding(16, 8, 16, 8)
            text = "正在打开百度手机版登录页…\n登录成功后自动返回腕盘。"
        }
        root.addView(progressBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        ))
        root.addView(statusView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        ))

        if (savedInstanceState != null && savedInstanceState.getBoolean(KEY_SAVED, false)) {
            // 上一次会话已经保存过凭证，避免重复捕获直接返回。
            finish()
            return
        }

        val created = runCatching { createWebView() }
        if (created.isFailure) {
            showFatal("WebView 初始化失败", created.exceptionOrNull())
            return
        }
        setContentView(root)

        try {
            CookieManager.getInstance().setAcceptCookie(true)
        } catch (_: Throwable) { }

        web?.loadUrl(LOGIN_URL)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(): WebView {
        val ctx = this
        val w = WebView(ctx)
        try {
            CookieManager.getInstance().setAcceptThirdPartyCookies(w, true)
        } catch (_: Throwable) { }
        w.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            allowFileAccess = false
            allowContentAccess = false
            // 手机版 UA：百度据此返回支持「手机号 + 短信验证码」的登录页。
            userAgentString = MOBILE_UA
        }
        w.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                // 只允许百度系域名，防止跳出到任意页面。
                val host = request.url.host ?: return true
                return !host.endsWith("baidu.com")
            }

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                progressBar.visibility = ViewGroup.GONE
                tryCaptureCredentials()
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                // 登录跳转可能不触发 onPageFinished，这里兜底再查一次 Cookie。
                tryCaptureCredentials()
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                super.onReceivedError(view, request, error)
                if (request.isForMainFrame) {
                    showFatal("页面加载失败", RuntimeException("code=${error.errorCode} desc=${error.description} url=${request.url}"))
                }
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: android.webkit.WebResourceResponse) {
                super.onReceivedHttpError(view, request, errorResponse)
                if (request.isForMainFrame) {
                    statusView.text = "登录页返回 HTTP ${errorResponse.statusCode}，请重试。"
                }
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                // 手表低端 WebView 渲染进程可能被杀：记日志并提示，不闪退。
                showFatal("登录页渲染进程崩溃", RuntimeException("renderProcessGone detail=$detail"))
                return true
            }
        }
        w.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                progressBar.visibility = if (newProgress in 1..99) ViewGroup.VISIBLE else ViewGroup.GONE
            }
        }

        web = w
        root.addView(w, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f,
        ))
        return w
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_SAVED, saved)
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
        runCatching { tokenStore.saveCookie(bduss, stoken) }
            .onSuccess {
                statusView.text = "✅ 登录成功，凭证已加密保存，正在返回…"
                Toast.makeText(this, "登录成功", Toast.LENGTH_SHORT).show()
                // 稍作停留让用户看到成功提示，再回登录页（登录页会自动进入主页）。
                Handler(Looper.getMainLooper()).postDelayed({ finish() }, 1500)
            }
            .onFailure { e ->
                saved = false
                showFatal("凭证保存失败", e)
            }
    }

    private fun showFatal(title: String, e: Throwable?) {
        val msg = buildString {
            append(title)
            append("\n")
            append(e?.message ?: e?.toString() ?: "未知错误")
            append("\n\n请截图反馈开发者；详细堆栈已写入 crash.txt。")
        }
        statusView.text = msg
        runCatching {
            File(filesDir, "crash.txt").appendText("[WatchWebLogin] $msg\n" +
                (e?.stackTraceToString()?.take(1500) ?: "") + "\n\n")
        }
        Toast.makeText(this, title, Toast.LENGTH_LONG).show()

        if (web == null) {
            // WebView 都没建出来，给一个重试按钮兜底。
            val retry = Button(this).apply {
                text = "重试"
                setOnClickListener { recreate() }
            }
            root.addView(retry, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { gravity = Gravity.CENTER })
        }
    }

    private fun String.param(key: String): String? =
        split(";").map { it.trim() }
            .firstOrNull { it.startsWith("$key=") }
            ?.substringAfter('=')?.takeIf { it.isNotBlank() }

    private companion object {
        const val KEY_SAVED = "watch_web_login_saved"

        // 与真机浏览器一致的完整手机 UA（部分手表 UA 过短会被百度判为异常客户端）。
        const val MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 13; Watch) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Version/4.0 Chrome/119.0.6045.163 Mobile Safari/537.36"

        // 百度「手机版」登录页：支持 手机号+短信验证码 / 手机号+密码 / 账号密码。
        // 登录成功后跳回网盘域，BDUSS/STOKEN 落在该域 Cookie 中。
        const val LOGIN_URL =
            "https://wappass.baidu.com/passport/?login&tpl=netdisk&u=https%3A%2F%2Fpan.baidu.com%2F"
    }
}
