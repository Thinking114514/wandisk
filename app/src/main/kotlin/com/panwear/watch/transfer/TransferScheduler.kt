package com.panwear.watch.transfer

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.panwear.watch.data.local.TransferDao
import com.panwear.watch.data.local.TransferEntity
import com.panwear.watch.data.model.TransferStatus
import com.panwear.watch.data.model.TransferType
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TransferScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: TransferDao,
) {
    suspend fun enqueueDownload(remotePath: String, name: String, destDir: String, totalBytes: Long, fsId: Long): Long {
        val base = destDir.ifBlank {
            context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS)?.absolutePath ?: context.filesDir.absolutePath
        }
        val localPath = java.io.File(base, name).absolutePath
        val id = dao.insert(
            TransferEntity(
                type = TransferType.DOWNLOAD.name, remotePath = remotePath, displayName = name,
                localPath = localPath, totalBytes = totalBytes, fsId = fsId,
            )
        )
        start(id)
        return id
    }

    suspend fun enqueueUpload(sourceUri: String, name: String, remotePath: String, totalBytes: Long): Long {
        val id = dao.insert(
            TransferEntity(
                type = TransferType.UPLOAD.name, remotePath = remotePath, displayName = name,
                localPath = "", totalBytes = totalBytes, sourceUri = sourceUri,
            )
        )
        start(id)
        return id
    }

    private suspend fun start(id: Long) {
        val task = dao.get(id) ?: return
        val request = OneTimeWorkRequestBuilder<com.panwear.watch.transfer.TransferWorker>()
            .setInputData(Data.Builder().putLong(TransferWorker.KEY_ID, id).build())
            .addTag("pan_transfer")
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("pan-transfer-$id", ExistingWorkPolicy.REPLACE, request)
        if (task.status == TransferStatus.PAUSED.name) return
        dao.setStatus(id, TransferStatus.RUNNING.name, null)
    }

    suspend fun pause(id: Long) {
        WorkManager.getInstance(context).cancelUniqueWork("pan-transfer-$id")
        dao.setStatus(id, TransferStatus.PAUSED.name, null)
    }

    suspend fun resume(id: Long) {
        dao.setStatus(id, TransferStatus.QUEUED.name, null)
        start(id)
    }

    suspend fun cancel(id: Long) {
        WorkManager.getInstance(context).cancelUniqueWork("pan-transfer-$id")
        dao.setStatus(id, TransferStatus.CANCELLED.name, null)
    }

    suspend fun remove(id: Long) {
        WorkManager.getInstance(context).cancelUniqueWork("pan-transfer-$id")
        dao.delete(id)
    }
}
