package com.panwear.watch

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import dagger.hilt.android.HiltAndroidApp
import java.io.File
import javax.inject.Inject

@HiltAndroidApp
class PanWearApplication : Application(), Configuration.Provider, ImageLoaderFactory {
    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var imageLoader: ImageLoader

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .setMaxSchedulerLimit(2)
            .build()

    override fun newImageLoader(): ImageLoader = imageLoader

    override fun onCreate() {
        super.onCreate()
        installCrashReporter()
    }

    /** 崩溃兜底：堆栈落盘 + 尽力经 DataClient 发送到手机伴侣 App 展示。 */
    private fun installCrashReporter() {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val stack = (e ?: t)?.let { x ->
                    if (x is Throwable) x.stackTraceToString() else x.toString()
                } ?: "unknown crash"
                File(filesDir, "crash.txt").writeText(stack)
                val req = PutDataMapRequest.create("/baidu/crash").apply {
                    dataMap.putString("stack", stack.take(8000))
                }
                Wearable.getDataClient(this).putDataItem(req.asPutDataRequest().setUrgent())
            }
            if (prev != null) {
                prev.uncaughtException(t, e)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
            }
        }
    }
}
