package com.panwear.watch.ui.screens

import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import coil.compose.AsyncImage
import com.panwear.watch.data.model.PanCategory
import com.panwear.watch.data.model.PanItem
import com.panwear.watch.ui.components.ErrorState
import com.panwear.watch.ui.components.LoadingState
import com.panwear.watch.ui.components.PanChip
import com.panwear.watch.ui.theme.Coral
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.TextMuted
import com.panwear.watch.ui.viewmodel.PreviewViewModel
import com.panwear.watch.util.formatBytes
import com.panwear.watch.util.isPreviewableText

@Composable
fun PreviewScreen(
    item: PanItem,
    onBack: () -> Unit,
    vm: PreviewViewModel = hiltViewModel(),
) {
    val listState = rememberScalingLazyListState()
    LaunchedEffect(item) { if (isPreviewableText(item)) vm.loadText(item) }

    ScreenScaffold(scrollState = listState) { padding ->
        Box(Modifier.fillMaxSize()) {
        ScalingLazyColumn(state = listState, contentPadding = backClearPadding(padding), modifier = Modifier.fillMaxWidth()) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(formatBytes(item.size), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }
            when (item.category) {
                PanCategory.IMAGE -> item { ImagePreview(item) }
                PanCategory.VIDEO -> item { UnsupportedPane("视频", "手表端暂不支持在线播放，可下载后用本地播放器打开", onDownload = { vm.download(item) }) }
                else -> {
                    if (isPreviewableText(item)) item { TextPreview(vm) }
                    else item { UnsupportedPane("文档 / PDF", "可在手表上下载原文件查看", onDownload = { vm.download(item) }) }
                }
            }
        }
        BottomBack(onBack)
        }
    }
}

@Composable
private fun ImagePreview(item: PanItem) {
    val urls = listOfNotNull(item.thumbUrl ?: "https://picsum.photos/seed/${item.fsId}/480/480")
    val pagerState = rememberPagerState(pageCount = { urls.size })
    var scale by remember { mutableFloatStateOf(1f) }
    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth()) { page ->
        AsyncImage(
            model = urls[page],
            contentDescription = item.name,
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .graphicsLayer(scaleX = scale, scaleY = scale)
                .pointerInput(Unit) {
                    detectTransformGestures { _, _, zoom, _ -> scale = (scale * zoom).coerceIn(1f, 4f) }
                },
        )
    }
}

@Composable
private fun TextPreview(vm: PreviewViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    when {
        state.isLoading -> LoadingState("读取文本…")
        state.error != null -> ErrorState((state.error?.message ?: "出错了"), onRetry = null)
        else -> {
            val text = state.text ?: ""
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                text.lines().forEach { line ->
                    when {
                        line.startsWith("# ") -> Text(line.removePrefix("# "), style = MaterialTheme.typography.titleMedium, color = Lime)
                        line.startsWith("## ") -> Text(line.removePrefix("## "), style = MaterialTheme.typography.titleMedium, color = Lime)
                        line.startsWith("> ") -> Text(line.removePrefix("> "), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        line.startsWith("- ") -> Text("• " + line.removePrefix("- "), style = MaterialTheme.typography.bodySmall)
                        line.isBlank() -> Spacer(Modifier.height(4.dp))
                        else -> Text(cleanInline(line), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun UnsupportedPane(kind: String, hint: String, onDownload: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(12.dp)) {
        Text("$kind 无法在此查看", style = MaterialTheme.typography.titleMedium, color = Coral)
        Text(hint, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        Spacer(Modifier.height(8.dp))
        PanChip("下载到手表", selected = true, onClick = onDownload)
    }
}

private fun cleanInline(s: String): String = s
    .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
    .replace(Regex("\\*(.+?)\\*"), "$1")
    .replace(Regex("`(.+?)`"), "$1")
    .replace(Regex("\\[(.+?)\\]\\(.+?\\)"), "$1")
