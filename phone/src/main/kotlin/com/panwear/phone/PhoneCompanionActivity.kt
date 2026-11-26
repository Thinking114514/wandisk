package com.panwear.phone

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.DataMap
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class PhoneCompanionActivity : ComponentActivity() {
    private val scope = CoroutineScope(Dispatchers.IO)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    var bduss by remember { mutableStateOf("") }
                    var stoken by remember { mutableStateOf("") }
                    var keyword by remember { mutableStateOf("") }
                    var status by remember { mutableStateOf("就绪") }
                    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("腕盘手表伴侣", style = MaterialTheme.typography.headlineSmall)
                        Text(status, style = MaterialTheme.typography.bodyMedium)
                        OutlinedTextField(bduss, { bduss = it }, label = { Text("BDUSS") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(stoken, { stoken = it }, label = { Text("STOKEN（可空）") }, modifier = Modifier.fillMaxWidth())
                        Button(onClick = { sendCredentials(bduss, stoken) { status = it } }, modifier = Modifier.fillMaxWidth()) { Text("下发凭证到手表") }
                        OutlinedTextField(keyword, { keyword = it }, label = { Text("搜索词") }, modifier = Modifier.fillMaxWidth())
                        Button(onClick = { sendSearch(keyword) { status = it } }, modifier = Modifier.fillMaxWidth()) { Text("发送搜索词到手表") }
                    }
                }
            }
        }
    }

    private fun sendCredentials(bduss: String, stoken: String, done: (String) -> Unit) {
        scope.launch {
            runCatching {
                val map = DataMap().apply { putString("bduss", bduss); putString("stoken", stoken) }
                sendMessage("/baidu/credentials", map)
            }.onSuccess { done("已下发凭证") }.onFailure { done("失败：${it.message}") }
        }
    }

    private fun sendSearch(keyword: String, done: (String) -> Unit) {
        scope.launch {
            runCatching {
                val request = PutDataMapRequest.create("/baidu/search").apply { dataMap.putString("keyword", keyword) }
                Wearable.getDataClient(this@PhoneCompanionActivity).putDataItem(request.asPutDataRequest().setUrgent()).await()
            }.onSuccess { done("已发送搜索词") }.onFailure { done("失败：${it.message}") }
        }
    }

    private suspend fun sendMessage(path: String, map: DataMap) {
        val client = Wearable.getMessageClient(this)
        val nodes = Tasks.await(Wearable.getNodeClient(this).getConnectedNodes())
        nodes.forEach { Tasks.await(client.sendMessage(it.id, path, map.toByteArray())) }
    }

    private fun <T> com.google.android.gms.tasks.Task<T>.await(): T = Tasks.await(this)
}
