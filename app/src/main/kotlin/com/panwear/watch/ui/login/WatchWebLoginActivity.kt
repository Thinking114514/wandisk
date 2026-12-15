package com.panwear.watch.ui.login

import com.panwear.watch.R
import com.panwear.watch.ui.i18n.tx
import com.panwear.watch.ui.components.RoundToast

import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import com.panwear.watch.data.local.TokenStore
import dagger.hilt.android.AndroidEntryPoint
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

/**
 * 手表独立登录（v5）：百度官方「手机版登录页」，支持 手机号+短信验证码 / 账号密码。
 * 登录成功后从 Cookie 捕获 BDUSS / STOKEN 加密保存，全程无需手机伴侣 App。
 *
 * v1.5.15 起移除 GeckoView 内置引擎：在低内存手表（如 SM-L3150）上加载登录页
 * ~16s 必被系统 LMK 杀死（OOM），且带来 80MB 体积。本页只依赖**系统 WebView**——
 * 固件缺失该组件（WebView 为 null）时给出圆屏适配的说明页，引导改用
 * 「粘贴 BDUSS / STOKEN」登录（见手机端「腕盘 · 登录助手」）。
 * 若将来给手表侧载官方 WebView 组件成功，本页无需改动即可恢复网页登录。
 *
 * 圆屏约束：本页是原生 View（非 Compose），所有文案必须短且居中，
 * 异常堆栈只写日志、不上屏——否则会被表盘圆弧裁切，用户看不清。
 *
 * 日志：全生命周期写 filesDir/weblogin_log.txt（设置页可查看）。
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

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private val accent = Color.parseColor("#D7FF3F")

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        log("onCreate savedInstanceState=${savedInstanceState != null}")

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        progressBar = ProgressBar(this).apply { visibility = ViewGroup.GONE }
        statusView = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 11f
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(8), dp(20), dp(6))
            text = tx("正在打开百度登录页…")
        }
        root.addView(progressBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        ))
        root.addView(statusView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        ))
        // 先渲染界面再创建 WebView：即使初始化失败，也能在屏幕上看到原因 + 操作按钮，
        // 而不是黑屏只有一个 Toast。
        setContentView(root)

        if (savedInstanceState != null && savedInstanceState.getBoolean(KEY_SAVED, false)) {
            log(tx("上次会话已保存凭证，直接返回"))
            finish()
            return
        }

        val created = runCatching { createWebView() }
        if (created.isFailure) {
            val e = created.exceptionOrNull()
            log(tx("WebView 创建失败: {0} → 本机无浏览器组件，提示改用粘贴登录", e))
            showFatal(
                title = tx("无法在手表内网页登录"),
                e = e,
                guidance = tx("本机缺少系统 WebView 组件。\n请返回，改用「粘贴 BDUSS / STOKEN」登录。"),
            )
            return
        }
        log(tx("WebView 创建成功"))

        runCatching { CookieManager.getInstance().setAcceptCookie(true) }
            .onFailure { log(tx("setAcceptCookie 失败: {0}", it.message)) }

        val loadResult = runCatching { web?.loadUrl(LOGIN_URL) }
        if (loadResult.isFailure) {
            log(tx("loadUrl 失败: {0}", loadResult.exceptionOrNull()))
            showFatal(tx("页面加载失败"), loadResult.exceptionOrNull())
        } else {
            log(tx("loadUrl({0}) 已发起", LOGIN_URL))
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
                    showFatal(tx("页面加载失败"), RuntimeException("code=${error.errorCode} desc=${error.description} url=${request.url}"))
                }
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: android.webkit.WebResourceResponse) {
                super.onReceivedHttpError(view, request, errorResponse)
                log("onReceivedHttpError main=${request.isForMainFrame} status=${errorResponse.statusCode}")
                if (request.isForMainFrame) {
                    statusView.text = tx("登录页返回 HTTP {0}，点下方「重试」。", errorResponse.statusCode)
                }
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                log("onRenderProcessGone detail=$detail")
                // 必须把死亡的 WebView 移出视图树，否则框架绘制死视图会直接崩溃。
                runCatching { (view.parent as? ViewGroup)?.removeView(view) }
                showFatal(tx("登录页被系统终止"), RuntimeException("renderProcessGone"))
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

    // ────────────────────────────── 共用逻辑 ──────────────────────────────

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

    /** WebView 路径：从 CookieManager 读取并捕获凭证（HttpOnly cookie 对 native 可读）。 */
    private fun tryCaptureCredentials(from: String) {
        if (saved) return
        val cookie = runCatching {
            CookieManager.getInstance().getCookie("https://pan.baidu.com/")
        }.onFailure { log(tx("getCookie 失败({0}): {1}", from, it.message)) }.getOrNull() ?: return
        val bduss = cookie.param("BDUSS") ?: run {
            if (from == "onPageFinished") {
                val names = cookie.split(";").mapNotNull { it.trim().substringBefore('=').takeIf { k -> k.isNotBlank() } }
                log(tx("未捕获 BDUSS({0})，现有 Cookie 键: {1}", from, names))
            }
            return
        }
        val stoken = cookie.param("STOKEN")
        log(tx("捕获 BDUSS({0}) len={1} stoken={2}", from, bduss.length, stoken != null))
        onCredentialsCaptured(bduss, stoken)
    }

    /** 凭证捕获完成。 */
    private fun onCredentialsCaptured(bduss: String, stoken: String?) {
        if (saved) return
        saved = true
        runCatching { tokenStore.saveCookie(bduss, stoken) }
            .onSuccess {
                log(tx("凭证已加密保存，1.5s 后返回"))
                statusView.text = tx("登录成功，正在返回…")
                RoundToast.showOn(root, tx("登录成功"))
                Handler(Looper.getMainLooper()).postDelayed({ finish() }, 1500)
            }
            .onFailure { e ->
                saved = false
                log(tx("保存凭证失败: {0}", e))
                showFatal(tx("凭证保存失败"), e)
            }
    }

    /**
     * 失败页：圆表盘上只放「图标 + 短标题 + 两行说明 + 两个按钮」，
     * 异常详情只写日志；内容超长时整页可上下滚动，且左右留出圆弧安全边距。
     */
    private fun showFatal(title: String, e: Throwable?, guidance: String? = null) {
        val detail = when {
            e == null -> ""
            else -> "${e.javaClass.simpleName}: ${e.message ?: e.toString()}" +
                (e.cause?.let { " (caused by ${it.javaClass.simpleName}: ${it.message})" } ?: "")
        }
        log("FATAL: $title / ${detail.ifBlank { guidance ?: "未知错误" }}")
        RoundToast.showOn(root, title, 3000L)

        root.removeAllViews()
        root.gravity = Gravity.CENTER

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(30), dp(14), dp(30), dp(14))
        }

        box.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_win11_globe)
            setColorFilter(accent)
        }, LinearLayout.LayoutParams(dp(26), dp(26)).apply { gravity = Gravity.CENTER_HORIZONTAL })

        box.addView(TextView(this).apply {
            text = title
            setTextColor(accent)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(4))
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
        ))

        box.addView(TextView(this).apply {
            text = guidance ?: tx("可到「设置 → 关于」查看登录日志定位原因。")
            setTextColor(Color.parseColor("#C6C6C6"))
            textSize = 11f
            gravity = Gravity.CENTER
            setLineSpacing(dp(3).toFloat(), 1f)
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
        ))

        // 主操作：直接回登录页改用粘贴登录（finish 后由登录页接手）。
        box.addView(Button(this).apply {
            text = tx("返回并粘贴登录")
            textSize = 11f
            isAllCaps = false
            setTextColor(Color.BLACK)
            background = GradientDrawable().apply {
                cornerRadius = dp(22).toFloat()
                setColor(accent)
            }
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(40),
        ).apply { topMargin = dp(10) })

        // 次操作：重试一次（例如临时性渲染进程崩溃）。缺 WebView 是固件能力缺失，重试无意义。
        if (guidance == null) box.addView(Button(this).apply {
            text = tx("重试")
            textSize = 11f
            isAllCaps = false
            setTextColor(Color.parseColor("#C6C6C6"))
            background = GradientDrawable().apply {
                cornerRadius = dp(22).toFloat()
                setColor(Color.parseColor("#2A2A2A"))
            }
            setOnClickListener { recreate() }
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(38),
        ).apply { topMargin = dp(6) })

        scroll.addView(box, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        ))
        root.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT,
        ))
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
