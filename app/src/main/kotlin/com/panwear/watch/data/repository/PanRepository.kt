package com.panwear.watch.data.repository

import com.panwear.watch.data.model.AccountInfo
import com.panwear.watch.data.model.PanItem
import com.panwear.watch.data.model.PanPage
import com.panwear.watch.data.model.QuotaInfo
import com.panwear.watch.data.model.ShareInfo

interface PanRepository {
    suspend fun list(path: String, start: Int, limit: Int, order: String): PanPage
    suspend fun search(keyword: String, page: Int, limit: Int): PanPage
    suspend fun quota(): QuotaInfo
    suspend fun account(): AccountInfo
    suspend fun createFolder(path: String)
    suspend fun rename(path: String, newName: String)
    suspend fun delete(paths: List<String>)
    suspend fun move(paths: List<String>, dest: String)
    suspend fun copy(paths: List<String>, dest: String)
    suspend fun recycleList(page: Int, limit: Int): PanPage
    suspend fun restore(paths: List<String>)
    suspend fun purge(paths: List<String>)
    suspend fun createShare(fsIds: List<Long>, password: String?, periodDays: Int): ShareInfo
    suspend fun listShares(page: Int): List<com.panwear.watch.data.model.ShareRecord>
    /** 查回分享的提取码与真实短链，返回 (pwd, link)。 */
    suspend fun shareSurlInfo(shareId: Long): Pair<String?, String?>
    suspend fun cancelShares(shareIds: List<Long>)
    suspend fun resolveDownload(path: String): String
    suspend fun previewText(item: PanItem, maxBytes: Long): String
    suspend fun previewImageBytes(item: PanItem, maxBytes: Long): ByteArray
    suspend fun archiveList(path: String, subpath: String = "/"): List<com.panwear.watch.data.model.ArchiveEntry>
    suspend fun unzip(path: String, topath: String): Long
    suspend fun unzipTaskStatus(taskId: Long): com.panwear.watch.data.model.UnzipTask
    suspend fun previewDocBytes(item: PanItem, maxBytes: Long): ByteArray
    /** 文档预览：流式下载到目标文件（带重试），返回实际字节数。 */
    suspend fun downloadDocTo(item: PanItem, target: java.io.File, maxBytes: Long): Long
    suspend fun loginWithCookies(bduss: String, stoken: String?)
    suspend fun logout()
}
