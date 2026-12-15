package com.panwear.watch.ui.screens

import com.panwear.watch.R
import com.panwear.watch.ui.i18n.tx

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import com.panwear.watch.ui.components.GlassAlertDialog
import com.panwear.watch.ui.components.JellyButton as Button
import androidx.wear.compose.material3.MaterialTheme
import com.panwear.watch.ui.theme.PanScreenScaffold
import androidx.wear.compose.material3.Text
import com.panwear.watch.ui.components.EmptyState
import com.panwear.watch.ui.components.iosPress
import com.panwear.watch.ui.components.LoadingState
import com.panwear.watch.ui.components.PanChip
import com.panwear.watch.ui.components.PanListItem
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.viewmodel.TrashViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrashScreen(
    onBack: () -> Unit,
    vm: TrashViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val listState = rememberScalingLazyListState()
    var confirmPurge by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.load() }

    PanScreenScaffold(scrollState = listState, edgeButton = { EdgeBack(onBack) }) { padding ->
        ScalingLazyColumn(state = listState, contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text(tx("回收站"), style = MaterialTheme.typography.titleLarge, color = Lime, modifier = Modifier.weight(1f))
                    PanChip(tx("刷新"), iconRes = R.drawable.ic_win11_refresh) { vm.load() }
                }
            }
            if (state.selection.isNotEmpty()) {
                item {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        PanChip(tx("恢复已选"), iconRes = R.drawable.ic_win11_check, selected = true) { vm.restoreSelected() }
                        PanChip(tx("彻底删除"), iconRes = R.drawable.ic_win11_delete) { confirmPurge = true }
                        PanChip(tx("取消"), iconRes = R.drawable.ic_win11_close) { state.selection.forEach { vm.toggleSelect(it) } }
                    }
                }
            }
            when {
                state.isLoading && state.items.isEmpty() -> item { LoadingState() }
                state.items.isEmpty() -> item { EmptyState(tx("回收站为空")) }
                else -> items(state.items.size, key = { state.items[it].fsId }) { i ->
                    val it = state.items[i]
                    PanListItem(item = it, selected = it.fsId in state.selection, onClick = { vm.toggleSelect(it.fsId) }, onLongClick = { vm.toggleSelect(it.fsId) }, modifier = Modifier.padding(horizontal = 6.dp))
                }
            }
        }
    }

    if (confirmPurge) {
        GlassAlertDialog(
            visible = true,
            onDismissRequest = { confirmPurge = false },
            confirmButton = { Button(onClick = { confirmPurge = false; vm.purgeSelected() }, modifier = Modifier.iosPress()) { Text(tx("彻底删除")) } },
            title = { Text(tx("不可恢复")) },
            text = { Text(tx("确认彻底删除 {0} 项？", state.selection.size)) },
        )
    }
}
