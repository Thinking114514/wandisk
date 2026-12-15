package com.panwear.watch.ui.screens

import com.panwear.watch.R
import com.panwear.watch.ui.i18n.tx

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import com.panwear.watch.ui.theme.PanScreenScaffold
import androidx.wear.compose.material3.Text
import com.panwear.watch.data.model.PanItem
import com.panwear.watch.ui.components.EmptyState
import com.panwear.watch.ui.components.ErrorState
import com.panwear.watch.ui.components.LoadingState
import com.panwear.watch.ui.components.PanChip
import com.panwear.watch.ui.components.PanListItem
import com.panwear.watch.ui.components.rememberRemoteInputLauncher
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.viewmodel.SearchViewModel

@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpenItem: (PanItem) -> Unit,
    vm: SearchViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val listState = rememberScalingLazyListState()
    val input = rememberRemoteInputLauncher(tx("搜索文件名")) { vm.search(it) }

    LaunchedEffect(Unit) { vm.consumePending() }

    PanScreenScaffold(scrollState = listState, edgeButton = { EdgeBack(onBack) }) { padding ->
        ScalingLazyColumn(state = listState, contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text(tx("搜索"), style = MaterialTheme.typography.titleLarge, color = Lime)
                    if (state.query.isNotBlank()) Text("“${state.query}”", style = MaterialTheme.typography.bodySmall, color = androidx.compose.ui.graphics.Color(0xFFA8A8A0), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                        PanChip(tx("键盘输入"), iconRes = R.drawable.ic_win11_keyboard) { input() }
                        PanChip(tx("语音输入"), iconRes = R.drawable.ic_win11_mic, selected = true) { input() }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            when {
                state.isLoading -> item { LoadingState(tx("搜索中…")) }
                state.error != null -> item { ErrorState((state.error?.message ?: tx("出错了")), onRetry = { vm.search(state.query) }) }
                state.items.isEmpty() && state.query.isNotBlank() -> item { EmptyState(tx("没有找到匹配项")) }
                else -> items(state.items.size, key = { state.items[it].fsId }) { i ->
                    val it = state.items[i]
                    PanListItem(item = it, onClick = { onOpenItem(it) }, modifier = Modifier.padding(horizontal = 6.dp))
                }
            }
        }
    }
}
