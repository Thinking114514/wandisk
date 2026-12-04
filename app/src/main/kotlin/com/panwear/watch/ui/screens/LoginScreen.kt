package com.panwear.watch.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.panwear.watch.data.model.AuthSession
import com.panwear.watch.data.model.DeviceAuthState
import com.panwear.watch.data.model.LoginMode
import com.panwear.watch.ui.components.PanChip
import com.panwear.watch.ui.components.SplitToggleChip
import com.panwear.watch.ui.components.rememberRemoteInputLauncher
import com.panwear.watch.ui.theme.Coral
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.TextMuted
import com.panwear.watch.ui.viewmodel.AuthViewModel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 登录页：手表完全独立登录，不依赖手机伴侣 App。
 *  - 设备码模式：在任意设备浏览器打开 verification_url 输入用户码；
 *  - 手表网页登录：直接在手表 WebView 里登录百度账号（捕获 BDUSS/STOKEN）；
 *  - 兜底：手动粘贴 BDUSS。
 */
@Composable
fun LoginScreen(
    onBack: () -> Unit,
    onWebLogin: () -> Unit = {},
    vm: AuthViewModel = hiltViewModel(),
) {
    val session by vm.session.collectAsStateWithLifecycle()
    val settings by vm.settingsFlow.collectAsStateWithLifecycle()
    val deviceState by vm.deviceState.collectAsStateWithLifecycle()
    val listState = rememberScalingLazyListState()
    val pasteBduss = rememberRemoteInputLauncher("粘贴 BDUSS（建议连 STOKEN 一起）") { raw ->
        // 兼容多种粘贴内容：裸 BDUSS 值、"BDUSS=xxx;"、整段 Cookie（含 STOKEN）、
        // Cookie-Editor 的 JSON 导出格式，甚至整条 URL。
        val bduss = raw.parseCookieKey("BDUSS") ?: raw.parseJsonCookie("BDUSS") ?: raw.trim()
        vm.loginWithCookies(bduss, raw.parseCookieKey("STOKEN") ?: raw.parseJsonCookie("STOKEN"))
    }
    // 登录反馈：粘贴登录失败时此前完全静默，用户只能回主页看到报错，这里就地显示原因。
    var loginFeedback by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { vm.messages.collect { loginFeedback = it } }
    // 手表内网页登录依赖系统 WebView（部分固件缺失，缺失时页面会提示改用粘贴登录），
    // 收进二级菜单，一级只保留最可靠的「粘贴 BDUSS/STOKEN」。
    var showWebLogin by remember { mutableStateOf(false) }

    // 仅在真正登录成功后自动进入主页。
    // 注意：绝不能把 settings.useMock 作为条件——settingsFlow 的初始占位值 useMock=true
    // 会在 DataStore 加载完成前触发导航，导致「登录页闪一下就被弹回主页」（v1.2.3 及之前的 bug）。
    LaunchedEffect(session) {
        if (session !is AuthSession.Anonymous) onBack()
    }

    ScreenScaffold(scrollState = listState) { padding ->
        ScalingLazyColumn(state = listState, contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            if (showWebLogin) {
                // 二级菜单：手表内网页登录，依赖系统 WebView 组件（部分固件缺失）。
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                        Text("网页登录", style = MaterialTheme.typography.titleLarge, color = Lime)
                        Text("需要手表带系统 WebView 组件", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        Spacer(Modifier.height(12.dp))
                    }
                }
                item { WatchWebLoginSection(
                    onWebLogin = onWebLogin,
                    onPaste = { pasteBduss() },
                    onMock = { vm.setUseMock(true); onBack() },
                    showWebLoginEntry = true,
                ) }
                item {
                    PanChip("‹ 返回登录方式", onClick = { showWebLogin = false }, modifier = Modifier.fillMaxWidth())
                }
            } else {
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                        Text("登录腕盘", style = MaterialTheme.typography.titleLarge, color = Lime)
                        Text("手表独立登录，无需手机 App", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        Spacer(Modifier.height(12.dp))
                        SplitToggleChip(
                            checked = settings.loginMode == LoginMode.DEVICE_CODE,
                            onCheckedChange = { vm.setLoginMode(if (it) LoginMode.DEVICE_CODE else LoginMode.WATCH_WEBVIEW) },
                            onLabel = "设备码", offLabel = "手表登录",
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                if (settings.loginMode == LoginMode.DEVICE_CODE) {
                    item { DeviceCodeSection(deviceState, useMock = settings.useMock, onStart = { vm.startDeviceCode() }, onReset = { vm.resetDeviceState() }) }
                } else {
                    item { WatchWebLoginSection(
                        onWebLogin = { showWebLogin = true },
                        onPaste = { pasteBduss() },
                        onMock = { vm.setUseMock(true); onBack() },
                        showWebLoginEntry = false,
                    ) }
                }
            }
            loginFeedback?.let { msg ->
                item {
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = Coral, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp))
                }
            }
            item {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text("合规提示", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                    Text("本应用需你的账号授权，凭证仅加密存储在本机，不会上传。", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }
        }
    }

    // 首次启动免责声明：disclaimerAccepted 为 null 表示尚未加载完成，不弹窗避免闪烁。
    val disclaimerAccepted by vm.disclaimerAccepted.collectAsStateWithLifecycle()
    if (disclaimerAccepted == false) {
        androidx.wear.compose.material3.AlertDialog(
            visible = true,
            onDismissRequest = { /* 必须点确认才可继续，不支持滑动关闭 */ },
            confirmButton = {
                Button(onClick = { vm.acceptDisclaimer() }) { Text("我已阅读并同意") }
            },
            title = { Text("免责声明") },
            text = {
                Text(
                    "本应用为第三方网盘客户端，与百度官方无关。使用需自行登录个人账号，凭证仅加密存储在本机；网盘接口非官方开放，随时可能失效或触发账号风控。本应用仅供个人学习与合规使用，请勿用于任何违法用途，使用产生的一切风险与后果由使用者自行承担。",
                    style = MaterialTheme.typography.bodySmall,
                )
            },
        )
    }
}

@Composable
private fun WatchWebLoginSection(
    onWebLogin: () -> Unit,
    onPaste: () -> Unit,
    onMock: () -> Unit,
    showWebLoginEntry: Boolean,
) {
    Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (showWebLoginEntry) {
            // 二级页面：真正触发手表内网页登录（系统 WebView）。
            Text("在手表内打开百度登录页", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text("依赖系统 WebView 组件；若本机未内置（部分手表固件缺失），会提示改用粘贴方式。登录成功后自动捕获凭证。", style = MaterialTheme.typography.bodySmall, color = TextMuted)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onWebLogin, modifier = Modifier.fillMaxWidth()) { Text("手机号登录（短信验证码）") }
        } else {
            // 一级页面：把最可靠的粘贴登录放在最显眼位置。
            Text("粘贴 Cookie 登录（推荐）", style = MaterialTheme.typography.titleMedium, color = Lime)
            Spacer(Modifier.height(4.dp))
            Text("在手机登录后复制 BDUSS 与 STOKEN 粘贴进来，最稳定、秒开。", style = MaterialTheme.typography.bodySmall, color = TextMuted)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onPaste, modifier = Modifier.fillMaxWidth()) { Text("粘贴 BDUSS / STOKEN") }
            Spacer(Modifier.height(4.dp))
            Text("格式：BDUSS=值; STOKEN=值（缺 STOKEN 部分接口会被拒绝）", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Spacer(Modifier.height(12.dp))
            PanChip("以体验模式进入", selected = true, onClick = onMock, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            PanChip("网页登录（实验性）›", onClick = onWebLogin, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun DeviceCodeSection(
    state: DeviceAuthState,
    useMock: Boolean,
    onStart: () -> Unit,
    onReset: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (useMock) {
            // 体验模式下设备码是模拟的（如 MOCK1234），在百度官网输入必然报「用户码有误」。
            Text("⚠ 当前为体验模式，下方设备码是模拟码，无法在百度官网使用。请先在「设置 → 体验模式」关闭后再获取真实设备码。", style = MaterialTheme.typography.bodySmall, color = Coral)
            Spacer(Modifier.height(8.dp))
        }
        when (state) {
            is DeviceAuthState.Idle -> {
                Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) { Text("获取设备码") }
            }
            is DeviceAuthState.RequestingCode -> Text("正在获取设备码…", style = MaterialTheme.typography.bodyMedium)
            is DeviceAuthState.Waiting -> {
                Text("在任意浏览器打开授权页", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(state.code.verificationUrl, style = MaterialTheme.typography.bodySmall, color = Lime, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                Text("用户码", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text(state.code.userCode, style = MaterialTheme.typography.displaySmall, color = Lime)
                Spacer(Modifier.height(4.dp))
                Text("授权后自动跳转，请保持手表亮屏", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                Spacer(Modifier.height(8.dp))
                PanChip("取消", onClick = onReset)
            }
            is DeviceAuthState.Authorized -> Text("授权成功 ✅", style = MaterialTheme.typography.titleMedium, color = Lime)
            is DeviceAuthState.Denied -> { Text("授权被拒绝", style = MaterialTheme.typography.titleMedium); Text(state.message, style = MaterialTheme.typography.bodySmall, color = TextMuted); Spacer(Modifier.height(8.dp)); Button(onClick = onReset) { Text("重试") } }
            is DeviceAuthState.Failed -> { Text("授权失败", style = MaterialTheme.typography.titleMedium); Text(state.message, style = MaterialTheme.typography.bodySmall, color = TextMuted); Spacer(Modifier.height(8.dp)); Button(onClick = onReset) { Text("重试") } }
        }
    }
}

/** 从任意粘贴文本（裸值 / key=value / 整段 Cookie / URL）中抽取指定 Cookie 键的值。 */
private fun String.parseCookieKey(key: String): String? =
    Regex("$key=([^;\\s\"'&]+)", RegexOption.IGNORE_CASE).find(this)?.groupValues?.get(1)?.takeIf { it.isNotBlank() }

/** 兼容 Cookie-Editor「导出」的 JSON 格式：[{"name":"BDUSS","value":"..."},...] 或 {"cookies":[...]} */
private fun String.parseJsonCookie(key: String): String? {
    val t = trimStart()
    if (!t.startsWith("[") && !t.startsWith("{")) return null
    return runCatching {
        val root = Json.parseToJsonElement(t)
        val arr: JsonArray = when {
            root is JsonArray -> root
            root is JsonObject && root["cookies"] is JsonArray -> root["cookies"]!!.jsonArray
            else -> return null
        }
        arr.firstOrNull { el ->
            el is JsonObject && el["name"]?.jsonPrimitive?.contentOrNull?.equals(key, ignoreCase = true) == true
        }?.jsonObject?.get("value")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
    }.getOrNull()
}
