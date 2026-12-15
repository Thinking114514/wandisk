package com.panwear.watch.ui.screens

import androidx.compose.foundation.Canvas
import com.panwear.watch.ui.i18n.tx
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import com.panwear.watch.ui.theme.PanScreenScaffold
import androidx.wear.compose.material3.Text
import com.panwear.watch.ui.components.LoadingState
import com.panwear.watch.ui.theme.Coral
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.TextMuted
import com.panwear.watch.ui.viewmodel.HomeViewModel
import com.panwear.watch.util.formatBytes
import com.panwear.watch.ui.components.Win11ErrorIcon
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width

@Composable
fun CapacityScreen(
    onBack: () -> Unit,
    vm: HomeViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val listState = rememberScalingLazyListState()
    PanScreenScaffold(scrollState = listState, edgeButton = { EdgeBack(onBack) }) { padding ->
        ScalingLazyColumn(state = listState, contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            item {
                val q = state.quota
                when {
                    state.isLoading || q == null -> LoadingState(tx("读取容量…"))
                    else -> Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        CapacityRing(q.usedRatio, Modifier.size(140.dp))
                        Spacer(Modifier.height(12.dp))
                        Text(tx("已用 {0}", formatBytes(q.used)), style = MaterialTheme.typography.titleMedium)
                        Text(tx("总量 {0}", formatBytes(q.total)), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        Text(tx("剩余 {0}", formatBytes(q.free)), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        if (q.usedRatio > 0.9f) {
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Win11ErrorIcon(Modifier.size(16.dp), tint = Coral)
                                Spacer(Modifier.width(4.dp))
                                Text(tx("容量即将耗尽，请清理或续费扩容"), style = MaterialTheme.typography.labelMedium, color = Coral)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CapacityRing(ratio: Float, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
            drawArc(TextMuted.copy(alpha = 0.3f), 0f, 360f, useCenter = false, style = stroke)
            drawArc(if (ratio > 0.9f) Coral else Lime, -90f, 360f * ratio.coerceIn(0f, 1f), useCenter = false, style = stroke)
        }
        Text("${(ratio * 100).toInt()}%", style = MaterialTheme.typography.displaySmall, color = Lime)
    }
}
