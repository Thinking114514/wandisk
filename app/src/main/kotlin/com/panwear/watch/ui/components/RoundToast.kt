package com.panwear.watch.ui.components

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import kotlin.math.PI
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.panwear.watch.ui.theme.LocalIsWatch
import com.panwear.watch.ui.theme.LocalScreenShape
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.ScreenShape
import com.panwear.watch.ui.theme.SurfaceHigh
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import java.util.concurrent.atomic.AtomicLong

/**
 * RoundToast：全应用统一的「药丸形」浮层提示（不是系统 Toast，也不是全屏 Dialog）。
 *
 * - Compose 屏：任意位置调用 `RoundToast.show("…")`，由 MainActivity 里的 [RoundToastHost] 统一展示。
 * - 传统 View Activity（登录页）：调用 `RoundToast.showOn(root, "…")` 叠加同款药丸。
 * - 需要交互的结果卡片（如分享成功）：用 [RoundToastCard] 保持同款外观。
 */
object RoundToast {
    internal data class Message(val id: Long, val text: String, val durationMs: Long)

    private val seq = AtomicLong(0)
    internal val messages = MutableSharedFlow<Message>(extraBufferCapacity = 16)

    /** 在 Compose 界面显示一条药丸提示，约 2.2 秒后自动消失。 */
    fun show(text: String, durationMs: Long = 2200L) {
        messages.tryEmit(Message(seq.incrementAndGet(), text, durationMs))
    }

    /** 在传统 View Activity 上显示同款药丸提示（叠加在传入根视图上）。 */
    fun showOn(view: View, text: String, durationMs: Long = 2200L) {
        val host = view.rootView as? ViewGroup ?: return
        val pill = TextView(view.context).apply {
            this.text = text
            textSize = 15f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(44, 26, 44, 26)
            alpha = 0f
            scaleX = 0.85f
            scaleY = 0.85f
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 999f
                setColor(Color.rgb(34, 38, 43))
                setStroke(2, Color.rgb(215, 255, 63))
            }
        }
        val lp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
        ).apply { bottomMargin = 90 }
        runCatching { host.addView(pill, lp) }.onFailure { return }
        // 苹果式弹入：OvershootInterpolator 过冲回弹。
        pill.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(320)
            .setInterpolator(android.view.animation.OvershootInterpolator(1.6f)).start()
        pill.postDelayed({
            // 弹回退场：先鼓到 1.06 蓄力，再整体缩小淡出（iOS 回弹感）。
            pill.animate().alpha(0f).scaleX(0.8f).scaleY(0.8f).setDuration(360)
                .setInterpolator(android.view.animation.OvershootInterpolator(1.4f))
                .withEndAction { runCatching { host.removeView(pill) } }
                .start()
        }, durationMs)
    }
}

/** 进场：透明度快进 + 低阻尼 spring 过冲弹入（弹出）。 */
private fun toastEnter(): EnterTransition =
    fadeIn(tween(150)) +
        scaleIn(initialScale = 0.8f, animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow)) +
        slideInVertically(initialOffsetY = { it / 3 }, animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow))

/** 退场：先微微鼓起（回弹蓄力）再缩回消失 + 向下滑走，iOS 式「弹回」。 */
private fun toastExit(): ExitTransition =
    fadeOut(tween(260, delayMillis = 80)) +
        scaleOut(
            targetScale = 0.82f,
            animationSpec = keyframes {
                durationMillis = 340
                1f at 0 using FastOutSlowInEasing
                1.06f at 90 using FastOutSlowInEasing   // 先鼓一下（回弹蓄力）
                0.94f at 170 using FastOutSlowInEasing  // 反向压回
                0.82f at 340 using FastOutSlowInEasing  // 收尾缩小
            },
        ) +
        slideOutVertically(
            targetOffsetY = { it / 4 },
            animationSpec = tween(340, easing = FastOutSlowInEasing),
        )

/** 挂在 MainActivity 主题内的全局宿主；spring 过冲弹入，淡出消失。 */
@Composable
fun RoundToastHost() {
    var current by remember { mutableStateOf<RoundToast.Message?>(null) }
    // 退场动画期间 current 已置 null，content 不能跟着变空，否则退场动画根本看不见。
    // 记住最后一条消息，动画播完（visible=false）后再清除。
    var shown by remember { mutableStateOf<RoundToast.Message?>(null) }
    LaunchedEffect(Unit) { RoundToast.messages.collect { current = it } }
    val msg = current
    LaunchedEffect(msg?.id) {
        if (msg != null) {
            shown = msg
            delay(msg.durationMs)
            if (current?.id == msg.id) current = null
        }
    }
    AnimatedVisibility(
        visible = msg != null,
        enter = toastEnter(),
        exit = toastExit(),
        label = "RoundToast",
    ) {
        shown?.let { visibleMsg ->
            if (LocalScreenShape.current == ScreenShape.ROUND) {
                // 圆屏：贴着表盘下缘的弧形药丸，文字沿弧线排列。
                CurvedRoundToast(visibleMsg.text)
            } else {
                // 方屏：直条药丸。开液态玻璃时走 Kyant0 真玻璃（圆角矩形可用 lens 折射）。
                val pageBackdrop = CurrentPageBackdrop.value
                val glass = LocalLiquidGlass.current && liquidGlassSupported && pageBackdrop != null
                val density = LocalDensity.current
                val shape = RoundedCornerShape(50)
                val glassMod = if (glass && pageBackdrop != null) {
                    val blurPx = with(density) { 6.dp.toPx() } * glassBlurScale.floatValue
                    val refractionOn = glassRefractionEnabled()
                    val blurOn = glassBlurEnabled()
                    Modifier.drawBackdrop(
                        backdrop = pageBackdrop,
                        shape = { shape },
                        effects = {
                            vibrancy()
                            if (blurOn) blur(blurPx)
                            if (refractionOn) lens(
                                with(density) { 14.dp.toPx() },
                                with(density) { 26.dp.toPx() } * glassLensScale(),
                            )
                        },
                        // 关掉库默认白色描边——正是它让提示发灰泛白。
                        highlight = null,
                        shadow = null,
                        onDrawSurface = { drawRect(androidx.compose.ui.graphics.Color(0x2B0C0F13)) },
                    )
                } else {
                    Modifier
                        .background(SurfaceHigh, shape)
                        .border(1.dp, Lime, shape)
                }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    Text(
                        visibleMsg.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = androidx.compose.ui.graphics.Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .padding(horizontal = 18.dp, vertical = 52.dp)
                            .then(if (LocalIsWatch.current) Modifier.fillMaxWidth() else Modifier.widthIn(max = 320.dp))
                            .then(glassMod)
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                    )
                }
            }
        }
    }
}

/**
 * 圆屏专属 RoundToast：弧形药丸 + 沿弧文字。
 *
 * 实现说明：曾用 Wear 官方 CurvedLayout + basicCurvedText，但 1.5.0-beta01 的
 * CurvedText 在「表盘底部 + Reversed + 长 CJK 文本」组合下，测量弧长与实际字形宽度
 * 不一致，尾部字符会画到路径外（表现为「码」「）」重叠/掉出弧带，多轮参数调整无法根治）。
 * 故弧形文字改用 Android 官方 Canvas drawTextOnPath API 绘制：测量与绘制同一支画笔，
 * 弧长必然吻合，从机制上杜绝重叠；弧带形状与文字沿同一半径计算，永远贴合。
 *
 * 所有几何尺寸按屏幕宽度等比缩放，兼容不同规格圆表；文字超长自动缩字号。
 */
@Composable
private fun CurvedRoundToast(text: String) {
    // 提示挂在 MainActivity 根层，但页面的背景图层已通过 CurrentPageBackdrop 全局镜像下来，
    // 因此可以走 Kyant0 的 drawBackdrop 真采样背景（vibrancy + blur），不再是手工叠白边的假玻璃。
    // 这样和上面的玻璃卡片同源，不会发灰泛白。
    val pageBackdrop = CurrentPageBackdrop.value
    val glass = LocalLiquidGlass.current && liquidGlassSupported && pageBackdrop != null

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        // 基准必须用像素尺寸（不能把 screenWidthDp 的 dp 当像素用，否则缩到 ~46%）。
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        val screenPx = minOf(wPx, hPx)
        // 尺寸：带厚 0.092w、基准字号 0.056w。
        val bandH = screenPx * 0.092f
        val inset = screenPx * 0.026f
        val baseFont = screenPx * 0.056f
        val minFont = screenPx * 0.046f
        val outlineW = screenPx * 0.0035f
        val cx = wPx / 2f
        val cy = hPx / 2f
        val screenEdgeR = screenPx / 2f
        // Stroke 以路径圆为中心向两侧各扩 width/2，路径半径取「弧带中线」。
        val bandCenterR = screenEdgeR - inset - bandH / 2f

        // 文字测量与自适应缩字号（测量/绘制同一支画笔，杜绝宽度不一致）。
        val paint = remember(text, baseFont) {
            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                letterSpacing = 0.02f
            }
        }
        paint.textSize = baseFont
        var textW = paint.measureText(text)
        val maxArc = 2f * PI.toFloat() * bandCenterR * 0.30f
        if (textW > maxArc && textW > 0f) {
            paint.textSize = maxOf(paint.textSize * (maxArc / textW), minFont)
            textW = paint.measureText(text)
        }
        val degPerDp = 180f / PI.toFloat() / bandCenterR
        val textSweep = textW * degPerDp
        val padSweep = (screenPx * 0.040f) * degPerDp
        val bandSweep = textSweep + padSweep * 2f
        val startAngle = 90f - bandSweep / 2f

        // 弧带填充 Shape：把「圆头描边弧」用 Paint.getFillPath 转成精确填充路径，
        // 供 drawBackdrop 裁剪。这样玻璃底和文字沿的是同一条弧，永远贴合。
        val bandShape = remember(cx, cy, bandCenterR, bandH, startAngle, bandSweep) {
            GenericShape { _: Size, _: LayoutDirection ->
                val stroke = android.graphics.Path().apply {
                    addArc(
                        android.graphics.RectF(cx - bandCenterR, cy - bandCenterR, cx + bandCenterR, cy + bandCenterR),
                        startAngle, bandSweep,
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
        }

        // 玻璃底 / 实心底 + 文字，全屏叠放。
        Box(Modifier.fillMaxSize()) {
            if (glass && pageBackdrop != null) {
                // 真玻璃：Kyant0 采样页面背景。vibrancy 增艳 + blur 磨砂 + arcLens 折射。
                // 库的 lens 只对圆角矩形算 SDF，弧带用会抛异常，所以这里用同包的 arcLens
                // （圆环扇区 SDF，与 lens 同源），把背后画面沿弧带边缘掰弯——这就是「折射」。
                // blur 半径读 glassBlurScale（Snapshot），跟随设置里的「玻璃模糊」滑块。
                val blurPx = with(density) { 6.dp.toPx() } * glassBlurScale.floatValue
                val lensH = with(density) { 16.dp.toPx() }
                val lensA = with(density) { 34.dp.toPx() } * glassLensScale()
                val refractionOn = glassRefractionEnabled()
                val blurOn = glassBlurEnabled()
                Box(
                    Modifier.fillMaxSize().drawBackdrop(
                        backdrop = pageBackdrop,
                        shape = { bandShape },
                        effects = {
                            vibrancy()
                            if (blurOn) blur(blurPx)
                            if (refractionOn) arcLens(
                                centerX = cx,
                                centerY = cy,
                                radius = bandCenterR,
                                halfBand = bandH / 2f,
                                startAngleRad = Math.toRadians(startAngle.toDouble()).toFloat(),
                                endAngleRad = Math.toRadians((startAngle + bandSweep).toDouble()).toFloat(),
                                refractionHeight = lensH,
                                refractionAmount = lensA,
                            )
                        },
                        // 库默认白色描边会在这里又糊一道白边（正是泛白的来源），关掉。
                        highlight = null,
                        shadow = null,
                        onDrawSurface = {
                            // 极淡深色垫底，保证白字在浅色壁纸上也读得清；不用白描边。
                            drawRect(androidx.compose.ui.graphics.Color(0x2B0C0F13))
                        },
                    )
                )
            } else {
                // 关玻璃 / 无背景层：退回原来的实心药丸 + 细描边（用 Canvas 画）。
                Canvas(Modifier.fillMaxSize()) {
                    val oval = Offset(cx - bandCenterR, cy - bandCenterR)
                    val ovalSize = Size(bandCenterR * 2f, bandCenterR * 2f)
                    drawArc(
                        color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.22f),
                        startAngle = startAngle, sweepAngle = bandSweep, useCenter = false,
                        topLeft = oval, size = ovalSize,
                        style = Stroke(width = bandH, cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = SurfaceHigh,
                        startAngle = startAngle, sweepAngle = bandSweep, useCenter = false,
                        topLeft = oval, size = ovalSize,
                        style = Stroke(width = bandH - outlineW * 2f, cap = StrokeCap.Round),
                    )
                }
            }

            // 文字沿弧，叠在玻璃/实心底之上。
            // 墨迹中心对准弧带中线 bandCenterR；从左下逆时针经正下方扫到右下，文字左→右可读。
            Canvas(Modifier.fillMaxSize()) {
                drawIntoCanvas { canvas ->
                    val ascent = paint.fontMetrics.ascent
                    val descent = paint.fontMetrics.descent
                    val glyphH = descent - ascent
                    val textPathR = bandCenterR - descent + glyphH / 2f
                    val path = android.graphics.Path().apply {
                        addArc(
                            android.graphics.RectF(cx - textPathR, cy - textPathR, cx + textPathR, cy + textPathR),
                            90f + textSweep / 2f, -textSweep,
                        )
                    }
                    val pathLen = textPathR * Math.toRadians(textSweep.toDouble()).toFloat()
                    canvas.nativeCanvas.drawTextOnPath(
                        text, path, ((pathLen - textW) / 2f).coerceAtLeast(0f), 0f, paint,
                    )
                }
            }
        }
    }
}

/**
 * 同款外观的交互卡片：用于「分享成功」这类带复制按钮的结果提示。
 * 点卡片外部关闭；进入/退出带缩放淡入动画。
 */
@Composable
fun RoundToastCard(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AnimatedVisibility(visible = true, enter = toastEnter(), exit = toastExit()) {
        Box(Modifier.fillMaxSize()) {
            // 背景蒙层：点外部关闭
            Box(Modifier.fillMaxSize().clickable(onClick = onDismiss))
            val cardShape = RoundedCornerShape(28.dp)
            val glass = rememberControlGlass(cardShape, solid = SurfaceHigh)
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 40.dp)
                    .then(glass)
                    .border(1.dp, Lime, cardShape)
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = content,
            )
        }
    }
}
