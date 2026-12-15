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
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.pow
import com.panwear.watch.ui.i18n.tx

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
    // 用户资料缓存（昵称 + 头像），同样按 BDUSS 前缀失效，供主页用户卡片显示。
    @Volatile private var cachedDisplayName: String? = null
    @Volatile private var cachedAvatarUrl: String? = null
    // bdstoken 缓存：上传 precreate/create 必带，过期（errno≈-6/2）时自动重取。
    @Volatile private var cachedBdstoken: String? = null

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
                    return@withContext handleResponse(path, resp)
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
            throw (last ?: IOException(tx("网络请求失败")))
        }
    }

    /**
     * 表单 POST 通道：上传相关的 precreate / create 接口只接受 POST 表单，
     * 走 GET 时服务端读不到参数，必现 errno=2「参数错误」。
     * 公共参数放 query（与网页端一致），业务参数放 form body。
     */
    private suspend fun executePost(path: String, form: Map<String, String>): JsonObject {
        return withContext(Dispatchers.IO) {
            var last: Exception? = null
            repeat(3) { attempt ->
                try {
                    if (attempt > 0) delay(800L * 2.0.pow(attempt - 1).toLong())
                    throttle()
                    val body = okhttp3.FormBody.Builder().apply {
                        form.forEach { (k, v) -> add(k, v) }
                    }.build()
                    val resp = service.post(path.trimStart('/'), PAN_COMMON_PARAMS, body)
                    return@withContext handleResponse(path, resp)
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
            throw (last ?: IOException(tx("网络请求失败")))
        }
    }

    private suspend fun handleResponse(path: String, resp: retrofit2.Response<ResponseBody>): JsonObject {
        val body = resp.body()?.string().orEmpty()
        if (resp.isSuccessful) {
            val obj = json.parseToJsonElement(body).jsonObject
            val errno = obj["errno"]?.jsonPrimitive?.int ?: 0
            if (errno == 0) return obj
            val hasStoken = (tokenStore.session.value as? AuthSession.Cookie)?.stoken?.isNotBlank() == true
            apiLog.append(path, "HTTP 200 errno=$errno stoken=$hasStoken body=${body.take(200)}")
            throw BaiduErrorMapper.fromErrno(errno, body, resp.code())
        }
        val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
        val errno = obj?.get("errno")?.jsonPrimitive?.int
        if (errno != null && errno != 0) {
            apiLog.append(path, "HTTP ${resp.code()} errno=$errno body=${body.take(200)}")
            throw BaiduErrorMapper.fromErrno(errno, body, resp.code())
        }
        apiLog.append(path, "HTTP ${resp.code()} body=${body.take(200)}")
        throw BaiduErrorMapper.fromHttp(resp.code(), body)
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
                    // 顺带提取昵称与头像（uinfo 的 netdisk_name / baidu_name / avatar_url），供主页用户卡片使用。
                    val name = obj["netdisk_name"]?.jsonPrimitive?.contentOrNull
                        ?: obj["baidu_name"]?.jsonPrimitive?.contentOrNull
                    val avatar = obj["avatar_url"]?.jsonPrimitive?.contentOrNull
                    if (!name.isNullOrBlank()) cachedDisplayName = name
                    if (!avatar.isNullOrBlank()) cachedAvatarUrl = avatar
                    apiLog.append("rest/2.0/xpan/nas", "uinfo vip_type=$type -> $vip, name=$name, avatar=${if (avatar.isNullOrBlank()) "无" else "有"}")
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
        // api/quota 的 free 字段并非 total-used（实测会返回会员权益等无关数值），
        // 直接展示会与总量/已用对不上，剩余容量一律本地计算（QuotaInfo 默认值）。
        // 配额接口本身不返回会员等级，主页的会员状态由 HomeViewModel 异步补充（见下），
        // 这里只保留容量，确保首屏不被会员探测拖慢。
        return QuotaInfo(total = dto.total, used = dto.used)
    }

    suspend fun account(): com.panwear.watch.data.model.AccountInfo {
        // 先触发会员探测（内部会顺带缓存昵称/头像），再一起返回。
        val vip = runCatching { currentVipLevel() }.getOrDefault(VipLevel.UNKNOWN)
        return com.panwear.watch.data.model.AccountInfo(
            displayName = cachedDisplayName,
            avatarUrl = cachedAvatarUrl,
            vipLevel = vip,
        )
    }

    // ---------- 文件操作 ----------

    // api/create 创建文件夹与上传 precreate/commit 同源，必须 POST 表单 + bdstoken；
    // 用 execute(GET) 无 bdstoken 时服务端读不到参数，静默失败（errno=2）。
    suspend fun createFolder(path: String) {
        executePost("api/create", mapOf(
            "a" to "commit", "path" to path, "isdir" to "1", "block_list" to "[]",
            "bdstoken" to ensureBdstoken(),
        ))
    }

    // filemanager（删除/重命名/移动/复制）走网页 api 通道。
    // 关键（v1.5.48 日志实测 errno=2 info=[]）：api/filemanager 的 opera/bdstoken/newname/dest
    // 等业务参数在 URL query 上读取，不能全塞进 form body（那样服务端读不到 opera，静默失败）。
    // 网页端真实格式：POST /api/filemanager?opera=rename&async=2&onnest=fail&bdstoken=...&newname=...
    //   body 只有 filelist=["/路径"]（urlencoded），且需 X-Requested-With: XMLHttpRequest。
    // 因此这里把所有业务参数放 query，body 只放 filelist，与 precreate/create 的通道区分开。
    private suspend fun executeFileManager(opera: String, filelist: List<String>, extra: Map<String, String> = emptyMap()) {
        // 关键（v1.5.57）：rename/move/copy 的 filelist 必须是对象数组 [{"path":..,"newname":..,"dest":..}]，
        // 纯字符串数组 ["path"] 只有 delete 能用。之前 rename/move/copy 用字符串数组 + newname/dest 放 query，
        // 服务端解析不到对象字段 → errno=2 info=[]。对标百度官方与 OpenList 实现修正。
        val jsonList = if (opera == "delete") {
            filelist.joinToString(",", "[", "]") { "\"$it\"" }
        } else {
            val dest = extra["dest"] ?: ""
            filelist.joinToString(",", "[", "]") { path ->
                // rename 用 extra 的 newname；move/copy 未传 newname 时用原文件名（保持同名移动/复制）。
                val newName = extra["newname"] ?: path.substringAfterLast('/')
                buildList {
                    add("\"path\":\"$path\"")
                    if (dest.isNotBlank()) add("\"dest\":\"$dest\"")
                    if (newName.isNotBlank()) add("\"newname\":\"$newName\"")
                    add("\"ondup\":\"fail\"")
                }.joinToString(",", "{", "}")
            }
        }
        // 网页端真实参数（抓包核对）：async=2&onnest=fail&opera=..&bdstoken=..&newVerify=1&clienttype=0&app_id=250528&web=1&dp-logid=..
        val dpLogid = "${System.currentTimeMillis()}${(10000..99999).random()}"
        val query = PAN_COMMON_PARAMS + mapOf(
            "opera" to opera,
            "bdstoken" to ensureBdstoken(),
            "async" to "2",
            "onnest" to "fail",
            "newVerify" to "1",
            "dp-logid" to dpLogid,
        ) + extra
        val body = okhttp3.FormBody.Builder().add("filelist", jsonList).build()
        apiLog.append("api/filemanager", "$opera 请求 filelist=$jsonList query=$query")
        withContext(Dispatchers.IO) {
            var last: Exception? = null
            repeat(3) { attempt ->
                try {
                    if (attempt > 0) delay(800L * 2.0.pow(attempt - 1).toLong())
                    throttle()
                    val resp = service.post("api/filemanager", query, body)
                    return@withContext handleResponse("api/filemanager", resp)
                } catch (e: BaiduApiException) {
                    apiLog.append("api/filemanager", "$opera 失败: ${e.message}")
                    if (!e.retryable) throw e
                    last = e
                } catch (e: IOException) {
                    apiLog.append("api/filemanager", "$opera IO异常: ${e.javaClass.simpleName} ${e.message}")
                    last = e
                }
            }
            throw (last ?: IOException(tx("网络请求失败")))
        }
    }

    suspend fun rename(path: String, newName: String) {
        executeFileManager("rename", listOf(path), mapOf("newname" to newName))
    }

    suspend fun delete(paths: List<String>) = executeFileManager("delete", paths)

    suspend fun move(paths: List<String>, dest: String) = executeFileManager("move", paths, mapOf("dest" to dest))

    suspend fun copy(paths: List<String>, dest: String) = executeFileManager("copy", paths, mapOf("dest" to dest))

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

    // ---------- 压缩包在线内容 / 云端解压 ----------

    /**
     * 列出压缩包内部文件（网页端 /api/zipfile/list）。
     * 返回 list[]：每项含 filename / is_dir / size / subpath。
     */
    suspend fun archiveList(path: String, subpath: String = "/"): List<com.panwear.watch.data.model.ArchiveEntry> {
        // subpath 是压缩包内的目录路径。百度 web 端对该参数的格式要求在不同版本不一致
        // （"/xxx/" / "xxx/" / "xxx" 都见过），且拿不到真机日志确认。这里对非根目录
        // 依次尝试多种写法，取第一个返回非空列表的格式，彻底避开格式猜测导致的「空文件夹」。
        val candidates: List<String> = if (subpath.isBlank() || subpath == "/") {
            listOf("/")
        } else {
            val seg = subpath.trim().trim('/')
            listOf(subpath, "/$seg/", "$seg/", "/$seg", seg, "$seg/".removePrefix("/")).distinct()
        }
        var lastArr: kotlinx.serialization.json.JsonArray? = null
        for (cand in candidates) {
            val obj = runCatching {
                execute("api/zipfile/list", mapOf(
                    "path" to path,
                    "subpath" to cand,
                    "start" to "0",
                    "limit" to "1000",
                    "passwd" to "",
                    "bdstoken" to ensureBdstoken(),
                ))
            }.getOrNull() ?: continue
            // 兼容 list 直接顶层与 result.list / data.list 三种包装。
            val arr = obj["list"]?.jsonArray
                ?: obj["result"]?.jsonObject?.get("list")?.jsonArray
                ?: obj["data"]?.jsonObject?.get("list")?.jsonArray
            apiLog.append("zipfile/list", "subpath=$cand 条目数=${arr?.size ?: -1}")
            if (arr != null && arr.isNotEmpty()) {
                apiLog.append("zipfile/list", "命中 subpath=$cand 首项完整=${arr.firstOrNull()?.toString().orEmpty()}")
                return arr.map(::parseArchiveEntry)
            }
            if (arr != null) lastArr = arr
        }
        // 所有候选都为空（合法空目录，或接口不支持该子路径）→ 返回空。
        if (lastArr != null) apiLog.append("zipfile/list", "所有 subpath 候选均为空，末次条目数=${lastArr!!.size}")
        return emptyList()
    }

    /** 解析单个 zipfile/list 条目；字段名多变，启发式挑出最像文件名的字符串。 */
    private fun parseArchiveEntry(el: kotlinx.serialization.json.JsonElement): com.panwear.watch.data.model.ArchiveEntry {
            val e = el.jsonObject
            fun field(vararg keys: String): String? {
                for (k in keys) {
                    val v = e[k] ?: continue
                    val s = runCatching { (v as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull }.getOrNull()
                    if (!s.isNullOrBlank()) return s
                }
                return null
            }
            // 递归收集条目里所有字符串值（含嵌套对象），启发式挑出最像文件名的那个。
            // 百度该接口字段名在 web 端多次变更（filename/name/path/file_name…），
            // 不再逐个猜——把所有字符串摊开，过滤掉数字/开关值，优先含 . 或 / 的。
            fun collectStrings(obj: kotlinx.serialization.json.JsonObject, out: MutableList<String>) {
                for ((k, v) in obj.entries) {
                    when (v) {
                        is kotlinx.serialization.json.JsonObject -> collectStrings(v, out)
                        is kotlinx.serialization.json.JsonArray -> v.forEach { item ->
                            (item as? kotlinx.serialization.json.JsonObject)?.let { collectStrings(it, out) }
                        }
                        is kotlinx.serialization.json.JsonPrimitive -> {
                            val s = v.contentOrNull
                            if (!s.isNullOrBlank() && k !in NON_NAME_KEYS) out += s
                        }
                        else -> Unit
                    }
                }
            }
            val strings = mutableListOf<String>().also { collectStrings(e, it) }
            fun looksLikeName(s: String) = s.toLongOrNull() == null && s != "0" && s != "1" &&
                !s.equals("true", true) && !s.equals("false", true)
            val name = field("filename", "name", "file_name", "server_filename", "path", "subpath")
                ?.takeIf(::looksLikeName)
                ?: strings.firstOrNull { it.contains('/') || it.contains('.') }
                ?: strings.firstOrNull(::looksLikeName)
                ?: field("path", "subpath")?.trimEnd('/')?.substringAfterLast('/')
                ?: ""
            val sub = field("path", "subpath") ?: name
            val dirFlag = field("is_dir", "isdir")
            val isDir = dirFlag == "1" || dirFlag?.equals("true", ignoreCase = true) == true
            val size = field("size", "uncompressed_size", "uncompress_size")?.toLongOrNull() ?: 0L
            return com.panwear.watch.data.model.ArchiveEntry(
                name = name.trimEnd('/').substringAfterLast('/').ifBlank { name },
                subpath = sub,
                isDir = isDir,
                size = size,
            )
    }

    /**
     * 触发云端解压（网页端 /api/zipfile/copy?opera=unzip）。
     * topath 为目标目录，subpath 为空数组表示解压全部。返回 taskid。
     */
    suspend fun unzip(path: String, topath: String): Long {
        val obj = execute("api/zipfile/copy", mapOf(
            "opera" to "unzip",
            "type" to "unzip",
            "path" to path,
            "topath" to topath,
            "subpath" to "[]",
            "passwd" to "",
            "bdstoken" to ensureBdstoken(),
        ))
        return obj["taskid"]?.jsonPrimitive?.longOrNull
            ?: obj["task_id"]?.jsonPrimitive?.longOrNull
            ?: 0L
    }

    /**
     * 查询云解压任务进度（/share/taskquery）。
     * status: pending / running / success / failed。
     */
    suspend fun unzipTaskStatus(taskId: Long): com.panwear.watch.data.model.UnzipTask {
        val obj = execute("share/taskquery", mapOf("taskid" to taskId.toString()))
        // 真实响应（web 端抓包）：{errno, request_id, task_errno, status, [list], [total]}
        // status ∈ pending / running / success / failed，没有 progress 字段。
        // 旧代码读 obj["progress"] 恒为 null → 界面永远显示 0%。
        fun text(key: String): String? = runCatching {
            obj[key]?.jsonPrimitive?.contentOrNull
        }.getOrNull()

        val status = text("status").orEmpty().lowercase()
        // 兼容个别版本仍返回 progress（数字或字符串）。
        val progress = text("progress")?.toIntOrNull()
        val total = runCatching { obj["total"]?.jsonPrimitive?.intOrNull }.getOrNull() ?: 0
        val listSize = runCatching { obj["list"]?.jsonArray?.size }.getOrNull() ?: 0
        // 无 progress 时，用成功条目数 / total 推算；两者都无则交给 UI 显示「处理中」而非 0%。
        val computed = when {
            progress != null -> progress
            total > 0 && listSize > 0 -> (listSize * 100 / total).coerceIn(0, 100)
            status == "success" -> 100
            else -> 0
        }
        val taskErrno = runCatching { obj["task_errno"]?.jsonPrimitive?.intOrNull }.getOrNull()
        val err = taskErrno?.takeIf { it != 0 }?.toString()
        apiLog.append("share/taskquery", "taskid=$taskId status=$status total=$total list=$listSize progress=$computed task_errno=$taskErrno")
        return com.panwear.watch.data.model.UnzipTask(taskId, status, computed, err)
    }

    /**
     * 下载文档字节用于在线预览（走已鉴权 dlink 通道）。
     * 复用 openDownload 处理 302/UA/CDN，限制 maxBytes 防止 OOM。
     */
    suspend fun previewDocBytes(url: String, maxBytes: Long): ByteArray = withContext(Dispatchers.IO) {
        val resp = openDownload(url)
        if (!resp.isSuccessful) {
            val code = resp.code
            resp.close()
            throw IOException(tx("文档预览下载失败（HTTP {0}）", code))
        }
        resp.body?.use { body ->
            val src = body.source()
            val buffer = okio.Buffer()
            var remaining = maxBytes
            while (remaining > 0) {
                val read = src.read(buffer, minOf(16384L, remaining))
                if (read == -1L) break
                remaining -= read
            }
            return@withContext buffer.readByteArray()
        }
        throw IOException(tx("无法读取文档内容"))
    }

    /**
     * 文档过大，超出在线预览上限。单独成类，便于 UI 区分并引导「下载后查看」，
     * 而不是误报成网络断开。
     */
    class DocTooLargeException(val sizeBytes: Long) : IOException(tx("文档过大，超出在线预览上限"))

    /**
     * 文档预览专用：流式下载到目标文件（不全量读进内存，避免手表 OOM），
     * 带 3 次指数退避重试应对弱网瞬时断流，并用 Content-Length 提前拦截超大文件。
     *
     * 手表 Wi-Fi 常间歇性掉线：普通一次读取失败率很高，必须重试整个下载；
     * 每轮失败会清空已写入的临时文件，下一轮从头写，避免残留半个损坏 PDF。
     *
     * @return 实际写入字节数
     */
    suspend fun downloadDocTo(url: String, target: java.io.File, maxBytes: Long): Long = withContext(Dispatchers.IO) {
        var lastError: IOException? = null
        repeat(3) { attempt ->
            if (attempt > 0) delay(800L * 2.0.pow(attempt - 1).toLong())
            runCatching { if (target.exists()) target.delete() }
            try {
                val resp = openDownload(url)
                if (!resp.isSuccessful) {
                    val code = resp.code
                    resp.close()
                    throw IOException(tx("文档下载失败（HTTP {0}）", code))
                }
                resp.body?.use { body ->
                    // 提前识别超大文件，避免浪费流量下载几十 MB 后才发现打不开。
                    val declared = body.contentLength()
                    if (declared > maxBytes) throw DocTooLargeException(declared)
                    val src = body.source()
                    java.io.BufferedOutputStream(target.outputStream(), 16 * 1024).use { out ->
                        val buf = ByteArray(16 * 1024)
                        var remaining = maxBytes
                        var total = 0L
                        while (remaining > 0) {
                            val n = src.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
                            if (n == -1) break
                            out.write(buf, 0, n)
                            total += n
                            remaining -= n
                        }
                        out.flush()
                        if (total <= 0L) throw IOException(tx("文档内容为空"))
                        apiLog.append("previewDoc", "第 ${attempt + 1} 次下载成功 bytes=$total")
                        return@withContext total
                    }
                }
                throw IOException(tx("无法读取文档内容"))
            } catch (e: DocTooLargeException) {
                throw e // 超大文件不重试，直接上抛引导下载
            } catch (e: IOException) {
                lastError = e
                apiLog.append("previewDoc", "第 ${attempt + 1} 次失败: ${e.message}")
            }
        }
        throw lastError ?: IOException(tx("文档下载失败"))
    }

    // ---------- 分享 ----------

    suspend fun createShare(fsIds: List<Long>, password: String?, periodDays: Int): ShareInfo {
        // 网页端真实接口（抓包核对）：POST /share/set（不是 /api/share/set，后者必 404）。
        // fid_list 必须是 fs_id 数字数组 [123456]，不是路径字符串数组。
        // pwd 必传且必须是 4 字符（schannel=4 私密分享），否则 errno=2 "pwd length param error"。
        val pwd = if (password.isNullOrBlank()) randomSharePwd() else password.take(4)
        val params = mutableMapOf(
            "fid_list" to fsIds.joinToString(",", "[", "]"),
            "period" to periodDays.toString(),
            "schannel" to "4",
            "channel_list" to "[]",
            "pwd" to pwd,
            "bdstoken" to ensureBdstoken(),
        )
        val dto = json.decodeFromString<ShareSetDto>(executePost("share/set", params).toString())
        return ShareInfo(link = dto.link ?: dto.shortUrl ?: "", password = pwd, periodDays = periodDays, shareId = dto.shareId)
    }

    /** 网页端同款 4 位提取码字符集（小写字母 + 数字，去掉易混淆的 l/o/1/0）。 */
    private fun randomSharePwd(): String {
        val chars = "abcdefghjkmnpqrstuvwxyz23456789"
        return (1..4).map { chars.random() }.joinToString("")
    }

    suspend fun cancelShares(shareIds: List<Long>) {
        // 网页端真实接口：POST /share/cancel，shareid_list 必须是数字数组 [123]（不是字符串、不是 /api/ 前缀）。
        executePost("share/cancel", mapOf("shareid_list" to shareIds.joinToString(",", "[", "]")))
    }

    /**
     * 我的分享列表（GET /share/record?page=N&desc=1&order=time，BaiduPCS-Go 同款通道）。
     * 空列表时百度返回 "list":{}（对象而非数组），解析失败按空列表处理。
     */
    suspend fun listShares(page: Int): List<com.panwear.watch.data.model.ShareRecord> {
        val obj = execute("share/record", mapOf("page" to page.toString(), "desc" to "1", "order" to "time"))
        val parsed = runCatching { json.decodeFromString<ShareRecordListDto>(obj.toString()) }
        val list = parsed.getOrNull()?.list ?: return emptyList()
        return list.filter { it.shareId > 0 }.map {
            com.panwear.watch.data.model.ShareRecord(
                shareId = it.shareId,
                path = it.typicalPath ?: "",
                // typicalPath 是文件路径不是分享链接；真实短链由 shareSurlInfo 逐条补齐
                link = "",
                expiredTime = it.expiredTime,
                viewCount = it.viewCount,
            )
        }
    }

    /**
     * 查回分享的提取码与真实短链（GET /share/surlinfoinrecord）。
     * sign 为 md5(shareId + "_sharesurlinfo!@#")，BaiduPCS-Go 同款算法。
     * 返回 (提取码, 完整链接)；注意列表接口 typicalPath 是网盘文件路径而非分享链接，
     * 真正的短链在 shorturl（形如 /s/1AbCdEf-）里，必须从这里取。
     */
    suspend fun shareSurlInfo(shareId: Long): Pair<String?, String?> {
        val md5Hex = java.security.MessageDigest.getInstance("MD5")
            .digest("${shareId}_sharesurlinfo!@#".toByteArray())
            .joinToString("") { "%02x".format(it) }
        val obj = execute("share/surlinfoinrecord", mapOf("shareid" to shareId.toString(), "sign" to md5Hex))
        val dto = runCatching { json.decodeFromString<ShareSurlDto>(obj.toString()) }.getOrNull()
            ?: return null to null
        apiLog.append("share", "surlinfoinrecord shareid=$shareId shorturl=${dto.shortUrl} pwd=${dto.pwd}")
        // 服务端无密码时 pwd 返回 "0"（BaiduPCS-Go 同款处理）
        val pwd = dto.pwd?.takeIf { it.isNotBlank() && it != "0" }
        // shorturl 只是 22 位 surl key（无 /s/1 前缀），完整链接需补全；兼容各种返回形态
        val link = dto.shortUrl?.takeIf { it.isNotBlank() }?.let { s ->
            when {
                s.startsWith("http") -> s
                s.startsWith("/s/") -> "https://pan.baidu.com$s"
                // 已含 "1" 前缀的完整 key（23 位）：只补 /s/
                s.length >= 23 && s.startsWith("1") -> "https://pan.baidu.com/s/$s"
                // 纯 22 位 key：补 /s/1
                else -> "https://pan.baidu.com/s/1$s"
            }
        }
        return pwd to link
    }

    // ---------- 下载 / 预览 ----------

    suspend fun templateVars(): TemplateResult? {
        val obj = execute(
            "api/gettemplatevariable",
            mapOf("fields" to "[\"bdstoken\",\"sign\",\"timestamp\",\"uk\"]"),
        )
        return json.decodeFromString<TemplateDto>(obj.toString()).result
    }

    /**
     * 构造下载直链。
     *
     * 网页 api/download(type=dlink) 依赖前端 sign（bdstoken 参与计算），
     * gettemplatevariable 在 Cookie 通道下 sign 返回空，导致必现 errno=2「参数错误」。
     * 改用 PCS REST 下载：d.pcs.baidu.com/rest/2.0/pcs/file?method=download&path=...，
     * 直接以 BDUSS/STOKEN Cookie 鉴权，无需 sign/dlink —— BaiduPCS-Go 等成熟方案即走此通道。
     */
    suspend fun resolveDownload(path: String): String {
        // 必须带全公共参数（channel/web/app_id/clienttype），与 locateupload 保持一致；
        // 手写 URL 只带 app_id 时 method=download 会返回错误 JSON，导致下载失败。
        // 另用 HttpUrl.Builder 自动编码 path（URLEncoder 会把空格编码成 +，PCS 不认）。
        val url = BaiduConstants.PCS_BASE.toHttpUrl().newBuilder()
            .addPathSegments("rest/2.0/pcs/file")
            .apply {
                PAN_COMMON_PARAMS.forEach { (k, v) -> addQueryParameter(k, v) }
                addQueryParameter("method", "download")
                addQueryParameter("path", path)
            }
            .build()
            .toString()
        apiLog.append("resolveDownload", "PCS path=$path -> ${url.take(180)}")
        return url
    }

    suspend fun openDownload(url: String, rangeStart: Long = 0): Response = withContext(Dispatchers.IO) {
        // 关键（逆向实录验证的唯一可靠通道）：d.pcs.baidu.com 入口请求就必须用 UA=pan.baidu.com，
        // 大文件（>50MB）入口用浏览器 UA 会拿到签名不匹配的 302 直链，CDN 必返 31362 sign error。
        // 该通道原生支持 Range（入口直接回 206）。OkHttp 默认跟随 302 会保留原请求头，
        // 因此不跟随重定向，手动取 Location 后用同一 UA 请求 CDN。
        val entryReq = Request.Builder().url(url).get()
            .header("User-Agent", BaiduConstants.UA_PAN)
            .apply {
                tokenStore.cookieHeader()?.let { header("Cookie", it) }
                if (rangeStart > 0) header("Range", "bytes=$rangeStart-")
            }
            .build()
        // 用不跟随重定向的 client 拿 302 Location；主 okHttp 带拦截器会强设 UA_WEB，故单独建一个。
        val entryResp = downloadNoRedirectClient.newCall(entryReq).execute()
        val target = when (entryResp.code) {
            301, 302, 303, 307, 308 -> entryResp.header("Location")?.let { loc ->
                if (loc.startsWith("http")) loc else java.net.URL(java.net.URL(url), loc).toString()
            }
            else -> null
        }
        if (target == null) {
            // 没有重定向：直接把 entryResp 作为响应返回（UA_PAN 通道直出 206/200 文件流）。
            apiLog.append("download", "PCS 直出 HTTP=${entryResp.code} ctype=${entryResp.header("Content-Type")}")
            return@withContext entryResp
        }
        entryResp.close()
        apiLog.append("download", "PCS 302 -> ${target.take(120)}")
        val cdnReq = Request.Builder().url(target).get()
            .header("User-Agent", BaiduConstants.UA_PAN)
            .apply { if (rangeStart > 0) header("Range", "bytes=$rangeStart-") }
            .build()
        val resp = downloadNoRedirectClient.newCall(cdnReq).execute()
        apiLog.append("download", "CDN HTTP=${resp.code} ctype=${resp.header("Content-Type")} ua=${BaiduConstants.UA_PAN}")
        resp
    }

    /** 不跟随重定向的下载专用 client；只做连接超时配置，不注入 UA/Cookie（由 openDownload 精确控制）。 */
    private val downloadNoRedirectClient: okhttp3.OkHttpClient by lazy {
        okhttp3.OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
            .build()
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
        throw IOException(tx("无法读取文件内容"))
    }

    /**
     * 读取图片的真实字节用于在线预览：走已鉴权的下载通道（含 PCS 302 + CDN UA），
     * 绝不返回占位图/随机图，确保所见即网盘原图。限制 maxBytes 防止超大图耗尽手表内存。
     */
    suspend fun previewImageBytes(url: String, maxBytes: Long): ByteArray = withContext(Dispatchers.IO) {
        val resp = openDownload(url)
        val ctype = resp.header("Content-Type").orEmpty()
        if (!resp.isSuccessful || ctype.contains("json", true) || ctype.contains("text", true)) {
            val preview = resp.body?.let { b -> runCatching { b.string() }.getOrDefault("") }.orEmpty().take(200)
            resp.close()
            throw IOException("图片预览失败（HTTP ${resp.code} $ctype）：$preview")
        }
        resp.body?.use { body ->
            val src = body.source()
            val buffer = okio.Buffer()
            var remaining = maxBytes
            while (remaining > 0) {
                val read = src.read(buffer, minOf(16384L, remaining))
                if (read == -1L) break
                remaining -= read
            }
            return@withContext buffer.readByteArray()
        }
        throw IOException(tx("无法读取图片内容"))
    }

    // ---------- 上传 ----------

    /** 获取并缓存 bdstoken（precreate/create 表单必带；获取失败返回空串，服务端再拒就重试）。 */
    private suspend fun ensureBdstoken(): String {
        cachedBdstoken?.let { return it }
        val token = runCatching { templateVars()?.bdstoken }.getOrNull().orEmpty()
        if (token.isNotBlank()) {
            cachedBdstoken = token
            apiLog.append("api/precreate", "bdstoken 获取成功 (${token.length})")
        } else {
            apiLog.append("api/precreate", "bdstoken 获取失败，先无 token 尝试")
        }
        return token
    }

    suspend fun precreate(path: String, size: Long, blockMd5s: List<String>): PrecreateDto {
        val obj = executePost(
            "api/precreate",
            mapOf("path" to path, "size" to size.toString(), "isdir" to "0",
                "block_list" to blockMd5s.joinToString(",", "[", "]") { "\"$it\"" },
                "autoinit" to "1", "rtype" to "3",
                "bdstoken" to ensureBdstoken()),
        )
        return json.decodeFromString<PrecreateDto>(obj.toString())
    }

    /**
     * 上传服务器定位（rest/2.0/pcs/file?method=locateupload）。
     * precreate 返回的 uploadid 会绑定到一台特定 PCS 服务器（uploadid 里 base64 编码的就是它的 IP），
     * 分片必须传到同一台机器；固定传 d.pcs.baidu.com 会被路由到别的服务器，
     * 那边没有该会话就报 31299 "Invalid param size"。参考 OpenList 对同一问题的修复。
     * 获取失败时回退 d.pcs.baidu.com（小文件/N1 服务器通常仍可接受）。
     */
    suspend fun locateUploadServer(path: String, uploadId: String): String = withContext(Dispatchers.IO) {
        runCatching {
            val url = BaiduConstants.PCS_BASE.toHttpUrl().newBuilder()
                .addPathSegments("rest/2.0/pcs/file")
                .apply {
                    PAN_COMMON_PARAMS.forEach { (k, v) -> addQueryParameter(k, v) }
                    addQueryParameter("method", "locateupload")
                    addQueryParameter("path", path)
                    addQueryParameter("uploadid", uploadId)
                    addQueryParameter("upload_version", "2.0")
                }
                .build()
            val req = Request.Builder().url(url).get()
                .header("User-Agent", BaiduConstants.UA_WEB)
                .header("Referer", BaiduConstants.REFERER_WEB)
                .apply { tokenStore.cookieHeader()?.let { header("Cookie", it) } }
                .build()
            okHttp.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                val server = runCatching {
                    json.parseToJsonElement(text).jsonObject["servers"]?.jsonArray
                        ?.firstOrNull()?.jsonObject?.get("server")?.jsonPrimitive?.content
                }.getOrNull()
                apiLog.append("locateupload", "HTTP ${resp.code} server=$server body=${text.take(150)}")
                server?.takeIf { it.isNotBlank() } ?: BaiduConstants.PCS_BASE
            }
        }.getOrElse {
            apiLog.append("locateupload", "定位失败 ${it.javaClass.simpleName}: ${it.message}，回退默认域名")
            BaiduConstants.PCS_BASE
        }
    }

    suspend fun uploadChunk(url: String, form: Map<String, String>, bytes: ByteArray): String = withContext(Dispatchers.IO) {
        // 官方文档/通用实现确认：superfile2 的业务参数（method/type/path/uploadid/partseq）
        // 都在 URL query 上（含公共参数），multipart 里只有 file。不额外带 size/offset。
        val withQuery = url.toHttpUrl().newBuilder()
            .apply {
                PAN_COMMON_PARAMS.forEach { (k, v) -> addQueryParameter(k, v) }
                form.forEach { (k, v) -> addQueryParameter(k, v) }
            }
            .build()
        val body = okhttp3.MultipartBody.Builder().setType(okhttp3.MultipartBody.FORM)
            .addFormDataPart("file", "chunk", bytes.toRequestBody())
            .build()
        val req = Request.Builder().url(withQuery).post(body)
            .header("User-Agent", BaiduConstants.UA_WEB)
            .header("Referer", BaiduConstants.REFERER_WEB)
            .header("Origin", BaiduConstants.ORIGIN)
            .apply { tokenStore.cookieHeader()?.let { header("Cookie", it) } }
            .build()
        okHttp.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                apiLog.append("superfile2", "分片失败 HTTP ${resp.code} body=${text.take(300)}")
                throw BaiduErrorMapper.fromHttp(resp.code, text)
            }
            // superfile2 出错时返回 {"errno":..} JSON 而非 md5/retcode=6，必须识别，否则分片被当成功、最后 commit 才炸。
            if (text.contains("\"errno\"")) {
                val errno = runCatching {
                    json.parseToJsonElement(text).jsonObject["errno"]?.jsonPrimitive?.int
                }.getOrNull()
                if (errno != null && errno != 0) {
                    apiLog.append("superfile2", "分片上传失败 errno=$errno body=${text.take(200)}")
                    throw BaiduErrorMapper.fromErrno(errno, text, resp.code)
                }
            }
            apiLog.append("superfile2", "分片成功 resp=${text.take(120)}")
            return@withContext text
        }
    }

    suspend fun commitUpload(path: String, size: Long, uploadId: String, blockMd5s: List<String>) {
        executePost(
            "api/create",
            mapOf("a" to "commit", "path" to path, "size" to size.toString(), "uploadid" to uploadId,
                "block_list" to blockMd5s.joinToString(",", "[", "]") { "\"$it\"" },
                "isdir" to "0", "rtype" to "3",
                "bdstoken" to ensureBdstoken()),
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
        // 压缩包条目里明显不是文件名的字段，启发式挑选时排除。
        private val NON_NAME_KEYS = setOf(
            "size", "is_dir", "isdir", "mtime", "time", "type", "category", "path", "subpath",
            "md5", "crc32", "encrypted", "compress_type", "uncompressed_size", "compress_size",
        )
    }
}
