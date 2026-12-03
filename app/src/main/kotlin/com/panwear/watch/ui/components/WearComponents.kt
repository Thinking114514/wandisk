package com.panwear.watch.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.SwipeToDismissValue
import androidx.wear.compose.foundation.rememberSwipeToDismissBoxState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.Dialog
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SwipeToDismissBox
import androidx.wear.compose.material3.Text
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import com.panwear.watch.data.model.PanCategory
import com.panwear.watch.data.model.PanItem
import com.panwear.watch.ui.theme.Coral
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.Sky
import com.panwear.watch.ui.theme.SurfaceHigh
import com.panwear.watch.ui.theme.TextMuted
import com.panwear.watch.util.categoryBadge
import com.panwear.watch.util.itemSubtitle

// ---------- Chip（Material3 Button：选中 Lime / 未选 SurfaceHigh，药丸形紧凑款） ----------

@Composable
fun PanChip(
    text: String,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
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
        modifier = modifier.height(ButtonDefaults.CompactButtonHeight),
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
    ) {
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

// ---------- SplitToggleChip（分段开关：Lime 亮块随选中在两段之间滑动） ----------

@Composable
fun SplitToggleChip(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onLabel: String = "开",
    offLabel: String = "关",
) {
    BoxWithConstraints(
        modifier = modifier
            .height(ButtonDefaults.CompactButtonHeight)
            .clip(RoundedCornerShape(50))
            .background(SurfaceHigh),
    ) {
        val half = maxWidth / 2
        // 滑动指示块：选中「开」时贴左侧，「关」时滑到右侧，带缓动动画。
        val thumbX by animateDpAsState(
            targetValue = if (checked) 0.dp else half,
            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
            label = "splitThumb",
        )
        Box(
            modifier = Modifier
                .offset(x = thumbX)
                .width(half)
                .fillMaxHeight()
                .clip(RoundedCornerShape(50))
                .background(Lime),
        )
        Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            SplitSegment(onLabel, active = checked, modifier = Modifier.weight(1f)) { onCheckedChange(true) }
            SplitSegment(offLabel, active = !checked, modifier = Modifier.weight(1f)) { onCheckedChange(false) }
        }
    }
}

/** 分段开关的单段文字，激活时黑字（在 Lime 上），否则灰字，颜色随切换渐变。 */
@Composable
private fun SplitSegment(text: String, active: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val color by animateColorAsState(
        targetValue = if (active) Color.Black else TextMuted,
        animationSpec = tween(durationMillis = 150),
        label = "segmentText",
    )
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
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
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(8.dp))
            options.forEach { (label, action) ->
                Card(onClick = { onDismiss(); action() }, modifier = Modifier.fillMaxWidth()) {
                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

// ---------- 文件类型徽标 ----------

@Composable
fun FileTypeBadge(item: PanItem, modifier: Modifier = Modifier) {
    val color = when (item.category) {
        PanCategory.FOLDER -> Sky
        PanCategory.IMAGE -> Lime
        PanCategory.VIDEO -> Coral
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Box(
        modifier = modifier.size(34.dp).background(color, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(categoryBadge(item), color = Color.Black, style = MaterialTheme.typography.labelSmall, maxLines = 1)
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
        modifier = modifier.fillMaxWidth(),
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
                Text("✓", color = Lime, style = MaterialTheme.typography.titleMedium)
            } else if (item.isDir) {
                Text("›", color = TextMuted, style = MaterialTheme.typography.titleLarge)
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
    emoji: String,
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
        Text(emoji, style = MaterialTheme.typography.displaySmall)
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

@Composable fun LoadingState(label: String = "加载中…") = StatePane("⏳", label)
@Composable fun EmptyState(label: String = "这里空空如也") = StatePane("🗂", label)
@Composable fun ErrorState(message: String, onRetry: (() -> Unit)? = null, onLogin: (() -> Unit)? = null) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        StatePane("⚠️", "出错了", message, actionLabel = if (onRetry != null) "重试" else null, onAction = onRetry)
        if (onLogin != null) {
            Spacer(Modifier.height(8.dp))
            PanChip("重新登录", onClick = onLogin)
        }
    }
}
@Composable fun OfflineState(onRetry: () -> Unit) = StatePane("📡", "当前处于离线状态", "请检查网络连接", "重试", onRetry)
