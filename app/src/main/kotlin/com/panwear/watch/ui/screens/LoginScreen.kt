package com.panwear.watch.ui.screens



import androidx.compose.foundation.layout.width
import com.panwear.watch.ui.i18n.tx

import com.panwear.watch.ui.components.ButtonIcon

import com.panwear.watch.R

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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import com.panwear.watch.ui.components.JellyButton as Button
import com.panwear.watch.ui.components.GlassAlertDialog
import androidx.wear.compose.material3.MaterialTheme
import com.panwear.watch.ui.theme.PanScreenScaffold
import androidx.wear.compose.material3.Text
import com.panwear.watch.ui.components.PanChip
import com.panwear.watch.ui.components.iosPress
import com.panwear.watch.ui.components.rememberRemoteInputLauncher
import com.panwear.watch.ui.theme.Coral
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.TextMuted
import com.panwear.watch.data.model.AuthSession
import com.panwear.watch.ui.viewmodel.AuthViewModel
import com.panwear.watch.ui.viewmodel.ShizukuViewModel
import com.panwear.watch.shizuku.ShizukuManager
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 登录页：手表完全独立登录，不依赖手机伴侣 App。
 *  - 主用：粘贴 BDUSS/STOKEN（可配合手机端凭证助手获取）；
 *  - 备选：手表网页登录（依赖系统 WebView，收在二级菜单）；
 *  - 「不登录继续」：直接进入界面浏览布局，不注入任何演示数据，主页会提示去登录。
 */
@Composable
fun LoginScreen(
    onBack: () -> Unit,
    // 冷启动/更新后进入为 false：凭证恢复为已登录时自动进主页，保持登录态。
    // 用户主动点「重新登录」为 true：停留登录页，不被自动弹回（避免「闪一下就没了」）。
    relogin: Boolean = false,
    onWebLogin: () -> Unit = {},
    // 打开应用内「法律与协议」页（首次同意弹窗的「查看协议全文」入口）。
    onOpenLegal: () -> Unit = {},
    vm: AuthViewModel = hiltViewModel(),
    shizukuVm: ShizukuViewModel = hiltViewModel(),
) {
    val shizukuState by shizukuVm.state.collectAsStateWithLifecycle()
    val shizukuGuideDone by shizukuVm.guideDone.collectAsStateWithLifecycle()
    val listState = rememberScalingLazyListState()
    val pasteBduss = rememberRemoteInputLauncher(tx("粘贴 BDUSS（建议连 STOKEN 一起）")) { raw ->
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

    // 两种自动进主页的场景，用 once 标记避免重复跳转（跳转后本页即销毁）：
    // 1) 冷启动/更新后（relogin=false）：TokenStore 异步从加密存储恢复凭证，
    //    session 由 Anonymous 翻转为已登录 → 必须自动进主页，否则用户会以为「登录态没保持」。
    // 2) 本次登录动作成功（loginSuccess 事件）→ 进主页。
    // 关键：relogin=true（用户主动点「重新登录」）时绝不能因 session 已是登录态就自动返回，
    // 否则又回到「闪一下就没了」。所以场景 1 严格用 !relogin 门控。
    val session by vm.session.collectAsStateWithLifecycle()
    // 首次启动法律协议同意状态：null = 尚未加载完成；false = 需要弹窗强制同意。
    // 未同意前不自动跳主页，避免已登录的老用户升级后「弹窗一闪而过」。
    val legalAccepted by vm.legalAccepted.collectAsStateWithLifecycle()
    var navigatedHome by remember { mutableStateOf(false) }
    LaunchedEffect(session, relogin, legalAccepted) {
        if (!relogin && legalAccepted == true && !navigatedHome && session !is AuthSession.Anonymous) {
            navigatedHome = true
            onBack()
        }
    }
    LaunchedEffect(Unit) { vm.loginSuccess.collect { if (!navigatedHome && legalAccepted == true) { navigatedHome = true; onBack() } } }

    PanScreenScaffold(scrollState = listState) { padding ->
        ScalingLazyColumn(state = listState, contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            if (showWebLogin) {
                // 二级菜单：手表内网页登录，依赖系统 WebView 组件（部分固件缺失）。
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                        Text(tx("网页登录"), style = MaterialTheme.typography.titleLarge, color = Lime)
                        Text(tx("需要手表带系统 WebView 组件"), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        Spacer(Modifier.height(12.dp))
                    }
                }
                item { WatchWebLoginSection(
                    onWebLogin = onWebLogin,
                    onPaste = { pasteBduss() },
                    onSkip = { onBack() },
                    showWebLoginEntry = true,
                ) }
                item {
                    PanChip(tx("返回登录方式"), iconRes = R.drawable.ic_win11_back, onClick = { showWebLogin = false }, modifier = Modifier.fillMaxWidth())
                }
            } else {
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                        Text(tx("登录腕盘"), style = MaterialTheme.typography.titleLarge, color = Lime)
                        Text(tx("手表独立登录，无需手机 App"), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        Spacer(Modifier.height(12.dp))
                    }
                }
                item { WatchWebLoginSection(
                    onWebLogin = { showWebLogin = true },
                    onPaste = { pasteBduss() },
                    onSkip = { onBack() },
                    showWebLoginEntry = false,
                ) }
            }
            loginFeedback?.let { msg ->
                item {
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = Coral, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp))
                }
            }
            item {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(tx("合规提示"), style = MaterialTheme.typography.labelMedium, color = TextMuted)
                    Text(tx("本应用需你的账号授权，凭证仅加密存储在本机，不会上传到任何服务器。"), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }
        }
    }

    // 首次启动：必须阅读并同意《用户服务协议》与《隐私政策》才能继续（合并原免责声明文案）。
    // legalAccepted 为 null 表示尚未加载完成，不弹窗避免闪烁。
    val context = LocalContext.current
    if (legalAccepted == false) {
        GlassAlertDialog(
            visible = true,
            onDismissRequest = { /* 必须明确选择同意或退出，不支持滑动关闭 */ },
            confirmButton = {
                Button(onClick = { vm.acceptLegal() }, modifier = Modifier.iosPress()) { Text(tx("同意并继续")) }
            },
            dismissButton = {
                Button(onClick = {
                    // 不同意则退出应用，不进行任何数据请求。
                    (context as? android.app.Activity)?.finishAffinity()
                }, modifier = Modifier.iosPress()) { Text(tx("不同意并退出")) }
            },
            title = { Text(tx("用户协议与隐私政策")) },
            text = {
                // 社区分发版：说明性质、凭证存放位置、接口风险与责任边界；内容较长，可上下滚动查看。
                // 注意：Wear 的 AlertDialog 以无限高度测量 text 插槽，这里绝不能套 verticalScroll
                // （会抛 "Vertically scrollable component was measured with an infinity maximum height"）。
                Column {
                    Text(
                        tx("本应用是第三方非官方百度网盘客户端，与百度公司无关联，免费、无广告。") + "\n\n" +
                            tx("登录需自行提供 BDUSS / STOKEN（等同登录态），仅加密保存在本机，不上传任何服务器。") + "\n\n" +
                            tx("接口非官方开放，可能失效或触发风控，建议用小号；请遵守网盘协议与法律法规，使用风险自负。"),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        tx("继续使用前，请阅读并同意《用户服务协议》和《隐私政策》。"),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    PanChip(
                        tx("查看协议全文"),
                        iconRes = R.drawable.ic_win11_globe,
                        onClick = onOpenLegal,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
        )
    }

    // API_V23 是 dangerous 运行时权限，需通过系统弹窗授予。
    val shizukuPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> shizukuVm.onFrameworkGrantResult(granted) }

    // 首次引导：同意免责声明后，引导申请 Shizuku 权限（用于文件管理访问手表全盘）。
    // 需先安装并启动 Shizuku/Sui；已授权或跳过则不再弹出。
    if (legalAccepted == true && shizukuGuideDone == false && !shizukuState.granted) {
        GlassAlertDialog(
            visible = true,
            onDismissRequest = { shizukuVm.markGuideDone() },
            confirmButton = {
                Button(onClick = {
                    if (shizukuVm.frameworkGranted()) {
                        shizukuVm.request()  // 框架权限已授予，走 Shizuku 申请
                    } else {
                        shizukuPermLauncher.launch(ShizukuManager.PERM) // 先拿系统运行时权限
                    }
                    shizukuVm.markGuideDone() // 无论结果如何不再重复弹，避免卡引导
                }) { Text(tx("申请权限")) }
            },
            dismissButton = {
                Button(onClick = { shizukuVm.markGuideDone() }, modifier = Modifier.iosPress()) { Text(tx("跳过")) }
            },
            title = { Text(tx("文件访问权限")) },
            text = {
                Text(
                    if (shizukuState.available)
                        tx("文件管理需 Shizuku 权限才能浏览手表全盘文件。点「申请权限」在 Shizuku 中授权；可在设置里随时重试。")
                    else
                        tx("文件管理需 Shizuku 权限。请先在手表安装并启动 Shizuku（或 Magisk 的 Sui 模块），再回来点「申请权限」。可稍后在设置里重试。"),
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
    onSkip: () -> Unit,
    showWebLoginEntry: Boolean,
) {
    Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (showWebLoginEntry) {
            // 二级页面：真正触发手表内网页登录（系统 WebView）。
            Text(tx("在手表内打开百度登录页"), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(tx("依赖系统 WebView 组件；若本机未内置（部分手表固件缺失），会提示改用粘贴方式。登录成功后自动捕获凭证。"), style = MaterialTheme.typography.bodySmall, color = TextMuted)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onWebLogin, modifier = Modifier.fillMaxWidth().iosPress()) {
                ButtonIcon(R.drawable.ic_win11_phone, tint = MaterialTheme.colorScheme.onPrimary)
                Spacer(Modifier.width(6.dp))
                Text(tx("手机号登录（短信验证码）"))
            }
        } else {
            // 一级页面：把最可靠的粘贴登录放在最显眼位置。
            Text(tx("粘贴 Cookie 登录（推荐）"), style = MaterialTheme.typography.titleMedium, color = Lime)
            Spacer(Modifier.height(4.dp))
            Text(tx("在手机登录后复制 BDUSS 与 STOKEN 粘贴进来，最稳定、秒开。"), style = MaterialTheme.typography.bodySmall, color = TextMuted)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onPaste, modifier = Modifier.fillMaxWidth().iosPress()) {
                ButtonIcon(R.drawable.ic_win11_copy, tint = MaterialTheme.colorScheme.onPrimary)
                Spacer(Modifier.width(6.dp))
                Text(tx("粘贴 BDUSS / STOKEN"))
            }
            Spacer(Modifier.height(4.dp))
            Text(tx("格式：BDUSS=值; STOKEN=值（缺 STOKEN 部分接口会被拒绝）"), style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Spacer(Modifier.height(12.dp))
            PanChip(tx("不登录，继续浏览"), iconRes = R.drawable.ic_win11_eye, onClick = onSkip, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(4.dp))
            Text(tx("仅查看界面，不含任何演示数据；查看真实文件需登录。"), style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Spacer(Modifier.height(8.dp))
            PanChip(tx("网页登录（实验性）"), iconRes = R.drawable.ic_win11_globe, onClick = onWebLogin, modifier = Modifier.fillMaxWidth())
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
