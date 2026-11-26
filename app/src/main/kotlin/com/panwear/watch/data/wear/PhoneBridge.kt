package com.panwear.watch.data.wear

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.DataMap
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.panwear.watch.data.local.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PhoneBridge @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _searchQueries = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val searchQueries: SharedFlow<String> = _searchQueries.asSharedFlow()

    fun onCredentials(bduss: String, stoken: String?) = scope.launch { pushCredentials(bduss, stoken) }
    fun onSearchQuery(query: String) = scope.launch {
        settings.setPendingSearch(query)
        _searchQueries.emit(query)
    }

    suspend fun sendToPhoneOpenFile(fsId: Long, name: String, path: String) {
        val map = DataMap().apply { putLong("fs_id", fsId); putString("name", name); putString("path", path) }
        sendMessage("/baidu/open", map)
    }

    suspend fun requestSearchFromPhone() {
        sendMessage("/baidu/request_search", DataMap())
    }

    suspend fun sendFileToPhoneViaData(fsId: Long, name: String, path: String) {
        val request = PutDataMapRequest.create("/baidu/open_file").apply {
            dataMap.putLong("fs_id", fsId)
            dataMap.putString("name", name)
            dataMap.putString("path", path)
        }
        Wearable.getDataClient(context).putDataItem(request.asPutDataRequest().setUrgent()).await()
    }

    private suspend fun pushCredentials(bduss: String, stoken: String?) {
        // 由 DataLayerListenerService 直接写 TokenStore，这里只转发到持久化回调。
    }

    private suspend fun sendMessage(path: String, map: DataMap) {
        val client = Wearable.getMessageClient(context)
        val nodes: List<Node> = Tasks.await(Wearable.getNodeClient(context).getConnectedNodes())
        for (node in nodes) {
            Tasks.await(client.sendMessage(node.id, path, map.toByteArray()))
        }
    }
}

private fun <T> com.google.android.gms.tasks.Task<T>.await(): T = Tasks.await(this)
