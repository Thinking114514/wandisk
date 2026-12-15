package com.panwear.watch.data.repository

import com.panwear.watch.data.local.TokenStore
import com.panwear.watch.data.model.AuthSession
import com.panwear.watch.data.model.ErrorAction
import com.panwear.watch.data.remote.BaiduApiException
import com.panwear.watch.data.remote.BaiduPanApi
import javax.inject.Inject
import javax.inject.Singleton
import com.panwear.watch.ui.i18n.tx

@Singleton
class RemotePanRepository @Inject constructor(
    private val api: BaiduPanApi,
    private val tokenStore: TokenStore,
) : PanRepository {
    override suspend fun list(path: String, start: Int, limit: Int, order: String) = withCookie { api.list(path, start, limit, order) }
    override suspend fun search(keyword: String, page: Int, limit: Int) = withCookie { api.search(keyword, page, limit) }
    override suspend fun quota() = withCookie { api.quota() }
    override suspend fun account() = withCookie { api.account() }
    override suspend fun createFolder(path: String) = withCookie { api.createFolder(path) }
    override suspend fun rename(path: String, newName: String) = withCookie { api.rename(path, newName) }
    override suspend fun delete(paths: List<String>) = withCookie { api.delete(paths) }
    override suspend fun move(paths: List<String>, dest: String) = withCookie { api.move(paths, dest) }
    override suspend fun copy(paths: List<String>, dest: String) = withCookie { api.copy(paths, dest) }
    override suspend fun recycleList(page: Int, limit: Int) = withCookie { api.recycleList(page, limit) }
    override suspend fun restore(paths: List<String>) = withCookie { api.restore(paths) }
    override suspend fun purge(paths: List<String>) = withCookie { api.purge(paths) }
    override suspend fun createShare(fsIds: List<Long>, password: String?, periodDays: Int) = withCookie { api.createShare(fsIds, password, periodDays) }
    override suspend fun cancelShares(shareIds: List<Long>) = withCookie { api.cancelShares(shareIds) }
    override suspend fun listShares(page: Int) = withCookie { api.listShares(page) }
    override suspend fun shareSurlInfo(shareId: Long) = withCookie { api.shareSurlInfo(shareId) }
    override suspend fun resolveDownload(path: String) = withCookie { api.resolveDownload(path) }
    override suspend fun previewText(item: com.panwear.watch.data.model.PanItem, maxBytes: Long) =
        api.previewText(resolveDownload(item.path), maxBytes)

    override suspend fun previewImageBytes(item: com.panwear.watch.data.model.PanItem, maxBytes: Long) =
        api.previewImageBytes(resolveDownload(item.path), maxBytes)
    override suspend fun archiveList(path: String, subpath: String) = withCookie { api.archiveList(path, subpath) }
    override suspend fun unzip(path: String, topath: String) = withCookie { api.unzip(path, topath) }
    override suspend fun unzipTaskStatus(taskId: Long) = withCookie { api.unzipTaskStatus(taskId) }
    override suspend fun previewDocBytes(item: com.panwear.watch.data.model.PanItem, maxBytes: Long) =
        api.previewDocBytes(resolveDownload(item.path), maxBytes)

    override suspend fun downloadDocTo(item: com.panwear.watch.data.model.PanItem, target: java.io.File, maxBytes: Long) =
        api.downloadDocTo(resolveDownload(item.path), target, maxBytes)

    override suspend fun loginWithCookies(bduss: String, stoken: String?) {
        // 真 BDUSS 是一长串字母数字（约 200+ 字符）。过短/含空白说明粘贴内容不对，
        // 直接给出明确提示，避免"看起来登录了但主页报错"的困惑。
        if (bduss.isBlank() || bduss.length < 32 || bduss.any { it.isWhitespace() || it == '"' || it == '\'' }) {
            throw BaiduApiException(null, null, null, ErrorAction.LOGIN,
                tx("BDUSS 无效：请在手机浏览器 Cookie 里复制 BDUSS 条目的 Value 值（一长串字母数字）"), false)
        }
        tokenStore.saveCookie(bduss, stoken, null)
        // 用一次轻量请求验证凭证有效性，失败即回滚。
        try {
            api.list("/", 0, 1, "name")
        } catch (e: Exception) {
            tokenStore.clear()
            throw e
        }
    }

    override suspend fun logout() = tokenStore.clear()

    private suspend fun <T> withCookie(block: suspend () -> T): T {
        if (tokenStore.session.value !is AuthSession.Cookie) {
            throw BaiduApiException(null, null, null, ErrorAction.LOGIN, tx("尚未登录，请先粘贴 BDUSS / STOKEN 登录后再查看网盘文件"), false)
        }
        return block()
    }
}
