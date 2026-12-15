package com.panwear.watch.util

import com.panwear.watch.data.model.PanCategory
import com.panwear.watch.ui.i18n.tx
import com.panwear.watch.data.model.PanItem
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val dateFmt = DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.CHINA)
private val shortDateFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.CHINA)

fun formatBytes(bytes: Long): String {
    if (bytes < 0) return "—"
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    if (gb < 1024) return String.format(Locale.US, "%.2f GB", gb)
    return String.format(Locale.US, "%.2f TB", gb / 1024.0)
}

fun formatSpeed(bytesPerSec: Long): String = if (bytesPerSec <= 0) "…" else "${formatBytes(bytesPerSec)}/s"

fun formatDate(epochSeconds: Long): String {
    if (epochSeconds <= 0) return tx("未知时间")
    return dateFmt.format(Instant.ofEpochSecond(epochSeconds).atZone(ZoneId.systemDefault()))
}

fun formatDateShort(epochSeconds: Long): String {
    if (epochSeconds <= 0) return tx("未知")
    return shortDateFmt.format(Instant.ofEpochSecond(epochSeconds).atZone(ZoneId.systemDefault()))
}

fun relativeTime(epochMillis: Long): String {
    if (epochMillis <= 0) return tx("刚刚")
    val delta = abs(System.currentTimeMillis() - epochMillis)
    return when {
        delta < 60_000 -> tx("刚刚")
        delta < 3_600_000 -> tx("{0} 分钟前", delta / 60_000)
        delta < 86_400_000 -> tx("{0} 小时前", delta / 3_600_000)
        delta < 30L * 86_400_000 -> tx("{0} 天前", delta / 86_400_000)
        else -> formatDateShort(epochMillis / 1000)
    }
}

fun categoryFor(name: String, isDir: Boolean, remoteCategory: Int = -1): PanCategory {
    // 文件夹只认 isDir；百度 category=6 是「其他」（zip/apk 等）而非文件夹，
    // 早前把 6 当文件夹会让压缩包全显示成黄色文件夹，且遮挡按扩展名的细分图标。
    if (isDir) return PanCategory.FOLDER
    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    val byName = when {
        ext in setOf("jpg", "jpeg", "png", "gif", "webp", "heic", "bmp", "svg") -> PanCategory.IMAGE
        ext in setOf("mp4", "mkv", "mov", "avi", "webm", "m4v", "ts") -> PanCategory.VIDEO
        ext in setOf("mp3", "flac", "wav", "aac", "m4a", "ogg", "opus") -> PanCategory.AUDIO
        ext in setOf("txt", "md", "markdown", "json", "xml", "csv", "kt", "java", "py", "log", "html", "css", "js") -> PanCategory.DOCUMENT
        ext in setOf("pdf", "doc", "docx", "ppt", "pptx", "xls", "xlsx", "epub") -> PanCategory.DOCUMENT
        ext in setOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz") -> PanCategory.ARCHIVE
        else -> PanCategory.OTHER
    }
    // 服务端分类仅在文件名判断不出（OTHER）时兜底补全。
    if (byName != PanCategory.OTHER) return byName
    return when (remoteCategory) {
        1 -> PanCategory.VIDEO
        2 -> PanCategory.AUDIO
        3 -> PanCategory.IMAGE
        4 -> PanCategory.DOCUMENT
        7 -> PanCategory.ARCHIVE
        else -> PanCategory.OTHER
    }
}

fun itemSubtitle(item: PanItem): String = when {
    item.isDir -> tx("文件夹 · {0}", formatDate(item.modifiedAt))
    item.category == PanCategory.IMAGE -> "${formatBytes(item.size)} · ${formatDate(item.modifiedAt)}"
    else -> "${formatBytes(item.size)} · ${formatDate(item.modifiedAt)}"
}

fun normalizeDir(path: String): String {
    if (path.isBlank() || path == "/") return "/"
    val trimmed = path.trim()
    return "/" + trimmed.trim('/').replace(Regex("/{2,}"), "/")
}

fun joinPath(parent: String, name: String): String {
    val p = normalizeDir(parent)
    val clean = name.trim('/').trim()
    return if (p == "/") "/$clean" else "$p/$clean"
}

fun parentPath(path: String): String? {
    val p = normalizeDir(path)
    if (p == "/") return null
    val parent = p.substringBeforeLast('/', missingDelimiterValue = "/")
    return if (parent.isBlank()) "/" else parent
}

fun breadcrumb(path: String): String {
    val p = normalizeDir(path)
    if (p == "/") return tx("根目录")
    val segments = p.trim('/').split('/')
    return if (segments.size <= 2) p else "…/" + segments.takeLast(2).joinToString("/")
}

fun fileExtension(name: String): String = name.substringAfterLast('.', "").lowercase(Locale.ROOT)

fun isPreviewableText(item: PanItem): Boolean =
    !item.isDir && fileExtension(item.name) in setOf("txt", "md", "markdown", "json", "xml", "csv", "log", "kt", "java", "py", "html", "css", "js")

fun isPreviewableImage(item: PanItem): Boolean = !item.isDir && item.category == PanCategory.IMAGE
