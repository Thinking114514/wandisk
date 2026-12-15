package com.panwear.watch.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer

/**
 * 界面动效总开关（默认关，用户在设置里选开才生效）。
 * 关闭时下面所有动效工具直接返回终态值 / 原样 Modifier，界面与无动效版本完全一致。
 */
val LocalUiMotion = compositionLocalOf { false }

/**
 * 列表项错落入场动效：淡入 + 轻微上滑(10px) + 微缩放(0.94→1)，低阻尼 spring 收尾，
 * 与全局按压回弹 / QQ 弹弹共用同一套弹性语言，不引入玻璃/模糊等效果。
 *
 * index 只影响起始延迟（每项 +22ms，最多 10 项封顶），让首屏卡片依次浮现而不拖沓；
 * 用于 ScalingLazyColumn 时，新滚入视口的项也会轻柔淡入。
 * 开关关闭时原样返回，无任何入场动画。
 */
fun Modifier.enterItem(index: Int = 0): Modifier = composed {
    if (!LocalUiMotion.current) return@composed this
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(index.coerceAtMost(10) * 22L)
        visible = true
    }
    val p by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "enterItem",
    )
    this
        .alpha(p)
        .graphicsLayer {
            translationY = (1f - p) * 10f
            val s = 0.94f + 0.06f * p
            scaleX = s
            scaleY = s
        }
}

/**
 * 数字滚动：从 0 平滑递增到 [target]，用于容量字节数的 count-up 动画。
 * target 变化时（如下载后容量更新）从当前值继续平滑过渡，不闪跳。
 * 开关关闭时直接返回 [target] 终值。
 */
@Composable
fun animateCountUp(target: Long, durationMs: Int = 900): Float {
    if (!LocalUiMotion.current) return target.toFloat()
    val anim = remember { Animatable(0f) }
    LaunchedEffect(target) {
        anim.animateTo(target.toFloat(), animationSpec = tween(durationMs, easing = FastOutSlowInEasing))
    }
    return anim.value
}

/**
 * 0→1 的进度动画，用于容量进度条等宽度/比例平滑增长。
 * 开关关闭时直接返回 [target] 终值，进度条瞬间到位（与旧版一致）。
 */
@Composable
fun animateProgress(target: Float, durationMs: Int = 900): Float {
    val end = target.coerceIn(0f, 1f)
    if (!LocalUiMotion.current) return end
    val anim = remember { Animatable(0f) }
    LaunchedEffect(target) {
        anim.animateTo(end, animationSpec = tween(durationMs, easing = FastOutSlowInEasing))
    }
    return anim.value
}
