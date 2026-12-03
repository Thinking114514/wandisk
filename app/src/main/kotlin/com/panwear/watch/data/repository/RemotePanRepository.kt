package com.panwear.watch.data.repository

import com.panwear.watch.data.local.TokenStore
import com.panwear.watch.data.model.AuthSession
import com.panwear.watch.data.model.ErrorAction
import com.panwear.watch.data.remote.BaiduApiException
import com.panwear.watch.data.remote.BaiduPanApi
import javax.inject.Inject
import javax.inject.Singleton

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
    override suspend fun createShare(paths: List<String>, password: String?, periodDays: Int) = withCookie { api.createShare(paths, password, periodDays) }
    override suspend fun cancelShare(shareId: String) = withCookie { api.cancelShare(shareId) }
    override suspend fun resolveDownload(fsId: Long) = withCookie { api.resolveDownload(fsId) }
    override suspend fun previewText(item: com.panwear.watch.data.model.PanItem, maxBytes: Long) =
        api.previewText(resolveDownload(item.fsId), maxBytes)

    override suspend fun requestDeviceCode() = api.requestDeviceCode()
    override suspend fun pollDeviceToken(deviceCode: String): PollOutcome {
        val dto = api.pollDeviceToken(deviceCode)
        return when {
            dto.error == "authorization_pending" || dto.error == "slow_down" -> PollOutcome.Pending
            dto.accessToken != null -> {
                tokenStore.saveOAuth(dto.accessToken, dto.refreshToken.orEmpty(), dto.expiresIn.toLong())
                PollOutcome.Success
            }
            else -> PollOutcome.Denied(dto.errorDescription ?: dto.error ?: "授权未完成")
        }
    }

    override suspend fun loginWithCookies(bduss: String, stoken: String?) {
        // 真 BDUSS 是一长串字母数字（约 200+ 字符）。过短/含空白说明粘贴内容不对，
        // 直接给出明确提示，避免"看起来登录了但主页报错"的困惑。
        if (bduss.isBlank() || bduss.length < 32 || bduss.any { it.isWhitespace() || it == '"' || it == '\'' }) {
            throw BaiduApiException(null, null, null, ErrorAction.LOGIN,
                "BDUSS 无效：请在手机浏览器 Cookie 里复制 BDUSS 条目的 Value 值（一长串字母数字）", false)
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
            throw BaiduApiException(null, null, null, ErrorAction.LOGIN, "浏览个人网盘需要手机下发 BDUSS 登录", false)
        }
        return block()
    }
}
