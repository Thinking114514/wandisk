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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import okio.Buffer
import okio.buffer
import java.io.RandomAccessFile
import com.panwear.watch.ui.i18n.tx

@HiltWorker
class TransferWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val dao: TransferDao,
    private val api: BaiduPanApi,
    private val shareApi: com.panwear.watch.data.remote.BaiduShareGuestApi,
    private val settings: SettingsRepository,
    private val apiLog: com.panwear.watch.util.ApiLog,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val id = inputData.getLong(KEY_ID, -1L)
        val task = dao.get(id) ?: return Result.success()
        apiLog.append("transfer", "任务开始 id=$id type=${task.type} name=${task.displayName} size=${task.totalBytes} src=${task.sourceUri?.take(80)} remote=${task.remotePath}")
        return try {
            // 体验模式（模拟传输）已移除，一律走真实上传/下载。
            when (task.type) {
                TransferType.DOWNLOAD.name -> runDownload(task)
                else -> runUpload(task)
            }
            Result.success()
        } catch (e: Exception) {
            apiLog.append("transfer", "任务失败 id=$id ${e.javaClass.simpleName}: ${e.message}")
            // 下载失败且目标文件仍是 0 字节（刚建空壳就失败，如 HTTP 403/网络错误）时删除空壳，
            // 避免本地文件管理器里留下误导性的 0B 文件；已续传的部分文件保留以便下次续传。
            if (task.type == TransferType.DOWNLOAD.name && task.localPath.isNotBlank()) {
                runCatching {
                    val f = java.io.File(task.localPath)
                    if (f.exists() && f.length() == 0L && f.delete()) {
                        apiLog.append("transfer", "已清理下载空壳 id=$id path=${task.localPath.take(120)}")
                    }
                }
            }
            if (isStopped) {
                dao.setStatus(id, TransferStatus.PAUSED.name, null)
            } else {
                val ui = com.panwear.watch.data.remote.BaiduErrorMapper.toUi(e)
                dao.update(id, task.bytesDone, TransferStatus.FAILED.name, 0, ui.message)
            }
            // 只有可重试错误（网络抖动、限流、5xx）才走 backoff 重试；
            // 400/404 这类请求错误重试也不会成功，直接失败避免无限重试刷屏。
            val retryable = (e as? com.panwear.watch.data.remote.BaiduApiException)?.retryable ?: (e is java.io.IOException)
            if (retryable) Result.retry() else Result.failure()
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

    private suspend fun runDownload(task: com.panwear.watch.data.local.TransferEntity) {
        // share:// 前缀 = 别人分享的链接下载：解码会话现取限时 sign 换 dlink，走 netdisk UA 通道
        val isShareTask = task.remotePath.startsWith("share://")
        val link = if (isShareTask) {
            shareApi.resolveShareDownloadLink(task.remotePath)
        } else {
            api.resolveDownload(task.remotePath.ifBlank { throw IllegalStateException(tx("缺少文件路径")) })
        }
        val file = java.io.File(task.localPath)
        file.parentFile?.mkdirs()
        val raf = RandomAccessFile(file, "rw")
        var offset = raf.length()
        raf.seek(offset)
        setForegroundAsync(TransferNotifications.foregroundInfo(applicationContext, task.id, task.displayName, 0))
        val resp = if (isShareTask) shareApi.openDownload(link, offset) else api.openDownload(link, offset)
        val body = resp.body ?: throw IllegalStateException(tx("空响应"))
        // PCS 错误时返回 JSON（errno/msg）而非文件流，不能写进文件，否则得到损坏文件。
        // 注意：不能用 readUtf8(512)——短 JSON 不足 512 字节会抛 EOFException，把真实错误掩盖掉。
        val ctype = resp.header("Content-Type").orEmpty()
        apiLog.append("transfer", "下载响应 name=${task.displayName} HTTP=${resp.code} ctype=$ctype len=${resp.header("Content-Length")} finalUrl=${resp.request.url.toString().take(160)}")
        if (!resp.isSuccessful || ctype.contains("json", true) || ctype.contains("text", true)) {
            val preview = runCatching { body.string() }.getOrDefault("").take(300)
            body.close()
            apiLog.append("transfer", "下载错误体 name=${task.displayName} HTTP=${resp.code} body=$preview")
            throw IllegalStateException(tx("下载接口返回错误（HTTP {0} {1}）：{2}", resp.code, ctype, preview))
        }
        var bytes = offset
        body.source().use { src ->
            val chunk = Buffer()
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
        apiLog.append("transfer", "下载完成 name=${task.displayName} 共写入 ${bytes - offset} 字节")
        dao.update(task.id, task.totalBytes.coerceAtLeast(offset), TransferStatus.COMPLETED.name, 0, null)
    }

    private suspend fun runUpload(task: com.panwear.watch.data.local.TransferEntity) {
        val uri = task.sourceUri ?: throw IllegalStateException(tx("缺少源文件"))
        val resolver = applicationContext.contentResolver
        val settingMb = settings.settings.first().chunkSizeMb
        // 自动分片：百度 superfile2 要求每片 >= 4MB，自动模式统一用标准 4MB；手动值低于 4MB 也会抬到 4MB。
        val chunkSize = TransferPlanner.effectiveChunkSizeBytes(settingMb, task.totalBytes)
        val total = task.totalBytes.coerceAtLeast(1)
        val mode = if (settingMb <= 0) "自动" else if (settingMb < 4) "自动(旧值${settingMb}M已修正)" else "手动${settingMb}M"
        apiLog.append("transfer", "上传开始 name=${task.displayName} total=$total chunk=$chunkSize 分片=$mode uri=$uri")

        // 第一遍：计算每片 MD5。
        val md5s = mutableListOf<String>()
        resolver.openInputStream(android.net.Uri.parse(uri))?.use { input ->
            val buf = ByteArray(chunkSize.toInt())
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                md5s.add(TransferPlanner.md5Hex(buf.copyOf(read)))
            }
        } ?: throw IllegalStateException(tx("无法读取源文件"))
        apiLog.append("transfer", "MD5 完成 片数=${md5s.size} 首片=${md5s.firstOrNull()?.take(10)}")

        val pre = api.precreate(task.remotePath, total, md5s)
        val uploadId = pre.uploadid ?: throw IllegalStateException(tx("预上传未返回 uploadid"))
        apiLog.append("transfer", "precreate 成功 uploadid=$uploadId")
        // uploadid 绑定了特定 PCS 服务器，分片必须传到同一台，否则 31299 Invalid param size。
        val uploadBase = api.locateUploadServer(task.remotePath, uploadId)
        apiLog.append("transfer", "上传服务器=$uploadBase")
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
                // 与官方文档/可用实现保持一致：method/type/path/uploadid/partseq，
                // 不带 size/offset（之前多带 size 反而在部分服务器上报 31299）。
                val form = mapOf(
                    "method" to "upload", "type" to "tmpfile", "path" to task.remotePath,
                    "uploadid" to uploadId, "partseq" to partSeq.toString(),
                )
                api.uploadChunk(uploadBase + "/rest/2.0/pcs/superfile2", form, chunk)
                uploaded += read
                partSeq += 1
                apiLog.append("transfer", "分片 #$partSeq 完成 ${uploaded}/$total")
                throttledUpdate(task.id, uploaded, TransferStatus.RUNNING.name, 0)
                setProgress(workDataOf("progress" to (uploaded * 100 / total).toInt()))
                if (System.currentTimeMillis() - lastDbWrite < 100) continue
                if (checkPaused(task.id)) return
            }
        } ?: throw IllegalStateException(tx("无法读取源文件"))

        api.commitUpload(task.remotePath, total, uploadId, md5s)
        apiLog.append("transfer", "commit 成功 上传完成 ${task.displayName}")
        dao.update(task.id, total, TransferStatus.COMPLETED.name, 0, null)
    }

    companion object {
        const val KEY_ID = "transfer_id"
    }
}
