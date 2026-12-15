package com.panwear.watch.ui.screens

import androidx.compose.animation.animateContentSize
import com.panwear.watch.ui.i18n.tx
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.rotate

import androidx.compose.foundation.layout.width

import androidx.compose.foundation.layout.Spacer

import com.panwear.watch.ui.components.ButtonIcon

import com.panwear.watch.R

import com.panwear.watch.ui.components.RoundToast
import com.panwear.watch.ui.components.iosPress

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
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
import com.panwear.watch.data.model.ShareRecord
import com.panwear.watch.ui.components.ErrorState
import com.panwear.watch.ui.components.LoadingState
import com.panwear.watch.ui.components.PanChip
import com.panwear.watch.ui.components.rememberControlGlass
import com.panwear.watch.ui.theme.Coral
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.SurfaceHigh
import com.panwear.watch.ui.theme.TextMuted
import com.panwear.watch.ui.viewmodel.ShareManageViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ShareManageScreen(
    onBack: () -> Unit,
    vm: ShareManageViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val listState = rememberScalingLazyListState()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var cancelTarget by remember { mutableStateOf<ShareRecord?>(null) }

    LaunchedEffect(Unit) { vm.load() }

    PanScreenScaffold(scrollState = listState, edgeButton = { EdgeBack(onBack) }) { padding ->
        ScalingLazyColumn(state = listState, contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text(tx("管理分享"), style = MaterialTheme.typography.titleLarge, color = Lime, modifier = Modifier.weight(1f))
                    PanChip(tx("刷新"), iconRes = R.drawable.ic_win11_refresh) { vm.load() }
                }
            }
            when {
                state.isLoading -> item { LoadingState(tx("正在读取分享列表…")) }
                state.error != null -> item {
                    ErrorState(state.error ?: tx("出错了"), onRetry = { vm.clearError(); vm.load() }, onLogin = { onBack() })
                }
                state.items.isEmpty() -> item {
                    Text(
                        tx("还没有创建过分享\n去浏览页长按选中文件试试"),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
                else -> items(state.items.size, key = { state.items[it].shareId }) { idx ->
                    val record = state.items[idx]
                    ShareRecordCard(
                        record = record,
                        onCopyLink = {
                            if (record.link.isBlank()) {
                                RoundToast.show(tx("分享链接还没查到，稍后刷新重试"))
                            } else {
                                // 复制完整可用链接：有提取码时拼上 ?pwd=
                                val full = if (record.pwd != null) "${record.link}?pwd=${record.pwd}" else record.link
                                clipboard.setText(AnnotatedString(full))
                                RoundToast.show(tx("已复制链接{0}", if (record.pwd != null) tx("（含提取码）") else ""))
                            }
                        },
                        onCopyPwd = {
                            record.pwd?.let {
                                clipboard.setText(AnnotatedString(it))
                                RoundToast.show(tx("已复制提取码 {0}", it))
                            }
                        },
                        onCancel = { cancelTarget = record },
                    )
                }
            }
        }
    }

    cancelTarget?.let { target ->
        GlassAlertDialog(
            visible = true,
            onDismissRequest = { cancelTarget = null },
            confirmButton = {
                Button(onClick = {
                    vm.cancel(target.shareId)
                    cancelTarget = null
                }, modifier = Modifier.iosPress()) { Text(tx("确认取消"), color = Coral) }
            },
            title = { Text(tx("取消分享？"), color = Coral) },
            text = { Text(tx("{0}\n取消后链接立即失效", target.fileName), style = MaterialTheme.typography.bodySmall) },
        )
    }
}

@Composable
private fun ShareRecordCard(
    record: ShareRecord,
    onCopyLink: () -> Unit,
    onCopyPwd: () -> Unit,
    onCancel: () -> Unit,
) {
    // 默认收起：卡片只显示分享名称/路径/提取码；按下卡片才展开操作按钮，
    // 避免常驻按钮把「取消」挤到表盘圆弧外被裁掉。
    var expanded by remember { mutableStateOf(false) }
    // 箭头与高度都用中低阻尼 spring，轻微回弹一次即停，与全应用收敛后的手感一致。
    val arrow by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow),
        label = "share_expand_arrow",
    )
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp).animateContentSize(
            animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow),
        ),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val cardShape = CardDefaults.shape
        Card(
            onClick = { expanded = !expanded },
            modifier = Modifier
                .fillMaxWidth()
                .iosPress(pressedScale = 0.96f)
                .then(rememberControlGlass(cardShape, solid = MaterialTheme.colorScheme.surfaceContainer)),
            shape = cardShape,
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        ) {
            Row(
                Modifier.padding(horizontal = 10.dp, vertical = 8.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        record.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (record.isExpired) TextMuted else Lime,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        recordSubtitle(record),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(4.dp))
                ButtonIcon(
                    R.drawable.ic_win11_chevron,
                    tint = TextMuted,
                    modifier = Modifier.rotate(arrow),
                    size = 16.dp,
                )
            }
        }
        if (expanded) {
            // 所有按钮一律用 weight 分配宽度，避免固定 dp 在窄圆屏上横向溢出
            Button(onClick = onCopyLink, modifier = Modifier.fillMaxWidth().iosPress()) {
                ButtonIcon(R.drawable.ic_win11_copy, tint = MaterialTheme.colorScheme.onPrimary)
                Spacer(Modifier.width(6.dp))
                Text(tx("复制链接"))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (record.pwd != null) {
                    Button(onClick = onCopyPwd, modifier = Modifier.weight(1f).iosPress()) { Text(record.pwd) }
                }
                Button(onClick = onCancel, modifier = Modifier.weight(1f).iosPress()) { Text(tx("取消"), color = Coral) }
            }
        }
    }
}

private fun recordSubtitle(record: ShareRecord): String = buildList {
    add(record.path)
    if (record.pwd != null) add(tx("提取码 {0}", record.pwd))
    add(
        when {
            record.isExpired -> tx("已失效")
            record.expiredTime <= 0 -> tx("永久有效")
            else -> tx("至 ") + SimpleDateFormat("yy-MM-dd", Locale.getDefault()).format(Date(record.expiredTime * 1000))
        } + tx(" · 浏览{0}次", record.viewCount),
    )
}.joinToString("\n")
