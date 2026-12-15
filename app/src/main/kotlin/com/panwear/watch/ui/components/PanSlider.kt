package com.panwear.watch.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.SurfaceHigh
import com.panwear.watch.ui.theme.TextMain
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * 长按多久开始完全「融化」成液态玻璃。
 * 必须明显长于一次轻点（手表上通常 80–150ms），否则轻点也会被误判。
 */
private const val LIQUID_HOLD_MS = 240L

/** 滑条的基准尺寸：轨道是 8dp 细线，滑块是明显更高的一颗胶囊，四周留 3dp 内缩。 */
private val TrackHeight = 8.dp
private val KnobWidth = 28.dp
private val KnobHeight = 20.dp
private val KnobInset = 3.dp

/**
 * 连续滑块（任意区间），给背景的位置、缩放、旋转、亮度、模糊用。
 *
 * 松手：强调色胶囊；按下 90ms 轻微鼓起并半玻璃化；按住 240ms 或横向拖动完全变玻璃水滴；
 * 松手 150ms 平顺回落，没有回弹。
 *
 * 手势同样改用官方 [draggable] + [detectTapGestures]：
 * 横向位移的像素增量直接换算成数值增量，从按下的原值开始累加，零延迟跟手；
 * 纵向滚动由系统放行给外层 ScalingLazyColumn。
 */
@Composable
fun PanSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: ((Float) -> Unit)? = null,
) {
    val span = (range.endInclusive - range.start).takeIf { it > 0f } ?: 1f
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnFinish by rememberUpdatedState(onValueChangeFinished)

    var dragging by remember { mutableStateOf(false) }
    // 按下反馈由独立只观察监听器驱动，第一帧就半玻璃化。
    var pressed by remember { mutableStateOf(false) }
    var longHeld by remember { mutableStateOf(false) }
    var local by remember { mutableFloatStateOf(value.coerceIn(range.start, range.endInclusive)) }

    // 外部值变化（重置、换图）且不在拖动时同步回来。
    LaunchedEffect(value, range) {
        if (!dragging) local = value.coerceIn(range.start, range.endInclusive)
    }
    // 长按计时。拖动时 dragging=true，由 draggable 直接给出完全液态。
    LaunchedEffect(pressed) {
        if (pressed) {
            delay(LIQUID_HOLD_MS)
            longHeld = true
        } else {
            longHeld = false
        }
    }

    val fraction = ((local - range.start) / span).coerceIn(0f, 1f)

    val morph by animateFloatAsState(
        targetValue = when {
            dragging || longHeld -> 1f
            pressed -> 0.45f
            else -> 0f
        },
        animationSpec = tween(
            durationMillis = if (dragging || longHeld || pressed) 90 else 150,
            easing = FastOutSlowInEasing,
        ),
        label = "sliderMorph",
    )

    val trackShape = RoundedCornerShape(50)
    val knobShape = RoundedCornerShape(percent = 45)
    val trackGlass = rememberControlGlass(trackShape, solid = SurfaceHigh)
    val glassOn = rememberControlGlassActive()
    val knobGlass = if (glassOn) {
        rememberGlassSurface(
            shape = knobShape,
            solid = Lime,
            lensHeight = 12.dp,
            lensAmount = 26.dp,
            blurRadius = 7.dp,
            tint = Lime,
            tintAlpha = 0.26f,
        )
    } else {
        Modifier
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp),
    ) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val insetPx = with(density) { KnobInset.toPx() }
        val baseKnobWpx = with(density) { KnobWidth.toPx() }
        val travel = (widthPx - baseKnobWpx - insetPx * 2f).coerceAtLeast(1f)

        // draggableState 的 lambda 只记住一次，把会变的换算参数包进 rememberUpdatedState。
        val metrics by rememberUpdatedState(Triple(travel, span, range))
        val dragState = rememberDraggableState { delta ->
            val (tr, sp, rg) = metrics
            local = (local + delta / tr * sp).coerceIn(rg.start, rg.endInclusive)
            latestOnChange(local)
        }

        // 融化时滑块鼓到 36×26dp，中心始终对齐，不会因为变宽而左右漂。
        val knobW = (28f + 8f * morph).dp
        val knobH = (20f + 6f * morph).dp
        val knobWpx = with(density) { knobW.toPx() }
        val solidAlpha = if (glassOn) (1f - morph).coerceIn(0f, 1f) else 1f
        val glassAlpha = if (glassOn) morph.coerceIn(0f, 1f) else 0f

        val centerX = insetPx + baseKnobWpx / 2f + travel * fraction
        val knobX = (centerX - knobWpx / 2f)
            .coerceIn(insetPx, (widthPx - knobWpx - insetPx).coerceAtLeast(insetPx))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(TrackHeight)
                .align(Alignment.Center)
                .clip(trackShape)
                .then(trackGlass),
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset { IntOffset(knobX.roundToInt(), 0) }
                .width(knobW)
                .height(knobH),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = solidAlpha }
                    .clip(knobShape)
                    .background(
                        Brush.verticalGradient(
                            0f to lerp(Lime, Color.White, 0.22f),
                            0.55f to Lime,
                            1f to lerp(Lime, Color.Black, 0.11f),
                        )
                    ),
            )
            if (glassAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = glassAlpha }
                        .clip(knobShape)
                        .then(knobGlass)
                        .border(
                            width = 1.dp,
                            brush = Brush.verticalGradient(
                                0f to Color.White.copy(alpha = 0.90f),
                                0.42f to Color.White.copy(alpha = 0.12f),
                                0.78f to Color.Transparent,
                                1f to Color.White.copy(alpha = 0.34f),
                            ),
                            shape = knobShape,
                        ),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                // 按下反馈独立驱动，第一帧就半玻璃化。
                .pressFeedback { pressed = it }
                .pointerInput(widthPx, range) {
                    detectTapGestures(
                        onTap = { pos ->
                            // 长按只变玻璃、不改数值。
                            if (!longHeld) {
                                val f = ((pos.x - insetPx - baseKnobWpx / 2f) / travel).coerceIn(0f, 1f)
                                local = range.start + f * span
                                latestOnChange(local)
                                latestOnFinish?.invoke(local)
                            }
                        },
                    )
                }
                .draggable(
                    state = dragState,
                    orientation = Orientation.Horizontal,
                    onDragStarted = { dragging = true },
                    onDragStopped = {
                        dragging = false
                        latestOnFinish?.invoke(local)
                    },
                ),
        )
    }
}

/** 数值转可读文案（背景调节面板用）。 */
fun formatSliderValue(value: Float, unit: String = ""): String {
    val rounded = (value * 10f).roundToInt() / 10f
    val text = if (rounded % 1f == 0f) rounded.toInt().toString() else rounded.toString()
    return text + unit
}

/** 一行调节项：左侧标题、右侧当前值，下面跟滑块。 */
@Composable
fun SliderRow(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    display: String,
    onValueChangeFinished: ((Float) -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = TextMain,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Text(
                display,
                style = MaterialTheme.typography.labelMedium,
                color = Lime,
                maxLines = 1,
            )
        }
        PanSlider(
            value = value,
            onValueChange = onValueChange,
            range = range,
            onValueChangeFinished = onValueChangeFinished,
        )
    }
}
