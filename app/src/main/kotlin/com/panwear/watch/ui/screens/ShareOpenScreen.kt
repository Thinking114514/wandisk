package com.panwear.watch.ui.screens

import com.panwear.watch.R

import com.panwear.watch.ui.components.RoundToast

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import com.panwear.watch.ui.theme.PanScreenScaffold
import androidx.wear.compose.material3.Text
import com.panwear.watch.ui.components.EmptyState
import com.panwear.watch.ui.components.ErrorState
import com.panwear.watch.ui.components.LoadingState
import com.panwear.watch.ui.components.PanChip
import com.panwear.watch.ui.components.PanListItem
import com.panwear.watch.ui.components.rememberRemoteInputLauncher
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.TextMuted

/**
 * 打开分享：粘贴别人的百度网盘分享链接（可带提取码），浏览内容并下载到手表。
 * 手表输入用系统 RemoteInput（键盘/语音），不自绘输入框。
 */
@Composable
fun ShareOpenScreen(
    onBack: () -> Unit,
    vm: com.panwear.watch.ui.viewmodel.ShareOpenViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val listState = rememberScalingLazyListState()
    val context = LocalContext.current
    val linkInput = rememberRemoteInputLauncher("粘贴分享链接") { vm.open(it) }
    val pwdInput = rememberRemoteInputLauncher("输入4位提取码") { vm.submitPwd(it) }

    LaunchedEffect(Unit) {
        vm.messages.collect { msg -> RoundToast.show(msg) }
    }

    PanScreenScaffold(scrollState = listState, edgeButton = { EdgeBack(onBack) }) { padding ->
        ScalingLazyColumn(state = listState, contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text("打开分享", style = MaterialTheme.typography.titleLarge, color = Lime)
                    if (state.surlKey.isNotBlank()) {
                        Text(
                            "1${state.surlKey}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
            when {
                // 未打开链接：输入入口
                state.surlKey.isBlank() -> item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                        Text(
                            "粘贴 pan.baidu.com/s/1… 分享链接（可带 ?pwd=提取码）",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                        )
                        Spacer(Modifier.height(10.dp))
                        PanChip("粘贴链接", iconRes = R.drawable.ic_win11_link, selected = true, onClick = linkInput, modifier = Modifier.fillMaxWidth())
                    }
                }
                state.isLoading -> item { LoadingState("读取分享中…") }
                else -> {
                    state.error?.let { err ->
                        item { ErrorState(err, onRetry = { vm.reset(); linkInput() }) }
                    }
                    if (state.needsPwd) {
                        item { PanChip("输入提取码", iconRes = R.drawable.ic_win11_lock, selected = true, onClick = pwdInput, modifier = Modifier.fillMaxWidth()) }
                    }
                    // 分享内层级 >1：先在分享内返回上一级
                    if (state.pathStack.size > 1) {
                        item { PanChip("返回上一级", iconRes = R.drawable.ic_win11_up, onClick = { vm.goUp() }, modifier = Modifier.fillMaxWidth()) }
                    }
                    if (state.items.isEmpty() && state.error == null && !state.needsPwd) {
                        item { EmptyState("分享内容为空") }
                    }
                    items(state.items.size) { i ->
                        val item = state.items[i]
                        PanListItem(
                            item = item,
                            onClick = { if (item.isDir) vm.enterDir(item) else vm.download(item) },
                            modifier = Modifier.padding(horizontal = 6.dp),
                        )
                    }
                    if (state.pathStack.isNotEmpty()) {
                        item { PanChip("换个链接", iconRes = R.drawable.ic_win11_link, onClick = { vm.reset(); linkInput() }, modifier = Modifier.fillMaxWidth()) }
                    }
                }
            }
        }
    }
}
