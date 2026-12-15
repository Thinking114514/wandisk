package com.panwear.watch.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.ScrollIndicatorDefaults
import androidx.wear.compose.material3.TimeText
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.panwear.watch.ui.theme.LocalScreenShape
import com.panwear.watch.ui.theme.ScreenShape
import kotlin.math.PI

/**
 * 顶部时间：原生 TimeText + 液态玻璃背景。
 *
 * 时间文字完全交给 Wear 原生 [TimeText]（CurvedLayout 保证居中、字头朝外、方向正确），
 * 并放回 ScreenScaffold 的 timeText slot，恢复原生滚动显隐。区别只有背景：
 *  - 液态玻璃关闭：用 [TimeText] 自带的原生底色；
 *  - 液态玻璃开启：底色改为采样 [LocalLiquidBackdrop] 的真玻璃弧带，文字仍是原生样式。
 *
 * 注意：timeText slot 实际由最外层 AppScaffold 绘制（在页面 PanGlassScaffold 之外），
 * 拿不到页面的 [LocalLiquidBackdrop]，因此走全局镜像。时间采「整页层」[CurrentPageBackdrop]
 * （与 RoundToast 同源：背景 + 列表内容），这样玻璃带能折射到列表文字和卡片，而不只是氛围背景。
 * 时间画在 AppScaffold 层、在 PanGlassScaffold 的录层范围之外，采整页层不会自采样；
 * 只要保持 fillMaxSize、不加 Crossfade，就不会重现 v2.4.33 的顶部黑块。
 */
@Composable
fun GlassTimeText(modifier: Modifier = Modifier) {
    // timeText slot 在 AppScaffold 层（NavHost / PanGlassScaffold 录制范围之外）：
    // 采整页层 CurrentPageBackdrop（背景 + 列表内容），玻璃带才能折射文字/卡片，与 RoundToast 一致；
    // 纯背景镜像仅作兜底（整页层尚未就绪时）。时间在录层外，采整页层不会自采样。
    val backdrop = CurrentPageBackdrop.value ?: CurrentPagePureBackdrop.value
    val amount = LocalGlassAmount.current
    val glass = LocalLiquidGlass.current && liquidGlassSupported && backdrop != null && amount > 0f

    if (!glass || backdrop == null) {
        TimeText(modifier = modifier.fillMaxSize())
        return
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        val screenPx = minOf(wPx, hPx)
        val cx = wPx / 2f
        val cy = hPx / 2f
        // 与原生 TimeText 的背景弧带对齐：默认 edgePadding=2dp，文字弧带约 18dp 厚。
        val bandW = with(density) { 18.dp.toPx() }
        val insetPx = with(density) { 4.dp.toPx() }
        val centerR = screenPx / 2f - insetPx - bandW / 2f
        val sweepDeg = 34f
        val startAngle = -90f - sweepDeg / 2f
        val bandShape = remember(cx, cy, centerR, bandW, startAngle, sweepDeg) {
            arcBandShape(cx, cy, centerR, bandW, startAngle, sweepDeg)
        }
        val blurPx = with(density) { 4.dp.toPx() } * glassBlurScale.floatValue * amount
        val refractionHeightPx = with(density) { 10.dp.toPx() } * amount
        val refractionAmountPx = with(density) { 18.dp.toPx() } * glassLensScale() * amount
        // 性能档位：均衡档关实时折射（最省），省电档连模糊一起关。
        val refractionOn = glassRefractionEnabled()
        val blurOn = glassBlurEnabled()

        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxSize().drawBackdrop(
                    backdrop = backdrop,
                    shape = { bandShape },
                    effects = {
                        vibrancy()
                        if (blurOn) blur(blurPx)
                        if (refractionOn) arcLens(
                            centerX = cx, centerY = cy, radius = centerR, halfBand = bandW / 2f,
                            startAngleRad = Math.toRadians(startAngle.toDouble()).toFloat(),
                            endAngleRad = Math.toRadians((startAngle + sweepDeg).toDouble()).toFloat(),
                            refractionHeight = refractionHeightPx,
                            refractionAmount = refractionAmountPx,
                        )
                    },
                    highlight = null, shadow = null,
                    onDrawSurface = { drawRect(Color(0x240C0F13)) },
                )
            )
            TimeText(
                backgroundColor = Color.Transparent,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** 右侧滚动指示条（圆屏为弧形，方屏为竖直胶囊）。 */
@Composable
fun GlassScrollIndicator(
    scrollState: ScalingLazyListState,
    modifier: Modifier = Modifier,
) {
    val shape = LocalScreenShape.current
    // 滚动条画在 ScreenScaffold 内部，处于 PanGlassScaffold 的录层范围内，
    // 能直接拿到纯背景层 LocalLiquidBackdrop（采整页层 CurrentPageBackdrop 会自采样崩溃）。
    val pageBackdrop = LocalLiquidBackdrop.current
    val glass = LocalLiquidGlass.current && liquidGlassSupported && pageBackdrop != null

    // 液态玻璃关闭：完全还原 Wear 原生滚动指示器（默认颜色、不画任何自绘轨道）。
    if (!glass || pageBackdrop == null) {
        Box(modifier.fillMaxSize()) {
            ScrollIndicator(state = scrollState, modifier = Modifier.align(Alignment.CenterEnd))
        }
        return
    }

    if (shape == ScreenShape.ROUND) {
        BoxWithConstraints(modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val wPx = with(density) { maxWidth.toPx() }
            val hPx = with(density) { maxHeight.toPx() }
            val screenPx = minOf(wPx, hPx)
            val bandW = with(density) { 5.dp.toPx() }        // 轨道宽度
            val inset = with(density) { 2.dp.toPx() }        // edgePadding
            val cx = wPx / 2f
            val cy = hPx / 2f
            val screenEdgeR = screenPx / 2f
            val bandCenterR = screenEdgeR - inset - bandW / 2f
            // 轨道弧长对应 50dp（indicatorHeight），围绕正右方（0°）。
            val trackLenPx = with(density) { 50.dp.toPx() }
            val sweepDeg = (2f * Math.asin((trackLenPx / 2f / bandCenterR).toDouble()) * 180.0 / PI).toFloat()
            val startAngle = -sweepDeg / 2f
            val bandShape = remember(cx, cy, bandCenterR, bandW, startAngle, sweepDeg) {
                arcBandShape(cx, cy, bandCenterR, bandW, startAngle, sweepDeg)
            }
            val blurPx = with(density) { 4.dp.toPx() } * glassBlurScale.floatValue
            val refractionOn = glassRefractionEnabled()
            val blurOn = glassBlurEnabled()

            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier.fillMaxSize().drawBackdrop(
                        backdrop = pageBackdrop,
                        shape = { bandShape },
                        effects = {
                            vibrancy()
                            if (blurOn) blur(blurPx)
                            if (refractionOn) arcLens(
                                centerX = cx, centerY = cy,
                                radius = bandCenterR, halfBand = bandW / 2f,
                                startAngleRad = Math.toRadians(startAngle.toDouble()).toFloat(),
                                endAngleRad = Math.toRadians((startAngle + sweepDeg).toDouble()).toFloat(),
                                refractionHeight = with(density) { 10.dp.toPx() },
                                refractionAmount = with(density) { 18.dp.toPx() } * glassLensScale(),
                            )
                        },
                        highlight = null, shadow = null,
                        onDrawSurface = { drawRect(Color(0x240C0F13)) },
                    )
                )
                ScrollIndicator(
                    state = scrollState,
                    colors = ScrollIndicatorDefaults.colors(
                        indicatorColor = Color.White.copy(alpha = 0.85f),
                        trackColor = Color.Transparent,
                    ),
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }
        }
    } else {
        // 方屏：右侧竖直玻璃胶囊 + 原生 indicator。
        val density = LocalDensity.current
        val blurPx = with(density) { 4.dp.toPx() } * glassBlurScale.floatValue
        val refractionOn = glassRefractionEnabled()
        val blurOn = glassBlurEnabled()
        val shape50 = RoundedCornerShape(50)
        val glassMod = Modifier.drawBackdrop(
            backdrop = pageBackdrop,
            shape = { shape50 },
            effects = {
                vibrancy()
                if (blurOn) blur(blurPx)
                if (refractionOn) lens(with(density) { 10.dp.toPx() }, with(density) { 18.dp.toPx() } * glassLensScale())
            },
            highlight = null, shadow = null,
            onDrawSurface = { drawRect(Color(0x240C0F13)) },
        )
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .then(glassMod)
                    .fillMaxWidth(0.06f)
                    .fillMaxHeight(0.55f),
            )
            ScrollIndicator(
                state = scrollState,
                colors = ScrollIndicatorDefaults.colors(
                    indicatorColor = Color.White.copy(alpha = 0.85f),
                    trackColor = Color.Transparent,
                ),
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

/** 把圆头描边弧转成精确填充 Shape（供 drawBackdrop 裁剪），与 RoundToast 同源。 */
private fun arcBandShape(
    cx: Float, cy: Float, radius: Float, bandH: Float, startAngle: Float, sweep: Float,
): GenericShape = GenericShape { _: Size, _: LayoutDirection ->
    val stroke = android.graphics.Path().apply {
        addArc(
            android.graphics.RectF(cx - radius, cy - radius, cx + radius, cy + radius),
            startAngle, sweep,
        )
    }
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = bandH
        strokeCap = android.graphics.Paint.Cap.ROUND
    }
    val filled = android.graphics.Path()
    p.getFillPath(stroke, filled)
    addPath(filled.asComposePath())
}
