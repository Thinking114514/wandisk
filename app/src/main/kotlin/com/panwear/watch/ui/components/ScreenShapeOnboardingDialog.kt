package com.panwear.watch.ui.components

import androidx.compose.foundation.layout.PaddingValues
import com.panwear.watch.ui.i18n.tx
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import com.panwear.watch.ui.components.JellyButton as Button
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.Dialog
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.ScreenShape

/**
 * 首次启动的屏幕形状确认 Dialog。
 * 自动检测出一个结果并默认选中，用户可手动纠正（以防检测错误）。
 * 确认后写入设置（用户选自动测出的结果则存 auto，手动纠正则存具体形状）。
 */
@Composable
fun ScreenShapeOnboardingDialog(
    detected: ScreenShape,
    onConfirm: (mode: String) -> Unit,
) {
    var selected by remember { mutableStateOf(detected) }
    Dialog(visible = true, onDismissRequest = { /* 必须选一次，不允许点外部关闭 */ }) {
        GlassDialogSurface {
            ScalingLazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item {
                    Text(tx("选择屏幕形状"), style = MaterialTheme.typography.titleMedium, color = Lime)
                }
                item {
                    Text(
                        tx("自动检测：{0}\n如不正确请手动选择，之后可在设置里修改", tx(detected.label)),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                item {
                    val shape = androidx.wear.compose.material3.CardDefaults.shape
                    val glass = rememberControlGlass(shape, solid = MaterialTheme.colorScheme.surfaceContainer)
                    Card(
                        onClick = { selected = ScreenShape.ROUND },
                        modifier = Modifier.fillMaxWidth().iosPress(pressedScale = 0.96f).then(glass),
                        shape = shape,
                        colors = androidx.wear.compose.material3.CardDefaults.cardColors(containerColor = Color.Transparent),
                    ) {
                        Text(
                            tx("圆形表盘{0}", if (detected == ScreenShape.ROUND) tx("（检测）") else ""),
                            color = if (selected == ScreenShape.ROUND) Lime else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                item {
                    val shape = androidx.wear.compose.material3.CardDefaults.shape
                    val glass = rememberControlGlass(shape, solid = MaterialTheme.colorScheme.surfaceContainer)
                    Card(
                        onClick = { selected = ScreenShape.SQUARE },
                        modifier = Modifier.fillMaxWidth().iosPress(pressedScale = 0.96f).then(glass),
                        shape = shape,
                        colors = androidx.wear.compose.material3.CardDefaults.cardColors(containerColor = Color.Transparent),
                    ) {
                        Text(
                            tx("方形表盘{0}", if (detected == ScreenShape.SQUARE) tx("（检测）") else ""),
                            color = if (selected == ScreenShape.SQUARE) Lime else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                item {
                    Button(
                        onClick = {
                            onConfirm(if (selected == detected) "auto" else selected.modeValue)
                        },
                        modifier = Modifier.fillMaxWidth().iosPress(),
                    ) {
                        Text(tx("确定"))
                    }
                }
            }
        }
    }
}
