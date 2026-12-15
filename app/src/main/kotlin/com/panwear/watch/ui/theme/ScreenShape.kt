package com.panwear.watch.ui.theme

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.material3.ScreenScaffold
import com.panwear.watch.ui.components.GlassScrollIndicator
import com.panwear.watch.ui.components.GlassTimeText
import com.panwear.watch.ui.components.PanGlassScaffold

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
 * 当前是否为手表设备（PackageManager.FEATURE_WATCH）。
 * 默认 true 保持既有手表行为；手机等非手表设备为 false，界面层按手机尺寸做适配。
 */
val LocalIsWatch = compositionLocalOf { true }

/**
 * 方屏内容边距：方屏四角无需避让圆弧，左右可以更贴边、上下略收，
 * 从而在同一块方形屏上多显示约 1 行内容。圆屏沿用 Wear 默认 padding。
 */
private val SquarePadding = PaddingValues(horizontal = 10.dp, vertical = 20.dp)

/**
 * 形状感知的 ScreenScaffold 包装：圆屏行为与原版完全一致；
 * 方屏改用更紧凑的 contentPadding，让 ScalingLazyColumn 铺满矩形屏。
 *
 * 顶部时间放回 ScreenScaffold 的 timeText slot，恢复原生滚动显隐；[GlassTimeText]
 * 在液态玻璃开启时把原生底色换成液态玻璃弧带，关闭时保留原生底色。
 */
@Composable
fun PanScreenScaffold(
    scrollState: ScalingLazyListState,
    content: @Composable BoxScope.(PaddingValues) -> Unit,
) {
    val shape = LocalScreenShape.current
    val isWatch = LocalIsWatch.current
    PanGlassScaffold {
        Box(Modifier.fillMaxSize()) {
            ScreenScaffold(
                scrollState = scrollState,
                modifier = Modifier.fillMaxSize(),
                timeText = { if (isWatch) GlassTimeText() },
                scrollIndicator = { if (isWatch) GlassScrollIndicator(scrollState) },
            ) { padding ->
                content(
                    if (isWatch) {
                        if (shape == ScreenShape.SQUARE) SquarePadding else padding
                    } else {
                        phoneContentPadding()
                    }
                )
            }
        }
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
    val isWatch = LocalIsWatch.current
    PanGlassScaffold {
        Box(Modifier.fillMaxSize()) {
            ScreenScaffold(
                scrollState = scrollState,
                modifier = Modifier.fillMaxSize(),
                edgeButton = edgeButton,
                timeText = { if (isWatch) GlassTimeText() },
                scrollIndicator = { if (isWatch) GlassScrollIndicator(scrollState) },
            ) { padding ->
                content(
                    if (isWatch) {
                        if (shape == ScreenShape.SQUARE) SquarePadding else padding
                    } else {
                        phoneContentPadding()
                    }
                )
            }
        }
    }
}

/**
 * 手机内容边距：避开系统状态栏（顶部时间已在状态栏显示，不再画手表时间）
 * 和底部手势导航条，左右保留 16dp 呼吸空间。
 */
@Composable
private fun phoneContentPadding(): PaddingValues {
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return PaddingValues(
        start = 16.dp,
        top = statusTop + 14.dp,
        end = 16.dp,
        bottom = navBottom + 14.dp,
    )
}
