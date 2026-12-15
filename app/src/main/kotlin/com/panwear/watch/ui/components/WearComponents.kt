package com.panwear.watch.ui.components

import androidx.compose.animation.animateColorAsState
import com.panwear.watch.ui.i18n.tx
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import androidx.compose.animation.core.tween
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import com.panwear.watch.data.model.PanCategory
import com.panwear.watch.util.categoryFor
import java.io.File
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.BasicSwipeToDismissBox
import androidx.wear.compose.foundation.LocalSwipeToDismissBackgroundScrimColor
import androidx.wear.compose.foundation.LocalSwipeToDismissContentScrimColor
import androidx.wear.compose.foundation.SwipeToDismissValue
import androidx.wear.compose.foundation.rememberSwipeToDismissBoxState
import com.panwear.watch.ui.components.JellyButton as Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.Dialog
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import com.panwear.watch.data.model.PanItem
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.SurfaceHigh
import com.panwear.watch.ui.theme.TextMain
import com.panwear.watch.ui.theme.TextMuted
import com.panwear.watch.util.itemSubtitle

// ---------- Chip（Material3 Button：选中 Lime / 未选 SurfaceHigh，药丸形紧凑款） ----------

@Composable
fun PanChip(
    text: String,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    // 可选前导图标（vector 资源 id）：与文字同色，随选中态平滑变色。
    iconRes: Int? = null,
    onClick: () -> Unit = {},
) {
    // 选中/取消选中时容器与文字颜色平滑渐变。
    val container by animateColorAsState(
        targetValue = if (selected) Lime else SurfaceHigh,
        animationSpec = tween(durationMillis = 150),
        label = "chipContainer",
    )
    // 玻璃上的灰字会发飘，未选中时把文字提到 TextMain 保证对比度。
    val controlGlass = rememberControlGlassActive()
    val content by animateColorAsState(
        targetValue = when {
            selected -> Color.Black
            controlGlass -> TextMain
            else -> TextMuted
        },
        animationSpec = tween(durationMillis = 150),
        label = "chipContent",
    )
    // 玻璃由 JellyButton 统一接管：未选中是中性玻璃，选中态是染色玻璃（高光=强调色）。
    ChipButton(
        text = text,
        containerColor = container,
        contentColor = content,
        iconRes = iconRes,
        modifier = modifier
            .height(ButtonDefaults.CompactButtonHeight)
            .iosPress(),
        onClick = onClick,
    )
}

/** PanChip 的实际按钮体。 */
@Composable
private fun ChipButton(
    text: String,
    containerColor: Color,
    contentColor: Color,
    iconRes: Int?,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(50),
        containerColor = containerColor,
        contentColor = contentColor,
        // 带图标时收窄左右内边距，避免窄圆屏上两枚 chip 并排（weight=1f）时文字被挤掉。
        contentPadding = PaddingValues(horizontal = if (iconRes != null) 10.dp else 14.dp, vertical = 4.dp),
    ) {
        if (iconRes != null) {
            Image(
                painter = painterResource(iconRes),
                contentDescription = null,
                colorFilter = ColorFilter.tint(contentColor),
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            // 跑马灯：宽度不够放不下文字时自动横向滚动（放得下则静止不动）。
            modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
        )
    }
}

// ---------- 按钮前导图标 ----------

/** 按钮内的前导图标：统一 16dp + 指定着色，调用后自行补 Spacer。 */
@Composable
fun ButtonIcon(iconRes: Int, tint: Color, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 16.dp) {
    Image(
        painter = painterResource(iconRes),
        contentDescription = null,
        colorFilter = ColorFilter.tint(tint),
        modifier = modifier.size(size),
    )
}

// ---------- SplitToggleChip（分段开关：强调色亮块随选中在两段之间滑动） ----------

/**
 * 分段开关：中性玻璃胶囊轨道 + 内缩的强调色圆角亮块（四周留 3dp，独立成胶囊）。
 *
 * 交互：
 *  - 松手：实心强调色胶囊贴左「开」/贴右「关」；
 *  - 按住：100ms 平顺淡入玻璃 + 轻微鼓起，松手 150ms 回落，没有回弹；
 *  - 轻点任一侧切换；按住左右拖动切换。
 *
 * 手势用 Compose 官方 [draggable] + [detectTapGestures]，不再自己写 pointerInput 循环：
 * 横向拖动与外层列表滚动/滑动返回由系统裁决，不会互相抢事件。
 */
@Composable
fun SplitToggleChip(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onLabel: String = tx("开"),
    offLabel: String = tx("关"),
) {
    val density = LocalDensity.current
    val latestChecked by rememberUpdatedState(checked)
    val latestOn by rememberUpdatedState(onCheckedChange)
    val chipShape = RoundedCornerShape(50)
    val trackGlass = rememberControlGlass(chipShape, solid = SurfaceHigh)
    val glassOn = rememberControlGlassActive()
    // 局部 backdrop：把「开/关」文字录进采样层，玻璃亮块按住时折射它。
    // 只录字是不够的——字层背景透明，玻璃采样出来只剩几个糊字、没有透明质感，
    // 所以把页面背景层（不透明的氛围光/壁纸）一起合进来：玻璃区 = 模糊背景 + 折射字，
    // 既透出背后的色彩，又因为采样不透明而天然盖住底下那份清晰字，不会重影。
    val localBackdrop = rememberLayerBackdrop()
    val pageBackdrop = LocalLiquidBackdrop.current
    val glassBackdrop: Backdrop = if (pageBackdrop != null) {
        rememberCombinedBackdrop(pageBackdrop, localBackdrop)
    } else {
        localBackdrop
    }
    val thumbGlass = if (glassOn) {
        rememberGlassSurface(
            shape = chipShape,
            solid = Lime,
            lensHeight = 11.dp,
            lensAmount = 26.dp,
            blurRadius = 4.dp,
            tint = Lime,
            tintAlpha = 0.45f, // 青柠染色占主导：玻璃透出折射，但不把亮块压暗
            backdropOverride = glassBackdrop,
        )
    } else {
        Modifier
    }
    // 胶囊高度跟着字号走：系统字体放大（或英文标签降字号后行高变大）时，
    // 固定 32dp 会把文字顶出上下边界。这里按 labelMedium 的行高算一个下限。
    val chipHeight = rememberCompactChipHeight()
    BoxWithConstraints(
        modifier = modifier
            .height(chipHeight)
            .clip(RoundedCornerShape(50))
            .then(trackGlass),
    ) {
        val half = maxWidth / 2
        val halfPx = with(density) { half.toPx() }
        val pad = 3.dp
        val padPx = with(density) { pad.toPx() }

        // 左为「开」：checked=true 亮块贴左（0f），false 贴右（halfPx）。
        var dragX by remember { mutableFloatStateOf(if (checked) 0f else halfPx) }
        var dragging by remember { mutableStateOf(false) }
        // 按下反馈由独立的只观察监听器驱动，第一帧就置位，不受拖动/点击仲裁影响。
        var pressed by remember { mutableStateOf(false) }

        // 外部选中值变化（非拖动中）才同步目标；拖动中绝不打断跟手。
        LaunchedEffect(checked, halfPx) {
            if (!dragging) dragX = if (checked) 0f else halfPx
        }

        // 拖动增量直接累加到亮块位置：从按下那一刻的原位开始跟手，不跳。
        val dragState = rememberDraggableState { delta ->
            dragX = (dragX + delta).coerceIn(0f, halfPx)
        }

        // 玻璃柔和涌出：低刚度 spring 带轻微过冲，不再是硬切淡入。
        val morph by animateFloatAsState(
            targetValue = if (dragging || pressed) 1f else 0f,
            animationSpec = spring(
                dampingRatio = 0.72f,
                stiffness = Spring.StiffnessMediumLow,
            ),
            label = "splitMorph",
        )
        // 非玻璃态的按压配色：走短 tween，按下即亮、松手即退，跟手不拖沓。
        val tintPhase by animateFloatAsState(
            targetValue = if (dragging || pressed) 1f else 0f,
            animationSpec = tween(durationMillis = 90),
            label = "splitTint",
        )
        // 拖动中 snap 零延迟跟手（不破坏跟手修复）；松手/点击落位用欠阻尼 spring
        // 带一点过冲回弹——把之前删掉的点击回弹找回来，但只作用在落位阶段。
        val thumbX by animateFloatAsState(
            targetValue = dragX,
            animationSpec = if (dragging) {
                snap()
            } else {
                spring(dampingRatio = 0.48f, stiffness = Spring.StiffnessMediumLow)
            },
            label = "splitThumb",
        )

        // 字层：全段文字（扫色），挂在局部 backdrop 里供玻璃采样。
        // 这一层**永不淡出**，并且始终画在亮块之上；玻璃态时只把「亮块正下方」那一块擦掉，
        // 让玻璃折射出来的同一份字接管。擦除量跟随 morph：
        //  - 实心态 morph=0：一个字都不擦，亮块滑到哪就实时扫色；
        //  - 玻璃态 morph=1：亮块范围全擦，只剩折射字；
        //  - 松手 morph 回落：洞自动收拢，字原样长回来，不会出现「松手后亮块变成空块」。
        Row(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(1f)
                // DstOut 需要离屏图层，否则会擦到同一画布上先画好的亮块。
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val erase = morph.coerceIn(0f, 1f)
                    if (erase > 0.01f) {
                        drawRect(
                            color = Color.Black,
                            topLeft = Offset(thumbX - 2f, 0f),
                            size = Size(halfPx + 4f, size.height),
                            alpha = erase,
                            blendMode = BlendMode.DstOut,
                        )
                    }
                }
                .layerBackdrop(localBackdrop),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val tl = thumbX + padPx
            val tr = thumbX + halfPx - padPx
            // 左「开」右「关」：checked=true 时亮块贴在「开」上。
            SegLabel(onLabel, 0f, halfPx, tl, tr, Color.Black, TextMuted, Modifier.weight(1f))
            SegLabel(offLabel, halfPx, halfPx, tl, tr, Color.Black, TextMuted, Modifier.weight(1f))
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset { IntOffset(thumbX.roundToInt() + padPx.roundToInt(), padPx.roundToInt()) }
                .size(width = half - pad * 2, height = chipHeight - pad * 2)
                .graphicsLayer {
                    val inflate = 1f + 0.04f * morph
                    scaleX = inflate
                    scaleY = inflate
                },
        ) {
            // 实心亮块：颜色随 morph 实时提亮（玻璃关闭时这就是唯一的按压反馈），
            // 只往白里提、绝不压暗——按下去是"更亮的青柠"，不是"蒙一层灰"。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = if (glassOn) (1f - morph).coerceIn(0f, 1f) else 1f }
                    .clip(chipShape)
                    .background(
                        Brush.verticalGradient(
                            0f to lerp(lerp(Lime, Color.White, 0.22f), Color.White, 0.20f * tintPhase),
                            0.55f to lerp(Lime, Color.White, 0.22f * tintPhase),
                            1f to lerp(lerp(Lime, Color.Black, 0.11f), Lime, tintPhase),
                        )
                    ),
            )
            // 按住态的玻璃块。采样源含页面背景，本身不透明，能盖住底下那份清晰字；
            // 万一拿不到页面背景（页面没有玻璃脚手架），垫一层轨道同色兜底，避免透出重影。
            if (glassOn) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = morph.coerceIn(0f, 1f) }
                        .clip(chipShape)
                        .then(if (pageBackdrop == null) Modifier.background(SurfaceHigh) else Modifier)
                        .then(thumbGlass),
                )
            }
            // 亮块上不再放文字：玻璃态由折射字接管，实心态直接露出底层的扫色字。
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                // 按下反馈：独立监听器，第一帧就变玻璃，不和判定手势抢状态。
                .pressFeedback { pressed = it }
                // 轻点判定（只管切换，不管视觉）。
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { pos ->
                            // 左半 = 开（「开」标签在左）。
                            val on = pos.x < halfPx
                            if (on != latestChecked) latestOn(on)
                        },
                    )
                }
                // 横向拖动：系统负责与纵向滚动/滑动返回仲裁，不再手动 consume。
                .draggable(
                    state = dragState,
                    orientation = Orientation.Horizontal,
                    onDragStarted = {
                        dragX = if (latestChecked) 0f else halfPx
                        dragging = true
                    },
                    onDragStopped = {
                        // 开=左(dragX 0)、关=右(dragX halfPx)，与 onTap 的 pos.x < halfPx 保持一致。
                        val on = dragX < halfPx / 2f
                        // 先把位置吸附到目标端，再关动画——避免切回旧的 checked 位置。
                        dragX = if (on) 0f else halfPx
                        dragging = false
                        if (on != latestChecked) latestOn(on)
                    },
                ),
        )
    }
}

// ---------- SegmentedSlider（N 段滑块：内缩胶囊亮块随选中滑动） ----------

/**
 * N 段分段滑块：中性玻璃胶囊轨道 + 内缩的强调色亮块，选中段黑字、其余灰字。
 *
 * 与 [SplitToggleChip] 同一套手势：轻点选段、按住横向拖动选段、按住变玻璃。
 * 亮块位置在拖动中由 draggable 的像素增量累加，零动画延迟；松手四舍五入吸附到最近段。
 *
 * @param labels 各段文字（按左右顺序） @param selectedIndex 当前选中段下标
 */
@Composable
fun SegmentedSlider(
    labels: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val count = labels.size.coerceAtLeast(1)
    val safeIndex = selectedIndex.coerceIn(0, count - 1)
    val density = LocalDensity.current
    val latestSelected by rememberUpdatedState(safeIndex)
    val latestOnSelected by rememberUpdatedState(onSelected)

    val segShape = RoundedCornerShape(50)
    val trackGlass = rememberControlGlass(segShape, solid = SurfaceHigh)
    val glassOn = rememberControlGlassActive()
    // 局部 backdrop：把各段文字录进采样层，玻璃亮块按住时折射它。
    // 同样把页面背景合并进来，玻璃区才有「模糊背景 + 折射字」的透明质感，
    // 且不透明采样天然遮住底层清晰字，不出重影。
    val localBackdrop = rememberLayerBackdrop()
    val pageBackdrop = LocalLiquidBackdrop.current
    val glassBackdrop: Backdrop = if (pageBackdrop != null) {
        rememberCombinedBackdrop(pageBackdrop, localBackdrop)
    } else {
        localBackdrop
    }
    val thumbGlass = if (glassOn) {
        rememberGlassSurface(
            shape = segShape,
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

    val chipHeight = rememberCompactChipHeight()
    BoxWithConstraints(
        modifier = modifier
            .height(chipHeight)
            .clip(RoundedCornerShape(50))
            .then(trackGlass),
    ) {
        val segment = maxWidth / count
        val segmentPx = with(density) { segment.toPx() }
        val pad = 3.dp
        val padPx = with(density) { pad.toPx() }
        val thumbW = segment - pad * 2

        var dragLeft by remember { mutableFloatStateOf(segmentPx * safeIndex) }
        var dragging by remember { mutableStateOf(false) }
        // 按下反馈独立驱动，第一帧就变玻璃。
        var pressed by remember { mutableStateOf(false) }

        // 外部选中值变化（非拖动中）才同步目标；拖动中绝不打断跟手。
        LaunchedEffect(safeIndex, segmentPx) {
            if (!dragging) dragLeft = segmentPx * safeIndex
        }

        // 和 SplitToggleChip 一样用系统 draggable：从当前段的位置起累加增量，
        // 手指移多远亮块就跟多远，不会被外层滚动/滑动返回截断。
        val dragState = rememberDraggableState { delta ->
            dragLeft = (dragLeft + delta).coerceIn(0f, segmentPx * (count - 1))
        }

        // 玻璃柔和涌出：低刚度 spring 带轻微过冲。
        val morph by animateFloatAsState(
            targetValue = if (dragging || pressed) 1f else 0f,
            animationSpec = spring(
                dampingRatio = 0.72f,
                stiffness = Spring.StiffnessMediumLow,
            ),
            label = "segMorph",
        )
        // 非玻璃态的按压配色：短 tween，按下即亮、松手即退。
        val tintPhase by animateFloatAsState(
            targetValue = if (dragging || pressed) 1f else 0f,
            animationSpec = tween(durationMillis = 90),
            label = "segTint",
        )

        // 拖动中 snap 零延迟跟手；松手/点击落位用欠阻尼 spring 带回弹过冲。
        val left by animateFloatAsState(
            targetValue = dragLeft,
            animationSpec = if (dragging) {
                snap()
            } else {
                spring(dampingRatio = 0.48f, stiffness = Spring.StiffnessMediumLow)
            },
            label = "segLeft",
        )

        // 字层：全段文字（扫色），挂在局部 backdrop 里供玻璃采样。
        // 与开关一致：永不淡出、始终在亮块之上，只按 morph 在亮块范围挖一个渐变洞，
        // 让玻璃折射字接管；松手后洞收拢，未选中的段和当前段的字都会回来。
        Row(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(1f)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val erase = morph.coerceIn(0f, 1f)
                    if (erase > 0.01f) {
                        drawRect(
                            color = Color.Black,
                            topLeft = Offset(left - 2f, 0f),
                            size = Size(thumbW.toPx() + 4f, size.height),
                            alpha = erase,
                            blendMode = BlendMode.DstOut,
                        )
                    }
                }
                .layerBackdrop(localBackdrop),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            labels.forEachIndexed { i, label ->
                val tl = left + padPx
                val tr = left + segmentPx - padPx
                SegLabel(label, i * segmentPx, segmentPx, tl, tr, Color.Black, TextMuted, Modifier.weight(1f))
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset { IntOffset(left.roundToInt() + padPx.roundToInt(), padPx.roundToInt()) }
                .size(width = thumbW, height = chipHeight - pad * 2)
                .graphicsLayer {
                    val inflate = 1f + 0.04f * morph
                    scaleX = inflate
                    scaleY = inflate
                },
        ) {
            // 实心亮块：颜色随 morph 实时提亮（玻璃关闭时这就是唯一的按压反馈）。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = if (glassOn) (1f - morph).coerceIn(0f, 1f) else 1f }
                    .clip(segShape)
                    .background(
                        Brush.verticalGradient(
                            0f to lerp(lerp(Lime, Color.White, 0.22f), Color.White, 0.20f * tintPhase),
                            0.55f to lerp(Lime, Color.White, 0.22f * tintPhase),
                            1f to lerp(lerp(Lime, Color.Black, 0.11f), Lime, tintPhase),
                        )
                    ),
            )
            // 按住态的玻璃块。同样：采样源含页面背景，不透明即可盖住底层清晰字；
            // 拿不到页面背景时垫轨道同色兜底。
            if (glassOn) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = morph.coerceIn(0f, 1f) }
                        .clip(segShape)
                        .then(if (pageBackdrop == null) Modifier.background(SurfaceHigh) else Modifier)
                        .then(thumbGlass),
                )
            }
            // 亮块上不再放文字。
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                // 按下反馈独立驱动，第一帧就变玻璃。
                .pressFeedback { pressed = it }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { pos ->
                            val idx = (pos.x / segmentPx).toInt().coerceIn(0, count - 1)
                            if (idx != latestSelected) latestOnSelected(idx)
                        },
                    )
                }
                .draggable(
                    state = dragState,
                    orientation = Orientation.Horizontal,
                    onDragStarted = {
                        dragLeft = segmentPx * latestSelected
                        dragging = true
                    },
                    onDragStopped = {
                        val idx = (dragLeft / segmentPx).roundToInt().coerceIn(0, count - 1)
                        // 先把位置吸附到目标段，再关动画——避免切回旧的 safeIndex 段。
                        dragLeft = segmentPx * idx
                        dragging = false
                        if (idx != latestSelected) latestOnSelected(idx)
                    },
                ),
        )
    }
}

/**
 * 胶囊控件（开关 / 分段滑块）的高度。
 *
 * 以 32dp 为下限；系统字体放大时按 labelMedium 行高往上长，
 * 否则固定 32dp 会把文字顶出上下边界（字形被胶囊裁掉一半）。
 */
@Composable
private fun rememberCompactChipHeight(): Dp {
    val density = LocalDensity.current
    val fontSp = MaterialTheme.typography.labelMedium.fontSize.value
    return remember(density, fontSp) {
        val lineHeight = with(density) { (fontSp * 1.45f).sp.toDp() }
        (lineHeight + 10.dp).coerceAtLeast(ButtonDefaults.CompactButtonHeight)
    }
}

/** 分段/开关里的文字：激活时黑字，未激活灰字，颜色随状态渐变。 */
@Composable
private fun SegLabel(
    text: String,
    labelLeftPx: Float,
    labelWidthPx: Float,
    thumbLeftPx: Float,
    thumbRightPx: Float,
    activeColor: Color,
    idleColor: Color,
    modifier: Modifier = Modifier,
) {
    // 像素级扫色：把滑块覆盖区间换算成相对本标签盒子的 0..1，作为渐变画笔的高亮带。
    // 文字撑满整个标签盒且居中，画笔也横跨整个盒子，所以滑块边缘正好是字色切割线——
    // 压到字符中间就只有被压住的半边变色（iOS 液态玻璃 TabBar 同款），且全程动态跟手。
    val s = ((thumbLeftPx - labelLeftPx) / labelWidthPx).coerceIn(0f, 1f)
    val e = ((thumbRightPx - labelLeftPx) / labelWidthPx).coerceIn(0f, 1f)
    val brush = if (e <= s) {
        Brush.linearGradient(listOf(idleColor, idleColor))
    } else {
        val soft = minOf(0.012f, (e - s) / 2f) // 极窄软边，避免锯齿又几乎硬切
        // s 之前用 idle 填充、e 之后也用 idle 填充，中间 [s,e] 是高亮带，边界几乎硬切。
        Brush.linearGradient(
            s to idleColor,
            (s + soft).coerceIn(0f, 1f) to activeColor,
            (e - soft).coerceIn(0f, 1f) to activeColor,
            e to idleColor,
        )
    }
    // 英文标签比中文长得多（Landscape / Portrait / Capsule / Square），
    // 分段一多每段就窄，14sp 会被省略号砍成「Landsca…」「Portrait …」；
    // 系统字体放大后同样会顶出胶囊。这里量实测排版宽度，放不下就按 0.5sp 逐级降字号，
    // 最小 9sp，保证整词可见、仍是单行居中。
    val baseStyle = MaterialTheme.typography.labelMedium
    var fontSizeSp by remember(text) { mutableFloatStateOf(baseStyle.fontSize.value) }
    val style = remember(baseStyle, fontSizeSp) {
        baseStyle.copy(
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp * 1.25f).sp,
        )
    }
    Box(modifier.fillMaxHeight(), contentAlignment = Alignment.Center) {
        Text(
            text,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            style = style.copy(brush = brush),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            onTextLayout = { result ->
                if (result.didOverflowWidth && fontSizeSp > 9f) {
                    fontSizeSp = (fontSizeSp - 0.5f).coerceAtLeast(9f)
                }
            },
        )
    }
}

// ---------- PositionIndicator（底部页码点） ----------

@Composable
fun PositionIndicator(current: Int, total: Int, modifier: Modifier = Modifier) {
    val safeTotal = total.coerceAtLeast(1)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(safeTotal) { i ->
            Box(
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .size(if (i == current % safeTotal) 8.dp else 5.dp)
                    .background(if (i == current % safeTotal) Lime else TextMuted.copy(alpha = 0.4f), CircleShape)
            )
        }
    }
}

// ---------- OptionsMenu（列表型选项菜单） ----------

@Composable
fun OptionsMenu(
    visible: Boolean,
    title: String,
    options: List<Pair<String, () -> Unit>>,
    onDismiss: () -> Unit,
) {
    if (!visible) return
    Dialog(visible = visible, onDismissRequest = onDismiss) {
        GlassDialogSurface {
            // 圆形表盘上普通 Column 不可滚动，7 个选项会被屏幕上下边缘裁掉、底部按钮永远点不到。
            // 改用 ScalingLazyColumn 支持滚轮；上下留 contentPadding，让首尾项能滚到表盘中央完整显示。
            ScalingLazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item {
                    // 长文件名（无空格）会撑破对话框；限制行数+省略号避免溢出。
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                items(options.size) { index ->
                    val (label, action) = options[index]
                    // 必须先执行 action 再 dismiss：action 里读取 actionTarget/selection 等由本菜单负责清空的状态，
                    // 若先 dismiss 会把它们置空，导致「删除/上传」等选项点了没反应。
                    val cardShape = CardDefaults.shape
                    val glass = rememberControlGlass(cardShape, solid = MaterialTheme.colorScheme.surfaceContainer)
                    Card(
                        onClick = { action(); onDismiss() },
                        modifier = Modifier.fillMaxWidth().iosPress().then(glass),
                        shape = cardShape,
                        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    ) {
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

// ---------- 文件类型徽标 ----------

@Composable
fun FileTypeBadge(item: PanItem, modifier: Modifier = Modifier) {
    // 图片文件：有缩略图地址时优先显示真实缩略图（Coil 已配内存+磁盘缓存，滚动/回看秒显），
    // 加载中或失败回退到 Win11 矢量图标，绝不白屏。其余类型仍用矢量图标。
    if (item.category == PanCategory.IMAGE && !item.thumbUrl.isNullOrBlank()) {
        Box(modifier = modifier.size(30.dp), contentAlignment = Alignment.Center) {
            Win11FileIcon(item.category, name = item.name)
            AsyncImage(
                model = item.thumbUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(30.dp).clip(RoundedCornerShape(6.dp)),
                error = null,
                placeholder = null,
            )
        }
    } else {
        Win11FileIcon(item.category, name = item.name, modifier)
    }
}

/**
 * 本地图片缩略图：给定绝对路径显示真实图片，加载失败回退到矢量图标。
 * 非图片或无路径时只显示图标。
 */
@Composable
fun LocalFileThumb(
    absolutePath: String?,
    name: String,
    isDir: Boolean,
    modifier: Modifier = Modifier,
) {
    val category = categoryFor(name, isDir)
    if (category == PanCategory.IMAGE && !absolutePath.isNullOrBlank()) {
        Box(modifier = modifier.size(30.dp), contentAlignment = Alignment.Center) {
            Win11FileIcon(category, name = name)
            AsyncImage(
                model = File(absolutePath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(30.dp).clip(RoundedCornerShape(6.dp)),
                error = null,
                placeholder = null,
            )
        }
    } else {
        Win11FileIcon(category, name = name, modifier)
    }
}

// ---------- 列表项（每屏 1–2 条信息） ----------

@Composable
fun PanListItem(
    item: PanItem,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    onLongClick: (() -> Unit)? = null,
) {
    val border = if (selected) androidx.compose.foundation.BorderStroke(2.dp, Lime) else null
    // 列表项也是按下去有反馈的按钮：容器交给玻璃画，Card 自己只负责形状、点击与文字。
    val container = if (selected) SurfaceHigh else MaterialTheme.colorScheme.surfaceContainer
    val cardShape = CardDefaults.shape
    val glass = rememberControlGlass(cardShape, solid = container)
    Card(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.fillMaxWidth().iosPress(pressedScale = 0.96f).then(glass),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = border,
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            FileTypeBadge(item)
            Spacer(Modifier.size(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
                Text(itemSubtitle(item), style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
            }
            Spacer(Modifier.size(6.dp))
            if (selected) {
                Win11CheckIcon(Modifier.size(20.dp), tint = Lime)
            } else if (item.isDir) {
                Win11ChevronRightIcon(Modifier.size(18.dp), tint = TextMuted)
            }
        }
    }
}

// ---------- 滑动删除 + 撤销（SwipeToDismissBox） ----------

@Composable
fun SwipeToDismissItem(
    onDismissed: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val state = rememberSwipeToDismissBoxState()
    LaunchedEffect(state.currentValue) {
        if (state.currentValue == SwipeToDismissValue.Dismissed) onDismissed()
    }
    // Wear 的 SwipeToDismissBox 会在「背景层」和「内容层」下面各垫一层 scrim，
    // 颜色取 MaterialTheme.colorScheme.background —— 本项目是纯黑。
    // 那层 scrim 铺的是整块矩形，而卡片是圆角、外面还内缩了 6dp，
    // 于是卡片四周会漏出一圈直角黑框（480px 表上约 12px），看着像卡片自带黑色边框。
    // 背景层自己就是红的，不需要 scrim，这里两个都置透明。
    CompositionLocalProvider(
        LocalSwipeToDismissBackgroundScrimColor provides Color.Transparent,
        LocalSwipeToDismissContentScrimColor provides Color.Transparent,
    ) {
        BasicSwipeToDismissBox(state = state, modifier = modifier) { isBackground ->
            if (isBackground) {
                // 背景层与前景卡片同尺寸、同内边距、同圆角，静止时完全被前景盖住（修复红色底边缘外露）。
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.errorDim, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Text(tx("删除"), color = MaterialTheme.colorScheme.onError, modifier = Modifier.padding(16.dp))
                }
            } else {
                content()
            }
        }
    }
}

// ---------- 状态占位（加载 / 空 / 错误 / 离线） ----------

@Composable
fun StatePane(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        icon()
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted, textAlign = TextAlign.Center)
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(12.dp))
            PanChip(actionLabel, selected = true, onClick = onAction)
        }
    }
}

/** 加载态：花瓣/齿轮变形进度条（持续蠕动 + 高亮段流动）+ 文案。 */
@Composable
fun LoadingState(label: String = tx("加载中…")) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        PanLoadingIndicator()
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = TextMuted, textAlign = TextAlign.Center)
    }
}
@Composable fun EmptyState(label: String = tx("这里空空如也")) = StatePane(
    icon = { Win11EmptyIcon(Modifier.size(52.dp), tint = TextMuted) },
    title = label,
)
@Composable fun ErrorState(message: String, onRetry: (() -> Unit)? = null, onLogin: (() -> Unit)? = null) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        StatePane(
            icon = { Win11ErrorIcon(Modifier.size(52.dp)) },
            title = tx("出错了"), subtitle = message,
            actionLabel = if (onRetry != null) tx("重试") else null, onAction = onRetry,
        )
        if (onLogin != null) {
            Spacer(Modifier.height(8.dp))
            PanChip(tx("重新登录"), onClick = onLogin)
        }
    }
}
@Composable fun OfflineState(onRetry: () -> Unit) = StatePane(
    icon = { Win11OfflineIcon(Modifier.size(52.dp)) },
    title = tx("当前处于离线状态"), subtitle = tx("请检查网络连接"), actionLabel = tx("重试"), onAction = onRetry,
)
