package com.panwear.watch.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.panwear.watch.data.model.PanCategory

/**
 * 更细的文件类型：在 7 个大类基础上，按扩展名再分出 APK / TXT / PDF / Office / 代码等，
 * 让每种常见格式有辨识度高的专属图标（Win11 Fluent 风格：无底色方块、无 emoji、矢量绘制）。
 */
enum class FileKind {
    FOLDER, APK, TXT, PDF, WORD, EXCEL, PPT, CODE,
    IMAGE, VIDEO, AUDIO,
    ZIP, RAR, SEVENZ, TAR, GZ, BZ2, XZ, ARCHIVE, OTHER,
}

/** 根据文件名与大类推断细分类型。 */
fun fileKindFor(name: String?, category: PanCategory): FileKind {
    if (category == PanCategory.FOLDER) return FileKind.FOLDER
    val ext = name?.substringAfterLast('.', "")?.lowercase() ?: ""
    return when (ext) {
        "apk" -> FileKind.APK
        "zip" -> FileKind.ZIP
        "rar" -> FileKind.RAR
        "7z" -> FileKind.SEVENZ
        "tar" -> FileKind.TAR
        "gz", "tgz" -> FileKind.GZ
        "bz2" -> FileKind.BZ2
        "xz" -> FileKind.XZ
        "txt", "log" -> FileKind.TXT
        "pdf" -> FileKind.PDF
        "doc", "docx" -> FileKind.WORD
        "xls", "xlsx", "csv" -> FileKind.EXCEL
        "ppt", "pptx" -> FileKind.PPT
        "md", "markdown", "json", "xml", "kt", "java", "py", "html", "css", "js" -> FileKind.CODE
        "jpg", "jpeg", "png", "gif", "webp", "heic", "bmp", "svg" -> FileKind.IMAGE
        "mp4", "mkv", "mov", "avi", "webm", "m4v", "ts" -> FileKind.VIDEO
        "mp3", "flac", "wav", "aac", "m4a", "ogg", "opus" -> FileKind.AUDIO
        else -> when (category) {
            PanCategory.IMAGE -> FileKind.IMAGE
            PanCategory.VIDEO -> FileKind.VIDEO
            PanCategory.AUDIO -> FileKind.AUDIO
            PanCategory.ARCHIVE -> FileKind.ARCHIVE
            PanCategory.DOCUMENT -> FileKind.TXT
            else -> FileKind.OTHER
        }
    }
}

@Composable
fun Win11FileIcon(
    category: PanCategory,
    name: String? = null,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(30.dp)) {
        val w = size.width
        val h = size.height
        when (fileKindFor(name, category)) {
            FileKind.FOLDER -> drawFolder(w, h)
            FileKind.APK -> drawApk(w, h)
            FileKind.TXT -> drawTxt(w, h)
            FileKind.PDF -> drawOfficeCard(w, h, "PDF", PdfRed, Color.White)
            FileKind.WORD -> drawOfficeCard(w, h, "W", WordBlue, Color.White)
            FileKind.EXCEL -> drawOfficeCard(w, h, "X", ExcelGreen, Color.White)
            FileKind.PPT -> drawOfficeCard(w, h, "P", PptOrange, Color.White)
            FileKind.CODE -> drawOfficeCard(w, h, "</>", CodeDark, CodeTeal)
            FileKind.IMAGE -> drawImage(w, h)
            FileKind.VIDEO -> drawVideo(w, h)
            FileKind.AUDIO -> drawAudio(w, h)
            FileKind.ZIP -> drawZip(w, h)
            FileKind.RAR -> drawOfficeCard(w, h, "RAR", RarBlue, Color.White)
            FileKind.SEVENZ -> drawOfficeCard(w, h, "7Z", SevenZGray, Color.White)
            FileKind.TAR -> drawOfficeCard(w, h, "TAR", TarBrown, Color.White)
            FileKind.GZ -> drawOfficeCard(w, h, "GZ", GzRed, Color.White)
            FileKind.BZ2 -> drawOfficeCard(w, h, "BZ2", Bz2Orange, Color.White)
            FileKind.XZ -> drawOfficeCard(w, h, "XZ", XzTeal, Color.White)
            FileKind.ARCHIVE -> drawArchive(w, h)
            FileKind.OTHER -> drawOther(w, h)
        }
    }
}

private val FolderDark = Color(0xFFF0A930)
private val FolderLight = Color(0xFFFFCE4A)
private val PageWhite = Color(0xFFF5F8FD)
private val PageFold = Color(0xFFC9DCF7)
private val Blue = Color(0xFF4F8DF5)
private val Purple = Color(0xFF9B6BD6)
private val Magenta = Color(0xFFC65CC4)
private val Orange = Color(0xFFE8A33D)
private val Gray = Color(0xFF9AA5B1)
private val AndroidGreen = Color(0xFF3DDC84)
private val PdfRed = Color(0xFFE81123)
private val WordBlue = Color(0xFF2B579A)
private val ExcelGreen = Color(0xFF217346)
private val PptOrange = Color(0xFFD24726)
private val CodeDark = Color(0xFF32343A)
private val CodeTeal = Color(0xFF4EC9B0)
private val ZipOrange = Color(0xFFF0A12E)
private val RarBlue = Color(0xFF2E6FB7)
private val SevenZGray = Color(0xFF4A5560)
private val TarBrown = Color(0xFF9C6B3F)
private val GzRed = Color(0xFFC0392B)
private val Bz2Orange = Color(0xFFD9822B)
private val XzTeal = Color(0xFF2E8B84)

/** 文件夹：Win11 黄色文件夹，上方标签页 + 圆角主体，无背景块。 */
private fun DrawScope.drawFolder(w: Float, h: Float) {
    drawPath(
        Path().apply {
            moveTo(w * 0.06f, h * 0.24f)
            lineTo(w * 0.40f, h * 0.24f)
            lineTo(w * 0.49f, h * 0.34f)
            lineTo(w * 0.94f, h * 0.34f)
            lineTo(w * 0.94f, h * 0.46f)
            lineTo(w * 0.06f, h * 0.46f)
            close()
        },
        color = FolderDark,
    )
    drawRoundRect(
        color = FolderLight,
        topLeft = Offset(w * 0.06f, h * 0.38f),
        size = Size(w * 0.88f, h * 0.48f),
        cornerRadius = CornerRadius(w * 0.09f),
    )
}

/** APK：安卓小机器人（绿），两根天线 + 半圆头 + 眼睛 + 身体。 */
private fun DrawScope.drawApk(w: Float, h: Float) {
    // 天线
    drawLine(AndroidGreen, Offset(w * 0.32f, h * 0.32f), Offset(w * 0.25f, h * 0.17f), h * 0.04f, StrokeCap.Round)
    drawLine(AndroidGreen, Offset(w * 0.68f, h * 0.32f), Offset(w * 0.75f, h * 0.17f), h * 0.04f, StrokeCap.Round)
    // 头（上半圆 + 平底）
    drawArc(
        color = AndroidGreen,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(w * 0.20f, h * 0.26f),
        size = Size(w * 0.60f, h * 0.36f),
    )
    // 眼睛
    drawCircle(Color.White, radius = h * 0.026f, center = Offset(w * 0.39f, h * 0.43f))
    drawCircle(Color.White, radius = h * 0.026f, center = Offset(w * 0.61f, h * 0.43f))
    // 手臂
    drawLine(AndroidGreen, Offset(w * 0.30f, h * 0.62f), Offset(w * 0.17f, h * 0.74f), h * 0.045f, StrokeCap.Round)
    drawLine(AndroidGreen, Offset(w * 0.70f, h * 0.62f), Offset(w * 0.83f, h * 0.74f), h * 0.045f, StrokeCap.Round)
    // 身体
    drawRoundRect(
        color = AndroidGreen,
        topLeft = Offset(w * 0.30f, h * 0.56f),
        size = Size(w * 0.40f, h * 0.28f),
        cornerRadius = CornerRadius(w * 0.12f, h * 0.14f),
    )
}

/** TXT：白纸 + 折角 + 多行灰字（规整文本行）。 */
private fun DrawScope.drawTxt(w: Float, h: Float) {
    drawPage(w, h)
    for (i in 0..3) {
        drawLine(
            color = Gray,
            start = Offset(w * 0.28f, h * (0.42f + i * 0.12f)),
            end = Offset(w * (if (i == 3) 0.52f else 0.74f), h * (0.42f + i * 0.12f)),
            strokeWidth = h * 0.035f,
            cap = StrokeCap.Round,
        )
    }
}

/**
 * Office/代码类：实色圆角卡片 + 白色（或青色）大写字母/符号角标，
 * 模仿 Win11 的 Word/Excel/PPT/PDF 图标语言，一眼能区分格式。
 */
private fun DrawScope.drawOfficeCard(
    w: Float,
    h: Float,
    label: String,
    cardColor: Color,
    textColor: Color,
) {
    val left = w * 0.14f
    val top = h * 0.10f
    val cw = w * 0.72f
    val ch = h * 0.80f
    drawRoundRect(
        color = cardColor,
        topLeft = Offset(left, top),
        size = Size(cw, ch),
        cornerRadius = CornerRadius(w * 0.11f),
    )
    // 右上角折光三角
    drawPath(
        Path().apply {
            moveTo(w * 0.68f, top)
            lineTo(w * 0.86f, top)
            lineTo(w * 0.86f, top + h * 0.18f)
            close()
        },
        color = Color.White.copy(alpha = 0.28f),
    )
    // 用 Android 原生 Canvas 画角标文字（居中），与项目里 RoundToast 的做法一致，
    // 避免依赖本工程 Compose 版本里不可用的 drawText/toSp 扩展。
    drawIntoCanvas { canvas ->
        val paint = android.graphics.Paint().apply {
            isAntiAlias = true
            color = textColor.toArgb()
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            textSize = h * if (label.length > 1) 0.26f else 0.44f
        }
        val fm = paint.fontMetrics
        val baseline = top + ch / 2f - (fm.ascent + fm.descent) / 2f
        canvas.nativeCanvas.drawText(label, w / 2f, baseline, paint)
    }
}

/** 图片：白纸 + 折角，内部蓝色图片符号（圆点太阳 + 山峰）。 */
private fun DrawScope.drawImage(w: Float, h: Float) {
    drawPage(w, h)
    drawRoundRect(
        color = Blue,
        topLeft = Offset(w * 0.24f, h * 0.30f),
        size = Size(w * 0.52f, h * 0.40f),
        cornerRadius = CornerRadius(w * 0.06f),
    )
    drawCircle(color = Color.White, radius = w * 0.065f, center = Offset(w * 0.62f, h * 0.40f))
    drawPath(
        Path().apply {
            moveTo(w * 0.26f, h * 0.68f)
            lineTo(w * 0.44f, h * 0.47f)
            lineTo(w * 0.58f, h * 0.62f)
            lineTo(w * 0.68f, h * 0.52f)
            lineTo(w * 0.76f, h * 0.68f)
            close()
        },
        color = Color.White,
    )
}

/** 视频：紫色圆角卡片 + 白色播放三角。 */
private fun DrawScope.drawVideo(w: Float, h: Float) {
    drawRoundRect(
        color = Purple,
        topLeft = Offset(w * 0.10f, h * 0.22f),
        size = Size(w * 0.80f, h * 0.56f),
        cornerRadius = CornerRadius(w * 0.14f),
    )
    drawPath(
        Path().apply {
            moveTo(w * 0.42f, h * 0.34f)
            lineTo(w * 0.70f, h * 0.50f)
            lineTo(w * 0.42f, h * 0.66f)
            close()
        },
        color = Color.White,
    )
}

/** 音频：品红色音符（符头 + 符干 + 符尾）。 */
private fun DrawScope.drawAudio(w: Float, h: Float) {
    drawCircle(color = Magenta, radius = w * 0.14f, center = Offset(w * 0.30f, h * 0.72f))
    drawCircle(color = Magenta, radius = w * 0.12f, center = Offset(w * 0.70f, h * 0.64f))
    drawRoundRect(
        color = Magenta,
        topLeft = Offset(w * 0.39f, h * 0.24f),
        size = Size(w * 0.09f, h * 0.48f),
        cornerRadius = CornerRadius(w * 0.03f),
    )
    drawRoundRect(
        color = Magenta,
        topLeft = Offset(w * 0.79f, h * 0.18f),
        size = Size(w * 0.09f, h * 0.46f),
        cornerRadius = CornerRadius(w * 0.03f),
    )
    drawPath(
        Path().apply {
            moveTo(w * 0.43f, h * 0.24f)
            lineTo(w * 0.84f, h * 0.14f)
            lineTo(w * 0.84f, h * 0.26f)
            lineTo(w * 0.43f, h * 0.36f)
            close()
        },
        color = Magenta,
    )
}

/** 文档：白纸 + 折角 + 蓝色文本行。 */
private fun DrawScope.drawDocument(w: Float, h: Float) {
    drawPage(w, h)
    for (i in 0..2) {
        drawLine(
            color = Blue,
            start = Offset(w * 0.28f, h * (0.48f + i * 0.13f)),
            end = Offset(w * (if (i == 2) 0.58f else 0.74f), h * (0.48f + i * 0.13f)),
            strokeWidth = h * 0.045f,
            cap = StrokeCap.Round,
        )
    }
}

/** ZIP：橙黄卡片 + 白 ZIP 角标（专属图标，与 rar/7z 的通用压缩包区分）。 */
private fun DrawScope.drawZip(w: Float, h: Float) {
    drawOfficeCard(w, h, "ZIP", ZipOrange, Color.White)
}

/** 压缩包：橙色盒子 + 盒盖 + 拉链线。 */
private fun DrawScope.drawArchive(w: Float, h: Float) {
    drawRoundRect(
        color = Orange,
        topLeft = Offset(w * 0.14f, h * 0.34f),
        size = Size(w * 0.72f, h * 0.48f),
        cornerRadius = CornerRadius(w * 0.08f),
    )
    drawRoundRect(
        color = Color(0xFFFFC77A),
        topLeft = Offset(w * 0.10f, h * 0.22f),
        size = Size(w * 0.80f, h * 0.18f),
        cornerRadius = CornerRadius(w * 0.06f),
    )
    drawLine(
        color = Color.White,
        start = Offset(w * 0.42f, h * 0.50f),
        end = Offset(w * 0.42f, h * 0.74f),
        strokeWidth = h * 0.035f,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = Color.White,
        start = Offset(w * 0.58f, h * 0.50f),
        end = Offset(w * 0.58f, h * 0.74f),
        strokeWidth = h * 0.035f,
        cap = StrokeCap.Round,
    )
}

/** 其他文件：灰白纸 + 折角 + 灰色文本行。 */
private fun DrawScope.drawOther(w: Float, h: Float) {
    drawPage(w, h)
    for (i in 0..1) {
        drawLine(
            color = Gray,
            start = Offset(w * 0.28f, h * (0.52f + i * 0.15f)),
            end = Offset(w * 0.70f, h * (0.52f + i * 0.15f)),
            strokeWidth = h * 0.04f,
            cap = StrokeCap.Round,
        )
    }
}

/** 通用纸张：白纸主体 + 右上角折角。 */
private fun DrawScope.drawPage(w: Float, h: Float) {
    drawPath(
        Path().apply {
            moveTo(w * 0.20f, h * 0.10f)
            lineTo(w * 0.66f, h * 0.10f)
            lineTo(w * 0.82f, h * 0.26f)
            lineTo(w * 0.82f, h * 0.90f)
            lineTo(w * 0.20f, h * 0.90f)
            close()
        },
        color = PageWhite,
    )
    drawPath(
        Path().apply {
            moveTo(w * 0.66f, h * 0.10f)
            lineTo(w * 0.66f, h * 0.26f)
            lineTo(w * 0.82f, h * 0.26f)
            close()
        },
        color = PageFold,
    )
}
