package com.panwear.watch.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.panwear.watch.data.model.LoginMode
import com.panwear.watch.ui.components.PanChip
import com.panwear.watch.ui.components.SplitToggleChip
import com.panwear.watch.ui.theme.Coral
import com.panwear.watch.ui.theme.TextMuted
import com.panwear.watch.ui.viewmodel.SettingsViewModel

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onLogin: () -> Unit,
    vm: SettingsViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val listState = rememberScalingLazyListState()

    // 登录日志：从应用私有目录读取 weblogin_log.txt / crash.txt 的末尾内容。
    val context = androidx.compose.ui.platform.LocalContext.current
    var showLog by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var logText by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("点击上方按钮加载日志") }
    androidx.compose.runtime.LaunchedEffect(showLog) {
        if (showLog) {
            logText = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val readTail = { name: String, max: Int ->
                    runCatching {
                        val f = java.io.File(context.filesDir, name)
                        if (f.exists()) f.readText().takeLast(max) else "（$name 不存在）"
                    }.getOrDefault("（读取 $name 失败）")
                }
                "── weblogin_log.txt ──\n" + readTail("weblogin_log.txt", 2000) +
                    "\n\n── crash.txt ──\n" + readTail("crash.txt", 1000)
            }
        }
    }

    ScreenScaffold(
        scrollState = listState,
        edgeButton = { com.panwear.watch.ui.screens.EdgeBack(onBack) },
    ) { padding ->
        ScalingLazyColumn(state = listState, contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            item { SectionTitle("数据源") }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text("体验模式（Mock）", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    SplitToggleChip(checked = state.useMock, onCheckedChange = vm::setUseMock, modifier = Modifier.width(120.dp))
                }
            }
            item { SectionTitle("登录") }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text("登录方式", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    SplitToggleChip(
                        checked = state.loginMode == LoginMode.DEVICE_CODE,
                        onCheckedChange = { vm.setLoginMode(if (it) LoginMode.DEVICE_CODE else LoginMode.WATCH_WEBVIEW) },
                        onLabel = "设备码", offLabel = "手表登录",
                        modifier = Modifier.width(140.dp),
                    )
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    if (state.isLoggedIn) {
                        PanChip("退出登录", onClick = { vm.logout() }, modifier = Modifier.fillMaxWidth())
                    } else {
                        PanChip("去登录", selected = true, onClick = onLogin, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            item { SectionTitle("传输") }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text("并发数", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    SplitToggleChip(checked = state.concurrency == 2, onCheckedChange = { vm.setConcurrency(if (it) 2 else 1) }, onLabel = "2", offLabel = "1", modifier = Modifier.width(100.dp))
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text("分片大小", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Row {
                        PanChip("1M", selected = state.chunkSizeMb == 1) { vm.setChunkSizeMb(1) }
                        PanChip("4M", selected = state.chunkSizeMb == 4) { vm.setChunkSizeMb(4) }
                        PanChip("8M", selected = state.chunkSizeMb == 8) { vm.setChunkSizeMb(8) }
                    }
                }
            }
            item { SectionTitle("关于") }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text("腕盘 v1.2.3（手表独立版）", style = MaterialTheme.typography.titleMedium)
                    Text("零 Google 框架依赖，登录与使用全程在手表完成。数据来自 pan.baidu.com / openapi.baidu.com 的 Web 接口，接口随时可能调整，仅限个人学习与合规使用。", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    Spacer(Modifier.height(8.dp))
                    PanChip(if (showLog) "收起登录日志" else "查看登录日志", onClick = { showLog = !showLog }, modifier = Modifier.fillMaxWidth())
                    if (showLog) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            logText,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("账号风险提示", style = MaterialTheme.typography.labelMedium, color = Coral)
                    Text("BDUSS/STOKEN 等同登录态，请勿泄露。设备码模式的 SecretKey 若打包进 APK 无法保密，正式发布应改用服务端代理。", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }
        }
    }
}

@Composable
fun EdgeBack(onBack: () -> Unit) {
    androidx.wear.compose.material3.TextButton(onClick = onBack) { Text("返回") }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
}
