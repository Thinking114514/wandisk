package com.panwear.watch.ui.screens

import com.panwear.watch.R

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
import androidx.wear.compose.material3.MaterialTheme
import com.panwear.watch.ui.theme.PanScreenScaffold
import androidx.wear.compose.material3.Text
import com.panwear.watch.data.model.FavoriteRecord
import com.panwear.watch.data.model.PanItem
import com.panwear.watch.data.model.RecentRecord
import com.panwear.watch.ui.components.EmptyState
import com.panwear.watch.ui.components.PanChip
import com.panwear.watch.ui.components.PanListItem
import com.panwear.watch.ui.components.SwipeToDismissItem
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.viewmodel.LibraryViewModel
import kotlinx.coroutines.delay

@Composable
fun FavoritesScreen(onBack: () -> Unit, onOpen: (PanItem) -> Unit, vm: LibraryViewModel = hiltViewModel()) {
    val list by vm.favorites.collectAsStateWithLifecycle()
    val listState = rememberScalingLazyListState()
    PanScreenScaffold(scrollState = listState, edgeButton = { EdgeBack(onBack) }) { padding ->
        ScalingLazyColumn(state = listState, contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            item { Text("收藏", style = MaterialTheme.typography.titleLarge, color = Lime, modifier = Modifier.padding(horizontal = 12.dp)) }
            if (list.isEmpty()) item { EmptyState("还没有收藏") }
            else items(list.size, key = { list[it].fsId }) { i ->
                val r = list[i]
                val item = r.toPanItem()
                SwipeToDismissItem(onDismissed = { vm.removeFavorite(r.fsId) }) {
                    PanListItem(item = item, onClick = { onOpen(item) }, modifier = Modifier.padding(horizontal = 6.dp))
                }
            }
        }
    }
}

@Composable
fun RecentsScreen(onBack: () -> Unit, onOpen: (PanItem) -> Unit, vm: LibraryViewModel = hiltViewModel()) {
    val list by vm.recents.collectAsStateWithLifecycle()
    var undo by remember { mutableStateOf<RecentRecord?>(null) }
    val listState = rememberScalingLazyListState()
    PanScreenScaffold(scrollState = listState, edgeButton = { EdgeBack(onBack) }) { padding ->
        ScalingLazyColumn(state = listState, contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            item { Text("最近访问", style = MaterialTheme.typography.titleLarge, color = Lime, modifier = Modifier.padding(horizontal = 12.dp)) }
            item { PanChip("清空记录", iconRes = R.drawable.ic_win11_delete, onClick = { vm.clearRecents() }, modifier = Modifier.padding(horizontal = 12.dp)) }
            if (undo != null) {
                item {
                    PanChip(
                        "撤销删除",
                        iconRes = R.drawable.ic_win11_restore,
                        selected = true,
                        onClick = { vm.restoreRecent(undo!!.toPanItem()); undo = null },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }
            if (list.isEmpty()) item { EmptyState("还没有打开记录") }
            else items(list.size, key = { list[it].fsId }) { i ->
                val r = list[i]
                val item = r.toPanItem()
                SwipeToDismissItem(onDismissed = { vm.removeRecent(r.fsId); undo = r }) {
                    PanListItem(item = item, onClick = { onOpen(item) }, modifier = Modifier.padding(horizontal = 6.dp))
                }
            }
        }
    }
    LaunchedEffect(undo) {
        val u = undo ?: return@LaunchedEffect
        delay(4000)
        undo = null
    }
}

private fun FavoriteRecord.toPanItem() = PanItem(fsId, name, path, isDir, size, 0, category, thumbUrl)
private fun RecentRecord.toPanItem() = PanItem(fsId, name, path, isDir, size, 0, category, thumbUrl)
