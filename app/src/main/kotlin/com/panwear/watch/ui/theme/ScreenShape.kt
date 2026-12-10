package com.panwear.watch.ui.theme

import android.content.Context
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.material3.ScreenScaffold

/** 屏幕形状：圆屏 / 方屏。 */
enum class ScreenShape(val label: String, val modeValue: String) {
    ROUND("圆形表盘", "round"),
    SQUARE("方形表盘", "square"),
}

/**
 * 自动检测屏幕形状：系统 Configuration.isScreenRound 是官方判定（minSdk 30 覆盖）。
 * 部分设备/模拟器上报不准，因此设置里允许手动覆盖（见 resolveScreenShape）。
 */
fun detectScreenShape(context: Context): ScreenShape =
    if (context.resources.configuration.isScreenRound) ScreenShape.ROUND else ScreenShape.SQUARE

/** 根据保存的模式计算实际生效形状：auto 用检测值，round/square 为手动覆盖。 */
fun resolveScreenShape(mode: String, detected: ScreenShape): ScreenShape = when (mode) {
    "round" -> ScreenShape.ROUND
    "square" -> ScreenShape.SQUARE
    else -> detected
}

/** 全局屏幕形状：由 MainActivity 依据设置 + 检测结果提供，所有屏幕共享。 */
val LocalScreenShape = compositionLocalOf { ScreenShape.ROUND }

/**
 * 方屏内容边距：方屏四角无需避让圆弧，左右可以更贴边、上下略收，
 * 从而在同一块方形屏上多显示约 1 行内容。圆屏沿用 Wear 默认 padding。
 */
private val SquarePadding = PaddingValues(horizontal = 10.dp, vertical = 20.dp)

/**
 * 形状感知的 ScreenScaffold 包装：圆屏行为与原版完全一致；
 * 方屏改用更紧凑的 contentPadding，让 ScalingLazyColumn 铺满矩形屏。
 */
@Composable
fun PanScreenScaffold(
    scrollState: ScalingLazyListState,
    content: @Composable BoxScope.(PaddingValues) -> Unit,
) {
    val shape = LocalScreenShape.current
    ScreenScaffold(scrollState = scrollState) { padding ->
        content(if (shape == ScreenShape.SQUARE) SquarePadding else padding)
    }
}

/** 带底部 EdgeButton 的重载（返回键等）。 */
@Composable
fun PanScreenScaffold(
    scrollState: ScalingLazyListState,
    edgeButton: @Composable BoxScope.() -> Unit,
    content: @Composable BoxScope.(PaddingValues) -> Unit,
) {
    val shape = LocalScreenShape.current
    ScreenScaffold(scrollState = scrollState, edgeButton = edgeButton) { padding ->
        content(if (shape == ScreenShape.SQUARE) SquarePadding else padding)
    }
}
