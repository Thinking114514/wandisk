package com.panwear.watch.ui.screens

import androidx.compose.foundation.layout.Arrangement
import com.panwear.watch.ui.i18n.tx
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.panwear.watch.ui.components.PanChip
import com.panwear.watch.ui.components.PanGlassBackground
import com.panwear.watch.ui.components.SliderRow
import com.panwear.watch.ui.components.formatSliderValue
import com.panwear.watch.ui.theme.Coral
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.PanScreenScaffold
import com.panwear.watch.ui.theme.TextMuted
import com.panwear.watch.ui.viewmodel.BackgroundViewModel
import kotlin.math.roundToInt

/**
 * 背景调节页：位置 / 大小 / 旋转 / 亮度 / 模糊。
 *
 * 拖动时只改本地状态驱动上方预览，松手才写 DataStore——否则每帧一次磁盘写入会直接卡住。
 */
@Composable
fun BackgroundEditorScreen(
    onBack: () -> Unit,
    onPickImage: () -> Unit,
    vm: BackgroundViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val listState = rememberScalingLazyListState()

    // 本地值：拖动中即时预览，松手才提交。
    var scale by remember { mutableFloatStateOf(state.scale) }
    var offsetX by remember { mutableFloatStateOf(state.offsetX) }
    var offsetY by remember { mutableFloatStateOf(state.offsetY) }
    var rotation by remember { mutableFloatStateOf(state.rotation) }
    var brightness by remember { mutableFloatStateOf(state.brightness) }
    var blur by remember { mutableFloatStateOf(state.blur) }

    // 外部值变化（换图、重置、清空）时同步到本地滑块。
    LaunchedEffect(state) {
        scale = state.scale
        offsetX = state.offsetX
        offsetY = state.offsetY
        rotation = state.rotation
        brightness = state.brightness
        blur = state.blur
    }

    PanScreenScaffold(
        scrollState = listState,
        edgeButton = { EdgeBack(onBack) },
    ) { padding ->
        ScalingLazyColumn(
            state = listState,
            contentPadding = padding,
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(tx("背景"), style = MaterialTheme.typography.titleSmall, color = Lime)
                    Spacer(Modifier.height(6.dp))
                    // 圆形预览窗，和表盘形状一致；参数改动实时反映。
                    Box(
                        Modifier
                            .size(112.dp)
                            .clip(CircleShape),
                    ) {
                        PanGlassBackground(
                            imagePath = state.path,
                            scale = scale,
                            offsetX = offsetX,
                            offsetY = offsetY,
                            rotation = rotation,
                            brightness = brightness,
                            blurRadius = blur,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (state.path.isBlank()) tx("还没有选图，点下面「选择图片」") else tx("拖动滑块调整，松手立即生效"),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.path.isBlank()) Coral else TextMuted,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            item {
                SliderRow(
                    label = tx("大小"),
                    value = scale,
                    range = 0.5f..3f,
                    display = formatSliderValue(scale, "×"),
                    onValueChange = { scale = it },
                    onValueChangeFinished = { vm.setScale(it) },
                )
            }
            item {
                SliderRow(
                    label = tx("水平位置"),
                    value = offsetX,
                    range = -0.6f..0.6f,
                    display = "${(offsetX * 100).roundToInt()}%",
                    onValueChange = { offsetX = it },
                    onValueChangeFinished = { vm.setOffset(it, offsetY) },
                )
            }
            item {
                SliderRow(
                    label = tx("垂直位置"),
                    value = offsetY,
                    range = -0.6f..0.6f,
                    display = "${(offsetY * 100).roundToInt()}%",
                    onValueChange = { offsetY = it },
                    onValueChangeFinished = { vm.setOffset(offsetX, it) },
                )
            }
            item {
                SliderRow(
                    label = tx("旋转"),
                    value = rotation,
                    range = 0f..360f,
                    display = "${rotation.roundToInt()}°",
                    onValueChange = { rotation = it },
                    onValueChangeFinished = { vm.setRotation(it) },
                )
            }
            item {
                SliderRow(
                    label = tx("亮度"),
                    value = brightness,
                    range = 0.3f..1.8f,
                    display = formatSliderValue(brightness, "×"),
                    onValueChange = { brightness = it },
                    onValueChangeFinished = { vm.setBrightness(it) },
                )
            }
            item {
                SliderRow(
                    label = tx("模糊"),
                    value = blur,
                    range = 0f..30f,
                    display = formatSliderValue(blur, "dp"),
                    onValueChange = { blur = it },
                    onValueChangeFinished = { vm.setBlur(it) },
                )
            }

            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PanChip(
                        tx("重置"),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            scale = 1f; offsetX = 0f; offsetY = 0f
                            rotation = 0f; brightness = 1f; blur = 0f
                            vm.reset()
                        },
                    )
                    PanChip(
                        tx("换图"),
                        modifier = Modifier.weight(1f),
                        onClick = onPickImage,
                    )
                }
            }
            item {
                PanChip(
                    tx("移除背景"),
                    iconRes = com.panwear.watch.R.drawable.ic_win11_delete,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    onClick = {
                        vm.clear()
                        onBack()
                    },
                )
            }
            item {
                Text(
                    tx("背景图会参与液态玻璃的折射：把图片调亮或调糊，玻璃上看到的折射也跟着变。"),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                )
            }
        }
    }
}
