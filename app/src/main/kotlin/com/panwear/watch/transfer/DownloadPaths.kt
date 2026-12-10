package com.panwear.watch.transfer

import android.content.Context
import android.os.Environment
import java.io.File

/**
 * 统一的下载目录解析：下载 Worker、本地文件浏览页共用同一处，避免两处路径不一致。
 * configured 为空时使用应用专属外部下载目录（免存储权限）。
 */
object DownloadPaths {
    fun root(context: Context, configured: String = ""): File {
        val dir = if (configured.isNotBlank()) {
            File(configured)
        } else {
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: File(context.filesDir, "downloads")
        }
        runCatching { if (!dir.exists()) dir.mkdirs() }
        return dir
    }
}
