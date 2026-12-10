package com.panwear.watch.ui.screens

import com.panwear.watch.R

import androidx.compose.foundation.Image
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.background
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.MaterialTheme
import com.panwear.watch.ui.theme.PanScreenScaffold
import androidx.wear.compose.material3.Text
import com.panwear.watch.data.model.VipLevel
import com.panwear.watch.ui.components.ErrorState
import com.panwear.watch.ui.components.iosPress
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
    vm: HomeViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val listState = rememberScalingLazyListState()
    PanScreenScaffold(scrollState = listState) { padding ->
        ScalingLazyColumn(state = listState, contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            item { HomeHeader(state, onLogin = onLogin, onRetry = { vm.refresh() }) }
            // 主页统一「一行一个」整行大卡：圆表两列会把标题挤成单字（marquee 中间帧），
            // 整行后标题/副标题完整显示，Win11 图标也有足够空间不被压小。
            item { MenuCard("浏览文件", "查看我的网盘", Lime, com.panwear.watch.R.drawable.ic_win11_browse) { onBrowse("/") } }
            item { MenuCard("搜索", "手表键盘 / 语音", Sky, com.panwear.watch.R.drawable.ic_win11_search) { onSearch() } }
            item { MenuCard("传输队列", "下载与上传", Coral, com.panwear.watch.R.drawable.ic_win11_transfer) { onTransfers() } }
            item { MenuCard("本地下载", "打开已下载", Lime, com.panwear.watch.R.drawable.ic_win11_local) { onLocalFiles() } }
            item { MenuCard("文件管理", "浏览手表存储 · 选文件上传", Sky, com.panwear.watch.R.drawable.ic_win11_folder) { onFileManager() } }
            item { MenuCard("收藏", "已收藏", Lime, com.panwear.watch.R.drawable.ic_win11_favorite) { onFavorites() } }
            item { MenuCard("最近", "打开记录", Sky, com.panwear.watch.R.drawable.ic_win11_recent) { onRecents() } }
            item { MenuCard("回收站", "恢复 / 删除", Coral, com.panwear.watch.R.drawable.ic_win11_delete) { onTrash() } }
            item { MenuCard("容量", "空间使用", Lime, com.panwear.watch.R.drawable.ic_win11_capacity) { onCapacity() } }
            item { MenuCard("打开分享", "链接 · 提取码 · 下载", Lime, com.panwear.watch.R.drawable.ic_win11_openshare) { onShareOpen() } }
            item { MenuCard("管理分享", "链接 · 提取码 · 取消", Coral, com.panwear.watch.R.drawable.ic_win11_manageshare) { onShareManage() } }
            item { MenuCard("设置", "登录方式 · 并发 · 缓存", Sky, com.panwear.watch.R.drawable.ic_win11_settings) { onSettings() } }
            item {
                if (state.isLoggedIn) PanChip("切换账号 / 登录", iconRes = R.drawable.ic_win11_login, onClick = onLogin, modifier = Modifier.fillMaxWidth())
                else PanChip("登录百度网盘", iconRes = R.drawable.ic_win11_login, selected = true, onClick = onLogin, modifier = Modifier.fillMaxWidth())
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
                PanChip("去登录", iconRes = R.drawable.ic_win11_login, selected = true, onClick = onLogin, modifier = Modifier.fillMaxWidth())
            }
            state.error != null -> ErrorState(state.error?.message ?: "出错了", onRetry = onRetry, onLogin = onLogin)
            state.quota != null -> {
                val q = state.quota
                val ratio = q.usedRatio
                // 用户卡片：与关于页开发者卡片同款（圆形头像 + 名字 + 小字），显示当前百度账号。
                val account = state.account
                if (account != null) {
                    UserCard(account.displayName, account.avatarUrl, account.vipLevel)
                } else {
                    Text("百度网盘", style = MaterialTheme.typography.titleLarge, color = Lime)
                }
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

/** 用户资料卡片：圆形头像 + 昵称 + 会员标签，样式与关于页开发者卡片一致。 */
@Composable
private fun UserCard(displayName: String?, avatarUrl: String?, vipLevel: VipLevel) {
    val name = displayName?.takeIf { it.isNotBlank() } ?: "百度网盘用户"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(com.panwear.watch.ui.theme.SurfaceHigh)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 有头像 URL 用线圈加载（百度头像为公开 CDN），加载中/失败用主题色圆形占位。
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = "用户头像",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(44.dp).clip(CircleShape),
                error = painterResource(com.panwear.watch.R.drawable.ic_launcher),
                placeholder = painterResource(com.panwear.watch.R.drawable.ic_launcher),
            )
        } else {
            Image(
                painter = painterResource(com.panwear.watch.R.drawable.ic_launcher),
                contentDescription = "用户头像",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(44.dp).clip(CircleShape),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                name,
                style = MaterialTheme.typography.titleSmall,
                color = Lime,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                vipLabel(vipLevel),
                style = MaterialTheme.typography.bodySmall,
                color = when (vipLevel) {
                    VipLevel.SVIP, VipLevel.VIP -> Lime
                    else -> TextMuted
                },
                maxLines = 1,
            )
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
    Card(onClick = onClick, modifier = modifier.fillMaxWidth().iosPress(pressedScale = 0.96f)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (iconRes != null) {
                // 用 vector drawable + colorFilter 着色：系统级渲染，稳定可靠。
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
