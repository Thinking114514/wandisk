package com.panwear.watch.phone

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.DataMap
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PhoneCompanionActivity : ComponentActivity() {

    // 加密存储失败（个别机型密钥库异常）时降级为普通存储，保证绝不因凭证存储崩溃。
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
        val focusSearch = intent.getBooleanExtra(PhoneProtocol.EXTRA_FOCUS_SEARCH, false)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFD7FF3F), background = Color(0xFF050505))) {
                CompanionHome(focusSearch = focusSearch)
            }
        }
    }

    private fun currentBduss(): String = securePrefs.getString(PhoneProtocol.KEY_BDUSS, "").orEmpty()
    private fun currentStoken(): String? = securePrefs.getString(PhoneProtocol.KEY_STOKEN, null)
    private fun pendingSearch(): Boolean =
        getSharedPreferences(PhoneProtocol.PREFS, MODE_PRIVATE).getBoolean(PhoneProtocol.KEY_SEARCH_PENDING, false)
    private fun clearPendingSearch() =
        getSharedPreferences(PhoneProtocol.PREFS, MODE_PRIVATE).edit().putBoolean(PhoneProtocol.KEY_SEARCH_PENDING, false).apply()

    private suspend fun sendMessageToNodes(path: String, map: DataMap) {
        withContext(Dispatchers.IO) {
            val client = Wearable.getMessageClient(this@PhoneCompanionActivity)
            val nodes = Tasks.await(Wearable.getNodeClient(this@PhoneCompanionActivity).getConnectedNodes())
            if (nodes.isEmpty()) throw IllegalStateException(getString(R.string.nodes_none))
            nodes.forEach { Tasks.await(client.sendMessage(it.id, path, map.toByteArray())) }
        }
    }

    @Composable
    private fun CompanionHome(focusSearch: Boolean) {
        val scope = rememberCoroutineScope()
        var nodeCount by remember { mutableStateOf<Int?>(null) }
        var status by remember { mutableStateOf("") }
        var bduss by remember { mutableStateOf(currentBduss()) }
        var stoken by remember { mutableStateOf(currentStoken()) }
        var sentAt by remember { mutableStateOf(securePrefs.getString(PhoneProtocol.KEY_LAST_SENT_AT, null)) }
        var searchPending by remember { mutableStateOf(pendingSearch()) }
        var keyword by remember { mutableStateOf("") }

        fun refreshNodes() {
            scope.launch {
                status = ""
                runCatching {
                    withContext(Dispatchers.IO) {
                        Tasks.await(Wearable.getNodeClient(this@PhoneCompanionActivity).getConnectedNodes()).size
                    }
                }.onSuccess {
                    nodeCount = it
                    if (it == 0) status = getString(R.string.nodes_none)
                }.onFailure {
                    status = getString(R.string.gms_missing)
                }
            }
        }

        fun sendCredentials() {
            val b = bduss.trim()
            if (b.isEmpty()) return
            scope.launch {
                status = ""
                runCatching {
                    val map = DataMap().apply { putString("bduss", b); putString("stoken", stoken ?: "") }
                    sendMessageToNodes(PhoneProtocol.PATH_CREDENTIALS, map)
                }.onSuccess {
                    val now = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date())
                    securePrefs.edit().putString(PhoneProtocol.KEY_LAST_SENT_AT, now).apply()
                    sentAt = now
                    status = getString(R.string.status_sent)
                }.onFailure {
                    status = getString(R.string.status_failed, it.message ?: "")
                }
            }
        }

        fun sendKeyword() {
            val k = keyword.trim()
            if (k.isEmpty()) return
            scope.launch {
                status = ""
                runCatching {
                    val req = PutDataMapRequest.create(PhoneProtocol.PATH_SEARCH).apply { dataMap.putString("keyword", k) }
                    withContext(Dispatchers.IO) {
                        Tasks.await(Wearable.getDataClient(this@PhoneCompanionActivity).putDataItem(req.asPutDataRequest().setUrgent()))
                    }
                }.onSuccess {
                    keyword = ""
                    clearPendingSearch()
                    searchPending = false
                    status = getString(R.string.status_sent)
                }.onFailure {
                    status = getString(R.string.status_failed, it.message ?: "")
                }
            }
        }

        fun revoke() {
            scope.launch {
                runCatching { sendMessageToNodes(PhoneProtocol.PATH_LOGOUT, DataMap()) }
                securePrefs.edit().remove(PhoneProtocol.KEY_BDUSS).remove(PhoneProtocol.KEY_STOKEN).apply()
                bduss = ""
                stoken = null
                status = getString(R.string.logout_sent)
            }
        }

        LaunchedEffect(Unit) { refreshNodes() }

        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.app_name) + " · 手机伴侣", style = MaterialTheme.typography.headlineSmall)
                if (status.isNotBlank()) {
                    Text(status, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                }

                // ① 手表连接
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.status_section), style = MaterialTheme.typography.titleMedium)
                        Text(
                            when (nodeCount) {
                                null -> "…"
                                0 -> stringResource(R.string.nodes_none)
                                else -> stringResource(R.string.nodes_count, nodeCount ?: 0)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        OutlinedButton(onClick = { refreshNodes() }) { Text(stringResource(R.string.btn_refresh)) }
                    }
                }

                // ② 账号授权
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.account_section), style = MaterialTheme.typography.titleMedium)
                        if (bduss.isEmpty()) {
                            Text(stringResource(R.string.account_empty), style = MaterialTheme.typography.bodyMedium)
                            Button(onClick = { loginLauncher.launch(Intent(this@PhoneCompanionActivity, WebViewLoginActivity::class.java)) }) {
                                Text(stringResource(R.string.btn_login))
                            }
                        } else {
                            Text(stringResource(R.string.cred_captured, mask(bduss)), style = MaterialTheme.typography.bodyMedium)
                            sentAt?.let { Text(stringResource(R.string.sent_at, it), style = MaterialTheme.typography.bodySmall) }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { sendCredentials() }) { Text(stringResource(R.string.btn_send)) }
                                TextButton(onClick = { loginLauncher.launch(Intent(this@PhoneCompanionActivity, WebViewLoginActivity::class.java)) }) {
                                    Text(stringResource(R.string.btn_relogin))
                                }
                            }
                            TextButton(onClick = { revoke() }) {
                                Text(stringResource(R.string.btn_revoke), color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                // ③ 远程输入
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.search_section), style = MaterialTheme.typography.titleMedium)
                        if (searchPending || focusSearch) {
                            Text(stringResource(R.string.search_pending), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedTextField(
                            value = keyword,
                            onValueChange = { keyword = it },
                            label = { Text(stringResource(R.string.search_hint)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                        )
                        Button(onClick = { sendKeyword() }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.btn_send_keyword))
                        }
                    }
                }

                Text(
                    stringResource(R.string.footer_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    companion object {
        fun mask(s: String): String =
            if (s.length <= 12) s.take(4) + "****" else s.take(4) + "…" + s.takeLast(4)
    }
}
