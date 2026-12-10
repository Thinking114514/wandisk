package com.panwear.watch.util

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 日志自动清理：诊断日志（api_log.txt / weblogin_log.txt / crash.txt）超过
 * 12 小时未更新即在下次启动（或 ApiLog 写入）时清空。
 * 判定依据是文件 lastModified——每次追加写入都会刷新它，所以「12 小时无写入」即过期。
 */
@Singleton
class LogCleaner @Inject constructor(@ApplicationContext private val context: Context) {
    companion object {
        /** 日志保留时长：12 小时 */
        const val MAX_AGE_MS = 12L * 60 * 60 * 1000
        val LOG_FILES = listOf("api_log.txt", "weblogin_log.txt", "crash.txt")
    }

    /** 清掉所有超过 12 小时未更新的日志文件。App 启动时调用，开销仅几次 stat。 */
    fun cleanExpired() {
        runCatching {
            val now = System.currentTimeMillis()
            LOG_FILES.forEach { name ->
                val f = File(context.filesDir, name)
                if (f.exists() && now - f.lastModified() > MAX_AGE_MS) f.delete()
            }
        }
    }
}
