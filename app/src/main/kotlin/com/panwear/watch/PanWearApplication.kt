package com.panwear.watch

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Process
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.panwear.watch.data.local.FileIndexDao
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import com.panwear.watch.ui.i18n.tx

@HiltAndroidApp
class PanWearApplication : Application(), Configuration.Provider, ImageLoaderFactory {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    // 懒加载：避免冷启动时在主线程同步构建 Coil 缓存（此前是启动卡顿源之一）。
    @Inject lateinit var imageLoader: dagger.Lazy<ImageLoader>
    // 仅用于「移除体验模式后的一次性演示缓存清理」，懒加载不拖慢冷启动。
    @Inject lateinit var fileIndexDao: dagger.Lazy<FileIndexDao>
    // 诊断日志 12 小时自动清理（懒加载，仅几次文件 stat，开销可忽略）。
    @Inject lateinit var logCleaner: dagger.Lazy<com.panwear.watch.util.LogCleaner>

    override val workManagerConfiguration: Configuration
        // 注意：setMaxSchedulerLimit 不能低于 20（WorkManager 硬性要求），否则 cancel 任务时直接抛
        // IllegalArgumentException 崩溃（见 crash.txt）。这里使用默认配置。
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun newImageLoader(): ImageLoader = imageLoader.get()

    override fun onCreate() {
        super.onCreate()
        // 关键：Shizuku 用 app_process 以 shell 身份拉起 user service（文件浏览进程）时，
        // 系统也会反射实例化本 Application 并调用 onCreate。那个进程无正常 Android 运行环境
        // （Hilt 依赖图、Room、NotificationManager 均不可用），若继续执行下面的初始化会直接
        // 崩溃，导致 user service 进程秒退 → 客户端 onServiceConnected 永远不回调（bound 恒为 false）。
        // 因此 user service 进程只做最小初始化，立刻返回；文件服务本身不依赖这些。
        if (isShizukuServiceProcess()) return

        // Sui（Magisk 模块版 Shizuku）兼容：Sui 环境下必须先 init 才能把 Sui binder 接入
        // Shizuku API，否则会出现「授权管理里已勾选、应用内却始终显示未授权」。
        // 非 Sui 环境返回 false，无副作用。
        runCatching { rikka.sui.Sui.init(BuildConfig.APPLICATION_ID) }
        installCrashReporter()
        logCleaner.get().cleanExpired()
        purgeLegacyDemoCacheOnce()
    }

    /**
     * 是否运行在 Shizuku user service 进程。
     * 该进程由 app_process 以 shell(uid 2000)/root(uid 0) 身份启动，进程名带 :panwear_fs 后缀。
     * 主进程名恒等于包名，绝不会误判；UID 判断仅在"进程名明确非本应用"时作为兜底。
     */
    private fun isShizukuServiceProcess(): Boolean = runCatching {
        val name = Application.getProcessName().orEmpty()
        val uid = Process.myUid()
        name.contains(":panwear_fs") ||
            (name.isNotBlank() && name != BuildConfig.APPLICATION_ID && (uid == 2000 || uid == 0))
    }.getOrDefault(false)

    /**
     * 体验模式（内置演示文件）已移除。旧版本曾把演示文件写入 Room 的 file_index 浏览缓存，
     * 若不清理，升级后「不登录继续」或网络失败回退缓存时仍会显示这些假文件。
     * 这里用一次性标记，在首次启动本版本时清空索引缓存，之后不再重复执行。
     */
    private fun purgeLegacyDemoCacheOnce() {
        val flag = File(filesDir, "demo_cache_purged_v1")
        if (flag.exists()) return
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                fileIndexDao.get().clearAll()
                flag.createNewFile()
            }
        }
    }

    /**
     * 崩溃兜底：堆栈落盘到 filesDir/crash.txt，并发一条本地通知提醒。
     * 不依赖任何 Google 服务或手机伴侣 App（旧方案为 Wearable DataClient 推送）。
     * 下次打开「设置 → 关于」可查看 crash.txt 内容用于定位。
     */
    private fun installCrashReporter() {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val stack = (e ?: t)?.let { x ->
                    if (x is Throwable) x.stackTraceToString() else x.toString()
                } ?: "unknown crash"
                File(filesDir, "crash.txt").writeText(stack)
                notifyCrash(stack)
            }
            if (prev != null) {
                prev.uncaughtException(t, e)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
            }
        }
    }

    private fun notifyCrash(stack: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_CRASH, tx("崩溃上报"), NotificationManager.IMPORTANCE_HIGH)
        )
        val head = stack.lineSequence().firstOrNull { it.isNotBlank() } ?: tx("未知崩溃")
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_CRASH)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(tx("腕盘发生崩溃"))
            .setContentText(head.take(120))
            .setStyle(NotificationCompat.BigTextStyle().bigText(head + "\n\n" + stack.take(600)))
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(NOTIFY_ID_CRASH, notification) }
    }

    private companion object {
        const val CHANNEL_CRASH = "crash_report"
        const val NOTIFY_ID_CRASH = 9001
    }
}
