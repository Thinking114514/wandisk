package com.panwear.watch.transfer

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.work.ForegroundInfo
import com.panwear.watch.R

object TransferNotifications {
    const val CHANNEL_ID = "pan_transfer"
    const val NOTIFICATION_ID_BASE = 4000

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "文件传输", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "下载与上传任务进度"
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
        return ForegroundInfo(NOTIFICATION_ID_BASE + (id % 1000).toInt(), notification)
    }
}
