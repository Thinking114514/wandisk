package com.panwear.watch.transfer

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.ForegroundInfo
import com.panwear.watch.R
import com.panwear.watch.ui.i18n.tx

object TransferNotifications {
    const val CHANNEL_ID = "pan_transfer"
    const val NOTIFICATION_ID_BASE = 4000

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, tx("文件传输"), NotificationManager.IMPORTANCE_LOW).apply {
                    description = tx("下载与上传任务进度")
                }
            )
        }
    }

    fun foregroundInfo(context: Context, id: Long, name: String, progress: Int): ForegroundInfo {
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(name)
            .setContentText("$progress%")
            .setProgress(100, progress, false)
            .setOngoing(true)
            .build()
        val nid = NOTIFICATION_ID_BASE + (id % 1000).toInt()
        // Android 14 (API 34)+ 要求前台服务必须声明类型，否则抛 InvalidForegroundServiceTypeException。
        // 传输属于 dataSync 类型；低版本保持两参数构造以兼容。
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ForegroundInfo(nid, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(nid, notification)
        }
    }
}
