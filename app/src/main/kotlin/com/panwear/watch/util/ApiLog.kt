package com.panwear.watch.util

import android.content.Context
import com.panwear.watch.ui.i18n.tx
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 轻量接口错误日志：写入 filesDir/api_log.txt，随诊断日志导出。
 * 专门记录接口层异常（HTTP 状态、errno、网络异常），用于远程定位看着一样但实际不同的接口故障。
 */
@Singleton
class ApiLog @Inject constructor(@ApplicationContext private val context: Context) {
    private val file: File get() = File(context.filesDir, "api_log.txt")
    private val fmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.CHINA)

    fun append(source: String, detail: String) {
        runCatching {
            // 12 小时无写入（进程长时间运行不重启）则先清空过期日志。
            // lastModified 随每次写入刷新，超时即代表这段日志已陈旧。
            if (file.exists() && System.currentTimeMillis() - file.lastModified() > LogCleaner.MAX_AGE_MS) {
                file.delete()
            }
            // 上限 200KB，超限保留最新一半。
            if (file.exists() && file.length() > 200_000L) {
                file.writeText(file.readText().takeLast(100_000))
            }
            file.appendText("${fmt.format(Date())} [$source] $detail\n")
        }
    }
}
