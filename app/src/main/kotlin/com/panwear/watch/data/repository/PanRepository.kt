package com.panwear.watch.data.repository

import com.panwear.watch.data.model.AccountInfo
import com.panwear.watch.data.model.DeviceCode
import com.panwear.watch.data.model.PanItem
import com.panwear.watch.data.model.PanPage
import com.panwear.watch.data.model.QuotaInfo
import com.panwear.watch.data.model.ShareInfo

sealed interface PollOutcome {
    data object Pending : PollOutcome
    data object Success : PollOutcome
    data class Denied(val message: String) : PollOutcome
    data class Failed(val message: String) : PollOutcome
}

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
    suspend fun createShare(paths: List<String>, password: String?, periodDays: Int): ShareInfo
    suspend fun cancelShare(shareId: String)
    suspend fun resolveDownload(fsId: Long): String
    suspend fun previewText(item: PanItem, maxBytes: Long): String
    suspend fun requestDeviceCode(): DeviceCode
    suspend fun pollDeviceToken(deviceCode: String): PollOutcome
    suspend fun loginWithCookies(bduss: String, stoken: String?)
    suspend fun logout()
}
