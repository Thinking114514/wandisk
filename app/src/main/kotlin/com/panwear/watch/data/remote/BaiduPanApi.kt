package com.panwear.watch.data.remote

import com.panwear.watch.BuildConfig
import com.panwear.watch.data.local.TokenStore
import com.panwear.watch.data.model.AuthSession
import com.panwear.watch.data.model.QuotaInfo
import com.panwear.watch.data.model.ShareInfo
import com.panwear.watch.data.model.VipLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.pow

/**
 * 所有百度接口的收敛层：公共参数、UA/Referer/Cookie 组装、错误码映射、
 * token 自动续期、请求节流与指数退避重试都在这里完成，上层不得直接发请求。
 */
@Singleton
class BaiduPanApi @Inject constructor(
    private val service: BaiduPanService,
    private val okHttp: OkHttpClient,
    private val tokenStore: TokenStore,
    private val apiLog: com.panwear.watch.util.ApiLog,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }
    private val throttle = Mutex()
    private val refreshMutex = Mutex()
    private var lastRequestNanos = 0L
    // 会员等级缓存：key 为当前 BDUSS 前缀，切换账号自动失效，避免每次进主页都重复探测。
    @Volatile private var cachedVip: VipLevel? = null
    @Volatile private var cachedVipFor: String? = null

    // ---------- 通用执行 ----------

    private suspend fun throttle() = throttle.withLock {
        val now = System.nanoTime()
        val minGap = 180_000_000L // 180ms，节流防风控
        val wait = minGap - (now - lastRequestNanos)
        if (wait > 0) delay(wait / 1_000_000)
        lastRequestNanos = System.nanoTime()
    }

    private suspend fun execute(path: String, params: Map<String, String>): JsonObject {
        return withContext(Dispatchers.IO) {
            var last: Exception? = null
            repeat(3) { attempt ->
                try {
                    if (attempt > 0) delay(800L * 2.0.pow(attempt - 1).toLong())
                    throttle()
                    val base = if (params.containsKey("access_token")) OAUTH_API_PARAMS else PAN_COMMON_PARAMS
                    val merged = base + params
                    val resp = service.get(path.trimStart('/'), merged)
                    val body = resp.body()?.string().orEmpty()
                    if (resp.isSuccessful) {
                        val obj = json.parseToJsonElement(body).jsonObject
                        val errno = obj["errno"]?.jsonPrimitive?.int ?: 0
                        if (errno == 0) return@withContext obj
                        val hasStoken = (tokenStore.session.value as? AuthSession.Cookie)?.stoken?.isNotBlank() == true
                        apiLog.append(path, "HTTP 200 errno=$errno stoken=$hasStoken body=${body.take(200)}")
                        throw BaiduErrorMapper.fromErrno(errno, body, resp.code())
                    } else {
                        val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                        val errno = obj?.get("errno")?.jsonPrimitive?.int
                        if (errno != null && errno != 0) {
                            apiLog.append(path, "HTTP ${resp.code()} errno=$errno body=${body.take(200)}")
                            throw BaiduErrorMapper.fromErrno(errno, body, resp.code())
                        }
                        apiLog.append(path, "HTTP ${resp.code()} body=${body.take(200)}")
                        throw BaiduErrorMapper.fromHttp(resp.code(), body)
                    }
                } catch (e: BaiduApiException) {
                    if (e.httpStatus != null || e.message?.contains("errno") == true) {
                        apiLog.append(path, "异常重试: ${e.message}")
                    }
                    if (!e.retryable) throw e
                    last = e
                } catch (e: IOException) {
                    apiLog.append(path, "IO异常: ${e.javaClass.simpleName} ${e.message}")
                    last = e
                }
            }
            throw (last ?: IOException("网络请求失败"))
        }
    }

    private fun ensureAccessTokenForOAuth(): String? {
        val s = tokenStore.session.value
        return if (s is AuthSession.OAuth) s.accessToken else null
    }

    // ---------- 浏览 / 搜索 / 容量 ----------

    suspend fun list(path: String, start: Int, limit: Int, order: String): com.panwear.watch.data.model.PanPage {
        val obj = execute(
            "api/list",
            mapOf(
                "dir" to path, "start" to start.toString(), "limit" to limit.toString(),
                "order" to order, "sort" to if (order.startsWith("name")) "name" else "time",
            ),
        )
        val dto = json.decodeFromString<BaiduListDto>(obj.toString())
        val items = dto.list.map { it.toModel() }
        return com.panwear.watch.data.model.PanPage(items, start, dto.has_more == 1 || items.size >= limit)
    }

    suspend fun search(keyword: String, page: Int, limit: Int): com.panwear.watch.data.model.PanPage {
        val obj = execute(
            "api/search",
            mapOf("key" to keyword, "page" to page.toString(), "num" to limit.toString(), "recursion" to "1"),
        )
        val dto = json.decodeFromString<BaiduListDto>(obj.toString())
        val items = dto.list.map { it.toModel() }
        return com.panwear.watch.data.model.PanPage(items, (page - 1) * limit, dto.has_more == 1)
    }

    /** 查询当前会员等级；结果按会话指纹缓存，切换账号自动失效。 */
    suspend fun currentVipLevel(): VipLevel {
        val fingerprint = (tokenStore.session.value as? AuthSession.Cookie)?.bduss?.take(16)
        cachedVip?.let { if (cachedVipFor == fingerprint) return it }
        val vip = probeVipLevel()
        cachedVip = vip
        cachedVipFor = fingerprint
        return vip
    }

    /**
     * 会员等级探测。刻意绕开 execute() 的重试/节流：探测接口缺失时会 404，
     * 若走 execute 会重试 3 次并占用全局节流锁，拖慢首屏容量与后续操作。
     * 这里直接 GET、带短超时、不重试，最多 2 个请求，失败静默降级 UNKNOWN。
     *  1) rest/2.0/xpan/nas?method=uinfo —— 网页 Cookie 通道可用，返回 vip_type
     *     （0=普通用户 / 1=普通会员 VIP / 2=超级会员 SVIP），项目里的 NasDto 即为此定义；
     *  2) rest/2.0/membership/user?method=query —— 会员中心查询接口（纯 Cookie 通道可用），
     *     字段较杂，宽松解析 vip_type / is_vip / level / current_level。
     */
    private suspend fun probeVipLevel(): VipLevel = withContext(Dispatchers.IO) {
        // 复用 execute() 的同一套公共参数（channel/app_id/web/clienttype），
        // UA/Referer/Cookie 由 OkHttp interceptor 统一注入，无需重复设置。
        val common = PAN_COMMON_PARAMS
        // 主接口：uinfo（读取 vip_type；必须确认字段真的存在，避免把「无该字段」误判成普通用户）
        runCatching {
            val resp = withTimeout(5000L) { service.get("rest/2.0/xpan/nas", common + mapOf("method" to "uinfo")) }
            val body = resp.body()?.string().orEmpty()
            if (resp.isSuccessful && body.isNotBlank()) {
                val obj = json.parseToJsonElement(body).jsonObject
                val type = obj["vip_type"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                if ((obj["errno"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0) == 0 && type != null) {
                    val vip = when (type) { 2 -> VipLevel.SVIP; 1 -> VipLevel.VIP; else -> VipLevel.NORMAL }
                    apiLog.append("rest/2.0/xpan/nas", "uinfo vip_type=$type -> $vip")
                    return@withContext vip
                }
            }
        }
        // 降级：会员中心 query（宽松解析多种字段）
        runCatching {
            val resp = withTimeout(5000L) {
                service.get("rest/2.0/membership/user", common + mapOf("method" to "query"))
            }
            val body = resp.body()?.string().orEmpty()
            if (resp.isSuccessful && body.isNotBlank()) {
                val obj = json.parseToJsonElement(body).jsonObject
                val type = obj["vip_type"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                val level = obj["level"]?.jsonPrimitive?.contentOrNull
                    ?: obj["current_level"]?.jsonPrimitive?.contentOrNull
                val isVip = obj["is_vip"]?.jsonPrimitive?.contentOrNull
                val vip = when {
                    type == 2 || level?.contains("svip", true) == true -> VipLevel.SVIP
                    type == 1 || level?.contains("vip", true) == true -> VipLevel.VIP
                    type != null || isVip == "1" || isVip == "true" -> VipLevel.NORMAL
                    else -> return@runCatching
                }
                apiLog.append("rest/2.0/membership/user", "type=$type level=$level isVip=$isVip -> $vip")
                return@withContext vip
            }
        }
        apiLog.append("vip", "会员接口均不可用，降级 UNKNOWN")
        VipLevel.UNKNOWN
    }

    suspend fun quota(): QuotaInfo {
        val dto = json.decodeFromString<QuotaDto>(execute("api/quota", mapOf("checkfree" to "1", "checkexpire" to "1")).toString())
        // 配额接口本身不返回会员等级，主页的会员状态由 HomeViewModel 异步补充（见下），
        // 这里只保留容量，确保首屏不被会员探测拖慢。
        return QuotaInfo(total = dto.total, used = dto.used, free = dto.free)
    }

    suspend fun account(): com.panwear.watch.data.model.AccountInfo =
        com.panwear.watch.data.model.AccountInfo(
            displayName = null,
            vipLevel = runCatching { currentVipLevel() }.getOrDefault(VipLevel.UNKNOWN),
        )

    // ---------- 文件操作 ----------

    suspend fun createFolder(path: String) {
        execute("api/create", mapOf("a" to "commit", "path" to path, "isdir" to "1", "block_list" to "[]"))
    }

    suspend fun rename(path: String, newName: String) {
        execute("api/filemanager", mapOf("opera" to "rename", "filelist" to "[\"$path\"]", "newname" to newName))
    }

    suspend fun delete(paths: List<String>) {
        execute("api/filemanager", mapOf("opera" to "delete", "filelist" to paths.joinToString(",", "[", "]") { "\"$it\"" }))
    }

    suspend fun move(paths: List<String>, dest: String) {
        execute("api/filemanager", mapOf("opera" to "move", "filelist" to paths.joinToString(",", "[", "]") { "\"$it\"" }, "dest" to dest))
    }

    suspend fun copy(paths: List<String>, dest: String) {
        execute("api/filemanager", mapOf("opera" to "copy", "filelist" to paths.joinToString(",", "[", "]") { "\"$it\"" }, "dest" to dest))
    }

    // ---------- 回收站 ----------

    suspend fun recycleList(page: Int, limit: Int): com.panwear.watch.data.model.PanPage {
        val obj = execute("api/recycle/list", mapOf("num" to limit.toString(), "page" to page.toString()))
        val dto = json.decodeFromString<BaiduListDto>(obj.toString())
        return com.panwear.watch.data.model.PanPage(dto.list.map { it.toModel() }, (page - 1) * limit, dto.list.size >= limit)
    }

    suspend fun restore(paths: List<String>) {
        execute("api/recycle/restore", mapOf("fidlist" to paths.joinToString(",", "[", "]") { "\"$it\"" }))
    }

    suspend fun purge(paths: List<String>) {
        execute("api/recycle/delete", mapOf("fidlist" to paths.joinToString(",", "[", "]") { "\"$it\"" }))
    }

    // ---------- 分享 ----------

    suspend fun createShare(paths: List<String>, password: String?, periodDays: Int): ShareInfo {
        val params = mutableMapOf(
            "channel" to "chunlei", "web" to "1", "app_id" to BaiduConstants.PAN_APP_ID, "clienttype" to "0",
            "fid_list" to paths.joinToString(",", "[", "]") { "\"$it\"" },
            "period" to periodDays.toString(),
            "schannel" to "4",
        )
        if (!password.isNullOrBlank()) params["pwd"] = password
        // TODO: verify —— 网页分享创建 endpoint 与字段以抓包为准：F12 → share/set。
        val dto = json.decodeFromString<ShareSetDto>(execute("api/share/set", params).toString())
        return ShareInfo(link = dto.link ?: dto.shortUrl ?: "", password = password, periodDays = periodDays, shareId = dto.shareId)
    }

    suspend fun cancelShare(shareId: String) {
        execute("api/share/cancel", mapOf("shareid_list" to "[\"$shareId\"]"))
    }

    // ---------- 下载 / 预览 ----------

    suspend fun templateVars(): TemplateResult? {
        val obj = execute(
            "api/gettemplatevariable",
            mapOf("fields" to "[\"bdstoken\",\"sign\",\"timestamp\",\"uk\"]"),
        )
        return json.decodeFromString<TemplateDto>(obj.toString()).result
    }

    suspend fun resolveDownload(fsId: Long): String {
        val vars = templateVars()
        val sign = vars?.sign ?: ""
        val ts = vars?.timestamp ?: (System.currentTimeMillis() / 1000)
        val obj = execute(
            "api/download",
            mapOf(
                "sign" to sign, "timestamp" to ts.toString(),
                "fidlist" to "[$fsId]", "type" to "dlink",
                "channel" to "chunlei", "web" to "1", "app_id" to BaiduConstants.PAN_APP_ID, "clienttype" to "0",
            ),
        )
        val dto = json.decodeFromString<DownloadDto>(obj.toString())
        return dto.dlink ?: throw BaiduApiException(null, 200, null, com.panwear.watch.data.model.ErrorAction.NONE, "未取到下载直链", false)
    }

    suspend fun openDownload(url: String, rangeStart: Long = 0): Response = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).get()
            .header("User-Agent", BaiduConstants.UA_WEB)
            .header("Referer", BaiduConstants.REFERER_WEB)
            .apply { tokenStore.cookieHeader()?.let { header("Cookie", it) } }
            .apply { if (rangeStart > 0) header("Range", "bytes=$rangeStart-") }
            .build()
        okHttp.newCall(req).execute()
    }

    suspend fun previewText(url: String, maxBytes: Long): String = withContext(Dispatchers.IO) {
        val resp = openDownload(url)
        resp.body?.use { body ->
            val src = body.source()
            val buffer = okio.Buffer()
            var remaining = maxBytes
            while (remaining > 0) {
                val read = src.read(buffer, minOf(8192L, remaining))
                if (read == -1L) break
                remaining -= read
            }
            return@withContext buffer.readUtf8()
        }
        throw IOException("无法读取文件内容")
    }

    // ---------- 上传 ----------

    suspend fun precreate(path: String, size: Long, blockMd5s: List<String>): PrecreateDto {
        val obj = execute(
            "api/precreate",
            mapOf("path" to path, "size" to size.toString(), "isdir" to "0",
                "block_list" to blockMd5s.joinToString(",", "[", "]") { "\"$it\"" },
                "autoinit" to "1", "rtype" to "3"),
        )
        return json.decodeFromString<PrecreateDto>(obj.toString())
    }

    suspend fun uploadChunk(url: String, form: Map<String, String>, bytes: ByteArray): String = withContext(Dispatchers.IO) {
        val body = okhttp3.MultipartBody.Builder().setType(okhttp3.MultipartBody.FORM)
        form.forEach { (k, v) -> body.addFormDataPart(k, v) }
        body.addFormDataPart("file", "chunk", bytes.toRequestBody())
        val req = Request.Builder().url(url).post(body.build())
            .header("User-Agent", BaiduConstants.UA_WEB)
            .header("Referer", BaiduConstants.REFERER_WEB)
            .apply { tokenStore.cookieHeader()?.let { header("Cookie", it) } }
            .build()
        okHttp.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw BaiduErrorMapper.fromHttp(resp.code, resp.body?.string())
            return@withContext resp.body?.string().orEmpty()
        }
    }

    suspend fun commitUpload(path: String, size: Long, uploadId: String, blockMd5s: List<String>) {
        execute(
            "api/create",
            mapOf("a" to "commit", "path" to path, "size" to size.toString(), "uploadid" to uploadId,
                "block_list" to blockMd5s.joinToString(",", "[", "]") { "\"$it\"" }, "isdir" to "0", "rtype" to "3"),
        )
    }

    // ---------- OAuth token 刷新（保留供历史 OAuth 会话兼容） ----------

    suspend fun refreshAccessToken(): Boolean = refreshMutex.withLock {
        val s = tokenStore.session.value as? AuthSession.OAuth ?: return false
        withContext(Dispatchers.IO) {
            val url = oauthUrl("oauth/2.0/token", mapOf(
                "grant_type" to "refresh_token", "refresh_token" to s.refreshToken,
                "client_id" to clientId(), "client_secret" to clientSecret()))
            val dto = getOAuthJson<OAuthTokenDto>(url)
            if (dto.error != null) {
                tokenStore.clear()
                false
            } else {
                val access = dto.accessToken ?: return@withContext false
                tokenStore.updateOAuth(access, dto.refreshToken ?: s.refreshToken, dto.expiresIn.toLong())
                true
            }
        }
    }

    private suspend inline fun <reified T> getOAuthJson(url: HttpUrl): T {
        val req = Request.Builder().url(url).get().header("User-Agent", BaiduConstants.UA_WEB).build()
        okHttp.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                // OAuth 错误响应体是 JSON（如 invalid_client / invalid_scope），优先展示真实原因
                val detail = runCatching {
                    val obj = json.parseToJsonElement(body).jsonObject
                    val err = obj["error"]?.jsonPrimitive?.contentOrNull
                    val desc = obj["error_description"]?.jsonPrimitive?.contentOrNull
                    listOfNotNull(err, desc).joinToString("：").takeIf { it.isNotBlank() }
                }.getOrNull()
                throw BaiduErrorMapper.fromHttp(resp.code, detail ?: body)
            }
            return json.decodeFromString<T>(json.parseToJsonElement(body).jsonObject.toString())
        }
    }

    private fun oauthUrl(path: String, params: Map<String, String>): HttpUrl {
        val b = (BaiduConstants.OAUTH_BASE + "/" + path).toHttpUrl().newBuilder()
        params.forEach { (k, v) -> b.addQueryParameter(k, v) }
        return b.build()
    }

    private fun clientId(): String = BuildConfig.BAIDU_CLIENT_ID
    private fun clientSecret(): String = BuildConfig.BAIDU_CLIENT_SECRET

    private fun FNode.toModel() = com.panwear.watch.data.model.PanItem(
        fsId = fsId,
        name = serverFilename.ifBlank { path.substringAfterLast('/') },
        path = path,
        isDir = isdir == 1,
        size = size,
        modifiedAt = serverMtime,
        category = com.panwear.watch.util.categoryFor(serverFilename, isdir == 1, category),
        thumbUrl = thumbs?.url1 ?: thumbs?.url2,
        md5 = md5,
    )

    companion object {
        private val PAN_COMMON_PARAMS = mapOf(
            "channel" to BaiduConstants.CHANNEL,
            "web" to "1",
            "app_id" to BaiduConstants.PAN_APP_ID,
            "clienttype" to "0",
        )
        private val OAUTH_API_PARAMS = emptyMap<String, String>()
    }
}
