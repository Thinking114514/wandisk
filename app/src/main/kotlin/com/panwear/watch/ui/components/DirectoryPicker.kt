package com.panwear.watch.ui.components

import androidx.compose.foundation.layout.Arrangement
import com.panwear.watch.ui.i18n.tx
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import com.panwear.watch.ui.components.JellyButton as Button
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.viewmodel.DirectoryPickerViewModel
import com.panwear.watch.util.breadcrumb
import com.panwear.watch.ui.components.Win11FolderIcon
import com.panwear.watch.ui.components.FolderYellow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width

/**
 * 移动/复制的目标目录选择页。
 * - 顶部：选择此目录（把当前所在目录作为目标）
 * - 中间：当前目录下的文件夹，点击进入子目录
 * - 底部：返回上级 / 根目录
 */
@Composable
fun DirectoryPickerDialog(
    startPath: String,
    mode: String, // "移动" 或 "复制"
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
    vm: DirectoryPickerViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(startPath) { vm.open(startPath) }

    androidx.wear.compose.material3.Dialog(visible = true, onDismissRequest = onDismiss) {
        GlassDialogSurface {
            ScalingLazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item {
                    Text(tx("{0}到：{1}", mode, breadcrumb(state.path)), style = MaterialTheme.typography.titleSmall, color = Lime,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                item {
                    Button(onClick = { onPick(state.path) }, modifier = Modifier.fillMaxWidth().iosPress()) {
                        Text(tx("选择此目录"))
                    }
                }
                if (state.isLoading) {
                    item {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            PanLoadingIndicator()
                            Spacer(Modifier.size(4.dp))
                            Text(tx("加载中…"), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                } else if (state.error != null) {
                    item { Text(tx("加载失败：{0}", state.error), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                } else if (state.dirs.isEmpty()) {
                    item { Text(tx("此目录无子文件夹"), style = MaterialTheme.typography.labelSmall) }
                } else {
                    items(state.dirs.size) { i ->
                        val dir = state.dirs[i]
                        val shape = androidx.wear.compose.material3.CardDefaults.shape
                        val glass = rememberControlGlass(shape, solid = MaterialTheme.colorScheme.surfaceContainer)
                        Card(onClick = { vm.enter(dir) }, modifier = Modifier.fillMaxWidth().iosPress(pressedScale = 0.96f).then(glass),
                            shape = shape, colors = androidx.wear.compose.material3.CardDefaults.cardColors(containerColor = Color.Transparent)) {
                            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Win11FolderIcon(Modifier.size(24.dp), tint = FolderYellow)
                                Spacer(Modifier.width(8.dp))
                                Text(dir.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                item {
                    androidx.wear.compose.material3.TextButton(onClick = { vm.up() }, modifier = Modifier.fillMaxWidth().iosPress()) {
                        Text(tx("返回上级"))
                    }
                }
                item {
                    androidx.wear.compose.material3.TextButton(onClick = { vm.root() }, modifier = Modifier.fillMaxWidth().iosPress()) {
                        Text(tx("根目录"))
                    }
                }
            }
        }
    }
}
