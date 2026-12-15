package com.panwear.watch.ui.screens

import com.panwear.watch.R
import com.panwear.watch.ui.i18n.tx

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.panwear.watch.data.model.HomeTile
import com.panwear.watch.data.model.HomeTileKind
import com.panwear.watch.data.model.HomeTileShape
import com.panwear.watch.data.model.HomeTileSize
import com.panwear.watch.data.model.HomeTileSpan
import com.panwear.watch.ui.components.ErrorState
import com.panwear.watch.ui.components.LoadingState
import com.panwear.watch.ui.components.PanChip
import com.panwear.watch.ui.components.SegmentedSlider
import com.panwear.watch.ui.components.SplitToggleChip
import com.panwear.watch.ui.components.rememberControlGlass
import com.panwear.watch.ui.components.rememberGlassSurface
import com.panwear.watch.ui.theme.Coral
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.SurfaceHigh
import com.panwear.watch.ui.theme.TextMuted
import com.panwear.watch.ui.viewmodel.HomeLayoutViewModel
import com.panwear.watch.ui.theme.PanScreenScaffold
import kotlinx.coroutines.delay

/**
 * 主页自定义编辑页（vivo 橘子系统风格）：
 * 点卡片展开设置；长按卡片进入「抖动态」，此时上下拖拽可排序，
 * 并可切换横放（半宽两并排）/ 竖放（整行）、形状、大小、显示、删除。
 */
@Composable
fun HomeEditorScreen(
    onBack: () -> Unit,
    onPickShortcut: () -> Unit,
    vm: HomeLayoutViewModel = hiltViewModel(),
) {
    val layout by vm.layout.collectAsStateWithLifecycle()
    val tiles = layout.tiles
    val listState = rememberScalingLazyListState()

    // 同时只展开一张卡：表盘只有 1.6 寸，两张一起展开会把列表拉得老长，
    // 而且展开动画会把视线拉走，互斥反而更好找。展开状态放在这里而不是卡片内部，
    // 是为了能在展开的瞬间把这张卡滚到视口中央（卡片在下半屏时，展开区会被裁掉）。
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(expandedId) {
        val id = expandedId ?: return@LaunchedEffect
        val i = tiles.indexOfFirst { it.id == id }
        if (i < 0) return@LaunchedEffect
        // 等高度动画先长出来一点再滚，否则滚到的还是收缩前的位置，会看到二次跳动。
        delay(70)
        runCatching { listState.animateScrollToItem(i + 1) } // +1：第 0 项是标题
    }

    PanScreenScaffold(
        scrollState = listState,
        edgeButton = {
            EdgeButton(
                onClick = onBack,
                buttonSize = EdgeButtonSize.Small,
                colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Color.Black),
            ) { Text(tx("完成")) }
        },
    ) { padding ->
        ScalingLazyColumn(state = listState, contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text(tx("自定义主页"), style = MaterialTheme.typography.titleMedium, color = Lime)
                    Text(tx("点开每张卡片，改摆放 / 形状 / 大小 / 顺序"), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }
            items(count = tiles.size, key = { idx -> tiles[idx].id }) { idx ->
                val tile = tiles[idx]
                TileEditorCard(
                    tile = tile,
                    expanded = expandedId == tile.id,
                    onToggleExpanded = { expandedId = if (expandedId == tile.id) null else tile.id },
                    index = idx,
                    total = tiles.size,
                    onToggleVisible = { vm.setVisible(tile.id, !tile.visible) },
                    onSize = { vm.setSize(tile.id, it) },
                    onShape = { vm.setShape(tile.id, it) },
                    onSpan = { vm.setSpan(tile.id, it) },
                    onMoveUp = { vm.move(tile.id, -1) },
                    onMoveDown = { vm.move(tile.id, 1) },
                    onRemove = { vm.remove(tile.id) },
                )
            }
            item {
                PanChip(
                    tx("添加文件快捷方式"),
                    iconRes = R.drawable.ic_win11_openshare,
                    selected = true,
                    onClick = onPickShortcut,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                )
            }
            item {
                PanChip(
                    tx("恢复默认布局"),
                    iconRes = R.drawable.ic_win11_restore,
                    onClick = { vm.reset() },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun TileEditorCard(
    tile: HomeTile,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    index: Int,
    total: Int,
    onToggleVisible: () -> Unit,
    onSize: (HomeTileSize) -> Unit,
    onShape: (HomeTileShape) -> Unit,
    onSpan: (HomeTileSpan) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    // 整张卡也是玻璃：卡面透出背后的氛围光/壁纸，与设置页、列表页的控件保持同一套材质。
    // 液态玻璃关掉时自动退回实心 SurfaceHigh，调用点不用分支。
    val cardShape = RoundedCornerShape(18.dp)
    val cardGlass = rememberGlassSurface(
        shape = cardShape,
        solid = SurfaceHigh,
        lensHeight = 14.dp,
        lensAmount = 30.dp,
        blurRadius = 6.dp,
    )
    // 展开区里的小按钮（上移/下移/删除）同样走控件玻璃，只是折射带更窄。
    val rowGlass = rememberControlGlass(RoundedCornerShape(50), solid = SurfaceHigh)

    val kindLabel = when (tile.kind) {
        HomeTileKind.USER_CARD -> tx("用户卡片")
        HomeTileKind.CAPACITY -> tx("容量")
        HomeTileKind.ACTION -> tx("功能按钮")
        HomeTileKind.SHORTCUT -> tx("文件快捷方式")
    }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(cardShape)
            .then(cardGlass)
            .clickable { onToggleExpanded() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(if (tile.visible) Lime else TextMuted.copy(alpha = 0.4f))
                    .clickable { onToggleVisible() },
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "${index + 1}. ${tx(tile.label)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (tile.visible) MaterialTheme.colorScheme.primary else TextMuted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                )
                Text(kindLabel, style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 1)
            }
            // 箭头改用同一个 chevron 旋转 180°：原来是在 chevron / up 两个 drawable 之间硬切，
            // 展开的瞬间图标直接换一张，比高度动画更先暴露「生硬」。
            val arrowRotation by animateFloatAsState(
                targetValue = if (expanded) 180f else 0f,
                animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
                label = "tileArrow",
            )
            Image(
                painter = painterResource(R.drawable.ic_win11_chevron),
                contentDescription = null,
                colorFilter = ColorFilter.tint(TextMuted),
                modifier = Modifier
                    .size(14.dp)
                    .graphicsLayer { rotationZ = arrowRotation },
            )
        }

        // 展开/收起走高度动画：原来直接 if(expanded) 让内容凭空出现，
        // 卡片瞬间长高一截、下面的卡猛地跳一下，手感很硬。
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(
                animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow),
                expandFrom = Alignment.Top,
            ) + fadeIn(tween(durationMillis = 150, delayMillis = 40)),
            exit = shrinkVertically(
                animationSpec = tween(durationMillis = 190, easing = FastOutLinearInEasing),
                shrinkTowards = Alignment.Top,
            ) + fadeOut(tween(durationMillis = 110)),
        ) {
            Column(Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(6.dp))
                // 一道极淡的分隔线：展开区与标题行之间有个交代，
                // 否则点开就是凭空多出一堆控件。
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(TextMuted.copy(alpha = 0.18f)),
                )
                Spacer(Modifier.height(8.dp))
                // 横放 / 竖放：vivo 那种「横向小卡 vs 竖向整卡」。
                Text(tx("摆放"), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                val spanOptions = listOf(HomeTileSpan.HALF to tx("横放·半宽"), HomeTileSpan.FULL to tx("竖放·整行"))
                SegmentedSlider(
                    labels = spanOptions.map { it.second },
                    selectedIndex = spanOptions.indexOfFirst { it.first == tile.span }.coerceAtLeast(0),
                    onSelected = { onSpan(spanOptions[it].first) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(tx("形状"), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                val shapeOptions = listOf(HomeTileShape.CAPSULE to tx("胶囊"), HomeTileShape.ROUNDED to tx("圆角"), HomeTileShape.SQUARE to tx("方形"))
                SegmentedSlider(
                    labels = shapeOptions.map { it.second },
                    selectedIndex = shapeOptions.indexOfFirst { it.first == tile.shape }.coerceAtLeast(0),
                    onSelected = { onShape(shapeOptions[it].first) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(tx("大小"), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                val sizeOptions = listOf(HomeTileSize.COMPACT to tx("紧凑"), HomeTileSize.NORMAL to tx("标准"), HomeTileSize.LARGE to tx("大"))
                SegmentedSlider(
                    labels = sizeOptions.map { it.second },
                    selectedIndex = sizeOptions.indexOfFirst { it.first == tile.size }.coerceAtLeast(0),
                    onSelected = { onSize(sizeOptions[it].first) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(tx("显示"), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                SplitToggleChip(
                    checked = tile.visible,
                    onCheckedChange = { onToggleVisible() },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth()) {
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .then(rowGlass)
                            .clickable(enabled = index > 0) { onMoveUp() }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(tx("↑ 上移"), style = MaterialTheme.typography.labelMedium, color = if (index > 0) Lime else TextMuted) }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .then(rowGlass)
                            .clickable(enabled = index < total - 1) { onMoveDown() }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(tx("↓ 下移"), style = MaterialTheme.typography.labelMedium, color = if (index < total - 1) Lime else TextMuted) }
                }
                if (tile.kind == HomeTileKind.SHORTCUT) {
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                            .background(Coral.copy(alpha = 0.25f))
                            .clickable { onRemove() }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(tx("删除快捷方式"), style = MaterialTheme.typography.labelMedium, color = Coral) }
                }
            }
        }
    }
}

/**
 * 文件快捷方式选择器：浏览网盘目录，点文件或文件夹即添加为首页快捷方式并返回。
 */
@Composable
fun ShortcutPickerScreen(
    onBack: () -> Unit,
    onPicked: () -> Unit,
    vm: com.panwear.watch.ui.viewmodel.HomeLayoutViewModel = hiltViewModel(),
    pickerVm: com.panwear.watch.ui.viewmodel.ShortcutPickerViewModel = hiltViewModel(),
) {
    val state by pickerVm.state.collectAsStateWithLifecycle()
    val listState = rememberScalingLazyListState()

    LaunchedEffect(Unit) { pickerVm.load("/") }

    PanScreenScaffold(
        scrollState = listState,
        edgeButton = {
            EdgeButton(
                onClick = onBack,
                buttonSize = EdgeButtonSize.Small,
                colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Color.Black),
            ) { Text(tx("返回")) }
        },
    ) { padding ->
        ScalingLazyColumn(state = listState, contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text(tx("选择快捷方式"), style = MaterialTheme.typography.titleMedium, color = Lime)
                    Text(tx("当前：{0}", state.path), style = MaterialTheme.typography.bodySmall, color = TextMuted,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
                }
            }
            if (state.isLoading && state.items.isEmpty()) {
                item { LoadingState(tx("正在读取文件…")) }
            } else if (state.error != null && state.items.isEmpty()) {
                item { ErrorState(state.error?.message ?: tx("出错了"), onRetry = { pickerVm.load(state.path) }, onLogin = onBack) }
            } else {
                items(count = state.items.size) { idx ->
                    val item = state.items[idx]
                    val isFolder = item.isDir
                    PanChip(
                        text = item.name,
                        iconRes = if (isFolder) R.drawable.ic_win11_folder else R.drawable.ic_win11_local,
                        onClick = {
                            if (isFolder) {
                                val child = if (state.path == "/") "/${item.name}" else "${state.path.trimEnd('/')}/${item.name}"
                                pickerVm.load(child)
                            } else {
                                vm.addShortcut(item.fsId, item.name, item.path, item.isDir, item.category, item.size)
                                onPicked()
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    )
                }
                if (state.items.isEmpty()) {
                    item { Text(tx("此文件夹为空"), style = MaterialTheme.typography.bodySmall, color = TextMuted, modifier = Modifier.padding(horizontal = 12.dp)) }
                }
            }
        }
    }
}
