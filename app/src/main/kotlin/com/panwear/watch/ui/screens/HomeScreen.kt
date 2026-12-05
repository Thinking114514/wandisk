package com.panwear.watch.ui.screens

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.panwear.watch.data.model.VipLevel
import com.panwear.watch.ui.components.ErrorState
import com.panwear.watch.ui.components.LoadingState
import com.panwear.watch.ui.components.PanChip
import com.panwear.watch.ui.theme.Coral
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.Sky
import com.panwear.watch.ui.theme.TextMuted
import com.panwear.watch.ui.viewmodel.HomeUiState
import com.panwear.watch.ui.viewmodel.HomeViewModel
import com.panwear.watch.util.formatBytes

@Composable
fun HomeScreen(
    onBrowse: (String) -> Unit,
    onSearch: () -> Unit,
    onTransfers: () -> Unit,
    onFavorites: () -> Unit,
    onRecents: () -> Unit,
    onTrash: () -> Unit,
    onCapacity: () -> Unit,
    onSettings: () -> Unit,
    onLogin: () -> Unit,
    vm: HomeViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val listState = rememberScalingLazyListState()
    ScreenScaffold(scrollState = listState) { padding ->
        ScalingLazyColumn(state = listState, contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            item { HomeHeader(state, onLogin = onLogin, onRetry = { vm.refresh() }) }
            item { MenuCard("浏览文件", "查看我的网盘", Lime) { onBrowse("/") } }
            item { MenuCard("搜索", "手表键盘 / 语音", Sky) { onSearch() } }
            item { MenuCard("传输队列", "下载与上传", Coral) { onTransfers() } }
            item { Row(Modifier.fillMaxWidth()) {
                MenuCard("收藏", "已收藏", Lime, Modifier.weight(1f)) { onFavorites() }
                Spacer(Modifier.width(8.dp))
                MenuCard("最近", "打开记录", Sky, Modifier.weight(1f)) { onRecents() }
            } }
            item { Row(Modifier.fillMaxWidth()) {
                MenuCard("回收站", "恢复 / 删除", Coral, Modifier.weight(1f)) { onTrash() }
                Spacer(Modifier.width(8.dp))
                MenuCard("容量", "空间使用", Lime, Modifier.weight(1f)) { onCapacity() }
            } }
            item { MenuCard("设置", "登录方式 · 并发 · 缓存", Sky) { onSettings() } }
            item {
                if (state.isLoggedIn) PanChip("切换账号 / 登录", onClick = onLogin, modifier = Modifier.fillMaxWidth())
                else PanChip("登录百度网盘", selected = true, onClick = onLogin, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun HomeHeader(state: HomeUiState, onLogin: () -> Unit, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        when {
            state.isLoading -> LoadingState("正在读取容量…")
            !state.isLoggedIn -> {
                // 「不登录继续」：未登录时给出干净的引导，不显示红字错误、也不伪造容量数据。
                Text("百度网盘", style = MaterialTheme.typography.titleLarge, color = Lime)
                Spacer(Modifier.height(6.dp))
                Text("未登录 · 登录后查看容量与文件", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                Spacer(Modifier.height(8.dp))
                PanChip("去登录", selected = true, onClick = onLogin, modifier = Modifier.fillMaxWidth())
            }
            state.error != null -> ErrorState(state.error?.message ?: "出错了", onRetry = onRetry, onLogin = onLogin)
            state.quota != null -> {
                val q = state.quota
                val ratio = q.usedRatio
                Text("百度网盘", style = MaterialTheme.typography.titleLarge, color = Lime)
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(10.dp).background(TextMuted.copy(alpha = 0.3f), RoundedCornerShape(50))) {
                    Box(Modifier.fillMaxWidth(ratio).height(10.dp).background(Lime, RoundedCornerShape(50)))
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${formatBytes(q.used)} / ${formatBytes(q.total)}", style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        vipLabel(q.vipLevel),
                        style = MaterialTheme.typography.labelSmall,
                        // 会员用 Lime 突出；普通/未获取用中性灰，不再一律红色（避免被误读成报错）。
                        color = when (q.vipLevel) {
                            VipLevel.SVIP, VipLevel.VIP -> Lime
                            else -> TextMuted
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

private fun vipLabel(v: VipLevel) = when (v) {
    VipLevel.SVIP -> "超级会员"
    VipLevel.VIP -> "会员"
    VipLevel.NORMAL -> "普通用户"
    VipLevel.UNKNOWN -> "会员未获取"
}

@Composable
private fun MenuCard(title: String, subtitle: String, accent: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
        }
    }
}
