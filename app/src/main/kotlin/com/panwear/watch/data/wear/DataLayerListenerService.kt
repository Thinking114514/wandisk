package com.panwear.watch.data.wear

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMap
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.panwear.watch.data.local.TokenStore
import com.panwear.watch.data.model.VipLevel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * 接收手机端下发的 BDUSS/STOKEN、登出指令、搜索词与文件打开请求。
 * 协议（与手机端 App 约定，见 phone 模块 PhoneProtocol）：
 *  - MessageClient path = /baidu/credentials，data = DataMap{bduss, stoken}
 *  - MessageClient path = /baidu/logout，通知手表清除凭证
 *  - DataClient path = /baidu/search，data = DataMap{keyword}
 */
@AndroidEntryPoint
class DataLayerListenerService : WearableListenerService() {
    @Inject lateinit var tokenStore: TokenStore
    @Inject lateinit var bridge: PhoneBridge

    override fun onMessageReceived(messageEvent: MessageEvent) {
        val map = runCatching { DataMap.fromByteArray(messageEvent.data) }.getOrNull() ?: DataMap()
        when (messageEvent.path) {
            PATH_CREDENTIALS -> {
                val bduss = map.getString("bduss", "")
                val stoken = map.getString("stoken")?.takeIf { it.isNotBlank() }
                if (bduss.isNotBlank()) {
                    tokenStore.saveCookie(bduss, stoken, map.getString("display_name"), parseVip(map.getInt("vip")))
                }
            }
            PATH_LOGOUT -> tokenStore.clear()
            else -> Unit
        }
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        try {
            for (event in dataEvents) {
                if (event.type != DataEvent.TYPE_CHANGED) continue
                val item = event.dataItem
                if (item.uri.path == PATH_SEARCH) {
                    val map = item.data?.let { DataMap.fromByteArray(it) }
                    map?.getString("keyword")?.takeIf { it.isNotBlank() }?.let { bridge.onSearchQuery(it) }
                }
            }
        } finally {
            dataEvents.release()
        }
    }

    private fun parseVip(v: Int): VipLevel = VipLevel.entries.getOrElse(v) { VipLevel.UNKNOWN }

    companion object {
        const val PATH_CREDENTIALS = "/baidu/credentials"
        const val PATH_LOGOUT = "/baidu/logout"
        const val PATH_SEARCH = "/baidu/search"
    }
}
