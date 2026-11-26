package com.panwear.watch.phone

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMap
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

/**
 * 手机侧数据层监听（路径约定见 PhoneProtocol）：
 *  - /baidu/request_search：手表请求「从手机端输入」→ 记 pending 标记 + 通知直达输入区
 *  - /baidu/open、/baidu/open_file：手表请求在手机端打开文件
 */
class CompanionListenerService : WearableListenerService() {

    override fun onMessageReceived(messageEvent: MessageEvent) {
        when (messageEvent.path) {
            PhoneProtocol.PATH_REQUEST_SEARCH -> {
                getSharedPreferences(PhoneProtocol.PREFS, Context.MODE_PRIVATE)
                    .edit().putBoolean(PhoneProtocol.KEY_SEARCH_PENDING, true).apply()
                notify(getString(R.string.search_requested), withFocusSearch = true)
            }
            PhoneProtocol.PATH_OPEN -> {
                val map = runCatching { DataMap.fromByteArray(messageEvent.data) }.getOrNull()
                openOnPhone(map?.getString("name") ?: getString(R.string.open_on_phone))
            }
            else -> Unit
        }
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        try {
            for (event in dataEvents) {
                if (event.type != DataEvent.TYPE_CHANGED) continue
                val item = event.dataItem
                when (item.uri.path) {
                    PhoneProtocol.PATH_OPEN_FILE -> {
                        val map = item.data?.let { DataMap.fromByteArray(it) }
                        openOnPhone(map?.getString("name") ?: getString(R.string.open_on_phone))
                    }
                    PhoneProtocol.PATH_CRASH -> {
                        val map = item.data?.let { DataMap.fromByteArray(it) }
                        val stack = map?.getString("stack") ?: "（无堆栈）"
                        notifyCrash(stack)
                    }
                }
            }
        } finally {
            dataEvents.release()
        }
    }

    private fun notifyCrash(stack: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_CRASH, "腕盘崩溃", NotificationManager.IMPORTANCE_HIGH)
        )
        val intent = Intent(this, PhoneCompanionActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pi = PendingIntent.getActivity(
            this, 1, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        nm.notify(
            2,
            NotificationCompat.Builder(this, CHANNEL_CRASH)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle("手表端崩溃")
                .setContentText(stack.lineSequence().take(3).joinToString("\n"))
                .setStyle(NotificationCompat.BigTextStyle().bigText(stack.take(2000)))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
        )
    }

    /** TODO: verify —— 网盘文件在手机网页端的深链格式以抓包为准，当前仅打开网盘主页。 */
    private fun openOnPhone(name: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://pan.baidu.com/disk/main?from=watch"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(intent) }.onFailure { notify(name, withFocusSearch = false) }
    }

    private fun notify(text: String, withFocusSearch: Boolean) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.app_name), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val intent = Intent(this, PhoneCompanionActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(PhoneProtocol.EXTRA_FOCUS_SEARCH, withFocusSearch)
        val pi = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        nm.notify(
            1,
            NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle(getString(R.string.app_name))
                .setContentText(text)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
        )
    }

    companion object {
        private const val CHANNEL_ID = "pan_phone"
        private const val CHANNEL_CRASH = "pan_crash"
    }
}
