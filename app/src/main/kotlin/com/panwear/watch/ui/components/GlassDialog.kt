package com.panwear.watch.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.material3.Dialog
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.panwear.watch.ui.theme.LocalIsWatch

/**
 * 弹层（Dialog / AlertDialog / OptionsMenu）的统一背景容器。
 *
 * 背景：先铺一层自定义背景图（与页面一致，复用 [PanBackgroundCanvas] + [LocalBgSpec]），
 * 始终显示，与液态玻璃开关无关——「适配自定义背景」和「适配液态玻璃」是两件事。
 *
 * 玻璃：把这张背景录成一层局部 [com.kyant.backdrop.backdrops.LayerBackdrop]，再通过
 * [LocalLiquidBackdrop] 下发给弹层内容。这样弹层内的菜单项/按钮调用 [rememberGlassSurface]
 * 时就能像普通页面一样折射到背景图；关闭液态玻璃时 [LocalGlassAmount] 为 0，
 * [rememberGlassSurface] 自动退回实心底，无需在这里分支。
 *
 * 为什么不用页面已有的 backdrop：Wear 的 Dialog 是独立 window 的 subcomposition，
 * 拿不到页面的时间层；而且弹层浮在页面之上，折射「弹层自己的背景图」视觉上更自洽。
 *
 * 注意：Dialog 的 content 外层自带一个 matchParentSize + colorScheme.background 的不透明黑底，
 * 本容器铺在它之上，fillMaxSize 完全盖住即可。
 */
@Composable
fun GlassDialogSurface(
    content: @Composable () -> Unit,
) {
    val spec = LocalBgSpec.current
    val bitmap = rememberBgImage(spec.path)
    val dialogBackdrop = rememberLayerBackdrop()

    // ① 屏幕上真正可见的一份背景图（盖住 Dialog 自带的黑底）。
    PanBackgroundCanvas(spec, bitmap, Modifier.fillMaxSize())
    // ② 供弹层内玻璃卡片采样的一份：录进 dialogBackdrop，自身也会画到屏幕上（与①重合）。
    PanBackgroundCanvas(spec, bitmap, Modifier.fillMaxSize().layerBackdrop(dialogBackdrop))

    CompositionLocalProvider(LocalLiquidBackdrop provides dialogBackdrop) {
        if (LocalIsWatch.current) {
            Box(Modifier.fillMaxSize()) {
                content()
            }
        } else {
            // 手机：背景仍铺满整屏，弹层内容限宽 360dp 居中，避免菜单/弹窗横跨整块手机屏。
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = 360.dp).fillMaxHeight()) {
                    content()
                }
            }
        }
    }
}

/**
 * 带自定义背景 + 液态玻璃的确认弹窗，替代 Wear 原生 [androidx.wear.compose.material3.AlertDialog]。
 *
 * 参数与原生 AlertDialog 对齐（title/text/confirmButton/dismissButton），调用方几乎零改动。
 * 用 [Dialog] + [GlassDialogSurface] 撑起整屏背景图，内容用 ScalingLazyColumn 承载——
 * 长文本（免责声明）也能滚动，且不受原生「text 插槽无限高」的限制。
 * 按钮 lambda 里通常是 JellyButton，它自带玻璃、在 LocalLiquidBackdrop 下自动生效。
 */
@Composable
fun GlassAlertDialog(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
) {
    if (!visible) return
    Dialog(visible = visible, onDismissRequest = onDismissRequest) {
        GlassDialogSurface {
            ScalingLazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                // 顶对齐：弹窗内容（标题+长文本+按钮）常超过 227dp 表盘高度，
                // 默认的「首项居中」会把标题推到屏幕上沿之外，改为从顶部开始、向下滚动看按钮。
                autoCentering = null,
            ) {
                item { title() }
                item { text() }
                item {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { confirmButton() }
                }
                if (dismissButton != null) {
                    item {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { dismissButton() }
                    }
                }
            }
        }
    }
}
