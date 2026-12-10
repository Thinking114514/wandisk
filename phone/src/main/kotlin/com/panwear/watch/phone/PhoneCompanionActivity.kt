package com.panwear.watch.phone

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.panwear.watch.phone.R

/**
 * 腕盘 · 手机端凭证助手（独立工具，不依赖 Google Play 服务 / 数据层）。
 *
 * 在手机上用系统 WebView 登录百度，抓取 BDUSS / STOKEN 后显示并一键复制；
 * 用户在手表登录页点「粘贴 BDUSS / STOKEN」即可完成登录。
 *
 * v1.2 修复：凭证状态提升到 Activity 层 mutableStateOf，登录回调直接更新并触发
 * 界面重组（此前 onCreate 一次性读取 + remember 固定值，导致登录返回后界面不刷新，
 * 看起来像「登录后没生成凭证」，实际凭证已写入加密存储）。
 */
class PhoneCompanionActivity : ComponentActivity() {

    private val securePrefs: SharedPreferences by lazy {
        runCatching {
            val mk = MasterKey.Builder(this).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            EncryptedSharedPreferences.create(
                this, "pan_phone_secure", mk,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }.getOrElse { getSharedPreferences("pan_phone_fallback", MODE_PRIVATE) }
    }

    // 界面状态集中在 Activity 层，登录回调 / 清除 / 日志操作都直接改这里，立即重组。
    private var bdussState by mutableStateOf("")
    private var stokenState by mutableStateOf<String?>(null)
    private var copiedState by mutableStateOf(false)
    private var showLogState by mutableStateOf(false)
    private var logTextState by mutableStateOf("")

    private val loginLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            PhoneLog.d(this, "登录页返回 resultCode=${result.resultCode}")
            if (result.resultCode == RESULT_OK) {
                val bduss = result.data?.getStringExtra(PhoneProtocol.EXTRA_BDUSS).orEmpty()
                val stoken = result.data?.getStringExtra(PhoneProtocol.EXTRA_STOKEN)
                if (bduss.isNotBlank()) {
                    securePrefs.edit()
                        .putString(PhoneProtocol.KEY_BDUSS, bduss)
                        .putString(PhoneProtocol.KEY_STOKEN, stoken)
                        .apply()
                    // 关键：直接更新界面状态，触发 Compose 重组，凭证「立即」出现。
                    bdussState = bduss
                    stokenState = stoken
                    copiedState = false
                    PhoneLog.d(this, "凭证已更新到界面：BDUSS 有，STOKEN ${if (stoken.isNullOrBlank()) "无" else "有"}")
                } else {
                    PhoneLog.d(this, "返回数据里没有 BDUSS，忽略")
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bdussState = securePrefs.getString(PhoneProtocol.KEY_BDUSS, "").orEmpty()
        stokenState = securePrefs.getString(PhoneProtocol.KEY_STOKEN, null)
        PhoneLog.d(this, "=== 主界面 onCreate === 已存凭证：BDUSS ${if (bdussState.isBlank()) "无" else "有"}")
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Lime, background = Color(0xFF0B0B0B))) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AssistantHome(
                        bduss = bdussState,
                        stoken = stokenState,
                        copied = copiedState,
                        showLog = showLogState,
                        logText = logTextState,
                        onLogin = {
                            PhoneLog.d(this, "点「登录 / 重新登录」→ 启动登录页（登录页会先清旧 Cookie）")
                            val intent = Intent(this, WebViewLoginActivity::class.java)
                                .putExtra(PhoneProtocol.EXTRA_FORCE_RELOGIN, true)
                            loginLauncher.launch(intent)
                        },
                        onClear = {
                            securePrefs.edit()
                                .remove(PhoneProtocol.KEY_BDUSS)
                                .remove(PhoneProtocol.KEY_STOKEN)
                                .apply()
                            bdussState = ""
                            stokenState = null
                            copiedState = false
                            PhoneLog.d(this, "已清除本地凭证")
                        },
                        onCopy = {
                            copyToClipboard(it)
                            copiedState = true
                            PhoneLog.d(this, "已复制完整 Cookie 到剪贴板")
                        },
                        onToggleLog = {
                            showLogState = !showLogState
                            if (showLogState) {
                                logTextState = PhoneLog.read(this)
                                PhoneLog.d(this, "展开诊断日志")
                            }
                        },
                        onRefreshLog = { logTextState = PhoneLog.read(this) },
                        onClearLog = {
                            PhoneLog.clear(this)
                            logTextState = PhoneLog.read(this)
                            PhoneLog.d(this, "诊断日志已清空")
                        },
                        onCopyLog = { copyToClipboard(logTextState) },
                    )
                }
            }
        }
    }

    private fun copyToClipboard(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("腕盘凭证/日志", text))
    }

    private companion object {
        val Lime = Color(0xFFD7FF3F)
    }
}

@Composable
private fun AssistantHome(
    bduss: String,
    stoken: String?,
    copied: Boolean,
    showLog: Boolean,
    logText: String,
    onLogin: () -> Unit,
    onClear: () -> Unit,
    onCopy: (String) -> Unit,
    onToggleLog: () -> Unit,
    onRefreshLog: () -> Unit,
    onClearLog: () -> Unit,
    onCopyLog: () -> Unit,
) {
    // 完整 Cookie：手表端粘贴解析支持「BDUSS=值; STOKEN=值」。
    val cookie = buildString {
        if (bduss.isNotBlank()) append("BDUSS=").append(bduss)
        if (!stoken.isNullOrBlank()) {
            if (isNotEmpty()) append("; ")
            append("STOKEN=").append(stoken)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("腕盘 · 登录助手", style = MaterialTheme.typography.headlineSmall)
        Text(
            "手机登录百度网盘，自动抓取 BDUSS / STOKEN。复制后到手表「登录腕盘 → 粘贴 BDUSS / STOKEN」粘贴即可。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (bduss.isBlank()) {
            Button(onClick = onLogin, modifier = Modifier.fillMaxWidth()) {
                Text("打开百度网盘登录")
            }
        } else {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("已抓取凭证", style = MaterialTheme.typography.titleMedium)
                    Text("BDUSS：${mask(bduss)}", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "STOKEN：${if (stoken.isNullOrBlank()) "未抓到（见下方说明）" else mask(stoken.orEmpty())}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(2.dp))
                    Button(
                        onClick = { onCopy(cookie) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (copied) "已复制完整 Cookie ✓" else "复制完整 Cookie（粘贴到手表）")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onLogin) { Text("重新登录") }
                        TextButton(onClick = onClear) { Text("清除凭证") }
                    }
                }
            }

            if (stoken.isNullOrBlank()) {
                Text(
                    "提示：网页登录常只下发 BDUSS。若手表提示部分接口失败，请在浏览器登录 pan.baidu.com 后，"
                        + "用 Cookie 编辑器导出 STOKEN，与 BDUSS 一起粘贴。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        Text("使用步骤", style = MaterialTheme.typography.titleMedium)
        Text("1. 点上方按钮，在手机里登录百度账号。", style = MaterialTheme.typography.bodyMedium)
        Text("2. 登录成功后点登录页右上角「我登录好了」，凭证会立即出现在这里。", style = MaterialTheme.typography.bodyMedium)
        Text("3. 点「复制完整 Cookie」，手表打开腕盘 → 登录腕盘 → 粘贴 BDUSS / STOKEN。", style = MaterialTheme.typography.bodyMedium)
        Text(
            "凭证仅加密保存在本机，不上传任何服务器。网页接口非官方通道，请注意账号风控。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // ---- 诊断日志 ----
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.log_section), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onToggleLog) {
                Text(if (showLog) stringResource(R.string.btn_hide_log) else stringResource(R.string.btn_view_log))
            }
            if (showLog) {
                TextButton(onClick = onRefreshLog) { Text(stringResource(R.string.btn_refresh_log)) }
                TextButton(onClick = onCopyLog) { Text(stringResource(R.string.btn_copy_log)) }
                TextButton(onClick = onClearLog) { Text(stringResource(R.string.btn_clear_log)) }
            }
        }
        if (showLog) {
            Card(Modifier.fillMaxWidth()) {
                Text(
                    logText,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        // ---- 开发人员 ----
        Spacer(Modifier.height(8.dp))
        DeveloperCard()
        Spacer(Modifier.height(8.dp))
        GroupCard()
    }
}

/** 官方反馈群卡片：和开发者卡片同款样式，点击弹出群二维码。 */
@Composable
private fun GroupCard() {
    var showQr by remember { mutableStateOf(false) }
    Card(onClick = { showQr = true }, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.group_avatar),
                contentDescription = "官方反馈群头像",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                // 标签第一行，完整名称第二行，与手表端一致。
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        "官方反馈群",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    "腕盘（手表版百度网盘）",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text("QQ群：", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("617271646", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }

    // 点击群卡片弹出群二维码。
    if (showQr) {
        Dialog(onDismissRequest = { showQr = false }) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showQr = false },
                shape = RoundedCornerShape(16.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.dev_group),
                    contentDescription = "官方反馈群二维码",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                )
            }
        }
    }
}

/** 开发人员卡片：和手表关于页同款——圆形头像 + ty + 开发人员标签 + QQ 号。 */
@Composable
private fun DeveloperCard() {
    var showSupport by remember { mutableStateOf(false) }
    Card(onClick = { showSupport = true }, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.ty_avatar),
                contentDescription = "ty 的头像",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("ty", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            "开发人员",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text("QQ：", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("3264826631", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }

    // 点击开发者卡片弹出「支持开发」图片。
    if (showSupport) {
        Dialog(onDismissRequest = { showSupport = false }) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showSupport = false },
                shape = RoundedCornerShape(16.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.dev_support),
                    contentDescription = "支持开发",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                )
            }
        }
    }
}

private fun mask(s: String): String =
    if (s.length <= 12) s.take(4) + "****" else s.take(4) + "…" + s.takeLast(4)
