package com.panwear.watch.ui.components

import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.LoadingIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.panwear.watch.ui.theme.Lime

/**
 * 官方 Material3 Expressive 的 [LoadingIndicator]：多边形之间连续形变 + 旋转的加载动画。
 *
 * 相比默认参数的三处增强：
 * 1. 形状序列换成圆润有机的组合（花/阳光/八叶草/软爆炸等），转起来更灵动；
 * 2. 外层叠加「苹果式回弹」缩放：冲过头 → 弹回 → 稳住 → 缓回，keyframes 曲线模拟 spring 过冲手感；
 * 3. 尺寸与颜色自适应：大小随屏幕宽度缩放（约屏宽 1/4），颜色取全局 [Lime] 强调色。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PanLoadingIndicator(modifier: Modifier = Modifier) {
    val breath = rememberInfiniteTransition(label = "breath")
    // 一个循环：起 0.94 → 冲到 1.10（过冲）→ 回落 0.97 → 反弹 1.05 → 缓回 0.94，带两次递减回弹。
    val scale by breath.animateFloat(
        initialValue = 0.94f,
        targetValue = 0.94f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 1800
                1.10f at 550 using FastOutSlowInEasing
                0.97f at 900 using EaseInOut
                1.05f at 1250 using FastOutSlowInEasing
                0.94f at 1800 using EaseInOut
            },
            repeatMode = RepeatMode.Restart,
        ),
        label = "breathScale",
    )
    val size = (LocalConfiguration.current.screenWidthDp * 0.25f).dp

    LoadingIndicator(
        modifier = modifier
            .size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale },
        color = Lime,
        polygons = listOf(
            MaterialShapes.SoftBurst,
            MaterialShapes.Flower,
            MaterialShapes.Sunny,
            MaterialShapes.Clover8Leaf,
            MaterialShapes.Puffy,
            MaterialShapes.Oval,
        ),
    )
}
