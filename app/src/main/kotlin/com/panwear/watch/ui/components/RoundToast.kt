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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.PI
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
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
                // 方屏：直条药丸。
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    Text(
                        visibleMsg.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = androidx.compose.ui.graphics.Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 48.dp)
                            .fillMaxWidth()
                            .background(SurfaceHigh, RoundedCornerShape(50))
                            .border(1.dp, Lime, RoundedCornerShape(50))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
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
    Canvas(Modifier.fillMaxSize()) {
        // 基准必须用 Canvas 的像素尺寸（size.width），不能用 screenWidthDp——
        // 后者是 dp（如 220），直接当像素用会让整条弧带和文字缩小到 ~46%。
        val screenPx = minOf(size.width, size.height)
        // 弧带尺寸按屏幕宽度等比缩放。字号为兼顾可读性做了放大：
        // 基准 0.072w（旧值 0.058w 偏小），并设 0.058w 下限，长文本也不会缩到看不清。
        val bandH = screenPx * 0.116f
        val inset = screenPx * 0.030f
        val baseFont = screenPx * 0.072f
        val minFont = screenPx * 0.058f
        val outlineW = screenPx * 0.004f
        val cx = size.width / 2f
        val cy = size.height / 2f
        // 关键：Stroke 以路径圆为中心向两侧各扩 width/2，因此路径半径必须是
        // 「弧带中线」= 屏幕半径 - 离屏边 - 带厚/2。若把路径画在外缘，弧带会
        // 整体向外多扩 bandH/2、超出屏幕被裁，文字也会跟着骑到带外缘上。
        val screenEdgeR = minOf(size.width, size.height) / 2f
        val bandCenterR = screenEdgeR - inset - bandH / 2f // 弧带中线（绘制路径半径）
        val oval = Offset(cx - bandCenterR, cy - bandCenterR)
        val ovalSize = Size(bandCenterR * 2f, bandCenterR * 2f)

        // 文字测量与自适应缩字号（测量/绘制同一支画笔，杜绝宽度不一致）。
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = baseFont
            letterSpacing = 0.02f
        }
        var textW = paint.measureText(text)
        // 弧跨上限放宽到 ~0.30 圆周（旧值 0.20）：短文本用足大字，
        // 长文本先等比缩字号，但缩到 minFont 就停——宁可弧带稍长，
        // 也不能把字缩到看不清。这条下限是本次「字太小」反馈的关键修复。
        val maxArc = 2f * PI.toFloat() * bandCenterR * 0.30f
        if (textW > maxArc && textW > 0f) {
            val scaled = paint.textSize * (maxArc / textW)
            paint.textSize = maxOf(scaled, minFont)
            textW = paint.measureText(text)
        }
        val degPerDp = 180f / PI.toFloat() / bandCenterR // 每像素弧长对应的圆心角（度）
        val textSweep = textW * degPerDp
        val padSweep = (screenPx * 0.055f) * degPerDp // 两端各留圆头余量
        val bandSweep = textSweep + padSweep * 2f

        // 弧带：圆头（StrokeCap.Round），居中于表盘正下方（90°）。
        // 先画描边层（中性灰细线，与参考图一致），再用带色收窄填充，留下内外两圈细描边。
        val outlineColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.22f)
        drawArc(
            color = outlineColor,
            startAngle = 90f - bandSweep / 2f,
            sweepAngle = bandSweep,
            useCenter = false,
            topLeft = oval,
            size = ovalSize,
            style = Stroke(width = bandH, cap = StrokeCap.Round),
        )
        drawArc(
            color = SurfaceHigh,
            startAngle = 90f - bandSweep / 2f,
            sweepAngle = bandSweep,
            useCenter = false,
            topLeft = oval,
            size = ovalSize,
            style = Stroke(width = bandH - outlineW * 2f, cap = StrokeCap.Round),
        )

        // 文字沿弧：墨迹中心对准弧带中线 bandCenterR。
        // 墨迹纵向范围 = [baseline+ascent, baseline+descent]（ascent 朝圆心为负），
        // 墨迹中心半径 = pathR + descent - glyphH/2，令其 = bandCenterR：
        // pathR = bandCenterR - descent + glyphH/2。
        // 从左下角逆时针经正下方扫到右下角 → 文字左→右可读、字头朝向圆心（与参考图一致）。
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
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 40.dp)
                    .background(SurfaceHigh, RoundedCornerShape(28.dp))
                    .border(1.dp, Lime, RoundedCornerShape(28.dp))
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = content,
            )
        }
    }
}
