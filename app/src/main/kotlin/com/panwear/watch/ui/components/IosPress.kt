package com.panwear.watch.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

/** 全局「弹弹拉满」开关：关闭=默认手感，开启=按压与滑块的形变、回弹全部加大。 */
val LocalBouncy = compositionLocalOf { false }

/**
 * iOS 式按钮按压反馈：按下迅速缩小并轻微变暗，松手用低阻尼 spring 过冲弹回原尺寸。
 *
 * 只「观察」指针事件（Initial pass），不消费、不拦截点击，
 * 因此可以直接叠在任何 Button / Card / clickable 的 Modifier 上，不影响原有行为。
 *
 * @param pressedScale 按下时的缩放比例（0.94 ≈ iOS 手感）
 * @param pressedAlpha 按下时的透明度（轻微变暗，1f 表示不变暗）
 *
 * 设置里「弹弹拉满」开启时，按下幅度与回弹过冲自动加大，无需改调用点。
 */
fun Modifier.iosPress(
    pressedScale: Float = 0.90f,
    pressedAlpha: Float = 0.90f,
): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val bouncy = LocalBouncy.current
    // 拉满档：压得更狠、挤压更强、松手阻尼更低（过冲更明显、晃得更久）。
    val targetScale = if (pressed) {
        if (bouncy) 1f - (1f - pressedScale) * 2.7f else pressedScale
    } else 1f
    val squashTarget = if (pressed) (if (bouncy) 0.86f else 0.97f) else 1f
    // 按下：快速临界阻尼压到位（不弹）；松手：中等阻尼 + 中低刚度 spring。
    val releaseSpring = spring<Float>(
        dampingRatio = if (bouncy) 0.13f else 0.5f,
        stiffness = if (bouncy) Spring.StiffnessLow else Spring.StiffnessMediumLow,
    )
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = if (pressed) {
            spring(dampingRatio = 1f, stiffness = Spring.StiffnessHigh)
        } else {
            releaseSpring
        },
        label = "iosPressScale",
    )
    // 轻微挤压：按下时纵向比横向多压一点，松手一起回弹；幅度收小，不再夸张变形。
    val squash by animateFloatAsState(
        targetValue = squashTarget,
        animationSpec = if (pressed) {
            spring(dampingRatio = 1f, stiffness = Spring.StiffnessHigh)
        } else {
            releaseSpring
        },
        label = "iosPressSquash",
    )
    val alpha by animateFloatAsState(
        targetValue = if (pressed) pressedAlpha else 1f,
        animationSpec = if (pressed) {
            spring(dampingRatio = 1f, stiffness = Spring.StiffnessHigh)
        } else {
            releaseSpring
        },
        label = "iosPressAlpha",
    )
    this
        .graphicsLayer {
            scaleX = scale / squash
            scaleY = scale * squash
            this.alpha = alpha
        }
        .pointerInput(Unit) {
            awaitEachGesture {
                // Initial pass：在 clickable 消费之前先看到按下，保证不会漏反馈。
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                pressed = true
                try {
                    // 等抬起或手势取消（滚动/划走）；长按期间保持按下态，与 iOS 一致。
                    waitForUpOrCancellation(pass = PointerEventPass.Initial)
                } finally {
                    pressed = false
                }
            }
        }
}
