package com.panwear.watch.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.panwear.watch.data.model.TransferStatus
import com.panwear.watch.data.model.TransferTask
import com.panwear.watch.data.model.TransferType
import com.panwear.watch.ui.components.EmptyState
import com.panwear.watch.ui.components.PanChip
import com.panwear.watch.ui.theme.Coral
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.TextMuted
import com.panwear.watch.ui.viewmodel.TransfersViewModel
import com.panwear.watch.util.formatBytes
import com.panwear.watch.util.formatSpeed

@Composable
fun TransfersScreen(
    onBack: () -> Unit,
    vm: TransfersViewModel = hiltViewModel(),
) {
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val listState = rememberScalingLazyListState()
    ScreenScaffold(scrollState = listState) { padding ->
        Box(Modifier.fillMaxSize()) {
        ScalingLazyColumn(state = listState, contentPadding = backClearPadding(padding), modifier = Modifier.fillMaxWidth()) {
            item { Text("传输队列", style = MaterialTheme.typography.titleLarge, color = Lime, modifier = Modifier.padding(horizontal = 12.dp)) }
            if (tasks.isEmpty()) item { EmptyState("暂无传输任务") }
            else items(tasks.size, key = { tasks[it].id }) { i -> TaskRow(tasks[i], vm) }
        }
        BottomBack(onBack)
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun TaskRow(t: TransferTask, vm: TransfersViewModel) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (t.type == TransferType.DOWNLOAD) "↓" else "↑", color = if (t.type == TransferType.DOWNLOAD) Lime else Coral, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.width(6.dp))
            Text(t.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).basicMarquee(iterations = Int.MAX_VALUE))
        }
        val ratio = if (t.totalBytes > 0) (t.bytesDone.toFloat() / t.totalBytes).coerceIn(0f, 1f) else 0f
        Box(Modifier.fillMaxWidth().height(8.dp).background(TextMuted.copy(alpha = 0.3f), RoundedCornerShape(50))) {
            Box(Modifier.fillMaxWidth(ratio).height(8.dp).background(if (t.status == TransferStatus.FAILED) Coral else Lime, RoundedCornerShape(50)))
        }
        Text("${formatBytes(t.bytesDone)} / ${formatBytes(t.totalBytes)} · ${formatSpeed(t.speedBytesPerSec)}", style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
            when (t.status) {
                TransferStatus.RUNNING, TransferStatus.QUEUED -> {
                    PanChip("暂停") { vm.pause(t.id) }
                    PanChip("取消") { vm.cancel(t.id) }
                }
                TransferStatus.PAUSED -> {
                    PanChip("继续", selected = true) { vm.resume(t.id) }
                    PanChip("取消") { vm.cancel(t.id) }
                }
                TransferStatus.FAILED -> {
                    PanChip("重试", selected = true) { vm.resume(t.id) }
                    PanChip("删除") { vm.remove(t.id) }
                }
                TransferStatus.COMPLETED -> PanChip("删除") { vm.remove(t.id) }
                TransferStatus.CANCELLED -> PanChip("删除") { vm.remove(t.id) }
            }
        }
    }
}
