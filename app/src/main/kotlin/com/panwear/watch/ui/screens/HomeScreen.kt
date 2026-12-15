package com.panwear.watch.ui.screens

import com.panwear.watch.R
import com.panwear.watch.ui.i18n.tx

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.MaterialTheme
import com.panwear.watch.ui.theme.PanScreenScaffold
import androidx.wear.compose.material3.Text
import com.panwear.watch.data.model.HomeTile
import com.panwear.watch.data.model.HomeTileKind
import com.panwear.watch.data.model.HomeTileShape
import com.panwear.watch.data.model.HomeTileSize
import com.panwear.watch.data.model.HomeTileSpan
import com.panwear.watch.data.model.PanItem
import com.panwear.watch.data.model.VipLevel
import com.panwear.watch.ui.components.ErrorState
import com.panwear.watch.ui.components.iosPress
import com.panwear.watch.ui.components.enterItem
import com.panwear.watch.ui.components.animateProgress
import com.panwear.watch.ui.components.animateCountUp
import com.panwear.watch.ui.components.LoadingState
import com.panwear.watch.ui.components.PanChip
import com.panwear.watch.ui.components.rememberGlassSurface
import com.panwear.watch.ui.theme.Coral
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.Sky
import com.panwear.watch.ui.theme.SurfaceHigh
import com.panwear.watch.ui.theme.TextMuted
import com.panwear.watch.ui.viewmodel.HomeUiState
import com.panwear.watch.ui.viewmodel.HomeViewModel
import com.panwear.watch.util.formatBytes

@Composable
fun HomeScreen(
    onBrowse: (String) -> Unit,
    onSearch: () -> Unit,
    onTransfers: () -> Unit,
    onLocalFiles: () -> Unit,
    onFileManager: () -> Unit,
    onFavorites: () -> Unit,
    onRecents: () -> Unit,
    onTrash: () -> Unit,
    onShareManage: () -> Unit = {},
    onShareOpen: () -> Unit = {},
    onCapacity: () -> Unit,
    onSettings: () -> Unit,
    onLogin: () -> Unit,
    onOpenShortcut: (PanItem) -> Unit = {},
    onHomeEditor: () -> Unit = {},
    vm: HomeViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val layout by vm.layout.collectAsStateWithLifecycle()
    val listState = rememberScalingLazyListState()
    // 主页整理态：长按卡片或点“整理主页”进入；此时点卡片弹出该卡的操作面板。
    var editing by remember { mutableStateOf(false) }
    // 正在调整的卡片 id（非空时显示操作面板）。
    var sheetId by remember { mutableStateOf<String?>(null) }

    // 把 actionKey 映射到主页的各个导航回调，固定布局与自定义布局共用。
    fun actionOf(key: String): () -> Unit = when (key) {
        "browse" -> { { onBrowse("/") } }
        "search" -> onSearch
        "transfers" -> onTransfers
        "local" -> onLocalFiles
        "filemanager" -> onFileManager
        "favorites" -> onFavorites
        "recents" -> onRecents
        "trash" -> onTrash
        "shareOpen" -> onShareOpen
        "shareManage" -> onShareManage
        "capacity" -> onCapacity
        "settings" -> onSettings
        "login" -> onLogin
        else -> { {} }
    }

    // 单张自定义卡片的点击行为（编辑态下禁用，避免拖拽时误触发导航）。
    fun tileClick(tile: HomeTile) {
        if (editing) return
        when (tile.kind) {
            HomeTileKind.USER_CARD -> onLogin()
            HomeTileKind.CAPACITY -> onCapacity()
            HomeTileKind.ACTION -> actionOf(tile.actionKey)()
            HomeTileKind.SHORTCUT -> onOpenShortcut(
                PanItem(
                    fsId = tile.fsId, name = tx(tile.label), path = tile.path,
                    isDir = tile.isDir, size = tile.fileSize, modifiedAt = 0L,
                    category = runCatching {
                        com.panwear.watch.data.model.PanCategory.valueOf(tile.cat)
                    }.getOrDefault(com.panwear.watch.data.model.PanCategory.OTHER),
                )
            )
        }
    }

    Box(Modifier.fillMaxSize()) {
    PanScreenScaffold(scrollState = listState) { padding ->
        ScalingLazyColumn(
            state = listState,
            contentPadding = padding,
            modifier = Modifier.fillMaxWidth().pointerInput(Unit) {
                // 固定布局下长按空白处进入设置页开启自定义；自定义布局下由卡片自身长按进入就地编辑。
                if (!layout.customEnabled) detectTapGestures(onLongPress = { onHomeEditor() })
            },
        ) {
            if (layout.customEnabled && layout.tiles.isNotEmpty()) {
                // ===== 自定义布局 =====
                // 整理态：所有卡片轻微抖动 + 描边，点任意一张卡片弹出它的操作面板。
                if (editing) {
                    item {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
                            PanChip(
                                tx("完成整理"), iconRes = R.drawable.ic_win11_restore, selected = true,
                                onClick = { editing = false; sheetId = null },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                tx("点一下卡片，改宽窄 / 高矮 / 位置"),
                                style = MaterialTheme.typography.labelSmall, color = TextMuted,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                val visibleTiles = layout.tiles.filter { it.visible }
                val rows = groupTiles(visibleTiles)
                items(count = rows.size) { rowIdx ->
                    val row = rows[rowIdx]
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                    ) {
                        row.forEach { (tile, globalIndex) ->
                            Box(Modifier.weight(if (tile.span == HomeTileSpan.HALF) 1f else 2f)) {
                                EditableTile(
                                    tile = tile,
                                    state = state,
                                    index = globalIndex,
                                    editing = editing,
                                    selected = sheetId == tile.id,
                                    onEnterEdit = { editing = true },
                                    onSelect = { sheetId = tile.id },
                                    onLogin = onLogin,
                                    onRetry = { vm.refresh() },
                                    onClick = { tileClick(tile) },
                                )
                            }
                        }
                    }
                }
                if (!editing) {
                    // 两个入口语义分开：整理态里调大小/顺序；更多设置里改形状、隐藏、加快捷方式。
                    // 长按卡片之外的双保险（部分设备上列表滚动会吃掉长按）。
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                        ) {
                            PanChip(
                                tx("整理主页"), iconRes = R.drawable.ic_win11_restore, selected = true,
                                onClick = { editing = true }, modifier = Modifier.weight(1f),
                            )
                            PanChip(
                                tx("更多设置"), iconRes = R.drawable.ic_win11_settings,
                                onClick = onHomeEditor, modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            } else {
                // ===== 固定默认布局（自定义关闭）=====
                item { HomeHeader(state, onLogin = onLogin, onRetry = { vm.refresh() }) }
                item { MenuCard(tx("浏览文件"), tx("查看我的网盘"), Lime, com.panwear.watch.R.drawable.ic_win11_browse, modifier = Modifier.enterItem(0)) { onBrowse("/") } }
                item { MenuCard(tx("搜索"), tx("手表键盘 / 语音"), Sky, com.panwear.watch.R.drawable.ic_win11_search, modifier = Modifier.enterItem(1)) { onSearch() } }
                item { MenuCard(tx("传输队列"), tx("下载与上传"), Coral, com.panwear.watch.R.drawable.ic_win11_transfer, modifier = Modifier.enterItem(2)) { onTransfers() } }
                item { MenuCard(tx("本地下载"), tx("打开已下载"), Lime, com.panwear.watch.R.drawable.ic_win11_local, modifier = Modifier.enterItem(3)) { onLocalFiles() } }
                item { MenuCard(tx("文件管理"), tx("浏览手表存储 · 选文件上传"), Sky, com.panwear.watch.R.drawable.ic_win11_folder, modifier = Modifier.enterItem(4)) { onFileManager() } }
                item { MenuCard(tx("收藏"), tx("已收藏"), Lime, com.panwear.watch.R.drawable.ic_win11_favorite, modifier = Modifier.enterItem(5)) { onFavorites() } }
                item { MenuCard(tx("最近"), tx("打开记录"), Sky, com.panwear.watch.R.drawable.ic_win11_recent, modifier = Modifier.enterItem(6)) { onRecents() } }
                item { MenuCard(tx("回收站"), tx("恢复 / 删除"), Coral, com.panwear.watch.R.drawable.ic_win11_delete, modifier = Modifier.enterItem(7)) { onTrash() } }
                item { MenuCard(tx("容量"), tx("空间使用"), Lime, com.panwear.watch.R.drawable.ic_win11_capacity, modifier = Modifier.enterItem(8)) { onCapacity() } }
                item { MenuCard(tx("打开分享"), tx("链接 · 提取码 · 下载"), Lime, com.panwear.watch.R.drawable.ic_win11_openshare, modifier = Modifier.enterItem(9)) { onShareOpen() } }
                item { MenuCard(tx("管理分享"), tx("链接 · 提取码 · 取消"), Coral, com.panwear.watch.R.drawable.ic_win11_manageshare, modifier = Modifier.enterItem(10)) { onShareManage() } }
                item { MenuCard(tx("设置"), tx("登录方式 · 并发 · 缓存"), Sky, com.panwear.watch.R.drawable.ic_win11_settings, modifier = Modifier.enterItem(10)) { onSettings() } }
                item {
                    val loginMod = Modifier.fillMaxWidth().enterItem(10)
                    if (state.isLoggedIn) PanChip(tx("切换账号 / 登录"), iconRes = R.drawable.ic_win11_login, onClick = onLogin, modifier = loginMod)
                    else PanChip(tx("登录百度网盘"), iconRes = R.drawable.ic_win11_login, selected = true, onClick = onLogin, modifier = loginMod)
                }
            }
        }
    }

        // 卡片操作面板：覆盖在列表之上，点一下卡片就弹出。
        val sheetTile = sheetId?.let { id -> layout.tiles.firstOrNull { it.id == id } }
        if (editing && sheetTile != null) {
            TileEditSheet(
                tile = sheetTile,
                position = layout.tiles.indexOf(sheetTile) + 1,
                total = layout.tiles.size,
                onDismiss = { sheetId = null },
                onSpan = { vm.setSpan(sheetTile.id, it) },
                onSize = { vm.setSize(sheetTile.id, it) },
                onMove = { vm.moveTile(sheetTile.id, it) },
                onMore = {
                    sheetId = null
                    editing = false
                    onHomeEditor()
                },
            )
        }
    }
}

// ==================== 自定义布局渲染 ====================

/** 仅在 enabled 时挂 clickable；编辑态传 false 时不产生任何手势节点，避免抢占长按。 */
private fun Modifier.clickableIf(enabled: Boolean, onClick: () -> Unit): Modifier =
    if (enabled) this.clickable(onClick = onClick) else this

/**
 * 自定义布局里的一张卡片。
 * - 普通态：点按导航；长按进入整理态。
 * - 整理态：整卡轻微抖动并描边，点一下弹出该卡的操作面板。
 *
 * 刻意不做“拖拽改大小/排序”：454px 圆屏上手指会盖住卡片，拖动阈值一动就跨好几档，
 * 还会和列表滚动抢手势。改成“点卡片 → 面板里点大按钮”，慢但在表上不会误操作。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EditableTile(
    tile: HomeTile,
    state: HomeUiState,
    index: Int,
    editing: Boolean,
    selected: Boolean = false,
    onEnterEdit: () -> Unit,
    onSelect: () -> Unit,
    onLogin: () -> Unit,
    onRetry: () -> Unit,
    onClick: () -> Unit,
) {
    val shakeAnim = rememberInfiniteTransition(label = "tileShake")
    val shake by shakeAnim.animateFloat(
        initialValue = -0.8f, targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 120), RepeatMode.Reverse),
        label = "shakeAngle",
    )
    val corner = tileCorner(tile.shape)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { rotationZ = if (editing) shake else 0f }
            .then(
                if (editing) {
                    Modifier
                        .clip(corner)
                        .border(1.5.dp, if (selected) Lime else Lime.copy(alpha = 0.5f), corner)
                } else {
                    Modifier
                }
            )
            // combinedClickable 把点击和长按整合成单一手势节点，能穿透 ScalingLazyColumn
            // 的滚动检测；这是长按能可靠触发的关键（独立 detectTapGestures 会被抢占）。
            .combinedClickable(
                onClick = { if (editing) onSelect() else onClick() },
                onLongClick = { if (!editing) onEnterEdit() },
            ),
    ) {
        // 内层不挂 click：点击/长按统一由外层 combinedClickable 处理，
        // 避免两层手势节点重复触发与长按被拦截。
        CustomTile(
            tile = tile,
            state = state,
            index = index,
            halfWidth = tile.span == HomeTileSpan.HALF,
            clickEnabled = false,
            onLogin = onLogin,
            onRetry = onRetry,
            onClick = onClick,
        )
    }
}

/**
 * 单张卡片的操作面板。
 *
 * 用满屏 ScalingLazyColumn 而不是居中大卡片：454px 圆屏上，居中大卡的四角会被圆形屏幕裁掉，
 * 而 ScalingLazyColumn 是 Wear 官方列表，自动沿圆心缩放、内容多时可以滚。
 * 宽窄/高矮/位置全部是整行大按钮点选，改完背后的主页立刻能看到效果。
 */
@Composable
private fun TileEditSheet(
    tile: HomeTile,
    position: Int,
    total: Int,
    onDismiss: () -> Unit,
    onSpan: (HomeTileSpan) -> Unit,
    onSize: (HomeTileSize) -> Unit,
    onMove: (Int) -> Unit,
    onMore: () -> Unit,
) {
    val sheetList = rememberScalingLazyListState()
    val gap = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.88f))) {
        ScalingLazyColumn(
            state = sheetList,
            contentPadding = PaddingValues(horizontal = 6.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        tx(tile.label).ifBlank { tx("卡片") },
                        style = MaterialTheme.typography.titleSmall, color = Lime,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(tx("第 {0} / {1} 项", position, total), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
            }
            // 宽窄：半宽两个并排 / 整行独占一行
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = gap) {
                    PanChip(
                        tx("半宽"), selected = tile.span == HomeTileSpan.HALF,
                        onClick = { onSpan(HomeTileSpan.HALF) }, modifier = Modifier.weight(1f),
                    )
                    PanChip(
                        tx("整行"), selected = tile.span == HomeTileSpan.FULL,
                        onClick = { onSpan(HomeTileSpan.FULL) }, modifier = Modifier.weight(1f),
                    )
                }
            }
            // 高矮
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = gap) {
                    PanChip(tx("小"), selected = tile.size == HomeTileSize.COMPACT, onClick = { onSize(HomeTileSize.COMPACT) }, modifier = Modifier.weight(1f))
                    PanChip(tx("中"), selected = tile.size == HomeTileSize.NORMAL, onClick = { onSize(HomeTileSize.NORMAL) }, modifier = Modifier.weight(1f))
                    PanChip(tx("大"), selected = tile.size == HomeTileSize.LARGE, onClick = { onSize(HomeTileSize.LARGE) }, modifier = Modifier.weight(1f))
                }
            }
            // 位置
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = gap) {
                    PanChip(tx("上移"), onClick = { onMove(-1) }, modifier = Modifier.weight(1f))
                    PanChip(tx("下移"), onClick = { onMove(1) }, modifier = Modifier.weight(1f))
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = gap) {
                    PanChip(tx("更多设置"), onClick = onMore, modifier = Modifier.weight(1f))
                    PanChip(tx("收起"), selected = true, onClick = onDismiss, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * 把可见卡片按横竖跨度分组：两个连续的 HALF（半宽）合成一行，其余 FULL（整行）独占一行。
 * 每组内元素携带 (卡片, 全局索引) 用于入场动画错落。
 */
private fun groupTiles(tiles: List<HomeTile>): List<List<Pair<HomeTile, Int>>> {
    val rows = mutableListOf<List<Pair<HomeTile, Int>>>()
    var i = 0
    while (i < tiles.size) {
        val cur = tiles[i]
        if (cur.span == HomeTileSpan.HALF && i + 1 < tiles.size && tiles[i + 1].span == HomeTileSpan.HALF) {
            rows += listOf(cur to i, tiles[i + 1] to (i + 1))
            i += 2
        } else {
            rows += listOf(cur to i)
            i += 1
        }
    }
    return rows
}

/** 根据形状枚举返回卡片圆角。 */
private fun tileCorner(shape: HomeTileShape) = when (shape) {
    HomeTileShape.CAPSULE -> RoundedCornerShape(50)
    HomeTileShape.ROUNDED -> RoundedCornerShape(18.dp)
    HomeTileShape.SQUARE -> RoundedCornerShape(6.dp)
}

/** 根据大小枚举返回 (垂直内边距, 图标尺寸)。 */
private data class TileMetrics(val vPad: Dp, val icon: Dp)

private fun tileMetrics(size: HomeTileSize) = when (size) {
    HomeTileSize.COMPACT -> TileMetrics(7.dp, 20.dp)
    HomeTileSize.NORMAL -> TileMetrics(10.dp, 26.dp)
    HomeTileSize.LARGE -> TileMetrics(15.dp, 32.dp)
}

/**
 * 一块自定义卡片。用户卡片/容量/功能按钮/文件快捷方式都走这里，
 * 统一应用用户设置的大小与形状。
 */
@Composable
private fun CustomTile(
    tile: HomeTile,
    state: HomeUiState,
    index: Int,
    halfWidth: Boolean = false,
    clickEnabled: Boolean = true,
    onLogin: () -> Unit,
    onRetry: () -> Unit,
    onClick: () -> Unit,
) {
    val corner = tileCorner(tile.shape)
    val m = tileMetrics(tile.size)
    val accent = parseColor(tile.accentHex, Lime)
    val surface = rememberGlassSurface(corner)

    when (tile.kind) {
        HomeTileKind.USER_CARD -> {
            Box(Modifier.fillMaxWidth().clip(corner).enterItem(index)) {
                when {
                    !state.isLoggedIn -> Column(Modifier.fillMaxWidth().then(surface).clickableIf(clickEnabled, onLogin).padding(horizontal = 14.dp, vertical = m.vPad)) {
                        Text(tx("百度网盘"), style = MaterialTheme.typography.titleSmall, color = Lime)
                        if (!halfWidth) Text(tx("未登录 · 点此登录"), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                    state.account != null -> UserCard(
                        state.account!!.displayName, state.account!!.avatarUrl, state.account!!.vipLevel,
                        corner = corner, vPad = m.vPad, onClick = onClick.takeIf { clickEnabled }, compact = halfWidth,
                    )
                    else -> Column(Modifier.fillMaxWidth().then(surface).clickableIf(clickEnabled, onLogin).padding(horizontal = 14.dp, vertical = m.vPad)) {
                        Text(tx("百度网盘"), style = MaterialTheme.typography.titleSmall, color = Lime)
                    }
                }
            }
        }
        HomeTileKind.CAPACITY -> {
            Box(Modifier.fillMaxWidth().clip(corner).enterItem(index)) {
                if (halfWidth) CompactCapacity(state, corner, clickEnabled, onClick)
                else CapacityCard(state, corner, m.vPad, clickEnabled, onClick, onLogin, onRetry)
            }
        }
        HomeTileKind.ACTION, HomeTileKind.SHORTCUT -> {
            val iconRes = tile.iconRes.takeIf { it != 0 }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(corner)
                    .then(surface)
                    .clickableIf(clickEnabled, onClick)
                    .iosPress(pressedScale = 0.96f)
                    .enterItem(index),
            ) {
                if (halfWidth) {
                    // 半宽横放：图标在上、标题在下，紧凑竖排（vivo/三星小卡风格）。
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = m.vPad),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                    ) {
                        if (iconRes != null) {
                            Image(
                                painter = painterResource(iconRes),
                                contentDescription = null,
                                modifier = Modifier.size(m.icon),
                                colorFilter = ColorFilter.tint(accent),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(tx(tile.label), style = MaterialTheme.typography.labelMedium, color = accent,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = m.vPad), verticalAlignment = Alignment.CenterVertically) {
                        if (iconRes != null) {
                            Image(
                                painter = painterResource(iconRes),
                                contentDescription = null,
                                modifier = Modifier.size(m.icon),
                                colorFilter = ColorFilter.tint(accent),
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(tx(tile.label), style = MaterialTheme.typography.titleMedium, color = accent,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
                            if (tile.subtitle.isNotBlank()) {
                                Text(tx(tile.subtitle), style = MaterialTheme.typography.bodySmall, color = TextMuted,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 半宽容量小卡：图标 + 已用占比，紧凑显示。 */
@Composable
private fun CompactCapacity(
    state: HomeUiState,
    corner: androidx.compose.ui.graphics.Shape,
    clickEnabled: Boolean,
    onClick: () -> Unit,
) {
    val q = state.quota
    val surface = rememberGlassSurface(corner)
    Column(
        Modifier
            .fillMaxWidth()
            .then(surface)
            .clickableIf(clickEnabled, onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(painter = painterResource(R.drawable.ic_win11_capacity), contentDescription = null,
            colorFilter = ColorFilter.tint(Lime), modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(6.dp))
        Text(tx("容量"), style = MaterialTheme.typography.labelMedium, color = Lime)
        if (q != null) {
            Spacer(Modifier.height(4.dp))
            Text("${(q.usedRatio * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
    }
}

private fun parseColor(hex: String, fallback: Color): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(fallback)

// ==================== 固定布局组件（用户卡片 / 容量 / 菜单卡）====================

@Composable
private fun HomeHeader(state: HomeUiState, onLogin: () -> Unit, onRetry: () -> Unit ) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).enterItem(0)) {
        when {
            state.isLoading -> LoadingState(tx("正在读取容量…"))
            !state.isLoggedIn -> {
                Text(tx("百度网盘"), style = MaterialTheme.typography.titleLarge, color = Lime)
                Spacer(Modifier.height(6.dp))
                Text(tx("未登录 · 登录后查看容量与文件"), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                Spacer(Modifier.height(8.dp))
                PanChip(tx("去登录"), iconRes = R.drawable.ic_win11_login, selected = true, onClick = onLogin, modifier = Modifier.fillMaxWidth())
            }
            state.error != null -> ErrorState(state.error?.message ?: tx("出错了"), onRetry = onRetry, onLogin = onLogin)
            state.quota != null -> {
                val account = state.account
                if (account != null) UserCard(account.displayName, account.avatarUrl, account.vipLevel)
                else Text(tx("百度网盘"), style = MaterialTheme.typography.titleLarge, color = Lime)
                Spacer(Modifier.height(6.dp))
                CapacityBody(state)
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/** 容量卡片：自定义布局与固定布局共用。 */
@Composable
private fun CapacityCard(
    state: HomeUiState, corner: androidx.compose.ui.graphics.Shape, vPad: Dp,
    clickEnabled: Boolean, onClick: () -> Unit, onLogin: () -> Unit, onRetry: () -> Unit,
) {
    val surface = rememberGlassSurface(corner)
    Column(
        Modifier
            .fillMaxWidth()
            .then(surface)
            .clickableIf(clickEnabled, onClick)
            .padding(horizontal = 14.dp, vertical = vPad)
    ) {
        when {
            state.isLoading -> LoadingState(tx("正在读取容量…"))
            !state.isLoggedIn -> {
                Text(tx("容量"), style = MaterialTheme.typography.titleSmall, color = Lime)
                Text(tx("登录后查看"), style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
            state.error != null -> ErrorState(state.error?.message ?: tx("出错了"), onRetry = onRetry, onLogin = onLogin)
            state.quota != null -> {
                Text(tx("容量"), style = MaterialTheme.typography.titleSmall, color = Lime)
                Spacer(Modifier.height(2.dp))
                CapacityBody(state)
            }
        }
    }
}

/** 容量条 + 数字，独立出来供两种布局共用。 */
@Composable
private fun CapacityBody(state: HomeUiState) {
    val q = state.quota ?: return
    val ratio = q.usedRatio
    val barRatio = animateProgress(ratio)
    val usedAnimated = animateCountUp(q.used).toLong()
    Box(Modifier.fillMaxWidth().height(10.dp).background(TextMuted.copy(alpha = 0.3f), RoundedCornerShape(50))) {
        Box(Modifier.fillMaxWidth(barRatio).height(10.dp).background(Lime, RoundedCornerShape(50)))
    }
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("${formatBytes(usedAnimated)} / ${formatBytes(q.total)}", style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(8.dp))
        Text(
            vipLabel(q.vipLevel),
            style = MaterialTheme.typography.labelSmall,
            color = when (q.vipLevel) {
                VipLevel.SVIP, VipLevel.VIP -> Lime
                else -> TextMuted
            },
        )
    }
}

private fun vipLabel(v: VipLevel) = when (v) {
    VipLevel.SVIP -> tx("超级会员")
    VipLevel.VIP -> tx("会员")
    VipLevel.NORMAL -> tx("普通用户")
    VipLevel.UNKNOWN -> tx("会员未获取")
}

/** 用户资料卡片：圆形头像 + 昵称 + 会员标签。corner/vPad 可定制以适配自定义布局。 */
@Composable
private fun UserCard(
    displayName: String?, avatarUrl: String?, vipLevel: VipLevel,
    corner: androidx.compose.ui.graphics.Shape = RoundedCornerShape(18.dp),
    vPad: Dp = 10.dp,
    compact: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val name = displayName?.takeIf { it.isNotBlank() } ?: tx("百度网盘用户")
    val surface = rememberGlassSurface(corner)
    var mod = Modifier
        .fillMaxWidth()
        .clip(corner)
        .then(surface)
    if (onClick != null) mod = mod.clickable(onClick = onClick)
    val avatar: @Composable () -> Unit = {
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = tx("用户头像"),
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(if (compact) 36.dp else 44.dp).clip(CircleShape),
                error = painterResource(R.drawable.ic_launcher),
                placeholder = painterResource(R.drawable.ic_launcher),
            )
        } else {
            Image(
                painter = painterResource(R.drawable.ic_launcher),
                contentDescription = tx("用户头像"),
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(if (compact) 36.dp else 44.dp).clip(CircleShape),
            )
        }
    }
    if (compact) {
        Column(
            modifier = mod.padding(horizontal = 8.dp, vertical = vPad),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            avatar()
            Spacer(Modifier.height(6.dp))
            Text(name, style = MaterialTheme.typography.labelMedium, color = Lime, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
        }
    } else {
        Row(modifier = mod.padding(horizontal = 12.dp, vertical = vPad), verticalAlignment = Alignment.CenterVertically) {
            avatar()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleSmall, color = Lime, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
                Spacer(Modifier.height(2.dp))
                Text(vipLabel(vipLevel), style = MaterialTheme.typography.bodySmall,
                    color = when (vipLevel) { VipLevel.SVIP, VipLevel.VIP -> Lime; else -> TextMuted }, maxLines = 1)
            }
        }
    }
}

@Composable
private fun MenuCard(
    title: String, subtitle: String, accent: Color,
    iconRes: Int? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val surface = rememberGlassSurface(RoundedCornerShape(16.dp))
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().then(surface).iosPress(pressedScale = 0.96f),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (iconRes != null) {
                Image(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(26.dp),
                    colorFilter = ColorFilter.tint(accent),
                )
                Spacer(Modifier.width(8.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
            }
        }
    }
}
