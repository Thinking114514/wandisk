package com.panwear.watch.ui.screens

import com.panwear.watch.R
import com.panwear.watch.ui.i18n.tx

import android.content.Intent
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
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
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.Sky
import com.panwear.watch.ui.theme.SurfaceHigh
import com.panwear.watch.ui.theme.TextMuted
import com.panwear.watch.ui.viewmodel.LocalFile
import com.panwear.watch.ui.viewmodel.LocalFilesViewModel
import com.panwear.watch.util.formatBytes
import kotlinx.coroutines.launch
import com.panwear.watch.ui.components.Win11FileIcon
import com.panwear.watch.ui.components.LocalFileThumb
import com.panwear.watch.ui.components.rememberControlGlass
import com.panwear.watch.ui.components.Win11ChevronRightIcon
import com.panwear.watch.ui.components.Win11MoreIcon
import androidx.compose.foundation.layout.size

/** 本地下载浏览：列出下载目录文件；点开用系统应用打开，长按可上传回网盘。 */
@Composable
fun LocalFilesScreen(
    onBack: () -> Unit,
    onUploaded: () -> Unit = {},
    onPickUpload: () -> Unit = {},
    vm: LocalFilesViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val listState = rememberScalingLazyListState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var actionTarget by remember { mutableStateOf<LocalFile?>(null) }
    var showMessage by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<LocalFile?>(null) }

    LaunchedEffect(Unit) { vm.open() }

    PanScreenScaffold(scrollState = listState, edgeButton = { EdgeBack(onBack) }) { padding ->
        ScalingLazyColumn(state = listState, contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text(tx("本地下载"), style = MaterialTheme.typography.titleLarge, color = Lime, maxLines = 1)
                    // 顶部显示真实下载目录的绝对路径，便于确认文件到底存在哪里。
                    Text(tx("路径：{0}", state.rootPath), style = MaterialTheme.typography.labelSmall, color = TextMuted,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
                    Text(tx("当前：{0}", state.path), style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
                }
            }
            item {
                Row(Modifier.fillMaxWidth()) {
                    PanChip(tx("上传文件"), iconRes = R.drawable.ic_win11_upload, selected = true, modifier = Modifier.weight(1f)) { onPickUpload() }
                    Spacer(Modifier.width(8.dp))
                    PanChip(tx("刷新"), iconRes = R.drawable.ic_win11_refresh, modifier = Modifier.weight(1f)) { vm.open() }
                }
            }
            if (state.path != "/") {
                item { PanChip(tx("上级目录"), iconRes = R.drawable.ic_win11_up) { vm.parent() } }
            }
            when {
                state.isLoading && state.files.isEmpty() -> item { LoadingState(tx("正在读取本地文件…")) }
                state.files.isEmpty() -> item { EmptyState(tx("下载目录为空")) }
                else -> {
                    items(state.files.size, key = { state.files[it].relDir + "/" + state.files[it].name }) { i ->
                        val f = state.files[i]
                        LocalFileRow(
                            file = f,
                            rootPath = state.rootPath,
                            onClick = {
                                if (f.isDir) vm.enter(f)
                                else openWithSystem(context, vm, f, scope) { showMessage = it }
                            },
                            onLongClick = { actionTarget = f },
                        )
                    }
                }
            }
            if (showMessage != null) {
                item { Text(showMessage!!, style = MaterialTheme.typography.bodySmall, color = Sky,
                    modifier = Modifier.padding(horizontal = 12.dp)) }
            }
        }
    }

    OptionsMenu(
        visible = actionTarget != null,
        title = actionTarget?.name ?: "",
        options = listOf(
            tx("上传到网盘") to {
                actionTarget?.let { if (!it.isDir) { vm.upload(it); showMessage = tx("已加入上传队列") } }
            },
            tx("删除文件") to {
                actionTarget?.let { if (!it.isDir) pendingDelete = it else showMessage = tx("文件夹暂不支持删除") }
            },
            tx("取消") to {},
        ),
        onDismiss = { actionTarget = null },
    )

    if (pendingDelete != null) {
        GlassAlertDialog(
            visible = true,
            onDismissRequest = { pendingDelete = null },
            title = { Text(tx("删除本地文件")) },
            text = { Text(tx("确认删除「{0}」？网盘中的原文件不受影响。", pendingDelete?.name)) },
            confirmButton = {
                Button(modifier = Modifier.iosPress(), onClick = {
                    val f = pendingDelete
                    pendingDelete = null
                    if (f != null) {
                        scope.launch {
                            val ok = vm.delete(f)
                            showMessage = if (ok) tx("已删除本地文件") else tx("删除失败")
                            vm.open()
                        }
                    }
                }) { Text(tx("删除")) }
            },
            dismissButton = {
                Button(onClick = { pendingDelete = null }, modifier = Modifier.iosPress()) { Text(tx("取消")) }
            },
        )
    }

    // 上传后是否跳转由外层决定：这里仅提供回调占位（当前从主页进入，提示即可）。
    LaunchedEffect(showMessage) {
        if (showMessage?.startsWith(tx("已加入上传")) == true) onUploaded()
    }
}

private fun openWithSystem(
    context: android.content.Context,
    vm: LocalFilesViewModel,
    file: LocalFile,
    scope: kotlinx.coroutines.CoroutineScope,
    onError: (String) -> Unit,
) {
    scope.launch {
        val path = vm.absolutePath(file)
        val javaFile = java.io.File(path)
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", javaFile)
        }.getOrElse {
            onError(tx("分享文件失败：{0}", it.message)); return@launch
        }
        val mime = guessMime(file.name)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, tx("选择应用打开"))
        runCatching {
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        }.onFailure { onError(tx("没有可打开此文件的应用")) }
    }
}

private fun guessMime(name: String): String {
    val ext = name.substringAfterLast('.', "").lowercase()
    return when (ext) {
        "apk" -> "application/vnd.android.package-archive"
        "pdf" -> "application/pdf"
        "txt", "md", "log" -> "text/plain"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "gif" -> "image/gif"
        "mp4" -> "video/mp4"
        "mp3" -> "audio/mpeg"
        "zip" -> "application/zip"
        "json" -> "application/json"
        else -> "*/*"
    }
}

@Composable
private fun LocalFileRow(file: LocalFile, rootPath: String, onClick: () -> Unit, onLongClick: () -> Unit) {
    val cardShape = CardDefaults.shape
    Card(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .iosPress(pressedScale = 0.96f)
            .then(rememberControlGlass(cardShape, solid = MaterialTheme.colorScheme.surfaceContainer)),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            LocalFileThumb(listOf(rootPath, file.relDir, file.name).filter { it.isNotBlank() }.joinToString("/"), file.name, file.isDir, Modifier.size(30.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
                Text(if (file.isDir) tx("文件夹") else formatBytes(file.size),
                    style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 1)
            }
            Spacer(Modifier.width(6.dp))
            if (file.isDir) Win11ChevronRightIcon(Modifier.size(18.dp), tint = TextMuted)
            else Win11MoreIcon(Modifier.size(18.dp), tint = TextMuted)
        }
    }
}
