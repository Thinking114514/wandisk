package com.panwear.watch.ui.screens

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.panwear.watch.data.model.PanItem
import com.panwear.watch.ui.components.ErrorState
import com.panwear.watch.ui.components.LoadingState
import com.panwear.watch.ui.components.OptionsMenu
import com.panwear.watch.ui.components.PanChip
import com.panwear.watch.ui.components.PanListItem
import com.panwear.watch.ui.components.PositionIndicator
import com.panwear.watch.ui.components.rememberRemoteInputLauncher
import com.panwear.watch.ui.theme.Coral
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.TextMuted
import com.panwear.watch.ui.viewmodel.BrowseViewModel
import com.panwear.watch.util.breadcrumb
import com.panwear.watch.util.isPreviewableImage
import com.panwear.watch.util.isPreviewableText
import com.panwear.watch.util.parentPath

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrowseScreen(
    path: String,
    onBack: () -> Unit,
    onOpenDir: (String) -> Unit,
    onPreview: (PanItem) -> Unit,
    onSearch: () -> Unit = {},
    vm: BrowseViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val listState = rememberScalingLazyListState()
    var showActions by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var actionTarget by remember { mutableStateOf<PanItem?>(null) }
    var showShare by remember { mutableStateOf(false) }
    val newFolderInput = rememberRemoteInputLauncher("新文件夹名") { vm.createFolder(it) }
    val renameInput = rememberRemoteInputLauncher("新名称") { newName ->
        state.items.firstOrNull { it.fsId in state.selection }?.let { vm.rename(it, newName) }
    }
    val destInput = rememberRemoteInputLauncher("移动目标路径") { dest ->
        if (state.selection.isNotEmpty()) vm.moveSelected(dest)
    }
    val copyInput = rememberRemoteInputLauncher("复制目标路径") { dest ->
        if (state.selection.isNotEmpty()) vm.copySelected(dest)
    }

    // 无条件触发首次加载：幂等由 ViewModel 的 loadedPath 守卫负责。
    // 旧写法依赖 state.path != path，而初始 state.path="/" 与从主页进入的 path="/" 相等，
    // 导致首次根本不加载、直接显示「此目录为空」（必须手动点刷新才有内容）。
    LaunchedEffect(path) { vm.open(path) }

    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .collect { last ->
                if (last != null && last >= state.items.size - 3 && state.hasMore && !state.isLoading) vm.load(reset = false)
            }
    }

    ScreenScaffold(
        scrollState = listState,
        edgeButton = { EdgeBack(onBack) },
    ) { padding ->
        ScalingLazyColumn(state = listState, contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text(
                        breadcrumb(state.path),
                        style = MaterialTheme.typography.titleMedium,
                        color = Lime,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        // 路径过长时跑马灯滚动显示完整内容。
                        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                    )
                    // FlowRow：一行放不下自动换行，修复圆形表盘上药丸互相重叠/越界的问题。
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        PanChip("搜索", selected = true, onClick = onSearch)
                        PanChip("名称", selected = state.sortBy == "name") { vm.setSort("name") }
                        PanChip("时间", selected = state.sortBy == "time") { vm.setSort("time") }
                        PanChip("大小", selected = state.sortBy == "size") { vm.setSort("size") }
                        PanChip("刷新", selected = false, onClick = { vm.refresh() })
                    }
                    if (state.multiSelect) {
                        Text("已选 ${state.selection.size} 项", style = MaterialTheme.typography.labelMedium, color = Lime)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            PanChip("操作", selected = true) { showActions = true }
                            PanChip("新建文件夹") { newFolderInput() }
                            PanChip("取消") { vm.clearSelection() }
                        }
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            PanChip("新建文件夹") { newFolderInput() }
                            if (state.path != "/") PanChip("上级") { parentPath(state.path)?.let(onOpenDir) }
                        }
                    }
                    PositionIndicator(current = state.start / 100, total = ((state.start + 100) / 100).coerceAtLeast(1))
                }
            }
            if (state.isLoading && state.items.isEmpty()) {
                item { LoadingState() }
            } else if (state.error != null && state.items.isEmpty()) {
                item { ErrorState((state.error?.message ?: "出错了"), onRetry = { vm.refresh() }, onLogin = { }) }
            } else if (state.items.isEmpty()) {
                item { com.panwear.watch.ui.components.EmptyState("此目录为空") }
            } else {
                // 网络失败回退缓存时，明确告知用户这是过期缓存，而非实时文件列表。
                if (state.error != null) {
                    item {
                        Text(
                            "实时列表加载失败：${state.error?.message}\n以下为缓存内容（可能过期）",
                            style = MaterialTheme.typography.labelSmall,
                            color = Coral,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        )
                    }
                }
                // key 用 fsId：滑动/翻页时只重组变化的行，避免整页无效重组（列表卡顿主因之一）。
                items(state.items.size, key = { state.items[it].fsId }) { i ->
                    val it = state.items[i]
                    PanListItem(
                        item = it,
                        selected = it.fsId in state.selection,
                        onClick = {
                            if (state.multiSelect) vm.toggleSelect(it.fsId)
                            else if (it.isDir) { vm.enter(it); onOpenDir(it.path) }
                            else { vm.enter(it); onPreview(it) }
                        },
                        onLongClick = { vm.toggleSelect(it.fsId) },
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            visible = true,
            onDismissRequest = { showDeleteConfirm = false },
            confirmButton = { Button(onClick = { showDeleteConfirm = false; vm.deleteSelected() }) { Text("确认") } },
            title = { Text("删除到回收站") },
            text = { Text("确认删除已选 ${state.selection.size} 项？") },
        )
    }

    OptionsMenu(
        visible = showActions,
        title = "批量操作",
        options = listOf(
            "删除到回收站" to { showDeleteConfirm = true },
            "下载" to { state.items.filter { it.fsId in state.selection }.forEach { vm.download(it, "") }; vm.clearSelection() },
            "分享" to { showShare = true },
            "重命名" to { renameInput() },
            "移动" to { destInput() },
            "复制" to { copyInput() },
            "取消" to { vm.clearSelection() },
        ),
        onDismiss = { showActions = false },
    )

    if (showShare) {
        ShareDialog(
            onDismiss = { showShare = false },
            onCreate = { pwd, days ->
                vm.share(state.items.filter { it.fsId in state.selection }.map { it.path }, pwd, days)
                vm.clearSelection()
                showShare = false
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShareDialog(onDismiss: () -> Unit, onCreate: (String?, Int) -> Unit) {
    var period by remember { mutableStateOf(7) }
    var withPwd by remember { mutableStateOf(false) }
    val pwdInput = rememberRemoteInputLauncher("4位提取码") { pwd -> onCreate(pwd, period) }
    androidx.wear.compose.material3.Dialog(visible = true, onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text("创建分享", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PanChip("1天", selected = period == 1) { period = 1 }
                PanChip("7天", selected = period == 7) { period = 7 }
                PanChip("30天", selected = period == 30) { period = 30 }
                PanChip("永久", selected = period == 0) { period = 0 }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PanChip("公开", selected = !withPwd) { withPwd = false }
                PanChip("加密", selected = withPwd) { withPwd = true }
            }
            Button(onClick = { if (withPwd) pwdInput() else onCreate(null, period) }, modifier = Modifier.fillMaxWidth()) { Text(if (withPwd) "设置提取码并创建" else "创建分享") }
        }
    }
}
