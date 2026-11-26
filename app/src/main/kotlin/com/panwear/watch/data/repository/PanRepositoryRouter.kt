package com.panwear.watch.data.repository

import com.panwear.watch.data.local.SettingsRepository
import com.panwear.watch.data.local.TokenStore
import com.panwear.watch.data.model.AccountInfo
import com.panwear.watch.data.model.DeviceCode
import com.panwear.watch.data.model.PanItem
import com.panwear.watch.data.model.PanPage
import com.panwear.watch.data.model.QuotaInfo
import com.panwear.watch.data.model.ShareInfo
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** 根据设置动态切换 Mock / 远端实现，保持 UI 层只依赖 PanRepository。 */
@Singleton
class PanRepositoryRouter @Inject constructor(
    private val mock: MockPanRepository,
    private val remote: RemotePanRepository,
    private val settings: SettingsRepository,
    private val tokenStore: TokenStore,
) : PanRepository {
    private suspend fun delegate(): PanRepository = if (settings.settings.first().useMock) mock else remote

    override suspend fun list(path: String, start: Int, limit: Int, order: String): PanPage = delegate().list(path, start, limit, order)
    override suspend fun search(keyword: String, page: Int, limit: Int): PanPage = delegate().search(keyword, page, limit)
    override suspend fun quota(): QuotaInfo = delegate().quota()
    override suspend fun account(): AccountInfo = delegate().account()
    override suspend fun createFolder(path: String) = delegate().createFolder(path)
    override suspend fun rename(path: String, newName: String) = delegate().rename(path, newName)
    override suspend fun delete(paths: List<String>) = delegate().delete(paths)
    override suspend fun move(paths: List<String>, dest: String) = delegate().move(paths, dest)
    override suspend fun copy(paths: List<String>, dest: String) = delegate().copy(paths, dest)
    override suspend fun recycleList(page: Int, limit: Int): PanPage = delegate().recycleList(page, limit)
    override suspend fun restore(paths: List<String>) = delegate().restore(paths)
    override suspend fun purge(paths: List<String>) = delegate().purge(paths)
    override suspend fun createShare(paths: List<String>, password: String?, periodDays: Int): ShareInfo = delegate().createShare(paths, password, periodDays)
    override suspend fun cancelShare(shareId: String) = delegate().cancelShare(shareId)
    override suspend fun resolveDownload(fsId: Long): String = delegate().resolveDownload(fsId)
    override suspend fun previewText(item: PanItem, maxBytes: Long): String = delegate().previewText(item, maxBytes)
    override suspend fun requestDeviceCode(): DeviceCode = delegate().requestDeviceCode()
    override suspend fun pollDeviceToken(deviceCode: String): PollOutcome = delegate().pollDeviceToken(deviceCode)
    override suspend fun loginWithCookies(bduss: String, stoken: String?) = delegate().loginWithCookies(bduss, stoken)
    override suspend fun logout() {
        delegate().logout()
        tokenStore.clear()
    }
}
