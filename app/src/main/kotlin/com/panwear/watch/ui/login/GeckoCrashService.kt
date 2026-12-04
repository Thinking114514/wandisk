package com.panwear.watch.ui.login

import android.app.Service
import android.content.Intent
import android.os.IBinder
import org.mozilla.geckoview.GeckoRuntime
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * GeckoView 原生崩溃上报 Service。
 *
 * Gecko 的 native 进程（主进程或内容进程）崩溃时，会拉起在 Builder 里
 * 通过 .crashHandler() 注册的这个 Service，并带上崩溃进程类型与 minidump
 * 路径。我们把这些信息写入 weblogin_log.txt——这样即使 Java 层的
 * UncaughtExceptionHandler 抓不到 native SIGSEGV，也能在设置页的诊断日志
 * 里看到「崩的是哪个进程」，从而对症下药（而不是两眼一抹黑）。
 */
class GeckoCrashService : Service() {

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val fmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
        val type = intent?.getStringExtra(GeckoRuntime.EXTRA_CRASH_PROCESS_TYPE) ?: "unknown"
        val visibility = intent?.getStringExtra(GeckoRuntime.EXTRA_CRASH_PROCESS_VISIBILITY) ?: "unknown"
        val minidump = intent?.getStringExtra(GeckoRuntime.EXTRA_MINIDUMP_PATH)
        val tag = when (type) {
            GeckoRuntime.CRASHED_PROCESS_TYPE_MAIN -> "主进程"
            GeckoRuntime.CRASHED_PROCESS_TYPE_FOREGROUND_CHILD -> "前台内容进程"
            GeckoRuntime.CRASHED_PROCESS_TYPE_BACKGROUND_CHILD -> "后台内容进程"
            else -> type
        }
        runCatching {
            File(filesDir, "weblogin_log.txt").appendText(
                "${fmt.format(Date())} [GECKO-CRASH] 进程=$tag visibility=$visibility " +
                    "minidump=${minidump ?: "无"}\n"
            )
        }
        stopSelf()
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
