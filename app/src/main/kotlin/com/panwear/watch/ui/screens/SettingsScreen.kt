package com.panwear.watch.ui.screens

import com.panwear.watch.R

import com.panwear.watch.ui.components.RoundToast
import com.panwear.watch.ui.components.iosPress

import androidx.compose.foundation.Image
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Dialog
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.MaterialTheme
import com.panwear.watch.ui.theme.PanScreenScaffold
import androidx.wear.compose.material3.Text
import com.panwear.watch.ui.components.PanChip
import com.panwear.watch.ui.components.SegmentedSlider
import com.panwear.watch.ui.components.SplitToggleChip
import com.panwear.watch.ui.theme.Coral
import com.panwear.watch.ui.theme.SurfaceHigh
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.TextMuted
import com.panwear.watch.ui.viewmodel.SettingsViewModel
import com.panwear.watch.ui.viewmodel.ShizukuViewModel
import com.panwear.watch.shizuku.ShizukuManager

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onLogin: () -> Unit,
    onAbout: () -> Unit,
    vm: SettingsViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val listState = rememberScalingLazyListState()

    PanScreenScaffold(
        scrollState = listState,
        edgeButton = { EdgeBack(onBack) },
    ) { padding ->
        ScalingLazyColumn(state = listState, contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            item { SectionTitle("登录", R.drawable.ic_win11_login) }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    if (state.isLoggedIn) {
                        PanChip("退出登录", iconRes = R.drawable.ic_win11_logout, onClick = { vm.logout() }, modifier = Modifier.fillMaxWidth())
                    } else {
                        PanChip("去登录", iconRes = R.drawable.ic_win11_login, selected = true, onClick = onLogin, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            item { SectionTitle("交互", R.drawable.ic_win11_theme) }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text("弹弹效果拉满", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    SplitToggleChip(
                        checked = state.bouncyEnabled,
                        onCheckedChange = { vm.setBouncyEnabled(it) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("开启后按钮按压与滑块形变、回弹过冲整体加大。", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }
            item { SectionTitle("传输", R.drawable.ic_win11_transfer) }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(R.drawable.ic_win11_speed),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(TextMuted),
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text("并发数", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
                    }
                    Spacer(Modifier.height(4.dp))
                    // 两段分段滑块：可轻点也可按住左右拖，与分片大小/屏幕形状一致。
                    val concOptions = listOf(2 to "2 个", 1 to "1 个")
                    SegmentedSlider(
                        labels = concOptions.map { it.second },
                        selectedIndex = concOptions.indexOfFirst { it.first == state.concurrency }.coerceAtLeast(0),
                        onSelected = { i -> vm.setConcurrency(concOptions[i].first) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "同时进行的传输任务个数。2 个下载/上传更快，但更耗电，请求也更频繁，容易触发网盘风控；1 个更稳。",
                        style = MaterialTheme.typography.bodySmall, color = TextMuted,
                    )
                }
            }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(R.drawable.ic_win11_sortsize),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(TextMuted),
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text("分片大小", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
                    }
                    Spacer(Modifier.height(4.dp))
                    // 三段分段滑块：一排三选项，Lime 高亮块随选中 spring 回弹滑动。
                    val chunkOptions = listOf(0 to "自动", 4 to "4M", 8 to "8M")
                    SegmentedSlider(
                        labels = chunkOptions.map { it.second },
                        selectedIndex = chunkOptions.indexOfFirst { it.first == state.chunkSizeMb }.coerceAtLeast(0),
                        onSelected = { i -> vm.setChunkSizeMb(chunkOptions[i].first) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "自动：按百度分片规范选 4M（最稳，推荐）。4M/8M 为手动指定；上传分片低于 4M 会被网盘拒绝，已自动纠正。",
                        style = MaterialTheme.typography.bodySmall, color = TextMuted,
                    )
                }
            }
            item { SectionTitle("主题颜色", R.drawable.ic_win11_theme) }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    AccentPicker(state.accentColor, vm::setAccentColor)
                }
            }
            item { SectionTitle("屏幕形状", R.drawable.ic_win11_shape) }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text("自动检测或手动指定，方屏显示更紧凑", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    Spacer(Modifier.height(4.dp))
                    // 三段分段滑块：一排三选项，Lime 高亮块随选中滑动。
                    val shapeOptions = listOf("auto" to "自动", "round" to "圆形", "square" to "方形")
                    SegmentedSlider(
                        labels = shapeOptions.map { it.second },
                        selectedIndex = shapeOptions.indexOfFirst { it.first == state.screenShapeMode }.coerceAtLeast(0),
                        onSelected = { i -> vm.setScreenShapeMode(shapeOptions[i].first) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item { SectionTitle("关于", R.drawable.ic_win11_info) }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    PanChip("关于腕盘", iconRes = R.drawable.ic_win11_info, selected = true, onClick = onAbout, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/** 关于页：版本信息、开发者卡片、官方反馈群、Shizuku 状态与诊断日志。 */
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    shizukuVm: ShizukuViewModel = hiltViewModel(),
) {
    val shizukuState by shizukuVm.state.collectAsStateWithLifecycle()
    val listState = rememberScalingLazyListState()

    // API_V23 是 dangerous 运行时权限，需通过系统弹窗授予（声明不等于已授予）。
    val shizukuPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> shizukuVm.onFrameworkGrantResult(granted) }

    // 登录日志：从应用私有目录读取 weblogin_log.txt / crash.txt 的末尾内容。
    val context = androidx.compose.ui.platform.LocalContext.current
    var showLog by remember { mutableStateOf(false) }
    var logText by remember { mutableStateOf("点击上方按钮加载日志") }
    // WebView 环境自检结果（供侧载 WebView Provider 试验后判定是否生效）
    var webViewProbe by remember { mutableStateOf<String?>(null) }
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

    PanScreenScaffold(
        scrollState = listState,
        edgeButton = { EdgeBack(onBack) },
    ) { padding ->
        ScalingLazyColumn(state = listState, contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            item { DeveloperCard() }
            item { GroupCard() }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text("腕盘 v${com.panwear.watch.BuildConfig.VERSION_NAME} (${com.panwear.watch.BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.titleMedium)
                    Text("第三方非官方百度网盘客户端，与百度公司无关联，免费、无广告，零 Google 框架依赖，登录与使用全程在手表完成。数据来自 pan.baidu.com / openapi.baidu.com 的网页接口，并非官方开放能力，可能随时失效、限速或触发风控，建议使用小号。请遵守网盘协议与当地法律法规，勿用于侵权等违法用途。未登录可先浏览界面，查看真实文件需粘贴 BDUSS / STOKEN 登录。", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    Spacer(Modifier.height(8.dp))
                    val shizukuLabel = when {
                        shizukuState.granted -> "Shizuku：已授权（UID ${shizukuState.uid}）"
                        shizukuState.available -> "Shizuku：未授权，点此申请"
                        else -> "Shizuku：未安装/未启动"
                    }
                    PanChip(
                        shizukuLabel,
                        iconRes = R.drawable.ic_win11_shield,
                        selected = shizukuState.granted,
                        onClick = {
                            if (shizukuState.granted || !shizukuState.available) {
                                shizukuVm.refresh()
                            } else if (!shizukuVm.frameworkGranted()) {
                                // 先走系统运行时权限弹窗，拿到框架层 API_V23
                                shizukuPermLauncher.launch(ShizukuManager.PERM)
                            } else {
                                shizukuVm.request()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    PanChip("WebView 环境自检", iconRes = R.drawable.ic_win11_globe, onClick = { webViewProbe = probeWebView(context) }, modifier = Modifier.fillMaxWidth())
                    webViewProbe?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, style = MaterialTheme.typography.bodySmall, color = Lime, modifier = Modifier.fillMaxWidth())
                    }
                    Spacer(Modifier.height(6.dp))
                    PanChip(if (showLog) "收起登录日志" else "查看登录日志", iconRes = R.drawable.ic_win11_log, onClick = { showLog = !showLog }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    PanChip("分享完整日志", iconRes = R.drawable.ic_win11_share, onClick = { shareFullLog(context) }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    PanChip("清空日志", iconRes = R.drawable.ic_win11_delete, onClick = {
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
        modifier = modifier.iosPress(),
        buttonSize = EdgeButtonSize.Small,
        colors = ButtonDefaults.buttonColors(
            containerColor = Lime,
            contentColor = Color.Black,
        ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.ic_win11_back),
                contentDescription = null,
                colorFilter = ColorFilter.tint(Color.Black),
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.size(4.dp))
            Text("返回")
        }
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
        RoundToast.show("没有可用的分享应用")
    }
}

private fun clearLogs(context: android.content.Context) {
    listOf("weblogin_log.txt", "api_log.txt", "crash.txt").forEach { name ->
        runCatching { java.io.File(context.filesDir, name).writeText("") }
    }
}

@Composable
private fun SectionTitle(text: String, iconRes: Int) {
    Row(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = null,
            colorFilter = ColorFilter.tint(TextMuted),
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 开发人员卡片：左侧圆形头像，右侧蓝色名字 + 灰色 QQ 号。样式对齐参考图。 */
@Composable
private fun DeveloperCard() {
    var showSupport by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(SurfaceHigh)
            .iosPress(pressedScale = 0.96f)
            .clickable { showSupport = true }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(com.panwear.watch.R.drawable.ty_avatar),
            contentDescription = "ty 的头像",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "ty",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                ) {
                    Text(
                        "开发人员",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                "QQ：",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                maxLines = 1,
            )
            Text(
                "3264826631",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                maxLines = 1,
                modifier = Modifier.padding(start = 10.dp),
            )
        }
    }

    // 点击开发者卡片弹出「支持开发」图片（全屏居中，点任意处关闭）。
    if (showSupport) {
        Dialog(
            visible = showSupport,
            onDismissRequest = { showSupport = false },
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(com.panwear.watch.R.drawable.dev_support),
                    contentDescription = "支持开发",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(180.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showSupport = false },
                )
            }
        }
    }
}

/** 官方反馈群卡片：样式对齐开发者卡片，点击弹出群二维码。 */
@Composable
private fun GroupCard() {
    var showQr by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(SurfaceHigh)
            .iosPress(pressedScale = 0.96f)
            .clickable { showQr = true }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(com.panwear.watch.R.drawable.group_avatar),
            contentDescription = "官方反馈群头像",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            // 标签独占第一行，完整名称放第二行，避免长名称被截断。
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            ) {
                Text(
                    "官方反馈群",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                "腕盘（手表版百度网盘）",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "QQ群：",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                maxLines = 1,
            )
            Text(
                "617271646",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                maxLines = 1,
                modifier = Modifier.padding(start = 10.dp),
            )
        }
    }

    // 点击群卡片弹出群二维码（全屏居中，点任意处关闭）。
    if (showQr) {
        Dialog(
            visible = showQr,
            onDismissRequest = { showQr = false },
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(com.panwear.watch.R.drawable.dev_group),
                    contentDescription = "官方反馈群二维码",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(180.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showQr = false },
                )
            }
        }
    }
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
                    .iosPress(pressedScale = 0.9f)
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
