package com.panwear.watch.ui.screens

import com.panwear.watch.R
import com.panwear.watch.ui.i18n.tx

import com.panwear.watch.ui.components.RoundToast
import com.panwear.watch.ui.components.iosPress
import com.panwear.watch.ui.components.RoundToastCard

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.widget.Toast
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import com.panwear.watch.ui.components.JellyButton as Button
import com.panwear.watch.ui.components.GlassAlertDialog
import com.panwear.watch.ui.components.GlassDialogSurface
import com.panwear.watch.ui.components.JellyButton as Button
import androidx.wear.compose.material3.MaterialTheme
import com.panwear.watch.ui.theme.PanScreenScaffold
import androidx.wear.compose.material3.Text
import coil.imageLoader
import coil.request.ImageRequest
import com.panwear.watch.data.model.PanCategory
import com.panwear.watch.data.model.PanItem
import com.panwear.watch.ui.components.DirectoryPickerDialog
import com.panwear.watch.ui.components.ErrorState
import com.panwear.watch.ui.components.LoadingState
import com.panwear.watch.ui.components.OptionsMenu
import com.panwear.watch.ui.components.PanChip
import com.panwear.watch.ui.components.enterItem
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
    onDownloaded: () -> Unit = {},
    vm: BrowseViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val listState = rememberScalingLazyListState()
    var showActions by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var actionTarget by remember { mutableStateOf<PanItem?>(null) }
    var showShare by remember { mutableStateOf(false) }
    // 分享成功后的结果（完整链接，含 ?pwd=）：非空时弹结果弹窗展示链接+提取码。
    var shareResult by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    // 收集操作反馈：创建/删除/重命名/移动/复制/分享的结果。
    // 此前 BrowseScreen 从未收集 messages，所有提示（包括分享链接）都发射到虚空，用户看不到任何结果。
    LaunchedEffect(Unit) {
        vm.messages.collect { msg ->
            if (msg.startsWith(tx("分享成功："))) {
                shareResult = msg.removePrefix(tx("分享成功："))
            } else {
                RoundToast.show(msg)
            }
        }
    }
    // 移动/复制的目标目录选择器：null=未打开，"移动"/"复制"=当前模式。
    var pickerMode by remember { mutableStateOf<String?>(null) }
    val newFolderInput = rememberRemoteInputLauncher(tx("新文件夹名")) { vm.createFolder(it) }
    val renameInput = rememberRemoteInputLauncher(tx("新名称")) { newName ->
        state.items.firstOrNull { it.fsId in state.selection }?.let { vm.rename(it, newName) }
    }

    // 无条件触发首次加载：幂等由 ViewModel 的 loadedPath 守卫负责。
    // 旧写法依赖 state.path != path，而初始 state.path="/" 与从主页进入的 path="/" 相等，
    // 导致首次根本不加载、直接显示「此目录为空」（必须手动点刷新才有内容）。
    LaunchedEffect(path) { vm.open(path) }

    // 缩略图预取：列表数据就绪后，提前把前几项图片的缩略图加载进 Coil 内存/磁盘缓存，
    // 滚动到时秒显、点开预览更快。失败项交给 FileTypeBadge 回退图标，不影响列表。
    LaunchedEffect(state.items) {
        val loader = context.imageLoader
        state.items.take(8)
            .filter { it.category == PanCategory.IMAGE && !it.thumbUrl.isNullOrBlank() }
            .forEach { item ->
                loader.enqueue(ImageRequest.Builder(context).data(item.thumbUrl).build())
            }
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .collect { last ->
                if (last != null && last >= state.items.size - 3 && state.hasMore && !state.isLoading) vm.load(reset = false)
            }
    }

    PanScreenScaffold(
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
                    // 所有 chip 合并到一个 FlowRow：原来拆成三组，组与组之间没有垂直间距，
                    // 圆形表盘换行后相邻两组的按钮（如「刷新」和「新建文件夹」）会贴在一起。统一一个列表，间距一致。
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PanChip(tx("搜索"), iconRes = R.drawable.ic_win11_search, selected = true, onClick = onSearch)
                        PanChip(tx("名称"), iconRes = R.drawable.ic_win11_sortaz, selected = state.sortBy == "name") { vm.setSort("name") }
                        PanChip(tx("时间"), iconRes = R.drawable.ic_win11_sorttime, selected = state.sortBy == "time") { vm.setSort("time") }
                        PanChip(tx("大小"), iconRes = R.drawable.ic_win11_sortsize, selected = state.sortBy == "size") { vm.setSort("size") }
                        PanChip(tx("刷新"), iconRes = R.drawable.ic_win11_refresh, selected = false) { vm.refresh() }
                        if (state.multiSelect) {
                            // 取消/全选已收进「操作」页，这里只留操作入口和新建文件夹，避免顶部拥挤。
                            PanChip(tx("操作"), iconRes = R.drawable.ic_win11_more, selected = true) { showActions = true }
                            PanChip(tx("新建文件夹"), iconRes = R.drawable.ic_win11_newfolder) { newFolderInput() }
                        } else {
                            PanChip(tx("新建文件夹"), iconRes = R.drawable.ic_win11_newfolder) { newFolderInput() }
                            if (state.path != "/") PanChip(tx("上级"), iconRes = R.drawable.ic_win11_up) { parentPath(state.path)?.let(onOpenDir) }
                        }
                    }
                    if (state.multiSelect) {
                        Text(tx("已选 {0} 项", state.selection.size), style = MaterialTheme.typography.labelMedium, color = Lime)
                    }
                    Spacer(Modifier.height(6.dp))
                    PositionIndicator(current = state.start / 100, total = ((state.start + 100) / 100).coerceAtLeast(1))
                }
            }
            if (state.isLoading && state.items.isEmpty()) {
                item { LoadingState() }
            } else if (state.error != null && state.items.isEmpty()) {
                item { ErrorState((state.error?.message ?: tx("出错了")), onRetry = { vm.refresh() }, onLogin = { }) }
            } else if (state.items.isEmpty()) {
                item { com.panwear.watch.ui.components.EmptyState(tx("此目录为空")) }
            } else {
                // 网络失败回退缓存时，明确告知用户这是过期缓存，而非实时文件列表。
                if (state.error != null) {
                    item {
                        Text(
                            tx("实时列表加载失败：{0}\n以下为缓存内容（可能过期）", state.error?.message),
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
                        // 长按选择；已经选中时再长按直接打开操作页（无需再去顶部找「操作」）。
                        onLongClick = {
                            if (it.fsId in state.selection) showActions = true
                            else vm.toggleSelect(it.fsId)
                        },
                        modifier = Modifier.padding(horizontal = 6.dp).enterItem(i % 11),
                    )
                }
            }
        }
    }

    if (showDeleteConfirm) {
        GlassAlertDialog(
            visible = true,
            onDismissRequest = { showDeleteConfirm = false },
            confirmButton = { Button(onClick = { showDeleteConfirm = false; vm.deleteSelected() }) { Text(tx("确认")) } },
            title = { Text(tx("删除到回收站")) },
            text = { Text(tx("确认删除已选 {0} 项？", state.selection.size)) },
        )
    }

    OptionsMenu(
        visible = showActions,
        title = tx("批量操作（已选 {0} 项）", state.selection.size),
        options = listOf(
            tx("全选（{0} 项）", state.items.size) to { vm.selectAll() },
            tx("删除到回收站") to { showDeleteConfirm = true },
            tx("下载") to {
                state.items.filter { it.fsId in state.selection }.forEach { vm.download(it, "") }
                vm.clearSelection()
                onDownloaded()
            },
            tx("分享") to { showShare = true },
            tx("重命名") to { renameInput() },
            tx("移动") to { pickerMode = tx("移动") },
            tx("复制") to { pickerMode = tx("复制") },
            tx("取消选择") to { vm.clearSelection() },
        ),
        onDismiss = { showActions = false },
    )

    if (showShare) {
        ShareDialog(
            onDismiss = { showShare = false },
            onCreate = { pwd, days ->
                vm.share(state.items.filter { it.fsId in state.selection }.map { it.fsId }, pwd, days)
                vm.clearSelection()
                showShare = false
            },
        )
    }

    pickerMode?.let { mode ->
        DirectoryPickerDialog(
            startPath = state.path,
            mode = mode,
            onDismiss = { pickerMode = null },
            onPick = { dest ->
                if (mode == "移动") vm.moveSelected(dest) else vm.copySelected(dest)
                pickerMode = null
            },
        )
    }

    shareResult?.let { link -> ShareResultDialog(link = link, onDismiss = { shareResult = null }) }
}

/** 分享结果弹窗：链接、提取码各占一个按钮，按按钮即复制对应内容（表盘上没有输入框，复制即用）。 */
@Composable
private fun ShareResultDialog(link: String, onDismiss: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    // full 形如 https://pan.baidu.com/s/1abc?pwd=x7km
    val pwd = link.substringAfter("pwd=", "").take(4).ifBlank { null }
    RoundToastCard(onDismiss = onDismiss) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item { Text(tx("分享成功"), style = MaterialTheme.typography.titleMedium, color = Lime) }
            item {
                // 按钮文案即链接本体，按下复制完整链接（含 ?pwd=）
                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(link))
                        RoundToast.show(tx("已复制链接"))
                    },
                    modifier = Modifier.fillMaxWidth().iosPress(),
                ) {
                    Text(
                        link,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.basicMarquee(),
                    )
                }
            }
            if (pwd != null) {
                item {
                    // 按下只复制 4 位提取码
                    Button(
                        onClick = {
                            clipboard.setText(AnnotatedString(pwd))
                            RoundToast.show(tx("已复制提取码 {0}", pwd))
                        },
                        modifier = Modifier.fillMaxWidth().iosPress(),
                    ) { Text(tx("提取码 {0}", pwd), style = MaterialTheme.typography.titleSmall) }
                }
            }
            item {
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().iosPress()) { Text(tx("关闭")) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShareDialog(onDismiss: () -> Unit, onCreate: (String?, Int) -> Unit) {
    var period by remember { mutableStateOf(7) }
    var withPwd by remember { mutableStateOf(false) }
    val pwdInput = rememberRemoteInputLauncher(tx("4位提取码")) { pwd -> onCreate(pwd, period) }
    androidx.wear.compose.material3.Dialog(visible = true, onDismissRequest = onDismiss) {
        GlassDialogSurface {
            // 圆形表盘上普通 Column 不可滚动，标题和底部「创建分享」按钮会被屏幕上下边缘裁掉、点不到。
            // 改用 ScalingLazyColumn 支持滚轮；上下留 contentPadding，让首尾项能滚到表盘中央完整显示。
            ScalingLazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item { Text(tx("创建分享"), style = MaterialTheme.typography.titleMedium) }
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        PanChip(tx("1天"), iconRes = R.drawable.ic_win11_recent, selected = period == 1) { period = 1 }
                        PanChip(tx("7天"), iconRes = R.drawable.ic_win11_recent, selected = period == 7) { period = 7 }
                        PanChip(tx("30天"), iconRes = R.drawable.ic_win11_recent, selected = period == 30) { period = 30 }
                        PanChip(tx("永久"), iconRes = R.drawable.ic_win11_check, selected = period == 0) { period = 0 }
                    }
                }
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        PanChip(tx("公开"), iconRes = R.drawable.ic_win11_globe, selected = !withPwd) { withPwd = false }
                        PanChip(tx("加密"), iconRes = R.drawable.ic_win11_lock, selected = withPwd) { withPwd = true }
                    }
                }
                item {
                    Button(onClick = { if (withPwd) pwdInput() else onCreate(null, period) }, modifier = Modifier.fillMaxWidth().iosPress()) {
                        Text(if (withPwd) tx("设置提取码并创建") else tx("创建分享"))
                    }
                }
            }
        }
    }
}
