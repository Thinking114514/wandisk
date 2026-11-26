package com.panwear.watch.transfer

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.panwear.watch.data.local.SettingsRepository
import com.panwear.watch.data.local.TransferDao
import com.panwear.watch.data.model.TransferStatus
import com.panwear.watch.data.model.TransferType
import com.panwear.watch.data.remote.BaiduConstants
import com.panwear.watch.data.remote.BaiduPanApi
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import okio.Buffer
import java.io.RandomAccessFile

@HiltWorker
class TransferWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val dao: TransferDao,
    private val api: BaiduPanApi,
    private val settings: SettingsRepository,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val id = inputData.getLong(KEY_ID, -1L)
        val task = dao.get(id) ?: return Result.success()
        val mock = settings.settings.first().useMock
        return try {
            if (mock) runSimulation(task) else when (task.type) {
                TransferType.DOWNLOAD.name -> runDownload(task)
                else -> runUpload(task)
            }
            Result.success()
        } catch (e: Exception) {
            if (isStopped) {
                dao.setStatus(id, TransferStatus.PAUSED.name, null)
            } else {
                val ui = com.panwear.watch.data.remote.BaiduErrorMapper.toUi(e)
                dao.update(id, task.bytesDone, TransferStatus.FAILED.name, 0, ui.message)
            }
            Result.retry()
        }
    }

    private suspend fun runSimulation(task: com.panwear.watch.data.local.TransferEntity) {
        var done = task.bytesDone
        val total = task.totalBytes.coerceAtLeast(1)
        setForegroundAsync(TransferNotifications.foregroundInfo(applicationContext, task.id, task.displayName, 0))
        while (coroutineContext.isActive && done < total) {
            delay(120)
            done = (done + total / 50 + 65536).coerceAtMost(total)
            val pct = (done * 100 / total).toInt()
            dao.update(task.id, done, TransferStatus.RUNNING.name, total / 5, null)
            setProgress(workDataOf("progress" to pct))
            val current = dao.get(task.id)
            if (current?.status == TransferStatus.PAUSED.name || current?.status == TransferStatus.CANCELLED.name) return
        }
        dao.update(task.id, total, TransferStatus.COMPLETED.name, 0, null)
    }

    private suspend fun runDownload(task: com.panwear.watch.data.local.TransferEntity) {
        val link = api.resolveDownload(task.fsId ?: throw IllegalStateException("缺少文件 id"))
        val file = java.io.File(task.localPath)
        file.parentFile?.mkdirs()
        val raf = RandomAccessFile(file, "rw")
        var offset = raf.length()
        raf.seek(offset)
        setForegroundAsync(TransferNotifications.foregroundInfo(applicationContext, task.id, task.displayName, 0))
        val resp = api.openDownload(link, offset)
        val body = resp.body ?: throw IllegalStateException("空响应")
        body.source().use { src ->
            val chunk = Buffer()
            var bytes = offset
            var lastUpdate = 0L
            var sample = bytes
            var sampleAt = System.currentTimeMillis()
            while (coroutineContext.isActive) {
                val read = src.read(chunk, 65536L)
                if (read == -1L) break
                val data = chunk.readByteArray()
                raf.write(data, 0, data.size)
                bytes += data.size
                val now = System.currentTimeMillis()
                if (now - lastUpdate >= 500) {
                    val speed = if (now > sampleAt) (bytes - sample) * 1000 / (now - sampleAt) else 0
                    dao.update(task.id, bytes, TransferStatus.RUNNING.name, speed, null)
                    setProgress(workDataOf("progress" to (bytes * 100 / task.totalBytes.coerceAtLeast(1)).toInt()))
                    lastUpdate = now
                    sample = bytes
                    sampleAt = now
                }
                val current = dao.get(task.id)
                if (current?.status == TransferStatus.PAUSED.name || current?.status == TransferStatus.CANCELLED.name) return
            }
        }
        raf.close()
        dao.update(task.id, task.totalBytes.coerceAtLeast(offset), TransferStatus.COMPLETED.name, 0, null)
    }

    private suspend fun runUpload(task: com.panwear.watch.data.local.TransferEntity) {
        val uri = task.sourceUri ?: throw IllegalStateException("缺少源文件")
        val resolver = applicationContext.contentResolver
        val chunkSize = settings.settings.first().chunkSizeMb * 1024L * 1024L
        val total = task.totalBytes.coerceAtLeast(1)

        // 第一遍：计算每片 MD5。
        val md5s = mutableListOf<String>()
        resolver.openInputStream(android.net.Uri.parse(uri))?.use { input ->
            val buf = ByteArray(chunkSize.toInt())
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                md5s.add(TransferPlanner.md5Hex(buf.copyOf(read)))
            }
        } ?: throw IllegalStateException("无法读取源文件")

        val pre = api.precreate(task.remotePath, total, md5s)
        val uploadId = pre.uploadid ?: throw IllegalStateException("预上传未返回 uploadid")
        setForegroundAsync(TransferNotifications.foregroundInfo(applicationContext, task.id, task.displayName, 0))

        var uploaded = 0L
        var partSeq = 0
        resolver.openInputStream(android.net.Uri.parse(uri))?.use { input ->
            val buf = ByteArray(chunkSize.toInt())
            while (true) {
                if (!coroutineContext.isActive) return
                val read = input.read(buf)
                if (read <= 0) break
                val chunk = buf.copyOf(read)
                val form = mapOf(
                    "method" to "upload", "type" to "tmpfile", "path" to task.remotePath,
                    "uploadid" to uploadId, "partseq" to partSeq.toString(),
                )
                // TODO: verify —— 上传域名应通过「获取上传域名」接口获取，勿在生产写死示例域名。
                api.uploadChunk(BaiduConstants.PCS_BASE + "/rest/2.0/pcs/superfile2", form, chunk)
                uploaded += read
                partSeq += 1
                dao.update(task.id, uploaded, TransferStatus.RUNNING.name, 0, null)
                setProgress(workDataOf("progress" to (uploaded * 100 / total).toInt()))
                val current = dao.get(task.id)
                if (current?.status == TransferStatus.PAUSED.name || current?.status == TransferStatus.CANCELLED.name) return
            }
        } ?: throw IllegalStateException("无法读取源文件")

        api.commitUpload(task.remotePath, total, uploadId, md5s)
        dao.update(task.id, total, TransferStatus.COMPLETED.name, 0, null)
    }

    companion object {
        const val KEY_ID = "transfer_id"
    }
}
