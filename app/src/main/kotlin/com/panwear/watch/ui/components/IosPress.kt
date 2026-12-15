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

/** 全局「弹弹拉满」开关：关闭=默认手感，开启=按钮摊开幅度与松手回弹加大（滑条/分段开关不受影响）。 */
val LocalBouncy = compositionLocalOf { false }

/**
 * 液体式按压反馈：按下时像水滴被按扁——横向铺开、纵向压扁（近似体积守恒），
 * 松手用低阻尼 spring 带过冲弹回原状。
 *
 * 只「观察」指针事件（Initial pass），不消费、不拦截点击，
 * 因此可以直接叠在任何 Button / Card / clickable 的 Modifier 上，不影响原有行为。
 *
 * @param pressedScale 摊开基准：值越小摊得越开（0.96 轻摊 / 0.90 标准 / 0.9 以下更开）
 * @param pressedAlpha 按下时的透明度（轻微变暗，1f 表示不变暗）
 *
 * 设置里「弹弹拉满」开启时，摊开幅度与回弹过冲自动加大，无需改调用点。
 */
fun Modifier.iosPress(
    pressedScale: Float = 0.90f,
    pressedAlpha: Float = 0.90f,
): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val bouncy = LocalBouncy.current
    // 摊开幅度：pressedScale 越小铺得越开；拉满档放大到 2.2 倍。
    val amp = (1f - pressedScale).coerceIn(0.02f, 0.2f) * (if (bouncy) 2.2f else 1f)
    val spreadX = if (pressed) 1f + amp else 1f
    // 纵向压扁约为横向摊开的 0.75，近似体积守恒，像液体往两边摊。
    val spreadY = if (pressed) 1f - amp * 0.75f else 1f

    // 按下：高刚度临界阻尼快速铺开到位（不在按住期间晃）；松手：低阻尼 spring 过冲回弹。
    val releaseSpring = spring<Float>(
        dampingRatio = if (bouncy) 0.28f else 0.42f,
        stiffness = Spring.StiffnessMediumLow,
    )
    val pressSpring = spring<Float>(dampingRatio = 1f, stiffness = Spring.StiffnessHigh)
    val sx by animateFloatAsState(
        targetValue = spreadX,
        animationSpec = if (pressed) pressSpring else releaseSpring,
        label = "iosPressSpreadX",
    )
    val sy by animateFloatAsState(
        targetValue = spreadY,
        animationSpec = if (pressed) pressSpring else releaseSpring,
        label = "iosPressSpreadY",
    )
    val alpha by animateFloatAsState(
        targetValue = if (pressed) pressedAlpha else 1f,
        animationSpec = if (pressed) pressSpring else releaseSpring,
        label = "iosPressAlpha",
    )
    this
        .graphicsLayer {
            scaleX = sx
            scaleY = sy
            this.alpha = alpha
        }
        .pointerInput(Unit) {
            awaitEachGesture {
                // Initial pass：在 clickable 消费之前先看到按下，保证不会漏反馈。
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                pressed = true
                try {
                    // 等抬起或手势取消（滚动/划走）；长按期间保持摊开态，与 iOS 一致。
                    waitForUpOrCancellation(pass = PointerEventPass.Initial)
                } finally {
                    pressed = false
                }
            }
        }
}
