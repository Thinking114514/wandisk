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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * 腕盘 · 手机端凭证助手（独立工具，不依赖 Google Play 服务 / 数据层）。
 *
 * 国行三星手表无 GMS 与系统 WebView，手表内网页登录（Gecko）易 OOM 闪退。
 * 本工具在手机上用系统 WebView 登录百度，抓取 BDUSS / STOKEN 后显示并一键复制；
 * 用户在手表登录页点「粘贴 BDUSS / STOKEN」即可完成登录。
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

    private val loginLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                val bduss = result.data?.getStringExtra(PhoneProtocol.EXTRA_BDUSS).orEmpty()
                val stoken = result.data?.getStringExtra(PhoneProtocol.EXTRA_STOKEN)
                if (bduss.isNotBlank()) {
                    securePrefs.edit()
                        .putString(PhoneProtocol.KEY_BDUSS, bduss)
                        .putString(PhoneProtocol.KEY_STOKEN, stoken)
                        .apply()
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bduss = securePrefs.getString(PhoneProtocol.KEY_BDUSS, "").orEmpty()
        val stoken = securePrefs.getString(PhoneProtocol.KEY_STOKEN, null)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Lime, background = Color(0xFF0B0B0B))) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AssistantHome(
                        initialBduss = bduss,
                        initialStoken = stoken,
                        onLogin = { loginLauncher.launch(Intent(this, WebViewLoginActivity::class.java)) },
                        onClear = {
                            securePrefs.edit()
                                .remove(PhoneProtocol.KEY_BDUSS)
                                .remove(PhoneProtocol.KEY_STOKEN)
                                .apply()
                        },
                        onCopy = { copyToClipboard(it) },
                    )
                }
            }
        }
    }

    private fun copyToClipboard(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("腕盘凭证", text))
    }

    private companion object {
        val Lime = Color(0xFFD7FF3F)
    }
}

@Composable
private fun AssistantHome(
    initialBduss: String,
    initialStoken: String?,
    onLogin: () -> Unit,
    onClear: () -> Unit,
    onCopy: (String) -> Unit,
) {
    var bduss by remember { mutableStateOf(initialBduss) }
    var stoken by remember { mutableStateOf(initialStoken) }
    var copied by remember { mutableStateOf(false) }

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
                        onClick = {
                            onCopy(cookie)
                            copied = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (copied) "已复制完整 Cookie ✓" else "复制完整 Cookie（粘贴到手表）")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onLogin) { Text("重新登录") }
                        TextButton(onClick = {
                            onClear()
                            bduss = ""
                            stoken = null
                            copied = false
                        }) { Text("清除凭证") }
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
        Text("2. 登录成功自动返回并抓取凭证，点「复制完整 Cookie」。", style = MaterialTheme.typography.bodyMedium)
        Text("3. 手表打开腕盘 → 登录腕盘 → 粘贴 BDUSS / STOKEN，在输入框粘贴。", style = MaterialTheme.typography.bodyMedium)
        Text(
            "凭证仅加密保存在本机，不上传任何服务器。网页接口非官方通道，请注意账号风控。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun mask(s: String): String =
    if (s.length <= 12) s.take(4) + "****" else s.take(4) + "…" + s.takeLast(4)
