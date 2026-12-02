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

    /** 数据库写入节流：进度至少间隔 500ms 才落库一次，避免 Room Flow 高频触发整页重组。 */
    private var lastDbWrite = 0L
    private suspend fun throttledUpdate(id: Long, done: Long, status: String, speed: Long, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastDbWrite < 500) return
        dao.update(id, done, status, speed, null)
        lastDbWrite = now
    }

    /** 暂停/取消检查随节流一起做，不再每读一个 chunk 查一次库。 */
    private suspend fun checkPaused(id: Long): Boolean {
        val s = dao.get(id)?.status
        return s == TransferStatus.PAUSED.name || s == TransferStatus.CANCELLED.name
    }

    private suspend fun runSimulation(task: com.panwear.watch.data.local.TransferEntity) {
        var done = task.bytesDone
        val total = task.totalBytes.coerceAtLeast(1)
        setForegroundAsync(TransferNotifications.foregroundInfo(applicationContext, task.id, task.displayName, 0))
        while (coroutineContext.isActive && done < total) {
            delay(200)
            done = (done + total / 50 + 65536).coerceAtMost(total)
            val pct = (done * 100 / total).toInt()
            throttledUpdate(task.id, done, TransferStatus.RUNNING.name, total / 5)
            setProgress(workDataOf("progress" to pct))
            if (checkPaused(task.id)) return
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
            var sample = bytes
            var sampleAt = System.currentTimeMillis()
            while (coroutineContext.isActive) {
                val read = src.read(chunk, 262144L)
                if (read == -1L) break
                val data = chunk.readByteArray()
                raf.write(data, 0, data.size)
                bytes += data.size
                val now = System.currentTimeMillis()
                if (now - lastDbWrite >= 500) {
                    val speed = if (now > sampleAt) (bytes - sample) * 1000 / (now - sampleAt) else 0
                    throttledUpdate(task.id, bytes, TransferStatus.RUNNING.name, speed)
                    setProgress(workDataOf("progress" to (bytes * 100 / task.totalBytes.coerceAtLeast(1)).toInt()))
                    sample = bytes
                    sampleAt = now
                    // 暂停/取消检查随节流一起执行，不再每个 chunk 查库。
                    if (checkPaused(task.id)) return
                }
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
                throttledUpdate(task.id, uploaded, TransferStatus.RUNNING.name, 0)
                setProgress(workDataOf("progress" to (uploaded * 100 / total).toInt()))
                if (System.currentTimeMillis() - lastDbWrite < 100) continue
                if (checkPaused(task.id)) return
            }
        } ?: throw IllegalStateException("无法读取源文件")

        api.commitUpload(task.remotePath, total, uploadId, md5s)
        dao.update(task.id, total, TransferStatus.COMPLETED.name, 0, null)
    }

    companion object {
        const val KEY_ID = "transfer_id"
    }
}
