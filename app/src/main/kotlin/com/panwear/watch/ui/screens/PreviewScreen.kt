package com.panwear.watch.ui.screens

import com.panwear.watch.R
import com.panwear.watch.ui.i18n.tx

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import com.panwear.watch.ui.components.rememberControlGlass
import com.panwear.watch.ui.theme.PanScreenScaffold
import androidx.wear.compose.material3.Text
import coil.compose.AsyncImage
import com.panwear.watch.data.model.PanCategory
import com.panwear.watch.data.model.PanItem
import com.panwear.watch.ui.components.ErrorState
import com.panwear.watch.ui.components.LoadingState
import com.panwear.watch.ui.components.PanChip
import com.panwear.watch.ui.components.RoundToast
import com.panwear.watch.ui.components.DirectoryPickerDialog
import com.panwear.watch.ui.components.Win11FileIcon
import com.panwear.watch.ui.components.JellyButton as Button
import androidx.compose.foundation.Image
import com.panwear.watch.util.categoryFor
import com.panwear.watch.ui.theme.Coral
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.TextMuted
import com.panwear.watch.ui.viewmodel.PreviewViewModel
import com.panwear.watch.ui.viewmodel.PreviewUiState
import com.panwear.watch.util.formatBytes
import com.panwear.watch.util.isPreviewableText

@Composable
fun PreviewScreen(
    item: PanItem,
    onBack: () -> Unit,
    onDownloaded: () -> Unit = {},
    vm: PreviewViewModel = hiltViewModel(),
) {
    val listState = rememberScalingLazyListState()
    val state by vm.state.collectAsStateWithLifecycle()
    var showUnzipPicker by remember { mutableStateOf(false) }

    // 收集操作反馈（解压提交/完成/失败）。
    LaunchedEffect(Unit) {
        vm.messages.collect { msg -> RoundToast.show(msg) }
    }

    LaunchedEffect(item) {
        when {
            item.category == PanCategory.ARCHIVE -> vm.loadArchive(item)
            isPreviewableText(item) -> vm.loadText(item)
            item.category == PanCategory.IMAGE -> vm.loadImage(item)
            item.category == PanCategory.DOCUMENT -> vm.loadDocument(item)
        }
    }

    // PDF 走独立全屏阅读器：单击下一页、双击上一页、双指缩放。
    // 必须在列表骨架之前分流，避免全屏内容被 ScalingLazyColumn 裁切。
    if (item.category == PanCategory.DOCUMENT &&
        item.name.substringAfterLast('.', "").equals("pdf", ignoreCase = true)
    ) {
        PdfFullScreen(
            state = state,
            onBack = onBack,
            onPage = { vm.setDocPage(it) },
            onDownload = { vm.download(item); onDownloaded() },
        )
        return
    }

    PanScreenScaffold(scrollState = listState, edgeButton = { EdgeBack(onBack) }) { padding ->
        ScalingLazyColumn(state = listState, contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(formatBytes(item.size), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }
            when {
                item.category == PanCategory.ARCHIVE -> {
                    // 头部：操作按钮 + 解压状态 + 目录返回。
                    item {
                        ArchiveHeader(
                            state,
                            onUnzip = { showUnzipPicker = true },
                            onDownload = { vm.download(item); onDownloaded() },
                            onNavigateUp = { vm.navigateArchiveUp() },
                        )
                    }
                    // 条目：与浏览列表同款独立卡片，逐条可滚动；文件夹可点进入。
                    val entries = state.archiveEntries.orEmpty().take(30)
                    items(entries.size, key = { entries[it].subpath + entries[it].name }) { i ->
                        ArchiveEntryCard(
                            entries[i],
                            onOpen = { vm.enterArchiveDir(entries[i]) },
                            modifier = Modifier.padding(horizontal = 6.dp),
                        )
                    }
                    if (state.archiveEntries.orEmpty().size > 30) {
                        item { Text(tx("…还有 {0} 项", state.archiveEntries.orEmpty().size - 30), style = MaterialTheme.typography.bodySmall, color = TextMuted, modifier = Modifier.padding(horizontal = 12.dp)) }
                    }
                    if (state.isLoading) item { LoadingState(tx("正在读取压缩包内容…")) }
                    if (state.error != null && state.archiveEntries == null) item { ErrorState(state.error?.message ?: tx("读取失败"), onRetry = null) }
                    if (!state.isLoading && state.error == null && state.archiveEntries.orEmpty().isEmpty()) {
                        item { Text(tx("压缩包内没有可列出的文件，或该格式不支持在线浏览"), style = MaterialTheme.typography.bodySmall, color = TextMuted, modifier = Modifier.padding(horizontal = 12.dp)) }
                    }
                }
                item.category == PanCategory.DOCUMENT && !isPreviewableText(item) -> item {
                    DocumentPreview(state, onDownload = { vm.download(item); onDownloaded() })
                }
                item.category == PanCategory.IMAGE -> item { ImagePreview(state) }
                item.category == PanCategory.VIDEO -> item {
                    UnsupportedPane(tx("视频"), tx("手表端暂不支持在线播放，可下载后用本地播放器打开"), onDownload = { vm.download(item); onDownloaded() })
                }
                isPreviewableText(item) -> item { TextPreview(state) }
                else -> item {
                    UnsupportedPane(tx("文件"), tx("此格式暂不支持在线预览，可下载到手表查看"), onDownload = { vm.download(item); onDownloaded() })
                }
            }
        }
    }

    if (showUnzipPicker) {
        DirectoryPickerDialog(
            startPath = item.path.substringBeforeLast('/').ifBlank { "/" },
            mode = tx("解压"),
            onDismiss = { showUnzipPicker = false },
            onPick = { dest ->
                showUnzipPicker = false
                vm.unzip(item, dest)
            },
        )
    }
}

/** 压缩包头部：操作按钮（下载为纯图标）+ 目录返回 + 解压状态 + 条目数。 */
@Composable
private fun ArchiveHeader(
    state: PreviewUiState,
    onUnzip: () -> Unit,
    onDownload: () -> Unit,
    onNavigateUp: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            // 非根目录时，左侧显示"返回上级"圆形图标按钮。
            if (state.archiveStack.size > 1) {
                Button(
                    onClick = onNavigateUp,
                    modifier = Modifier.size(48.dp),
                    shape = CircleShape,
                    containerColor = com.panwear.watch.ui.theme.SurfaceHigh,
                    contentColor = Lime,
                    contentPadding = PaddingValues(0.dp),
                ) {
                    // 关键：RowScope 里用 Box 撑满并居中，避免单个图标贴左上导致"错位"。
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Image(
                            painter = painterResource(R.drawable.ic_win11_back),
                            contentDescription = tx("返回上级"),
                            colorFilter = ColorFilter.tint(Lime),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            PanChip(tx("解压到网盘"), iconRes = R.drawable.ic_win11_newfolder, selected = true, onClick = onUnzip)
            // 下载改成纯图标圆形按钮：无文字，按下有果冻反馈，配色与未选中 chip 一致。
            Button(
                onClick = onDownload,
                modifier = Modifier.size(48.dp),
                shape = CircleShape,
                containerColor = com.panwear.watch.ui.theme.SurfaceHigh,
                contentColor = TextMuted,
                contentPadding = PaddingValues(0.dp),
            ) {
                // 关键：RowScope 里用 Box 撑满并居中，图标不再偏左上。
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Image(
                        painter = painterResource(R.drawable.ic_win11_download),
                        contentDescription = tx("下载"),
                        colorFilter = ColorFilter.tint(TextMuted),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        // 当前目录名（非根目录时显示），让用户知道自己在哪一层。
        if (state.archiveStack.size > 1) {
            val cur = state.archiveSubpath.trim('/').substringAfterLast('/')
            Spacer(Modifier.height(4.dp))
            Text(tx("当前：{0}", cur), style = MaterialTheme.typography.labelMedium, color = Lime, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        state.unzipTask?.let { task ->
            Spacer(Modifier.height(6.dp))
            // 百度 taskquery 不返回真实百分比；无有效进度时显示「请稍候」，避免出现误导性的 0%。
            val label = when (task.status.lowercase()) {
                "pending" -> tx("解压任务排队中…")
                "running" -> if (task.progress > 0) tx("云端解压中… {0}%", task.progress) else tx("云端解压中，请稍候…")
                "success" -> tx("解压完成")
                "failed" -> tx("解压失败{0}", if (task.error != null) "：${task.error}" else "")
                else -> tx("解压任务处理中…")
            }
            Text(label, style = MaterialTheme.typography.bodySmall, color = if (task.status.equals("failed", true)) Coral else Lime)
        }
        val count = state.archiveEntries.orEmpty().size
        if (count > 0) {
            Spacer(Modifier.height(8.dp))
            Text(tx("包含 {0} 项：", count), style = MaterialTheme.typography.labelMedium, color = Lime)
        }
    }
}

/** 压缩包内单个条目：与浏览列表 PanListItem 同款卡片（文件图标 + 名称 + 大小/文件夹），文件夹可点进入。 */
@Composable
private fun ArchiveEntryCard(
    entry: com.panwear.watch.data.model.ArchiveEntry,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val name = entry.name.ifBlank { entry.subpath.trimEnd('/').substringAfterLast('/') }.ifBlank { tx("(未命名)") }
    val category = categoryFor(name, entry.isDir)
    val cardShape = CardDefaults.shape
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = entry.isDir) { onOpen() }
            .then(rememberControlGlass(cardShape, solid = MaterialTheme.colorScheme.surfaceContainer)),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Win11FileIcon(category, name = name)
            Spacer(Modifier.size(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
                val sub = if (entry.isDir) tx("文件夹 · 点击打开") else if (entry.size > 0) formatBytes(entry.size) else tx("文件")
                Text(sub, style = MaterialTheme.typography.bodySmall, color = if (entry.isDir) Lime else TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // 文件夹右侧显示可进入的箭头。
            if (entry.isDir) {
                Spacer(Modifier.size(6.dp))
                Image(
                    painter = painterResource(R.drawable.ic_win11_chevron),
                    contentDescription = tx("打开"),
                    colorFilter = ColorFilter.tint(Lime),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/**
 * PDF 全屏阅读器：页面撑满屏幕，转表冠翻页、双指缩放+拖动。
 * 表冠累积滚动超过阈值翻一页（正向下翻/负向上翻），翻页后进入短冷却，
 * 避免转动惯性一次翻很多页；缩放状态换页自动复位。
 */
@Composable
private fun PdfFullScreen(
    state: PreviewUiState,
    onBack: () -> Unit,
    onPage: (Int) -> Unit,
    onDownload: () -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    // 表冠翻页状态放在普通对象里（表冠事件极频繁，用 Compose State 会反复触发重组）。
    // 翻页靠 ViewModel 的 state 变化驱动重组，这里只做累积与冷却判断。
    val rotary = remember {
        object {
            var accum = 0f
            var cooldownUntil = 0L
            var lastDir = 0f
        }
    }

    // 关键：onRotaryScrollEvent 只会把表冠事件发给「已获得焦点」的组件（或其子组件）。
    // 三星旋转表圈/虚拟表冠与物理表冠走同一套标准 rotary 事件，同样遵守这个规则。
    // 必须让容器 focusable 并主动 requestFocus，否则表冠翻页完全收不到事件。
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    LaunchedEffect(state.docPageIndex) {
        scale = 1f
        offsetX = 0f
        offsetY = 0f
    }

    // 翻页阈值（像素）：表冠一格约 ~100px，60 让轻转即可翻页又不至于太灵敏。
    val pageThreshold = 60f
    val rotaryModifier = Modifier.onRotaryScrollEvent { event ->
        val now = android.os.SystemClock.uptimeMillis()
        if (now < rotary.cooldownUntil) {
            return@onRotaryScrollEvent true // 冷却期内吞掉事件，防止惯性连翻
        }
        val delta = event.verticalScrollPixels
        if (delta == 0f) return@onRotaryScrollEvent true
        val dir = if (delta > 0) 1f else -1f
        // 方向切换时重置累积，避免来回抖动误翻。
        if (dir != rotary.lastDir && rotary.lastDir != 0f) rotary.accum = 0f
        rotary.lastDir = dir
        rotary.accum += delta
        val total = state.docTotalPages
        if (kotlin.math.abs(rotary.accum) >= pageThreshold && total > 1) {
            val target = state.docPageIndex + if (rotary.accum > 0) 1 else -1
            if (target in 0 until total) {
                onPage(target)
                rotary.accum = 0f
                rotary.cooldownUntil = now + 260L
            } else {
                rotary.accum = 0f // 已到首页/末页，避免继续累积
            }
        }
        true // 消费事件
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            // 表冠事件挂在整个全屏容器上；顺序必须是 rotary -> focusRequester -> focusable，
            // 且容器需持有焦点，其子页面（含背面按钮）事件才会冒泡到这里。
            .then(rotaryModifier)
            .focusRequester(focusRequester)
            .focusable()
    ) {
        when {
            state.isLoading || (state.docPage == null && !state.docUnsupported && state.error == null) ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LoadingState(tx("正在打开文档…"))
                }

            state.error != null && state.docPage == null ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        ErrorState(state.error?.message ?: tx("加载失败"), onRetry = null)
                    }
                }

            state.docUnsupported ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(tx("无法在此预览"), style = MaterialTheme.typography.titleMedium, color = Coral)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (state.docTooLarge) tx("文件较大，手表在线打开失败。请下载到手表后用本地阅读器查看。")
                            else tx("该文档暂不支持手表在线预览，请下载后查看。"),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = onDownload) { Text(tx("下载到手表")) }
                    }
                }

            state.docPage != null -> {
                val bmp = state.docPage!!
                val idx = state.docPageIndex
                val total = state.docTotalPages
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = tx("文档第 {0} 页", idx + 1),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        // 表冠事件由外层全屏 Box 统一接收（需焦点），这里只管缩放/拖动。
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offsetX
                            translationY = offsetY
                        }
                        // 双指缩放 + 拖动（放大后）。
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 5f)
                                if (scale > 1f) {
                                    offsetX += pan.x
                                    offsetY += pan.y
                                } else {
                                    offsetX = 0f
                                    offsetY = 0f
                                }
                            }
                        },
                )
                // 页码 + 翻页提示，半透明浮层。
                Column(
                    Modifier.align(Alignment.TopCenter).padding(top = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "${idx + 1} / $total",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                    Text(
                        tx("转动表冠翻页 · 双指缩放"),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.55f),
                    )
                }
                if (state.docPageLoading) {
                    Text(
                        tx("翻页中…"),
                        style = MaterialTheme.typography.labelSmall,
                        color = Lime,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
                    )
                }
            }
        }
        // 返回按钮常驻左下角。
        Button(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
                .size(42.dp),
            shape = CircleShape,
            containerColor = Color.Black.copy(alpha = 0.55f),
            contentColor = Color.White,
            contentPadding = PaddingValues(0.dp),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Image(
                    painter = painterResource(R.drawable.ic_win11_back),
                    contentDescription = tx("返回"),
                    colorFilter = ColorFilter.tint(Color.White),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** 文档：非 PDF 的可预览文本走 TextPreview；Office 等本地不可渲染的格式引导下载。 */
@Composable
private fun DocumentPreview(
    state: PreviewUiState,
    onDownload: () -> Unit,
) {
    when {
        state.isLoading -> LoadingState(tx("正在加载文档…"))
        state.error != null && state.docPage == null -> ErrorState(state.error?.message ?: tx("加载失败"), onRetry = null)
        state.docUnsupported -> {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text(tx("在线预览暂不可用"), style = MaterialTheme.typography.titleMedium, color = Coral)
                Text(tx("该格式手表无法在线排版，请下载后用支持该格式的应用查看。"), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                Spacer(Modifier.height(8.dp))
                Button(onClick = onDownload, modifier = Modifier.fillMaxWidth()) { Text(tx("下载到手表")) }
            }
        }
        else -> Text(tx("无预览数据"), style = MaterialTheme.typography.bodySmall, color = TextMuted)
    }
}

@Composable
private fun ImagePreview(state: PreviewUiState) {
    var scale by remember { mutableFloatStateOf(1f) }
    when {
        state.isLoading -> LoadingState(tx("正在加载原图…"))
        state.error != null -> ErrorState(state.error?.message ?: tx("图片加载失败"), onRetry = null)
        state.imageBytes != null -> AsyncImage(
            model = state.imageBytes,
            contentDescription = tx("网盘图片预览"),
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .graphicsLayer(scaleX = scale, scaleY = scale)
                .pointerInput(Unit) {
                    detectTransformGestures { _, _, zoom, _ -> scale = (scale * zoom).coerceIn(1f, 4f) }
                },
        )
        else -> Text(tx("无预览数据"), style = MaterialTheme.typography.bodySmall, color = TextMuted)
    }
}

@Composable
private fun TextPreview(state: PreviewUiState) {
    when {
        state.isLoading -> LoadingState(tx("读取文本…"))
        state.error != null -> ErrorState((state.error?.message ?: tx("出错了")), onRetry = null)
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
        Text(tx("{0} 无法在此查看", kind), style = MaterialTheme.typography.titleMedium, color = Coral)
        Text(hint, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        Spacer(Modifier.height(8.dp))
        PanChip(tx("下载到手表"), iconRes = R.drawable.ic_win11_download, selected = true, onClick = onDownload)
    }
}

private fun cleanInline(s: String): String = s
    .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
    .replace(Regex("\\*(.+?)\\*"), "$1")
    .replace(Regex("`(.+?)`"), "$1")
    .replace(Regex("\\[(.+?)\\]\\(.+?\\)"), "$1")
