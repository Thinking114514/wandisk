package com.panwear.watch.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas

/**
 * Windows 11（Fluent）风格功能图标库：纯 Canvas 矢量、圆头线性描边、无底色方块、无 emoji。
 * 全部图标共用一套几何基准（0..1 归一化坐标），单色 tint 绘制，随主题着色。
 * 与 Win11FileIcon（文件类型彩色图标）互补：这里负责操作/状态/菜单等功能性图标。
 */

@Composable
private fun IconCanvas(
    modifier: Modifier,
    tint: Color,
    draw: DrawScope.() -> Unit,
) {
    // 兜底最小尺寸：调用方若漏传 size（如放在 contentAlignment=Center 的 Box 里），
    // 宽松约束会把 Canvas 测成 0×0 导致图标完全不显示。
    // 取 16dp——应用里最小的显式图标也是 16dp，故不影响任何已传尺寸的图标，只救「漏传→0」的情况。
    Canvas(modifier = modifier.defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)) {
        val s = minOf(size.width, size.height)
        val ox = (size.width - s) / 2f
        val oy = (size.height - s) / 2f
        // 直接用原生 Canvas 的 save/scale/restore 把 0..1 归一化坐标映射到正方形绘制区。
        // 之前用 DrawScope.withTransform 在部分 Compose 版本上绘制 lambda 未生效（图标画不出来），
        // 这里改为显式 save/scale，再把 draw lambda 放进缩放后的坐标系执行，最可靠。
        drawIntoCanvas { native ->
            native.save()
            native.translate(ox, oy)
            native.scale(s, s)
            draw()
            native.restore()
        }
    }
}

/** 线性描边：圆头 + 圆角连接，Fluent 的简洁手感。 */
private fun strokeStyle(width: Float = 0.085f) =
    Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round)

/**
 * 兼容 Android Path 风格的 arcToCompat(cx, cy, rx, ry, start, sweep, forceMove)，
 * Compose 的 Path.arcTo 只接受 Rect，这里做一层转换。
 */
private fun Path.arcToCompat(
    cx: Float, cy: Float, rx: Float, ry: Float,
    startAngle: Float, sweepAngle: Float, forceMoveTo: Boolean,
) {
    arcTo(Rect(cx - rx, cy - ry, cx + rx, cy + ry), startAngle, sweepAngle, forceMoveTo)
}

// ---------------- 状态图标 ----------------

/** 空状态：Fluent 空盒子/收件箱。 */
@Composable
fun Win11EmptyIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    val st = strokeStyle()
    drawPath(
        Path().apply {
            moveTo(0.16f, 0.44f)
            lineTo(0.30f, 0.18f)
            lineTo(0.70f, 0.18f)
            lineTo(0.84f, 0.44f)
            lineTo(0.84f, 0.80f)
            lineTo(0.16f, 0.80f)
            close()
        },
        color = tint, style = st,
    )
    drawLine(tint, Offset(0.16f, 0.44f), Offset(0.38f, 0.44f), st.width, StrokeCap.Round)
    drawLine(tint, Offset(0.62f, 0.44f), Offset(0.84f, 0.44f), st.width, StrokeCap.Round)
}

/** 错误/警告：Fluent 三角警示，内含感叹号。 */
@Composable
fun Win11ErrorIcon(modifier: Modifier = Modifier, tint: Color = IconWarn) = IconCanvas(modifier, tint) {
    val st = strokeStyle()
    drawPath(
        Path().apply {
            moveTo(0.50f, 0.16f)
            lineTo(0.88f, 0.82f)
            lineTo(0.12f, 0.82f)
            close()
        },
        color = tint, style = st,
    )
    drawLine(tint, Offset(0.50f, 0.40f), Offset(0.50f, 0.60f), st.width, StrokeCap.Round)
    drawCircle(tint, radius = st.width / 2f, center = Offset(0.50f, 0.71f))
}

/** 离线：Fluent 云 + 斜杠（断连）。 */
@Composable
fun Win11OfflineIcon(modifier: Modifier = Modifier, tint: Color = IconWarn) = IconCanvas(modifier, tint) {
    val st = strokeStyle()
    drawPath(
        Path().apply {
            moveTo(0.30f, 0.66f)
            lineTo(0.26f, 0.66f)
            // 云左半
            moveTo(0.26f, 0.66f)
            arcToCompat(0.16f, 0.16f, 0f, 0f, 150f, 110f, false)
            // 云顶
            moveTo(0.34f, 0.46f)
            arcToCompat(0.20f, 0.20f, 0f, 0f, 200f, 140f, false)
            // 云右半
            moveTo(0.72f, 0.66f)
            arcToCompat(0.14f, 0.14f, 0f, 0f, 20f, 100f, false)
            lineTo(0.74f, 0.66f)
        },
        color = tint, style = st,
    )
    drawLine(tint, Offset(0.20f, 0.20f), Offset(0.80f, 0.80f), st.width, StrokeCap.Round)
}

// ---------------- 操作图标 ----------------

/** 下载：向下箭头 + 底线托盘。 */
@Composable
fun Win11DownloadIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    val st = strokeStyle()
    drawLine(tint, Offset(0.50f, 0.18f), Offset(0.50f, 0.68f), st.width, StrokeCap.Round)
    drawPath(
        Path().apply {
            moveTo(0.32f, 0.50f)
            lineTo(0.50f, 0.68f)
            lineTo(0.68f, 0.50f)
        },
        color = tint, style = st,
    )
    drawLine(tint, Offset(0.22f, 0.82f), Offset(0.78f, 0.82f), st.width, StrokeCap.Round)
}

/** 上传：向上箭头 + 底线托盘。 */
@Composable
fun Win11UploadIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    val st = strokeStyle()
    drawLine(tint, Offset(0.50f, 0.70f), Offset(0.50f, 0.20f), st.width, StrokeCap.Round)
    drawPath(
        Path().apply {
            moveTo(0.32f, 0.38f)
            lineTo(0.50f, 0.20f)
            lineTo(0.68f, 0.38f)
        },
        color = tint, style = st,
    )
    drawLine(tint, Offset(0.22f, 0.82f), Offset(0.78f, 0.82f), st.width, StrokeCap.Round)
}

/** 返回：向左箭头。 */
@Composable
fun Win11BackIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    val st = strokeStyle()
    drawPath(
        Path().apply {
            moveTo(0.76f, 0.50f)
            lineTo(0.24f, 0.50f)
            moveTo(0.46f, 0.28f)
            lineTo(0.24f, 0.50f)
            lineTo(0.46f, 0.72f)
        },
        color = tint, style = st,
    )
}

/** 进入/右箭头（旧 ›）。 */
@Composable
fun Win11ChevronRightIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    val st = strokeStyle()
    drawPath(
        Path().apply {
            moveTo(0.38f, 0.24f)
            lineTo(0.64f, 0.50f)
            lineTo(0.38f, 0.76f)
        },
        color = tint, style = st,
    )
}

/** 勾选（旧 ✓）。 */
@Composable
fun Win11CheckIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    val st = strokeStyle(width = 0.10f)
    drawPath(
        Path().apply {
            moveTo(0.22f, 0.52f)
            lineTo(0.44f, 0.74f)
            lineTo(0.80f, 0.28f)
        },
        color = tint, style = st,
    )
}

/** 刷新：环形箭头。 */
@Composable
fun Win11RefreshIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    val st = strokeStyle()
    drawPath(
        Path().apply {
            moveTo(0.80f, 0.38f)
            arcToCompat(0.30f, 0.30f, 0f, 0f, 300f, 150f, false)
        },
        color = tint, style = st,
    )
    drawPath(
        Path().apply {
            moveTo(0.80f, 0.18f)
            lineTo(0.80f, 0.40f)
            lineTo(0.58f, 0.40f)
        },
        color = tint, style = st,
    )
}

/** 搜索：放大镜。 */
@Composable
fun Win11SearchIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    val st = strokeStyle()
    drawCircle(tint, radius = 0.26f, center = Offset(0.44f, 0.44f), style = st)
    drawLine(tint, Offset(0.63f, 0.63f), Offset(0.82f, 0.82f), st.width, StrokeCap.Round)
}

/** 删除：垃圾桶。 */
@Composable
fun Win11DeleteIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    val st = strokeStyle()
    drawPath(
        Path().apply {
            moveTo(0.26f, 0.32f)
            lineTo(0.74f, 0.32f)
            lineTo(0.68f, 0.82f)
            lineTo(0.32f, 0.82f)
            close()
        },
        color = tint, style = st,
    )
    drawLine(tint, Offset(0.18f, 0.32f), Offset(0.82f, 0.32f), st.width, StrokeCap.Round)
    drawLine(tint, Offset(0.40f, 0.22f), Offset(0.60f, 0.22f), st.width, StrokeCap.Round)
    drawLine(tint, Offset(0.42f, 0.46f), Offset(0.44f, 0.70f), st.width, StrokeCap.Round)
    drawLine(tint, Offset(0.58f, 0.46f), Offset(0.56f, 0.70f), st.width, StrokeCap.Round)
}

/** 暂停：双竖条。 */
@Composable
fun Win11PauseIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    drawRoundRectLike(tint, 0.32f, 0.24f, 0.12f, 0.52f)
    drawRoundRectLike(tint, 0.56f, 0.24f, 0.12f, 0.52f)
}

/** 继续/播放：三角。 */
@Composable
fun Win11PlayIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    drawPath(
        Path().apply {
            moveTo(0.32f, 0.20f)
            lineTo(0.32f, 0.80f)
            lineTo(0.80f, 0.50f)
            close()
        },
        color = tint,
    )
}

/** 重试：逆时针环形箭头。 */
@Composable
fun Win11RetryIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    val st = strokeStyle()
    drawPath(
        Path().apply {
            moveTo(0.20f, 0.38f)
            arcToCompat(0.30f, 0.30f, 0f, 0f, 240f, 150f, false)
        },
        color = tint, style = st,
    )
    drawPath(
        Path().apply {
            moveTo(0.20f, 0.18f)
            lineTo(0.20f, 0.40f)
            lineTo(0.42f, 0.40f)
        },
        color = tint, style = st,
    )
}

/** 麦克风。 */
@Composable
fun Win11MicIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    val st = strokeStyle()
    drawRoundRectStroke(tint, 0.38f, 0.16f, 0.24f, 0.40f, 0.12f, st)
    drawPath(
        Path().apply {
            moveTo(0.28f, 0.46f)
            arcToCompat(0.22f, 0.22f, 0f, 0f, 0f, 180f, false)
        },
        color = tint, style = st,
    )
    drawLine(tint, Offset(0.50f, 0.68f), Offset(0.50f, 0.82f), st.width, StrokeCap.Round)
}

/** 键盘。 */
@Composable
fun Win11KeyboardIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    val st = strokeStyle()
    drawRoundRectStroke(tint, 0.12f, 0.28f, 0.76f, 0.44f, 0.08f, st)
    for (x in listOf(0.28f, 0.44f, 0.60f, 0.76f)) {
        drawLine(tint, Offset(x, 0.40f), Offset(x, 0.46f), st.width, StrokeCap.Round)
    }
    drawLine(tint, Offset(0.30f, 0.60f), Offset(0.70f, 0.60f), st.width, StrokeCap.Round)
}

/** 复制：叠放纸张。 */
@Composable
fun Win11CopyIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    val st = strokeStyle()
    drawRoundRectStroke(tint, 0.32f, 0.32f, 0.50f, 0.50f, 0.07f, st)
    drawRoundRectStroke(tint, 0.18f, 0.18f, 0.50f, 0.50f, 0.07f, st)
}

/** 链接。 */
@Composable
fun Win11LinkIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    val st = strokeStyle()
    drawPath(
        Path().apply {
            moveTo(0.40f, 0.60f)
            lineTo(0.60f, 0.40f)
            moveTo(0.34f, 0.50f)
            lineTo(0.28f, 0.56f)
            arcToCompat(0.16f, 0.16f, 0f, 0f, 180f, 180f, false)
            lineTo(0.44f, 0.70f)
            arcToCompat(0.16f, 0.16f, 0f, 0f, 0f, 180f, false)
            moveTo(0.66f, 0.50f)
            lineTo(0.72f, 0.44f)
            arcToCompat(0.16f, 0.16f, 0f, 0f, 0f, 180f, false)
            lineTo(0.56f, 0.30f)
            arcToCompat(0.16f, 0.16f, 0f, 0f, 180f, 180f, false)
        },
        color = tint, style = st,
    )
}

/** 更多（水平三点）。 */
@Composable
fun Win11MoreIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    for (x in listOf(0.26f, 0.50f, 0.74f)) {
        drawCircle(tint, radius = 0.06f, center = Offset(x, 0.50f))
    }
}

/** 文件夹（功能用，黄色线性）。 */
@Composable
fun Win11FolderIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    val st = strokeStyle()
    drawPath(
        Path().apply {
            moveTo(0.12f, 0.32f)
            lineTo(0.42f, 0.32f)
            lineTo(0.50f, 0.42f)
            lineTo(0.88f, 0.42f)
            lineTo(0.88f, 0.78f)
            lineTo(0.12f, 0.78f)
            close()
        },
        color = tint, style = st,
    )
}

// ---------------- 首页菜单图标 ----------------

/** 浏览（网格）。 */
@Composable
fun Win11BrowseIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    val st = strokeStyle(width = 0.08f)
    for (x in listOf(0.18f, 0.54f)) for (y in listOf(0.18f, 0.54f)) {
        drawRectStroke(tint, x, y, 0.28f, 0.28f, st)
    }
}

/** 传输（双向箭头）。 */
@Composable
fun Win11TransferIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    val st = strokeStyle()
    drawPath(
        Path().apply {
            moveTo(0.30f, 0.24f)
            lineTo(0.30f, 0.74f)
            moveTo(0.18f, 0.36f)
            lineTo(0.30f, 0.24f)
            lineTo(0.42f, 0.36f)
        },
        color = tint, style = st,
    )
    drawPath(
        Path().apply {
            moveTo(0.70f, 0.76f)
            lineTo(0.70f, 0.26f)
            moveTo(0.58f, 0.64f)
            lineTo(0.70f, 0.76f)
            lineTo(0.82f, 0.64f)
        },
        color = tint, style = st,
    )
}

/** 本地下载（设备 + 向下箭头）。 */
@Composable
fun Win11LocalIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    val st = strokeStyle()
    drawRoundRectStroke(tint, 0.26f, 0.16f, 0.48f, 0.64f, 0.10f, st)
    drawLine(tint, Offset(0.50f, 0.34f), Offset(0.50f, 0.62f), st.width, StrokeCap.Round)
    drawPath(
        Path().apply {
            moveTo(0.40f, 0.52f)
            lineTo(0.50f, 0.62f)
            lineTo(0.60f, 0.52f)
        },
        color = tint, style = st,
    )
}

/** 收藏（星形）。 */
@Composable
fun Win11FavoriteIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    val st = strokeStyle()
    drawPath(
        Path().apply {
            moveTo(0.50f, 0.14f)
            lineTo(0.62f, 0.40f)
            lineTo(0.90f, 0.43f)
            lineTo(0.69f, 0.61f)
            lineTo(0.76f, 0.88f)
            lineTo(0.50f, 0.73f)
            lineTo(0.24f, 0.88f)
            lineTo(0.31f, 0.61f)
            lineTo(0.10f, 0.43f)
            lineTo(0.38f, 0.40f)
            close()
        },
        color = tint, style = st,
    )
}

/** 最近（时钟）。 */
@Composable
fun Win11RecentIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    val st = strokeStyle()
    drawCircle(tint, radius = 0.33f, center = Offset(0.50f, 0.50f), style = st)
    drawLine(tint, Offset(0.50f, 0.30f), Offset(0.50f, 0.50f), st.width, StrokeCap.Round)
    drawLine(tint, Offset(0.50f, 0.50f), Offset(0.64f, 0.58f), st.width, StrokeCap.Round)
}

/** 容量（圆环饼图）。 */
@Composable
fun Win11CapacityIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    val st = strokeStyle()
    drawArc(tint, 0f, 300f, false, Offset(0.16f, 0.16f), Size(0.68f, 0.68f), style = st)
    drawLine(tint, Offset(0.50f, 0.50f), Offset(0.50f, 0.16f), st.width, StrokeCap.Round)
    drawLine(tint, Offset(0.50f, 0.50f), Offset(0.82f, 0.40f), st.width, StrokeCap.Round)
}

/** 打开分享（链接 + 箭头）。 */
@Composable
fun Win11OpenShareIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    val st = strokeStyle()
    drawPath(
        Path().apply {
            moveTo(0.44f, 0.56f)
            lineTo(0.60f, 0.40f)
            moveTo(0.38f, 0.46f)
            lineTo(0.30f, 0.54f)
            arcToCompat(0.15f, 0.15f, 0f, 0f, 180f, 180f, false)
            lineTo(0.48f, 0.72f)
            arcToCompat(0.15f, 0.15f, 0f, 0f, 0f, 180f, false)
        },
        color = tint, style = st,
    )
    drawPath(
        Path().apply {
            moveTo(0.58f, 0.20f)
            lineTo(0.82f, 0.20f)
            lineTo(0.82f, 0.44f)
        },
        color = tint, style = st,
    )
    drawLine(tint, Offset(0.82f, 0.20f), Offset(0.52f, 0.50f), st.width, StrokeCap.Round)
}

/** 管理分享（链接 + 齿轮点）。 */
@Composable
fun Win11ManageShareIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    val st = strokeStyle()
    drawCircle(tint, radius = 0.16f, center = Offset(0.34f, 0.34f), style = st)
    drawCircle(tint, radius = 0.16f, center = Offset(0.66f, 0.66f), style = st)
    drawLine(tint, Offset(0.46f, 0.46f), Offset(0.54f, 0.54f), st.width, StrokeCap.Round)
}

/** 设置（齿轮）。 */
@Composable
fun Win11SettingsIcon(modifier: Modifier = Modifier, tint: Color = IconFg) = IconCanvas(modifier, tint) {
    val st = strokeStyle()
    drawCircle(tint, radius = 0.14f, center = Offset(0.50f, 0.50f), style = st)
    val pts = listOf(
        Offset(0.50f, 0.14f), Offset(0.50f, 0.24f),
        Offset(0.70f, 0.20f), Offset(0.65f, 0.29f),
        Offset(0.84f, 0.38f), Offset(0.74f, 0.43f),
        Offset(0.84f, 0.62f), Offset(0.74f, 0.57f),
        Offset(0.70f, 0.80f), Offset(0.65f, 0.71f),
        Offset(0.30f, 0.80f), Offset(0.35f, 0.71f),
        Offset(0.16f, 0.62f), Offset(0.26f, 0.57f),
        Offset(0.16f, 0.38f), Offset(0.26f, 0.43f),
        Offset(0.30f, 0.20f), Offset(0.35f, 0.29f),
    )
    for (i in pts.indices step 2) drawLine(tint, pts[i], pts[i + 1], st.width * 1.1f, StrokeCap.Round)
}

// ---------------- 绘制辅助 ----------------

private fun DrawScope.drawRoundRectLike(color: Color, x: Float, y: Float, w: Float, h: Float) {
    drawRoundRect(
        color = color,
        topLeft = Offset(x, y),
        size = Size(w, h),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.35f),
    )
}

private fun DrawScope.drawRoundRectStroke(
    color: Color, x: Float, y: Float, w: Float, h: Float, r: Float, st: Stroke,
) {
    drawRoundRect(
        color = color,
        topLeft = Offset(x, y),
        size = Size(w, h),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(r),
        style = st,
    )
}

private fun DrawScope.drawRectStroke(color: Color, x: Float, y: Float, w: Float, h: Float, st: Stroke) {
    drawRect(color = color, topLeft = Offset(x, y), size = Size(w, h), style = st)
}

// ---------------- 调色板 ----------------

/** 默认图标前景（跟随调用处 tint 或主题色）。这里给一个中性亮灰作为兜底。 */
val IconFg = Color(0xFFE8EAED)
/** 警示色（Fluent 琥珀）。 */
val IconWarn = Color(0xFFFFB900)
/** 文件夹黄（Fluent）。 */
val FolderYellow = Color(0xFFFFCE4A)
