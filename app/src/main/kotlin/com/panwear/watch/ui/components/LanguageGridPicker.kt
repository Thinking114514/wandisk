package com.panwear.watch.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.panwear.watch.ui.i18n.AppLang
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.SurfaceHigh
import com.panwear.watch.ui.theme.TextMuted
import com.kyant.backdrop.Backdrop
import kotlin.math.roundToInt

/**
 * 九宫格语言选择器：3×3 共九种语言，长按亮块后可拖动，松手吸附到最近的格子并选中该格语言。
 *
 * 手感与设置里的分段滑块一致：
 *  - 九宫格整体一块圆角底（不是每格一块）；
 *  - **长按亮块本身才进入拖动**（按空白格长按不会拖），普通滑动留给外层列表滚动；轻点仍然直接选中；
 *  - 拖动为自由二维，横竖斜都可以；
 *  - 拖动实时跟手（snap），松手用欠阻尼 spring 落位带一点回弹；
 *  - 按下/拖动时亮块涌出液态玻璃，亮块外保持实心；
 *  - 文字像素级扫色：亮块压到哪一格，那一格的文字就变色；压到半个字就是半个字；
 *  - 字层永不整层淡出，只在亮块范围内按 morph 挖洞，让位给折射字。
 */
@Composable
fun LanguageGridPicker(
    current: AppLang,
    onPick: (AppLang) -> Unit,
    modifier: Modifier = Modifier,
    cellHeight: Dp = 36.dp,
    gap: Dp = 4.dp,
) {
    val density = LocalDensity.current
    val languages = AppLang.grid
    val cols = 3
    val rows = (languages.size + cols - 1) / cols

    val glassOn = rememberControlGlassActive()
    val pad = 2.dp
    val cellShape = RoundedCornerShape(10.dp)
    // 九宫格整块的圆角，比单格圆角略大，看起来是一整块板子。
    val outerShape = RoundedCornerShape(16.dp)

    // 采样层：与开关一致，把页面背景和这九格文字合成，玻璃才透得出背景色。
    val localBackdrop = rememberLayerBackdrop()
    val pageBackdrop = LocalLiquidBackdrop.current
    val glassBackdrop: Backdrop = if (pageBackdrop != null) {
        rememberCombinedBackdrop(pageBackdrop, localBackdrop)
    } else {
        localBackdrop
    }
    val thumbGlass = if (glassOn) {
        rememberGlassSurface(
            shape = cellShape,
            solid = Lime,
            lensHeight = 11.dp,
            lensAmount = 26.dp,
            blurRadius = 4.dp,
            tint = Lime,
            tintAlpha = 0.45f,
            backdropOverride = glassBackdrop,
        )
    } else {
        Modifier
    }

    // 九宫格整块底：液态玻璃开启时本身就是一块玻璃（折射页面背景），
    // 关闭时退回不透明实心底。它只采样页面背景（不含格子文字），
    // 所以玻璃板里不会浮出一层糊掉的残字。
    val baseGlass = rememberGlassSurface(
        shape = outerShape,
        solid = SurfaceHigh,
        lensHeight = 18.dp,
        lensAmount = 36.dp,
        blurRadius = 10.dp,
        tint = SurfaceHigh,
        tintAlpha = 0.45f,
        backdropOverride = pageBackdrop,
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val gapPx = with(density) { gap.toPx() }
        val padPx = with(density) { pad.toPx() }
        val cellW = (maxWidth - gap * (cols - 1)) / cols
        val cellWPx = with(density) { cellW.toPx() }
        val cellHPx = with(density) { cellHeight.toPx() }
        val totalW = cellW * cols + gap * (cols - 1)
        val totalH = cellHeight * rows + gap * (rows - 1)
        val thumbW = cellW - pad * 2
        val thumbH = cellHeight - pad * 2
        val thumbWPx = with(density) { thumbW.toPx() }
        val thumbHPx = with(density) { thumbH.toPx() }
        val maxX = with(density) { totalW.toPx() } - thumbWPx
        val maxY = with(density) { totalH.toPx() } - thumbHPx

        fun cellLeftPx(index: Int): Float = (index % cols) * (cellWPx + gapPx)
        fun cellTopPx(index: Int): Float = (index / cols) * (cellHPx + gapPx)

        var dragX by remember { mutableFloatStateOf(cellLeftPx(current.ordinal) + padPx) }
        var dragY by remember { mutableFloatStateOf(cellTopPx(current.ordinal) + padPx) }
        var dragging by remember { mutableStateOf(false) }
        var pressed by remember { mutableStateOf(false) }

        // 外部选中值变化（点选其他行/其他入口改语言）时，把亮块移到对应格。
        LaunchedEffect(current, cellWPx) {
            if (!dragging) {
                dragX = cellLeftPx(current.ordinal) + padPx
                dragY = cellTopPx(current.ordinal) + padPx
            }
        }

        // 拖动中零延迟跟手，松手落位用欠阻尼 spring 带回弹。
        val thumbX by animateFloatAsState(
            targetValue = dragX,
            animationSpec = if (dragging) snap() else spring(dampingRatio = 0.48f, stiffness = Spring.StiffnessMediumLow),
            label = "langThumbX",
        )
        val thumbY by animateFloatAsState(
            targetValue = dragY,
            animationSpec = if (dragging) snap() else spring(dampingRatio = 0.48f, stiffness = Spring.StiffnessMediumLow),
            label = "langThumbY",
        )
        val morph by animateFloatAsState(
            targetValue = if (dragging || pressed) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
            label = "langMorph",
        )

        /** 松手后吸附到最近格并选中。 */
        fun snapToNearest() {
            val col = ((dragX - padPx) / (cellWPx + gapPx)).roundToInt().coerceIn(0, cols - 1)
            val row = ((dragY - padPx) / (cellHPx + gapPx)).roundToInt().coerceIn(0, rows - 1)
            val index = (row * cols + col).coerceIn(0, languages.lastIndex)
            dragX = cellLeftPx(index) + padPx
            dragY = cellTopPx(index) + padPx
            onPick(languages[index])
        }

        /** 点击直接选中该坐标所在格。 */
        fun pickAt(x: Float, y: Float) {
            val col = (x / (cellWPx + gapPx)).toInt().coerceIn(0, cols - 1)
            val row = (y / (cellHPx + gapPx)).toInt().coerceIn(0, rows - 1)
            val index = (row * cols + col).coerceIn(0, languages.lastIndex)
            onPick(languages[index])
        }

        // ① 底层：九宫格整块圆角底（不是每格一块）。
        //    必须画在亮块**下面**——上一版把它混进 zIndex=1 的文字层，结果整块底盖住了亮块，
        //    看起来像「滑块沉进背景里」。液态玻璃开启走玻璃，关闭走不透明实心。
        Box(
            modifier = Modifier
                .size(totalW, totalH)
                .then(baseGlass),
        ) {}

        // ② 文字层：九格文字，永不整层淡出。画在亮块之上，
        //    玻璃态时按亮块矩形挖洞（DstOut + morph），洞里的折射字由玻璃接管。
        Box(
            modifier = Modifier
                .size(totalW, totalH)
                .zIndex(1f)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val erase = morph.coerceIn(0f, 1f)
                    if (erase > 0.01f) {
                        drawRect(
                            color = Color.Black,
                            topLeft = Offset(thumbX - 2f, thumbY - 2f),
                            size = Size(thumbWPx + 4f, thumbHPx + 4f),
                            alpha = erase,
                            blendMode = BlendMode.DstOut,
                        )
                    }
                }
                .layerBackdrop(localBackdrop),
        ) {
            languages.forEachIndexed { index, lang ->
                val left = (cellW + gap) * (index % cols)
                val top = (cellHeight + gap) * (index / cols)
                val leftPx = cellLeftPx(index)
                val topPx = cellTopPx(index)
                Box(
                    modifier = Modifier
                        .offset(left, top)
                        .size(cellW, cellHeight),
                ) {
                    // 底层：未选中色，整格居中。
                    Text(
                        text = lang.nativeName,
                        color = TextMuted,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center),
                    )
                    // 上层：选中色，只保留与亮块相交的部分 —— 压半个字就半个字变色。
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                val l = (thumbX - leftPx).coerceIn(0f, size.width)
                                val t = (thumbY - topPx).coerceIn(0f, size.height)
                                val r = (thumbX + thumbWPx - leftPx).coerceIn(0f, size.width)
                                val b = (thumbY + thumbHPx - topPx).coerceIn(0f, size.height)
                                if (r > l && b > t) {
                                    clipRect(l, t, r, b) { this@drawWithContent.drawContent() }
                                }
                            },
                    ) {
                        Text(
                            text = lang.nativeName,
                            color = Color.Black,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            maxLines = 1,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                }
            }
        }

        // 亮块：实心态是不透明青柠，玻璃态由玻璃接管（靠 morph 交叉淡化）。
        Box(
            modifier = Modifier
                .offset { IntOffset(thumbX.roundToInt(), thumbY.roundToInt()) }
                .size(thumbW, thumbH)
                .graphicsLayer {
                    val inflate = 1f + 0.04f * morph
                    scaleX = inflate
                    scaleY = inflate
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = if (glassOn) (1f - morph).coerceIn(0f, 1f) else 1f }
                    .clip(cellShape)
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            0f to lerpColor(Lime, Color.White, 0.22f),
                            0.55f to Lime,
                            1f to lerpColor(Lime, Color.Black, 0.11f),
                        )
                    ),
            )
            if (glassOn) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = morph.coerceIn(0f, 1f) }
                        .clip(cellShape)
                        .then(if (pageBackdrop == null) Modifier.background(com.panwear.watch.ui.theme.SurfaceHigh) else Modifier)
                        .then(thumbGlass),
                )
            }
        }

        // 手势层：轻点直接选中单格；必须**长按亮块本身**才进入拖动
        // （按在别的格子上长按不会拖，普通滑动留给列表滚动）；
        // 拖动为自由二维，横竖斜都可以走。
        Box(
            modifier = Modifier
                .fillMaxSize()
                // 按下反馈：只认落在亮块上的那一下。
                // 原先挂的是通用 pressFeedback，它对整块区域任何按下都置按下态，
                // 于是按住别的格子亮块也会变半透明——现在改成按下瞬间判定落点。
                .pointerInput(cellWPx, cellHPx) {
                    val slop = 8.dp.toPx()
                    fun insideThumb(p: Offset): Boolean =
                        p.x >= dragX - slop && p.x <= dragX + thumbWPx + slop &&
                            p.y >= dragY - slop && p.y <= dragY + thumbHPx + slop
                    awaitPointerEventScope {
                        var wasDown = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val anyDown = event.changes.any { it.pressed }
                            if (anyDown && !wasDown) {
                                val pos = (event.changes.firstOrNull { it.pressed } ?: event.changes.first()).position
                                pressed = insideThumb(pos)
                            } else if (!anyDown && wasDown) {
                                pressed = false
                            }
                            wasDown = anyDown
                        }
                    }
                }
                .pointerInput(cellWPx, cellHPx) {
                    detectTapGestures { pos -> pickAt(pos.x, pos.y) }
                }
                .pointerInput(cellWPx, cellHPx) {
                    // 长按落点容差：手指按在亮块边缘外一点点也算按住，不然小表盘上很难抓。
                    val grabSlop = 8.dp.toPx()
                    var grabbed = false
                    detectDragGesturesAfterLongPress(
                        onDragStart = { pos ->
                            grabbed = pos.x >= dragX - grabSlop &&
                                pos.x <= dragX + thumbWPx + grabSlop &&
                                pos.y >= dragY - grabSlop &&
                                pos.y <= dragY + thumbHPx + grabSlop
                            dragging = grabbed
                        },
                        onDrag = { change, delta ->
                            if (grabbed) {
                                change.consume()
                                dragX = (dragX + delta.x).coerceIn(0f, maxX)
                                dragY = (dragY + delta.y).coerceIn(0f, maxY)
                            }
                        },
                        onDragEnd = {
                            if (grabbed) snapToNearest()
                            grabbed = false
                            dragging = false
                        },
                        onDragCancel = {
                            if (grabbed) snapToNearest()
                            grabbed = false
                            dragging = false
                        },
                    )
                },
        )
    }
}

/** 局部微调色，避免为一个渐变再引入 lerp 的 import 冲突。 */
private fun lerpColor(from: Color, to: Color, fraction: Float): Color = Color(
    red = from.red + (to.red - from.red) * fraction,
    green = from.green + (to.green - from.green) * fraction,
    blue = from.blue + (to.blue - from.blue) * fraction,
    alpha = from.alpha + (to.alpha - from.alpha) * fraction,
)
