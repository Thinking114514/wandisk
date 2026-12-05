package com.panwear.watch

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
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

@HiltAndroidApp
class PanWearApplication : Application(), Configuration.Provider, ImageLoaderFactory {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    // 懒加载：避免冷启动时在主线程同步构建 Coil 缓存（此前是启动卡顿源之一）。
    @Inject lateinit var imageLoader: dagger.Lazy<ImageLoader>
    // 仅用于「移除体验模式后的一次性演示缓存清理」，懒加载不拖慢冷启动。
    @Inject lateinit var fileIndexDao: dagger.Lazy<FileIndexDao>

    override val workManagerConfiguration: Configuration
        // 注意：setMaxSchedulerLimit 不能低于 20（WorkManager 硬性要求），否则 cancel 任务时直接抛
        // IllegalArgumentException 崩溃（见 crash.txt）。这里使用默认配置。
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun newImageLoader(): ImageLoader = imageLoader.get()

    override fun onCreate() {
        super.onCreate()
        installCrashReporter()
        purgeLegacyDemoCacheOnce()
    }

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
            NotificationChannel(CHANNEL_CRASH, "崩溃上报", NotificationManager.IMPORTANCE_HIGH)
        )
        val head = stack.lineSequence().firstOrNull { it.isNotBlank() } ?: "未知崩溃"
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_CRASH)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("腕盘发生崩溃")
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
