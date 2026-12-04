package com.panwear.watch.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.panwear.watch.data.model.LoginMode
import com.panwear.watch.ui.components.PanChip
import com.panwear.watch.ui.components.SplitToggleChip
import com.panwear.watch.ui.theme.Coral
import com.panwear.watch.ui.theme.SurfaceHigh
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.TextMuted
import com.panwear.watch.ui.viewmodel.SettingsViewModel

@OptIn(ExperimentalLayoutApi::class)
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
    // WebView 环境自检结果（供侧载 WebView Provider 试验后判定是否生效）
    var webViewProbe by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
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
                    "\n\n── api_log.txt ──\n" + readTail("api_log.txt", 2500) +
                    "\n\n── crash.txt ──\n" + readTail("crash.txt", 1000)
            }
        }
    }

    ScreenScaffold(
        scrollState = listState,
        edgeButton = { EdgeBack(onBack) },
    ) { padding ->
        ScalingLazyColumn(state = listState, contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            item { SectionTitle("数据源") }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text("体验模式（Mock）", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
                    Spacer(Modifier.height(4.dp))
                    SplitToggleChip(checked = state.useMock, onCheckedChange = vm::setUseMock, onLabel = "开启", offLabel = "关闭", modifier = Modifier.fillMaxWidth())
                }
            }
            item { SectionTitle("登录") }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text("登录方式", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
                    Spacer(Modifier.height(4.dp))
                    SplitToggleChip(
                        checked = state.loginMode == LoginMode.DEVICE_CODE,
                        onCheckedChange = { vm.setLoginMode(if (it) LoginMode.DEVICE_CODE else LoginMode.WATCH_WEBVIEW) },
                        onLabel = "设备码", offLabel = "手表登录",
                        modifier = Modifier.fillMaxWidth(),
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
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text("并发数", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
                    Spacer(Modifier.height(4.dp))
                    SplitToggleChip(checked = state.concurrency == 2, onCheckedChange = { vm.setConcurrency(if (it) 2 else 1) }, onLabel = "2 个", offLabel = "1 个", modifier = Modifier.fillMaxWidth())
                }
            }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text("分片大小", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
                    Spacer(Modifier.height(4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        PanChip("1M", selected = state.chunkSizeMb == 1) { vm.setChunkSizeMb(1) }
                        PanChip("4M", selected = state.chunkSizeMb == 4) { vm.setChunkSizeMb(4) }
                        PanChip("8M", selected = state.chunkSizeMb == 8) { vm.setChunkSizeMb(8) }
                    }
                }
            }
            item { SectionTitle("主题颜色") }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    AccentPicker(state.accentColor, vm::setAccentColor)
                }
            }
            item { SectionTitle("关于") }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text("腕盘 v1.5.15（精简版）", style = MaterialTheme.typography.titleMedium)
                    Text("零 Google 框架依赖，登录与使用全程在手表完成。数据来自 pan.baidu.com / openapi.baidu.com 的 Web 接口，接口随时可能调整，仅限个人学习与合规使用。", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    Spacer(Modifier.height(8.dp))
                    PanChip("WebView 环境自检", onClick = { webViewProbe = probeWebView(context) }, modifier = Modifier.fillMaxWidth())
                    webViewProbe?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, style = MaterialTheme.typography.bodySmall, color = Lime, modifier = Modifier.fillMaxWidth())
                    }
                    Spacer(Modifier.height(6.dp))
                    PanChip(if (showLog) "收起登录日志" else "查看登录日志", onClick = { showLog = !showLog }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    PanChip("分享完整日志", onClick = { shareFullLog(context) }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    PanChip("清空日志", onClick = {
                        clearLogs(context)
                        logText = "日志已清空"
                    }, modifier = Modifier.fillMaxWidth())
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

/** 统一返回按钮：Material3 EdgeButton —— 贴屏幕底边、底边贴合圆形表盘弧线，主题主色 Lime 全应用统一。 */
@Composable
fun EdgeBack(onBack: () -> Unit, modifier: Modifier = Modifier) {
    EdgeButton(
        onClick = onBack,
        modifier = modifier,
        buttonSize = EdgeButtonSize.Small,
        colors = ButtonDefaults.buttonColors(
            containerColor = Lime,
            contentColor = Color.Black,
        ),
    ) {
        Text("← 返回")
    }
}

/** 参考样式统一配色：浅紫蓝底 + 深藏青文字。 */

/**
 * WebView 环境自检：供「侧载 WebView Provider」试验后判定是否生效。
 * 只读探测，不加载网页：
 *  1) 当前生效的 WebView 实现（getCurrentWebViewPackage）；
 *  2) 已安装的候选 provider 包（供核对包名是否与固件白名单匹配）；
 *  3) 真正 new 一个 WebView 看是否抛 UnsupportedOperationException。
 */
private fun probeWebView(context: android.content.Context): String {
    val sb = StringBuilder()
    val current = runCatching { android.webkit.WebView.getCurrentWebViewPackage() }.getOrNull()
    sb.appendLine("当前 WebView 实现：${current?.packageName ?: "null（系统未提供）"}")
    sb.appendLine("版本：${current?.versionName ?: "-"}")
    val pm = context.packageManager
    val candidates = listOf(
        "com.android.webview", "com.google.android.webview",
        "com.google.android.trichromelibrary", "com.android.chrome",
        "com.sec.android.app.sbrowser", "com.huawei.webview",
    )
    val installed = candidates.filter { pkg ->
        runCatching { pm.getPackageInfo(pkg, 0); true }.getOrDefault(false)
    }
    sb.appendLine("已安装候选包：${if (installed.isEmpty()) "无" else installed.joinToString(", ")}")
    // 关键判定：能否真正实例化 WebView（Wear OS 上通常抛 UnsupportedOperationException）
    val canCreate = runCatching {
        android.webkit.WebView(context).also { it.destroy() }
        true
    }.getOrElse { e ->
        sb.appendLine("实例化异常：${e.javaClass.simpleName}: ${e.message}")
        false
    }
    sb.appendLine("new WebView()：${if (canCreate) "成功 ✓ 网页登录可用" else "失败 ✗ 固件不支持 WebView"}")
    val result = sb.toString().trimEnd()
    // 同时写进 weblogin_log.txt，方便诊断日志导出时回看
    runCatching {
        java.io.File(context.filesDir, "weblogin_log.txt").appendText(
            "[WebView自检] " + result.replace("\n", " | ") + "\n"
        )
    }
    return result
}

/** 拼装完整诊断日志：版本/机型信息 + weblogin_log.txt 全文 + crash.txt 全文（各设上限）。 */
private fun buildFullLog(context: android.content.Context): String {
    val readAll = { name: String, max: Int ->
        runCatching {
            val f = java.io.File(context.filesDir, name)
            if (f.exists()) {
                val t = f.readText()
                if (t.length > max) t.takeLast(max) + "\n…（前段已截断，总长 ${t.length} 字符）" else t
            } else "（$name 不存在）"
        }.getOrDefault("（读取 $name 失败）")
    }
    return buildString {
        appendLine("=== 腕盘诊断日志 ===")
        appendLine("应用版本: ${com.panwear.watch.BuildConfig.VERSION_NAME} (${com.panwear.watch.BuildConfig.VERSION_CODE})")
        appendLine("设备: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}  Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
        appendLine("WebView: " + runCatching { android.webkit.WebView.getCurrentWebViewPackage()?.versionName }.getOrNull() ?: "未知")
        appendLine()
        appendLine("── weblogin_log.txt ──")
        appendLine(readAll("weblogin_log.txt", 300_000))
        appendLine()
        appendLine("── api_log.txt ──")
        appendLine(readAll("api_log.txt", 100_000))
        appendLine()
        appendLine("── crash.txt ──")
        appendLine(readAll("crash.txt", 150_000))
    }
}

/** 通过系统分享面板导出完整日志（微信 / QQ / 邮件 / 蓝牙均可接收）。 */
private fun shareFullLog(context: android.content.Context) {
    runCatching {
        val text = buildFullLog(context)
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_SUBJECT, "腕盘诊断日志")
            putExtra(android.content.Intent.EXTRA_TEXT, text)
        }
        context.startActivity(android.content.Intent.createChooser(intent, "分享日志"))
    }.onFailure {
        android.widget.Toast.makeText(context, "没有可用的分享应用", android.widget.Toast.LENGTH_SHORT).show()
    }
}

private fun clearLogs(context: android.content.Context) {
    listOf("weblogin_log.txt", "api_log.txt", "crash.txt").forEach { name ->
        runCatching { java.io.File(context.filesDir, name).writeText("") }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
}

/**
 * 主题强调色选择：跟随系统（莫奈取色，Material You）+ 预设色板。
 * 点选后全局立即变色（芯片/按钮/标题/返回胶囊等），并持久化到设置。
 */
@Composable
private fun AccentPicker(current: String, onPick: (String) -> Unit) {
    val presets = listOf(
        "system" to "莫奈取色" to Color(0xFF9AA0FF),
        "#D7FF3F" to "青柠" to Color(0xFFD7FF3F),
        "#7DD3FC" to "天蓝" to Color(0xFF7DD3FC),
        "#B69DFF" to "薰衣草" to Color(0xFFB69DFF),
        "#FFB3C7" to "樱花粉" to Color(0xFFFFB3C7),
        "#FFC94D" to "琥珀" to Color(0xFFFFC94D),
        "#6EE7B7" to "薄荷" to Color(0xFF6EE7B7),
        "#FF8A65" to "珊瑚" to Color(0xFFFF8A65),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        presets.forEach { (entry, _) ->
            val (value, label) = entry
            val selected = current == value
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) Lime else SurfaceHigh)
                    .clickable { onPick(value) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 「莫奈取色」用小圆环示意壁纸取色；纯色用实心圆点。
                if (value == "system") {
                    Box(
                        Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface, CircleShape),
                    )
                } else {
                    Box(
                        Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(Color(android.graphics.Color.parseColor(value)), CircleShape),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    label,
                    color = if (selected) Color.Black else TextMuted,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
            }
        }
    }
}
