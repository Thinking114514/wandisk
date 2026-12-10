package com.panwear.watch.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import com.panwear.watch.data.model.PanCategory
import com.panwear.watch.util.categoryFor
import java.io.File
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.SwipeToDismissValue
import androidx.wear.compose.foundation.rememberSwipeToDismissBoxState
import com.panwear.watch.ui.components.JellyButton as Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.Dialog
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SwipeToDismissBox
import androidx.wear.compose.material3.Text
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import com.panwear.watch.data.model.PanItem
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.SurfaceHigh
import com.panwear.watch.ui.theme.TextMuted
import com.panwear.watch.util.itemSubtitle

// ---------- Chip（Material3 Button：选中 Lime / 未选 SurfaceHigh，药丸形紧凑款） ----------

@Composable
fun PanChip(
    text: String,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    // 可选前导图标（vector 资源 id）：与文字同色，随选中态平滑变色。
    iconRes: Int? = null,
    onClick: () -> Unit = {},
) {
    // 选中/取消选中时容器与文字颜色平滑渐变。
    val container by animateColorAsState(
        targetValue = if (selected) Lime else SurfaceHigh,
        animationSpec = tween(durationMillis = 150),
        label = "chipContainer",
    )
    val content by animateColorAsState(
        targetValue = if (selected) Color.Black else TextMuted,
        animationSpec = tween(durationMillis = 150),
        label = "chipContent",
    )
    Button(
        onClick = onClick,
        modifier = modifier.height(ButtonDefaults.CompactButtonHeight).iosPress(),
        shape = RoundedCornerShape(50),
        containerColor = container,
        contentColor = content,
        // 带图标时收窄左右内边距，避免窄圆屏上两枚 chip 并排（weight=1f）时文字被挤掉。
        contentPadding = PaddingValues(horizontal = if (iconRes != null) 10.dp else 14.dp, vertical = 4.dp),
    ) {
        if (iconRes != null) {
            Image(
                painter = painterResource(iconRes),
                contentDescription = null,
                colorFilter = ColorFilter.tint(content),
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            // 跑马灯：宽度不够放不下文字时自动横向滚动（放得下则静止不动）。
            modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
        )
    }
}

// ---------- 按钮前导图标 ----------

/** 按钮内的前导图标：统一 16dp + 指定着色，调用后自行补 Spacer。 */
@Composable
fun ButtonIcon(iconRes: Int, tint: Color, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 16.dp) {
    Image(
        painter = painterResource(iconRes),
        contentDescription = null,
        colorFilter = ColorFilter.tint(tint),
        modifier = modifier.size(size),
    )
}

// ---------- SplitToggleChip（分段开关：Lime 亮块随选中在两段之间滑动） ----------

/**
 * 分段开关：SurfaceHigh 胶囊轨道 + 内缩的 Lime 圆角亮块（四周留 3dp，独立成胶囊），选中「开」贴左、「关」贴右，
 * 拖动时亮块按速度拉伸、松手过冲回弹（QQ 弹弹）；文字黑字/灰字随选中切换。轻点与拖动都判定，松手才回调。
 */
@Composable
fun SplitToggleChip(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onLabel: String = "开",
    offLabel: String = "关",
) {
    val density = LocalDensity.current
    val latestChecked by rememberUpdatedState(checked)
    val latestOn by rememberUpdatedState(onCheckedChange)
    BoxWithConstraints(
        modifier = modifier
            .height(ButtonDefaults.CompactButtonHeight)
            .clip(RoundedCornerShape(50))
            .background(SurfaceHigh),
    ) {
        val half = maxWidth / 2
        val halfPx = with(density) { half.toPx() }
        val pad = 3.dp
        val padPx = with(density) { pad.toPx() }
        var dragX by remember { mutableFloatStateOf(0f) }
        var dragging by remember { mutableStateOf(false) }
        var dragIdx by remember { mutableIntStateOf(if (checked) 0 else 1) }
        var dragVel by remember { mutableFloatStateOf(0f) }
        var pressed by remember { mutableStateOf(false) }
        val bouncy = LocalBouncy.current
        // QQ 弹弹：按下先摊开，拖动中按瞬时速度拉伸，松手低阻尼 spring 过冲回弹；拉满档幅度翻倍。
        val jelly by animateFloatAsState(
            targetValue = if (!pressed) 0f
                else if (dragging) (dragVel / (if (bouncy) 6.5f else 16f)).coerceIn(
                    -(if (bouncy) 0.9f else 0.4f), if (bouncy) 0.9f else 0.4f)
                else (if (bouncy) 0.6f else 0.26f),
            animationSpec = if (pressed) snap() else spring(
                dampingRatio = if (bouncy) 0.12f else 0.28f,
                stiffness = if (bouncy) Spring.StiffnessLow else Spring.StiffnessMedium,
            ),
            label = "splitJelly",
        )

        val thumbX by animateFloatAsState(
            targetValue = if (dragging) dragX else if (checked) 0f else halfPx,
            animationSpec = if (dragging) snap() else spring(
                dampingRatio = 0.5f,
                stiffness = Spring.StiffnessMediumLow,
            ),
            label = "splitThumb",
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset { IntOffset(thumbX.roundToInt() + padPx.roundToInt(), padPx.roundToInt()) }
                .size(width = half - pad * 2, height = ButtonDefaults.CompactButtonHeight - pad * 2)
                .clip(RoundedCornerShape(50))
                .background(Lime)
                .graphicsLayer {
                    val j = kotlin.math.abs(jelly)
                    scaleX = 1f + j
                    scaleY = 1f - j * 0.5f
                    transformOrigin = TransformOrigin(if (jelly >= 0f) 0f else 1f, 0.5f)
                },
        )
        val activeIndex = if (dragging) dragIdx else if (checked) 0 else 1
        Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            SegLabel(onLabel, activeIndex == 0, Color.Black, TextMuted, Modifier.weight(1f))
            SegLabel(offLabel, activeIndex == 1, Color.Black, TextMuted, Modifier.weight(1f))
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(halfPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downX = down.position.x
                        var lastX = downX
                        val slop = viewConfiguration.touchSlop
                        var isDragging = false
                        pressed = true
                        dragX = if (latestChecked) 0f else halfPx
                        dragIdx = if (latestChecked) 0 else 1
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                val on = if (isDragging) dragX > halfPx / 2f else (downX / halfPx).toInt() == 0
                                dragIdx = if (on) 0 else 1
                                dragging = false
                                dragVel = 0f
                                pressed = false
                                if (on != latestChecked) latestOn(on)
                                change.consume()
                                break
                            }
                            if (!isDragging && abs(change.position.x - downX) > slop) {
                                isDragging = true
                                dragging = true
                            }
                            if (isDragging) {
                                change.consume()
                                val dx = change.position.x - lastX
                                dragX = (dragX + dx).coerceIn(0f, halfPx)
                                dragVel = dx
                                lastX = change.position.x
                                dragIdx = if (dragX > halfPx / 2f) 0 else 1
                            }
                        }
                        if (isDragging) dragging = false
                        pressed = false
                    }
                },
        )
    }
}

// ---------- SegmentedSlider（N 段滑块：内缩胶囊亮块随选中滑动） ----------

/**
 * N 段分段滑块：SurfaceHigh 胶囊轨道 + 内缩的 Lime 圆角亮块（四周留 3dp，独立成胶囊），选中段黑字、其余灰字。
 * 可轻点、可拖动，松手才判定；亮块跟手，拖动时按速度拉伸、松手过冲回弹（QQ 弹弹），无扫光。
 *
 * @param labels 各段文字（按左右顺序） @param selectedIndex 当前选中段下标
 */
@Composable
fun SegmentedSlider(
    labels: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val count = labels.size.coerceAtLeast(1)
    val safeIndex = selectedIndex.coerceIn(0, count - 1)
    val density = LocalDensity.current
    val latestSelected by rememberUpdatedState(safeIndex)
    val latestOnSelected by rememberUpdatedState(onSelected)

    BoxWithConstraints(
        modifier = modifier
            .height(ButtonDefaults.CompactButtonHeight)
            .clip(RoundedCornerShape(50))
            .background(SurfaceHigh),
    ) {
        val segment = maxWidth / count
        val segmentPx = with(density) { segment.toPx() }
        val pad = 3.dp
        val padPx = with(density) { pad.toPx() }

        var dragLeft by remember { mutableFloatStateOf(0f) }
        var dragging by remember { mutableStateOf(false) }
        var dragIndex by remember { mutableIntStateOf(safeIndex) }
        var dragVel by remember { mutableFloatStateOf(0f) }
        var pressed by remember { mutableStateOf(false) }
        val bouncy = LocalBouncy.current
        // QQ 弹弹：按下先摊开，拖动中按瞬时速度拉伸，松手低阻尼 spring 过冲回弹；拉满档幅度翻倍。
        val jelly by animateFloatAsState(
            targetValue = if (!pressed) 0f
                else if (dragging) (dragVel / (if (bouncy) 6.5f else 16f)).coerceIn(
                    -(if (bouncy) 0.9f else 0.4f), if (bouncy) 0.9f else 0.4f)
                else (if (bouncy) 0.6f else 0.26f),
            animationSpec = if (pressed) snap() else spring(
                dampingRatio = if (bouncy) 0.12f else 0.28f,
                stiffness = if (bouncy) Spring.StiffnessLow else Spring.StiffnessMedium,
            ),
            label = "segJelly",
        )

        // 滑块左边缘：拖动时跟手（snap），静止时 spring 吸附到段位置。
        val left by animateFloatAsState(
            targetValue = if (dragging) dragLeft else segmentPx * safeIndex,
            animationSpec = if (dragging) snap() else spring(
                dampingRatio = 0.78f,
                stiffness = Spring.StiffnessMediumLow,
            ),
            label = "segLeft",
        )

        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset { IntOffset(left.roundToInt() + padPx.roundToInt(), padPx.roundToInt()) }
                .size(width = segment - pad * 2, height = ButtonDefaults.CompactButtonHeight - pad * 2)
                .clip(RoundedCornerShape(50))
                .background(Lime)
                .graphicsLayer {
                    val j = kotlin.math.abs(jelly)
                    scaleX = 1f + j
                    scaleY = 1f - j * 0.5f
                    transformOrigin = TransformOrigin(if (jelly >= 0f) 0f else 1f, 0.5f)
                },
        )

        Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            labels.forEachIndexed { i, label ->
                val activeNow = if (dragging) i == dragIndex else i == safeIndex
                SegLabel(
                    label,
                    activeNow,
                    Color.Black,
                    TextMuted,
                    Modifier.weight(1f),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(count, segmentPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downX = down.position.x
                        var lastX = downX
                        val slop = viewConfiguration.touchSlop
                        var isDragging = false
                        pressed = true
                        dragLeft = segmentPx * latestSelected
                        dragIndex = latestSelected
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                // 松手判定：拖动看滑块左边缘四舍五入；轻点看落点所在段（floor）。
                                val idx = if (isDragging) {
                                    (dragLeft / segmentPx).roundToInt()
                                } else {
                                    (downX / segmentPx).toInt()
                                }.coerceIn(0, count - 1)
                                dragIndex = idx
                                dragging = false
                                dragVel = 0f
                                pressed = false
                                if (idx != latestSelected) latestOnSelected(idx)
                                change.consume()
                                break
                            }
                            if (!isDragging && abs(change.position.x - downX) > slop) {
                                isDragging = true
                                dragging = true
                            }
                            if (isDragging) {
                                change.consume()
                                val dx = change.position.x - lastX
                                dragLeft = (dragLeft + dx)
                                    .coerceIn(0f, segmentPx * (count - 1))
                                dragVel = dx
                                lastX = change.position.x
                                dragIndex = (dragLeft / segmentPx).roundToInt().coerceIn(0, count - 1)
                            }
                        }
                        if (isDragging) dragging = false
                        pressed = false
                    }
                },
        )
    }
}

/** 分段/开关里的文字：激活时黑字，未激活灰字，颜色随状态渐变。 */
@Composable
private fun SegLabel(
    text: String,
    active: Boolean,
    activeColor: Color,
    idleColor: Color,
    modifier: Modifier = Modifier,
) {
    val color by animateColorAsState(
        targetValue = if (active) activeColor else idleColor,
        animationSpec = tween(durationMillis = 160),
        label = "segLabel",
    )
    Box(modifier.fillMaxHeight(), contentAlignment = Alignment.Center) {
        Text(
            text,
            color = color,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ---------- PositionIndicator（底部页码点） ----------

@Composable
fun PositionIndicator(current: Int, total: Int, modifier: Modifier = Modifier) {
    val safeTotal = total.coerceAtLeast(1)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(safeTotal) { i ->
            Box(
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .size(if (i == current % safeTotal) 8.dp else 5.dp)
                    .background(if (i == current % safeTotal) Lime else TextMuted.copy(alpha = 0.4f), CircleShape)
            )
        }
    }
}

// ---------- OptionsMenu（列表型选项菜单） ----------

@Composable
fun OptionsMenu(
    visible: Boolean,
    title: String,
    options: List<Pair<String, () -> Unit>>,
    onDismiss: () -> Unit,
) {
    if (!visible) return
    Dialog(visible = visible, onDismissRequest = onDismiss) {
        // 圆形表盘上普通 Column 不可滚动，7 个选项会被屏幕上下边缘裁掉、底部按钮永远点不到。
        // 改用 ScalingLazyColumn 支持滚轮；上下留 contentPadding，让首尾项能滚到表盘中央完整显示。
        ScalingLazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                // 长文件名（无空格）会撑破对话框；限制行数+省略号避免溢出。
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            items(options.size) { index ->
                val (label, action) = options[index]
                // 必须先执行 action 再 dismiss：action 里读取 actionTarget/selection 等由本菜单负责清空的状态，
                // 若先 dismiss 会把它们置空，导致「删除/上传」等选项点了没反应。
                Card(onClick = { action(); onDismiss() }, modifier = Modifier.fillMaxWidth().iosPress()) {
                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// ---------- 文件类型徽标 ----------

@Composable
fun FileTypeBadge(item: PanItem, modifier: Modifier = Modifier) {
    // 图片文件：有缩略图地址时优先显示真实缩略图（Coil 已配内存+磁盘缓存，滚动/回看秒显），
    // 加载中或失败回退到 Win11 矢量图标，绝不白屏。其余类型仍用矢量图标。
    if (item.category == PanCategory.IMAGE && !item.thumbUrl.isNullOrBlank()) {
        Box(modifier = modifier.size(30.dp), contentAlignment = Alignment.Center) {
            Win11FileIcon(item.category, name = item.name)
            AsyncImage(
                model = item.thumbUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(30.dp).clip(RoundedCornerShape(6.dp)),
                error = null,
                placeholder = null,
            )
        }
    } else {
        Win11FileIcon(item.category, name = item.name, modifier)
    }
}

/**
 * 本地图片缩略图：给定绝对路径显示真实图片，加载失败回退到矢量图标。
 * 非图片或无路径时只显示图标。
 */
@Composable
fun LocalFileThumb(
    absolutePath: String?,
    name: String,
    isDir: Boolean,
    modifier: Modifier = Modifier,
) {
    val category = categoryFor(name, isDir)
    if (category == PanCategory.IMAGE && !absolutePath.isNullOrBlank()) {
        Box(modifier = modifier.size(30.dp), contentAlignment = Alignment.Center) {
            Win11FileIcon(category, name = name)
            AsyncImage(
                model = File(absolutePath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(30.dp).clip(RoundedCornerShape(6.dp)),
                error = null,
                placeholder = null,
            )
        }
    } else {
        Win11FileIcon(category, name = name, modifier)
    }
}

// ---------- 列表项（每屏 1–2 条信息） ----------

@Composable
fun PanListItem(
    item: PanItem,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    onLongClick: (() -> Unit)? = null,
) {
    val border = if (selected) androidx.compose.foundation.BorderStroke(2.dp, Lime) else null
    Card(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.fillMaxWidth().iosPress(pressedScale = 0.96f),
        colors = CardDefaults.cardColors(containerColor = if (selected) SurfaceHigh else MaterialTheme.colorScheme.surfaceContainer),
        border = border,
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            FileTypeBadge(item)
            Spacer(Modifier.size(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
                Text(itemSubtitle(item), style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
            }
            Spacer(Modifier.size(6.dp))
            if (selected) {
                Win11CheckIcon(Modifier.size(20.dp), tint = Lime)
            } else if (item.isDir) {
                Win11ChevronRightIcon(Modifier.size(18.dp), tint = TextMuted)
            }
        }
    }
}

// ---------- 滑动删除 + 撤销（SwipeToDismissBox） ----------

@Composable
fun SwipeToDismissItem(
    onDismissed: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val state = rememberSwipeToDismissBoxState()
    LaunchedEffect(state.currentValue) {
        if (state.currentValue == SwipeToDismissValue.Dismissed) onDismissed()
    }
    SwipeToDismissBox(state = state, modifier = modifier, content = { isBackground ->
        if (isBackground) {
            // 背景层与前景卡片同尺寸、同内边距、同圆角，静止时完全被前景盖住（修复红色底边缘外露）。
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.errorDim, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text("删除", color = MaterialTheme.colorScheme.onError, modifier = Modifier.padding(16.dp))
            }
        } else {
            content()
        }
    })
}

// ---------- 状态占位（加载 / 空 / 错误 / 离线） ----------

@Composable
fun StatePane(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        icon()
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted, textAlign = TextAlign.Center)
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(12.dp))
            PanChip(actionLabel, selected = true, onClick = onAction)
        }
    }
}

/** 加载态：花瓣/齿轮变形进度条（持续蠕动 + 高亮段流动）+ 文案。 */
@Composable
fun LoadingState(label: String = "加载中…") {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        PanLoadingIndicator()
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = TextMuted, textAlign = TextAlign.Center)
    }
}
@Composable fun EmptyState(label: String = "这里空空如也") = StatePane(
    icon = { Win11EmptyIcon(Modifier.size(52.dp), tint = TextMuted) },
    title = label,
)
@Composable fun ErrorState(message: String, onRetry: (() -> Unit)? = null, onLogin: (() -> Unit)? = null) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        StatePane(
            icon = { Win11ErrorIcon(Modifier.size(52.dp)) },
            title = "出错了", subtitle = message,
            actionLabel = if (onRetry != null) "重试" else null, onAction = onRetry,
        )
        if (onLogin != null) {
            Spacer(Modifier.height(8.dp))
            PanChip("重新登录", onClick = onLogin)
        }
    }
}
@Composable fun OfflineState(onRetry: () -> Unit) = StatePane(
    icon = { Win11OfflineIcon(Modifier.size(52.dp)) },
    title = "当前处于离线状态", subtitle = "请检查网络连接", actionLabel = "重试", onAction = onRetry,
)
