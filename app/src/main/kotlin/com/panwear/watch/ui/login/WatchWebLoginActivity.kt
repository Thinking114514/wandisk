package com.panwear.watch.ui.login

import android.annotation.SuppressLint
import android.graphics.Color
import android.net.Uri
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
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoPreferenceController
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebExtension

/**
 * 手表独立登录（v4）：百度官方「手机版登录页」，支持 手机号+短信验证码 / 账号密码。
 * 登录成功后从 Cookie 捕获 BDUSS / STOKEN 加密保存，全程无需手机伴侣 App。
 *
 * v4 双引擎：
 *  - 优先使用系统 WebView；
 *  - 部分手表固件（如 SM-L3150）不内置 WebView 组件 → 自动降级 **GeckoView**（内置
 *    Mozilla 引擎，随 APK 打包，不依赖系统组件）；
 *  - Gecko 引擎下 HttpOnly 的 BDUSS 由内置 WebExtension（cookies 权限）经
 *    runtime 消息通道回传，见 assets/mozilla_extensions/panwear-login/。
 *
 * 日志：全生命周期写 filesDir/weblogin_log.txt（设置页可查看）。
 */
@AndroidEntryPoint
class WatchWebLoginActivity : ComponentActivity() {

    @Inject lateinit var tokenStore: TokenStore

    private var saved = false
    private var web: WebView? = null
    private var geckoSession: GeckoSession? = null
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

        // 检测上次是否非正常退出： Gecko 启动时写运行标记，只有页面完整加载
        // 完成才清除。若本次 onCreate 发现标记还在，说明上次进程在加载中途被杀。
        runCatching {
            val flag = File(filesDir, CRASH_FLAG)
            if (flag.exists()) {
                val startedAt = flag.readText().trim()
                val elapsed = System.currentTimeMillis() - (startedAt.toLongOrNull() ?: System.currentTimeMillis())
                log("检测到上次 Gecko 非正常退出：启动后 ${elapsed}ms 进程终止（未走到 onPageStop 成功）")
                flag.delete()
                // 连续异常退出计数：达到阈值就熔断，避免陷入「启动 → ~16s 崩溃 → 重启」死循环。
                val cf = File(filesDir, CRASH_COUNT)
                val n = (runCatching { cf.readText().trim().toIntOrNull() }.getOrNull() ?: 0) + 1
                cf.writeText("$n")
                log("Gecko 连续异常退出计数: $n / $CRASH_LIMIT")
            }
        }
        // 启动时记录可用内存：坐实是否为低内存杀手（LMK）SIGKILL。
        // LMK 杀进程不会给 Java 层任何回调，日志里只会看到「启动后 N ms 进程终止」。
        runCatching {
            val am = getSystemService(android.app.ActivityManager::class.java)
            val info = android.app.ActivityManager.MemoryInfo()
            am?.getMemoryInfo(info)
            log("内存快照 avail=${info.availMem / 1048576}MB total=${info.totalMem / 1048576}MB " +
                "threshold=${info.threshold / 1048576}MB lowMemory=${info.lowMemory}")
        }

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
            log("WebView 创建失败: $e → 尝试 GeckoView 内置引擎兜底")
            startGecko()
            return
        }
        log("WebView 创建成功")

        runCatching { CookieManager.getInstance().setAcceptCookie(true) }
            .onFailure { log("setAcceptCookie 失败: ${it.message}") }

        val loadResult = runCatching { web?.loadUrl(LOGIN_URL) }
        if (loadResult.isFailure) {
            log("loadUrl 失败: ${loadResult.exceptionOrNull()} → 尝试 GeckoView 兜底")
            startGecko()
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

    // ─────────────────────────── GeckoView 兜底引擎 ───────────────────────────

    /**
     * 在 GeckoRuntime 创建前注入省内存 pref。32 位进程地址空间有限，
     * WebGL / WebRender / JIT / 大缓存会占用大量内存，逐一关掉。
     * 每个 pref 独立 try-catch：某个 pref 名在 140 ESR 不存在也不影响其余。
     */
    private fun applyLowMemoryPrefs() {
        val boolPrefs = arrayOf(
            "webgl.disabled" to true,
            "webgl.force-enabled" to false,
            "gfx.webrender.all" to false,
            "gfx.webrender.enabled" to false,
            "gfx.canvas.azure.accelerated" to false,
            "javascript.options.ion" to false,       // 关闭 Ion JIT
            "javascript.options.baselinejit" to false,
            "javascript.options.wasm" to false,
            "browser.sessionstore.enabled" to false,
            "browser.sessionstore.resume_from_crash" to false,
            "dom.webnotifications.enabled" to false,
            "network.http.http2.enabled" to false,
        )
        val intPrefs = arrayOf(
            "dom.ipc.processCount" to 1,             // 只留一个内容进程
            "dom.ipc.processCount.web" to 1,
            "image.mem.max_decoded_image_kb" to 16384, // 限制解码图片缓存 16MB
            "browser.cache.memory.capacity" to 16384,
            "network.http.max-connections" to 6,
            "media.autoplay.default" to 5,           // 5 = 阻止所有自动播放
        )
        // setGeckoPref 返回 GeckoResult，此处 fire-and-forget（异步生效），
        // 不用 runBlocking 等待——Gecko 线程未就绪时阻塞等待有死锁风险。
        boolPrefs.forEach { (k, v) ->
            runCatching {
                GeckoPreferenceController.setGeckoPref(k, v, GeckoPreferenceController.PREF_BRANCH_DEFAULT)
            }.onFailure { log("pref $k 设置失败: ${it.message}") }
        }
        intPrefs.forEach { (k, v) ->
            runCatching {
                GeckoPreferenceController.setGeckoPref(k, v, GeckoPreferenceController.PREF_BRANCH_DEFAULT)
            }.onFailure { log("pref $k 设置失败: ${it.message}") }
        }
        log("省内存 pref 已注入: ${boolPrefs.size + intPrefs.size} 项")
    }

    private fun startGecko() {
        // 熔断：Gecko 在本机反复崩溃（大概率 LMK 内存不足）时不再自动重启，
        // 否则会陷入「启动 → ~16s 崩溃 → 重启」死循环。引导用户走轻量登录方式。
        val crashes = runCatching { File(filesDir, CRASH_COUNT).readText().trim().toIntOrNull() }.getOrNull() ?: 0
        if (crashes >= CRASH_LIMIT) {
            log("触发熔断：Gecko 已连续异常退出 $crashes 次，停止自动启动，引导改用粘贴登录")
            showGeckoFuseGuidance()
            return
        }
        web?.apply { runCatching { destroy() } }
        web = null
        statusView.text = "正在启动内置浏览器引擎（Gecko）…\n首次启动需要数秒。"
        // 进程被系统杀（LMK）或 native SIGSEGV 时，Java 的 UncaughtExceptionHandler
        // 抓不到。写「运行标记」：只有走到 onPageStop 成功才会清除；下次 onCreate
        // 若发现标记还在，说明上次是非正常退出，日志里直接标注。
        File(filesDir, CRASH_FLAG).writeText("${System.currentTimeMillis()}")
        log("运行标记已写入（等待 onPageStop 清除）")

        // 在 Runtime 创建【之前】注入省内存 pref——创建后再改部分 pref 不生效。
        // 32 位手表地址空间紧张，WebGL/WebRender/JIT/大缓存是内存大户，全部关掉。
        applyLowMemoryPrefs()

        val runtime = try {
            val geckoSettings = org.mozilla.geckoview.GeckoRuntimeSettings.Builder()
                .fissionEnabled(false)              // 关多进程站点隔离
                .extensionsProcessEnabled(false)    // 扩展回主进程，不单独 fork
                .javaScriptEnabled(true)
                .webFontsEnabled(false)             // 不下载网页字体（省内存+流量）
                .webManifest(false)
                .loginAutofillEnabled(false)
                .translationsOfferPopup(false)
                .globalPrivacyControlEnabled(false)
                .inputAutoZoomEnabled(false)
                .forceUserScalableEnabled(false)
                .disableShip(false)
                .aboutConfigEnabled(false)
                .consoleOutput(false)
                .debugLogging(false)
                .glMsaaLevel(0)                     // 关多重采样
                .lowMemoryDetection(false)          // 低内存时不主动回收，避免连锁崩溃
                .crashHandler(GeckoCrashService::class.java) // native 崩溃 -> 写日志
                .build()
            // 进程内单例：优先复用已创建的实例，其次取 Gecko 内部既有实例，
            // 都没有才新建。进程被 LMK 杀后立刻重启时，native 单例槽位可能尚未
            // 释放，getDefault 会短暂返回 null——短延迟重试几次，避免误报
            // "Only one GeckoRuntime instance is allowed" 连锁 FATAL。
            var rt = geckoRuntime
            if (rt == null) {
                repeat(3) { i ->
                    rt = runCatching { GeckoRuntime.getDefault(applicationContext) }.getOrNull()
                    if (rt != null || i == 2) return@repeat
                    Thread.sleep(150)
                }
            }
            rt ?: GeckoRuntime.create(applicationContext, geckoSettings).also { geckoRuntime = it }
        } catch (e: Exception) {
            log("GeckoRuntime 创建失败: $e")
            File(filesDir, CRASH_FLAG).runCatching { delete() }
            showFatal("内置浏览器引擎启动失败", e)
            return
        }
        log("GeckoRuntime 就绪（精简配置+省内存 pref+崩溃上报）")

        val settings = GeckoSessionSettings.Builder()
            .useTrackingProtection(false)
            // 手机版 UA：百度据此返回支持「手机号 + 短信验证码」的登录页。
            .userAgentOverride(MOBILE_UA)
            .build()
        val session = GeckoSession(settings)
        geckoSession = session

        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                log("gecko onPageStart url=$url")
                progressBar.visibility = ViewGroup.VISIBLE
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                log("gecko onPageStop success=$success")
                if (success) {
                    // 页面完整加载完成 → 引擎扛住了最重的一步：清运行标记 + 归零崩溃计数。
                    runCatching { File(filesDir, CRASH_FLAG).delete() }
                    runCatching { File(filesDir, CRASH_COUNT).writeText("0") }
                }
                progressBar.visibility = ViewGroup.GONE
                if (success) {
                    // 凭证主要由扩展的轮询/事件上报，这里只是记录状态。
                    if (!saved && statusView.text.toString().startsWith("正在")) {
                        statusView.text = "登录页已打开。\n在手机号登录并成功后，本页会自动保存凭证并返回。"
                    }
                } else {
                    statusView.text = "页面加载失败，请点下方「重试」。"
                }
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                progressBar.visibility = if (progress in 1..99) ViewGroup.VISIBLE else ViewGroup.GONE
            }
        }

        // 内容进程崩溃/被杀回调：这是定位 native 崩溃最直接的证据。
        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onFirstContentfulPaint(session: GeckoSession) {
                log("gecko onFirstContentfulPaint 首屏已绘制（引擎工作正常）")
            }

            override fun onCrash(session: GeckoSession) {
                log("gecko [onCrash] 内容进程崩溃（native）")
                showFatal("内置浏览器内容进程崩溃", RuntimeException("content process crash"))
            }

            override fun onKill(session: GeckoSession) {
                log("gecko [onKill] 内容进程被系统杀死（大概率内存不足）")
                showFatal("系统内存不足，浏览器进程被终止", RuntimeException("content process killed by system"))
            }
        }

        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLoadRequest(session: GeckoSession, request: GeckoSession.NavigationDelegate.LoadRequest): GeckoResult<AllowOrDeny> {
                val host = runCatching { Uri.parse(request.uri).host }.getOrNull()
                val blocked = host?.endsWith("baidu.com") != true
                log("gecko onLoadRequest host=$host blocked=$blocked")
                return if (blocked) GeckoResult.deny() else GeckoResult.allow()
            }
        }

        // 内置扩展：捕获 HttpOnly 的 BDUSS/STOKEN 并回传。
        runCatching {
            runtime.webExtensionController
                .ensureBuiltIn(EXT_LOCATION, EXT_ID)
                .accept { ext ->
                    log("扩展已装载 id=${ext?.id}")
                    ext?.setMessageDelegate(object : WebExtension.MessageDelegate {
                        override fun onMessage(nativeApp: String, message: Any, sender: WebExtension.MessageSender): GeckoResult<Any>? {
                            if (message is JSONObject && message.optString("type") == "cookies") {
                                val bduss = message.optString("bduss")
                                val stoken = message.optString("stoken").takeIf { it.isNotBlank() && it != "null" }
                                log("扩展回传凭证 bduss=${bduss.length} stoken=${stoken != null}")
                                if (bduss.isNotBlank()) onCredentialsCaptured(bduss, stoken)
                            }
                            return null
                        }
                    }, "browser.runtime")
                }
        }.onFailure { log("装载 Cookie 扩展失败: ${it}") }

        val view = GeckoView(this)
        root.addView(view, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f,
        ))
        try {
            session.open(runtime)
            view.setSession(session)
            session.loadUri(LOGIN_URL)
            log("gecko loadUri($LOGIN_URL) 已发起")
        } catch (e: Exception) {
            log("gecko 启动失败: $e")
            showFatal("内置浏览器引擎启动失败", e)
        }
    }

    // ────────────────────────────── 共用逻辑 ──────────────────────────────

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_SAVED, saved)
    }

    override fun onDestroy() {
        geckoSession?.let { s ->
            runCatching { s.stop() }
            runCatching { s.close() }
        }
        geckoSession = null
        web?.apply {
            runCatching { stopLoading() }
            runCatching { destroy() }
        }
        web = null
        super.onDestroy()
    }

    /** WebView 路径：从 CookieManager 读取并捕获凭证。 */
    private fun tryCaptureCredentials(from: String) {
        if (saved) return
        val cookie = runCatching {
            CookieManager.getInstance().getCookie("https://pan.baidu.com/")
        }.onFailure { log("getCookie 失败($from): ${it.message}") }.getOrNull() ?: return
        val bduss = cookie.param("BDUSS") ?: run {
            if (from == "onPageFinished") {
                val names = cookie.split(";").mapNotNull { it.trim().substringBefore('=').takeIf { k -> k.isNotBlank() } }
                log("未捕获 BDUSS($from)，现有 Cookie 键: $names")
            }
            return
        }
        val stoken = cookie.param("STOKEN")
        log("捕获 BDUSS($from) len=${bduss.length} stoken=${stoken != null}")
        onCredentialsCaptured(bduss, stoken)
    }

    /** 凭证捕获完成（WebView / Gecko / 扩展三条路径共用）。 */
    private fun onCredentialsCaptured(bduss: String, stoken: String?) {
        if (saved) return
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

        val retry = Button(this).apply {
            text = "重试"
            setOnClickListener { recreate() }
        }
        root.addView(retry, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { gravity = Gravity.CENTER })
    }

    /**
     * 崩溃熔断引导：Gecko 连续多次非正常退出后调用。
     * 不再自动重启引擎（否则每 ~16s 崩一次无限循环），给用户两条明确出路：
     * 推荐走轻量的「粘贴 BDUSS / STOKEN」登录；也保留手动再试一次的入口。
     */
    private fun showGeckoFuseGuidance() {
        progressBar.visibility = ViewGroup.GONE
        statusView.text = buildString {
            append("内置浏览器在本手表上反复崩溃（内存不足）。\n\n")
            append("建议改用「粘贴 BDUSS / STOKEN」登录：\n")
            append("无需浏览器，打开更快、更稳定。\n")
            append("入口：登录页 → 粘贴 Cookie 登录。")
        }
        val back = Button(this).apply {
            text = "返回，用粘贴方式登录"
            setOnClickListener { finish() }
        }
        root.addView(back, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        ))
        val retry = Button(this).apply {
            text = "仍要再试一次（可能再次崩溃）"
            setOnClickListener {
                runCatching { File(filesDir, CRASH_COUNT).writeText("0") }
                runCatching { File(filesDir, CRASH_FLAG).delete() }
                root.removeView(this)
                root.removeView(back)
                startGecko()
            }
        }
        root.addView(retry, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        ))
    }

    private fun String.param(key: String): String? =
        split(";").map { it.trim() }
            .firstOrNull { it.startsWith("$key=") }
            ?.substringAfter('=')?.takeIf { it.isNotBlank() }

    private companion object {
        const val KEY_SAVED = "watch_web_login_saved"
        const val CRASH_FLAG = "gecko_running.flag"
        const val CRASH_COUNT = "gecko_crash_count.txt"
        const val CRASH_LIMIT = 2   // 连续 2 次非正常退出即熔断，不再自动重启

        // GeckoRuntime 是进程内单例，需自行缓存（GeckoRuntime.getInstance() 包级可见，外部访问不到）
        @Volatile
        var geckoRuntime: GeckoRuntime? = null

        // 与真机浏览器一致的完整手机 UA（部分手表 UA 过短会被百度判为异常客户端）。
        const val MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 13; Watch) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Version/4.0 Chrome/119.0.6045.163 Mobile Safari/537.36"

        // 百度「手机版」登录页：支持 手机号+短信验证码 / 手机号+密码 / 账号密码。
        // 登录成功后跳回网盘域，BDUSS/STOKEN 落在该域 Cookie 中。
        const val LOGIN_URL =
            "https://wappass.baidu.com/passport/?login&tpl=netdisk&u=https%3A%2F%2Fpan.baidu.com%2F"

        // 内置 Cookie 捕获扩展：与 manifest.json 的 browser_specific_settings.gecko.id 一致。
        const val EXT_LOCATION = "resource://android/assets/mozilla_extensions/panwear-login"
        const val EXT_ID = "panwear-login@panwear.watch"
    }
}
