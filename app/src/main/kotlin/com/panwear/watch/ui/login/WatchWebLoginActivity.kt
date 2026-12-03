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
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.panwear.watch.data.local.TokenStore
import dagger.hilt.android.AndroidEntryPoint
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

/**
 * 手表独立登录（v3）：百度官方「手机版登录页」，支持 手机号+短信验证码 / 账号密码。
 * 登录成功后从 Cookie 捕获 BDUSS / STOKEN 加密保存，全程无需手机伴侣 App。
 *
 * v3 健壮性：
 *  - 全生命周期写 filesDir/weblogin_log.txt（设置页可查看），任何异常路径可定位；
 *  - WebView 初始化 / loadUrl / 渲染进程崩溃 / 页面加载错误全部捕获并**在页面上显示原因**；
 *  - 渲染进程崩溃时把死亡的 WebView 移出视图树（不移除会触发框架级崩溃）；
 *  - 仅登录成功才自动关闭，其余情况一律停留并显示错误 + 重试按钮。
 */
@AndroidEntryPoint
class WatchWebLoginActivity : ComponentActivity() {

    @Inject lateinit var tokenStore: TokenStore

    private var saved = false
    private var web: WebView? = null
    private lateinit var root: LinearLayout
    private lateinit var progressBar: ProgressBar
    private lateinit var statusView: TextView
    private val logFormat = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    private fun log(msg: String) {
        runCatching {
            File(filesDir, "weblogin_log.txt")
                .appendText("${logFormat.format(Date())} $msg\n")
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        log("onCreate savedInstanceState=${savedInstanceState != null}")

        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        progressBar = ProgressBar(this).apply { visibility = ViewGroup.GONE }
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
        // 先渲染界面再创建 WebView：即使初始化失败，也能在屏幕上看到原因 + 重试按钮，
        // 而不是黑屏只有一个 Toast。
        setContentView(root)

        if (savedInstanceState != null && savedInstanceState.getBoolean(KEY_SAVED, false)) {
            log("上次会话已保存凭证，直接返回")
            finish()
            return
        }

        val created = runCatching { createWebView() }
        if (created.isFailure) {
            val e = created.exceptionOrNull()
            log("WebView 创建失败: $e")
            if (e is UnsupportedOperationException) {
                // 设备缺少 WebView 实现（部分手表固件不内置 Android System WebView），
                // 无法在表上打开网页登录，给出替代流程引导。
                showFatal(
                    "本手表缺少 WebView 组件，无法网页登录",
                    null,
                    guidance = "替代方案：\n1. 在手机浏览器打开 pan.baidu.com 登录\n2. 复制 Cookie 里的 BDUSS（可加 STOKEN）\n3. 回到腕盘登录页选「粘贴 BDUSS 登录」",
                )
            } else {
                showFatal("WebView 初始化失败", e)
            }
            return
        }
        log("WebView 创建成功")

        runCatching { CookieManager.getInstance().setAcceptCookie(true) }
            .onFailure { log("setAcceptCookie 失败: ${it.message}") }

        val loadResult = runCatching { web?.loadUrl(LOGIN_URL) }
        if (loadResult.isFailure) {
            log("loadUrl 失败: ${loadResult.exceptionOrNull()}")
            showFatal("登录页加载调用失败", loadResult.exceptionOrNull())
        } else {
            log("loadUrl($LOGIN_URL) 已发起")
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(): WebView {
        val ctx = this
        val w = WebView(ctx)
        runCatching { CookieManager.getInstance().setAcceptThirdPartyCookies(w, true) }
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
                val host = request.url.host ?: return true
                val blocked = !host.endsWith("baidu.com")
                log("shouldOverrideUrlLoading host=$host blocked=$blocked")
                return blocked
            }

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                log("onPageFinished url=$url")
                progressBar.visibility = ViewGroup.GONE
                tryCaptureCredentials("onPageFinished")
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                log("doUpdateVisitedHistory url=$url reload=$isReload")
                tryCaptureCredentials("history")
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                super.onReceivedError(view, request, error)
                log("onReceivedError main=${request.isForMainFrame} code=${error.errorCode} desc=${error.description}")
                if (request.isForMainFrame) {
                    showFatal("页面加载失败", RuntimeException("code=${error.errorCode} desc=${error.description} url=${request.url}"))
                }
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: android.webkit.WebResourceResponse) {
                super.onReceivedHttpError(view, request, errorResponse)
                log("onReceivedHttpError main=${request.isForMainFrame} status=${errorResponse.statusCode}")
                if (request.isForMainFrame) {
                    statusView.text = "登录页返回 HTTP ${errorResponse.statusCode}，请点下方「重试」。"
                }
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                log("onRenderProcessGone detail=$detail")
                // 必须把死亡的 WebView 移出视图树，否则框架绘制死视图会直接崩溃。
                runCatching { (view.parent as? ViewGroup)?.removeView(view) }
                showFatal("登录页渲染进程被系统终止", RuntimeException("renderProcessGone"))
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

    override fun onDestroy() {
        web?.apply {
            runCatching { stopLoading() }
            runCatching { destroy() }
        }
        web = null
        super.onDestroy()
    }

    /** 页面每次加载完成后检查 Cookie，出现 BDUSS 即视为登录成功。 */
    private fun tryCaptureCredentials(from: String) {
        if (saved) return
        val cookie = runCatching {
            CookieManager.getInstance().getCookie("https://pan.baidu.com/")
        }.onFailure { log("getCookie 失败($from): ${it.message}") }.getOrNull() ?: return
        val bduss = cookie.param("BDUSS")
        if (bduss == null) {
            if (from == "onPageFinished") {
                val names = cookie.split(";").mapNotNull { it.trim().substringBefore('=').takeIf { k -> k.isNotBlank() } }
                log("未捕获 BDUSS($from)，现有 Cookie 键: $names")
            }
            return
        }
        val stoken = cookie.param("STOKEN")
        log("捕获 BDUSS($from) len=${bduss.length} stoken=${stoken != null}")
        saved = true
        runCatching { tokenStore.saveCookie(bduss, stoken) }
            .onSuccess {
                log("凭证已加密保存，1.5s 后返回")
                statusView.text = "✅ 登录成功，凭证已加密保存，正在返回…"
                Toast.makeText(this, "登录成功", Toast.LENGTH_SHORT).show()
                Handler(Looper.getMainLooper()).postDelayed({ finish() }, 1500)
            }
            .onFailure { e ->
                saved = false
                log("保存凭证失败: $e")
                showFatal("凭证保存失败", e)
            }
    }

    private fun showFatal(title: String, e: Throwable?, guidance: String? = null) {
        val detail = when {
            e == null -> ""
            else -> "${e.javaClass.simpleName}: ${e.message ?: e.toString()}" +
                (e.cause?.let { " (caused by ${it.javaClass.simpleName}: ${it.message})" } ?: "")
        }
        val msg = buildString {
            append(title)
            if (detail.isNotBlank()) append("\n").append(detail)
            if (guidance != null) append("\n\n").append(guidance)
            else append("\n\n可到「设置 → 关于」查看登录日志定位原因。")
        }
        log("FATAL: $title / ${detail.ifBlank { guidance ?: "未知错误" }}")
        statusView.text = msg
        Toast.makeText(this, title, Toast.LENGTH_LONG).show()

        if (web == null) {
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
