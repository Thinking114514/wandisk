package com.panwear.watch.ui.screens

import com.panwear.watch.R
import com.panwear.watch.ui.i18n.tx

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import com.panwear.watch.ui.components.GlassAlertDialog
import com.panwear.watch.ui.components.JellyButton as Button
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.MaterialTheme
import com.panwear.watch.ui.theme.PanScreenScaffold
import androidx.wear.compose.material3.Text
import com.panwear.watch.ui.components.EmptyState
import com.panwear.watch.ui.components.iosPress
import com.panwear.watch.ui.components.LoadingState
import com.panwear.watch.ui.components.OptionsMenu
import com.panwear.watch.ui.components.PanChip
import com.panwear.watch.ui.theme.Coral
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.Sky
import com.panwear.watch.ui.theme.TextMuted
import com.panwear.watch.ui.viewmodel.FileManagerViewModel
import com.panwear.watch.ui.viewmodel.FsEntry
import com.panwear.watch.util.formatBytes
import com.panwear.watch.shizuku.ShizukuManager
import com.panwear.watch.ui.components.Win11FileIcon
import com.panwear.watch.ui.components.LocalFileThumb
import com.panwear.watch.ui.components.rememberControlGlass
import com.panwear.watch.util.categoryFor
import androidx.compose.foundation.layout.size

/** 自建文件管理器：Shizuku 全盘浏览，选文件上传；风格与其他页面一致。 */
@Composable
fun FileManagerScreen(
    onBack: () -> Unit,
    onUploaded: () -> Unit = {},
    vm: FileManagerViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val listState = rememberScalingLazyListState()
    var actionTarget by remember { mutableStateOf<FsEntry?>(null) }
    var pendingDelete by remember { mutableStateOf<FsEntry?>(null) }

    // API_V23 为 dangerous 运行时权限，需系统弹窗授予。
    val shizukuPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> vm.onFrameworkGrantResult(granted) }

    // 默认进入用户视角的根目录（内部存储根），而不是文件系统真正的 "/"（其内容对上传无用）。
    LaunchedEffect(Unit) { vm.open(FileManagerViewModel.INTERNAL_ROOT) }
    LaunchedEffect(state.message) {
        if (state.message != null) {
            if (state.message!!.startsWith(tx("已加入上传"))) onUploaded()
            vm.consumeMessage()
        }
    }

    PanScreenScaffold(scrollState = listState, edgeButton = { EdgeBack(onBack) }) { padding ->
        ScalingLazyColumn(state = listState, contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text(tx("文件管理（手表本地）"), style = MaterialTheme.typography.titleLarge, color = Lime, maxLines = 1)
                    Text(tx("点文件传到网盘 · 看网盘文件请回浏览页"), style = MaterialTheme.typography.labelSmall, color = Sky, maxLines = 1)
                    Text(state.path, style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
                }
            }
            item {
                Row(Modifier.fillMaxWidth()) {
                    PanChip(tx("上级"), iconRes = R.drawable.ic_win11_up, modifier = Modifier.weight(1f)) { vm.parent() }
                    Spacer(Modifier.width(8.dp))
                    PanChip(tx("刷新"), iconRes = R.drawable.ic_win11_refresh, modifier = Modifier.weight(1f)) { vm.refresh() }
                }
            }
            // 全盘导航：已连上 Shizuku 时提供「根目录」快捷键；未连上时给「重试全盘」入口。
            item {
                Row(Modifier.fillMaxWidth()) {
                    if (state.fullDisk) {
                        PanChip(tx("根目录 /"), iconRes = R.drawable.ic_win11_folder, modifier = Modifier.weight(1f)) {
                            vm.open(FileManagerViewModel.INTERNAL_ROOT)
                        }
                    } else {
                        PanChip(tx("重试全盘"), iconRes = R.drawable.ic_win11_refresh, modifier = Modifier.weight(1f)) { vm.retryFullDisk() }
                    }
                }
            }
            // Shizuku 状态：未授权时给申请入口；已授权显示 shell/root 身份。
            if (!state.shizuku.granted) {
                item {
                    PanChip(
                        if (state.shizuku.available) tx("授予 Shizuku 权限") else tx("未检测到 Shizuku"),
                        iconRes = R.drawable.ic_win11_shield,
                        selected = true,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (state.shizuku.available) {
                            if (vm.frameworkGranted()) vm.requestPermission()
                            else shizukuPermLauncher.launch(ShizukuManager.PERM)
                        }
                    }
                }
                item {
                    Text(
                        if (state.shizuku.available)
                            tx("授予后可浏览手表全盘文件并上传；未授权仅能访问应用自身目录。")
                        else
                            tx("请先在手表安装并启动 Shizuku（或 Magisk 的 Sui 模块），再回来授予权限。"),
                        style = MaterialTheme.typography.labelSmall, color = Coral,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            } else {
                item {
                    if (state.fullDisk && state.shizuku.bound) {
                        Text(
                            tx("Shizuku 全盘已连接（UID {0}，{1}）", state.shizuku.uid, if (state.shizuku.uid == 0) "root" else "shell"),
                            style = MaterialTheme.typography.labelSmall, color = Sky,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    } else {
                        // granted=true 但 bound=false：服务没连上，不能谎称「可浏览全盘」。
                        Text(
                            tx("Shizuku 已授权，但全盘服务未连接（UID -1）。当前仅列出应用私有目录，请点「重试全盘」。"),
                            style = MaterialTheme.typography.labelSmall, color = Coral,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                }
            }
            when {
                state.isLoading && state.entries.isEmpty() -> item { LoadingState(tx("正在读取目录…")) }
                state.entries.isEmpty() -> item { EmptyState(tx("目录为空或无访问权限")) }
                else -> {
                    items(state.entries.size, key = { state.entries[it].path }) { i ->
                        val entry = state.entries[i]
                        FsRow(entry, onClick = {
                            if (entry.isDir) vm.enter(entry)
                            else if (entry.canRead || state.shizuku.granted) vm.upload(entry)
                        }, onLongClick = { if (!entry.isDir) actionTarget = entry })
                    }
                }
            }
            if (state.message != null) {
                item { Text(state.message!!, style = MaterialTheme.typography.bodySmall, color = Sky,
                    modifier = Modifier.padding(horizontal = 12.dp)) }
            }
        }
    }

    OptionsMenu(
        visible = actionTarget != null,
        title = actionTarget?.name ?: "",
        options = listOf(
            tx("上传到网盘") to { actionTarget?.let { vm.upload(it) } },
            tx("删除文件") to { actionTarget?.let { pendingDelete = it } },
            tx("取消") to {},
        ),
        onDismiss = { actionTarget = null },
    )

    if (pendingDelete != null) {
        GlassAlertDialog(
            visible = true,
            onDismissRequest = { pendingDelete = null },
            title = { Text(tx("删除文件")) },
            text = { Text(tx("确认删除「{0}」？此操作不可撤销。", pendingDelete?.name)) },
            confirmButton = {
                Button(modifier = Modifier.iosPress(), onClick = {
                    val f = pendingDelete
                    pendingDelete = null
                    if (f != null) vm.delete(f)
                }) { Text(tx("删除")) }
            },
            dismissButton = {
                Button(onClick = { pendingDelete = null }, modifier = Modifier.iosPress()) { Text(tx("取消")) }
            },
        )
    }
}

@Composable
private fun FsRow(entry: FsEntry, onClick: () -> Unit, onLongClick: () -> Unit) {
    val cardShape = CardDefaults.shape
    Card(
        onClick = onClick,
        onLongClick = onLongClick,
        enabled = entry.isDir || entry.canRead,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .iosPress(pressedScale = 0.96f)
            .then(rememberControlGlass(cardShape, solid = MaterialTheme.colorScheme.surfaceContainer)),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            LocalFileThumb(entry.path, entry.name, entry.isDir, Modifier.size(30.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(entry.name, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
                Text(if (entry.isDir) tx("文件夹") else formatBytes(entry.size),
                    style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 1)
            }
        }
    }
}
