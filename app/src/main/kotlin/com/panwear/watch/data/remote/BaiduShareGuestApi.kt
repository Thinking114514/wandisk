package com.panwear.watch.data.remote

import com.panwear.watch.data.model.PanCategory
import com.panwear.watch.data.model.PanItem
import com.panwear.watch.util.ApiLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import com.panwear.watch.ui.i18n.tx

/**
 * 免登录访问「别人分享的链接」：输入 pan.baidu.com/s/1xxx?pwd=xxxx 即可浏览与下载。
 *
 * 通道 = 完整模拟浏览器分享页流程（带内存 CookieJar 会话）：
 *  1. GET /s/1xxx?pwd=xxx —— 访问分享页，种下 BAIDUID 等匿名会话 Cookie（无 Cookie 裸请求会触发 9019 风控）
 *  2. POST /share/verify —— 提取码校验，服务端 Set-Cookie BDCLND（私密分享的会话凭证）
 *  3. GET /share/list —— shorturl+root=1 列根目录 / shareid+uk+dir 列子目录
 *  4. GET /share/tplconfig?surl=1xxx&fields=sign,timestamp —— 限时签名，约 5 分钟有效，下载前现取
 *  5. POST /api/sharedownload —— sign + sekey(BDCLND) 换 dlink（约 8 小时有效）
 *  6. dlink 直链下载（UA=netdisk，302 → CDN，支持 Range 续传）
 * 整条链路无需登录，Cookie 会话保存在进程内存。
 */
@Singleton
class BaiduShareGuestApi @Inject constructor(
    private val apiLog: ApiLog,
    private val tokenStore: com.panwear.watch.data.local.TokenStore,
) {
    companion object {
        /** 转存降级通道的目标目录 */
        const val TRANSFER_DIR = "/来自分享"
        /** 转存请求使用的桌面浏览器 UA（BaiduPCS-Go 配方） */
        const val UA_CHROME_TRANSFER =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/76.0.3809.100 Safari/537.36"
        private val BDSTOKEN_RE = Regex("""bdstoken"?\s*[:=]\s*["']([0-9a-f]{32})["']""")

        /** 从分享页 HTML 提取 bdstoken（locals.mset({...,"bdstoken":"xxx",...})） */
        internal fun extractBdstoken(html: String): String =
            BDSTOKEN_RE.find(html)?.groupValues?.getOrNull(1).orEmpty()
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    /** 按域名存内存 Cookie（BAIDUID/BDCLND 等），进程生命周期内复用。 */
    private val cookieJar = object : CookieJar {
        private val store = HashMap<String, MutableList<Cookie>>()
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            synchronized(store) {
                val list = store.getOrPut(url.host) { mutableListOf() }
                cookies.forEach { c -> list.removeAll { it.name == c.name }; list.add(c) }
            }
        }
        override fun loadForRequest(url: HttpUrl): List<Cookie> =
            synchronized(store) { store[url.host].orEmpty().toList() }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .cookieJar(cookieJar)
        .build()

    private val noRedirectClient: OkHttpClient by lazy {
        client.newBuilder().followRedirects(false).followSslRedirects(false).build()
    }

    /** 一次分享浏览的会话：shareid/uk/seckey(randsk) 在整个浏览期间复用。 */
    data class Session(
        val surlKey: String,
        val pwd: String,
        val shareid: Long,
        val uk: Long,
        val seckey: String,
    )

    // ---------- 链接解析 ----------

    /**
     * 解析分享链接，返回 (surlKey, pwd)。surlKey 为去掉 /s/1 中「1」前缀后的 key。
     * 兼容：完整链接、share/init?surl=1xxx、纯 key；提取码兼容 pwd=xxxx 与「提取码：xxxx」。
     */
    fun parseLink(input: String): Pair<String, String?> {
        val text = input.trim()
        val keyRe = Regex("""(?:pan\.baidu\.com/(?:s/|share/init\?surl=))1?([A-Za-z0-9_-]{4,32})""")
        val key = keyRe.find(text)?.groupValues?.get(1)
            ?: text.takeIf { Regex("""^[A-Za-z0-9_-]{4,32}$""").matches(it) && !it.startsWith("pan.") }
            ?: throw IllegalArgumentException(tx("没识别出分享链接，请粘贴完整的 pan.baidu.com/s/1… 链接"))
        val pwd = Regex("""pwd[=：:\s]*([A-Za-z0-9]{4})""").find(text)?.groupValues?.get(1)
            ?: Regex("""[码密][\s:：]*([A-Za-z0-9]{4})""").find(text)?.groupValues?.get(1)
        return key to pwd
    }

    // ---------- 会话建立 ----------

    /** 访问分享页种匿名 Cookie（BAIDUID 等）；失败不致命，仅影响风控通过率。 */
    private suspend fun openSharePage(key: String, pwd: String): String = withContext(Dispatchers.IO) {
        val url = "https://pan.baidu.com/s/1$key${if (pwd.isNotBlank()) "?pwd=$pwd" else ""}"
        val req = Request.Builder().url(url).get()
            .header("User-Agent", BaiduConstants.UA_WEB)
            .header("Referer", "https://pan.baidu.com/")
            .build()
        runCatching {
            client.newCall(req).execute().use { it.body?.string().orEmpty() }
        }.getOrDefault("")
    }

    /** 提取码校验：服务端 Set-Cookie BDCLND（CookieJar 自动保存），返回 randsk（= sekey）。 */
    private suspend fun verifyPwd(key: String, pwd: String): String = withContext(Dispatchers.IO) {
        // verify 的 surl 参数必须去掉前导「1」（/s/1KEY → surl=KEY），带 1 会返回 errno=105 链接不存在；
        // share/list、tplconfig 的 shorturl/surl 反而要带 1，两个接口规则不同
        val attempt = { withPrefix: Boolean ->
            val url = "https://pan.baidu.com/share/verify?surl=${if (withPrefix) "1" else ""}$key&t=${System.currentTimeMillis()}&channel=chunlei&web=1&app_id=250528&clienttype=0"
            val form = FormBody.Builder().add("pwd", pwd).build()
            val req = Request.Builder().url(url).post(form)
                .header("User-Agent", BaiduConstants.UA_WEB)
                .header("Referer", "https://pan.baidu.com/s/1$key${if (pwd.isNotBlank()) "?pwd=$pwd" else ""}")
                .header("Origin", BaiduConstants.ORIGIN)
                .header("X-Requested-With", "XMLHttpRequest")
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                    ?: throw IOException("提取码校验响应异常（HTTP ${resp.code}）")
                val errno = obj["errno"]?.jsonPrimitive?.intOrNull ?: -1
                if (errno != 0) {
                    apiLog.append("share/verify", "key=$key prefix=$withPrefix errno=$errno body=${body.take(160)}")
                    null to errno
                } else {
                    val randsk = obj["randsk"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    apiLog.append("share/verify", "key=$key prefix=$withPrefix errno=0 randsk=${randsk.isNotEmpty()}")
                    randsk to 0
                }
            }
        }
        // 主通道：不带前导 1；若返回 105（链接不存在）再试带 1 的旧格式兜底
        val (randsk, errno) = attempt(false)
        if (randsk != null) return@withContext randsk
        if (errno == 105) {
            val (fallback, errno2) = attempt(true)
            if (fallback != null) return@withContext fallback
            throw verifyError(errno2)
        }
        throw verifyError(errno)
    }

    private fun verifyError(errno: Int): IOException = when (errno) {
        -9, -12, -105, 200025 -> IOException(tx("提取码不对，请重新输入"))
        -62, -20, 9019 -> IOException(tx("百度风控：请在手机浏览器打开该分享并手动下载/转存一次完成安全验证后再试"))
        105 -> IOException(tx("分享链接不存在或已失效"))
        else -> IOException(tx("提取码校验失败（errno={0}）", errno))
    }

    /** 确保会话可用：私密分享且无 BDCLND 时先访问分享页再 verify，返回 randsk。 */
    private suspend fun ensureSession(key: String, pwd: String): String {
        if (pwd.isBlank()) return ""
        val hasBdclnd = cookieJar.loadForRequest("https://pan.baidu.com".toHttpUrl()).any { it.name == "BDCLND" }
        if (hasBdclnd) return ""
        openSharePage(key, pwd)
        return verifyPwd(key, pwd)
    }

    /**
     * 注入登录账号 Cookie（BDUSS/STOKEN）。
     * sharedownload 是账号级接口：纯匿名会话一律 9019 "need verify"（浏览 wxlist 可免登录，
     * 下载必须账号身份——与 Alist baidu_share / baiduwp-php 的成熟做法一致）。
     * 已登录时以账号身份走整条下载链路；未登录保持纯免登录流程。
     */
    private suspend fun seedAccountCookies() {
        val s = tokenStore.awaitSession() as? com.panwear.watch.data.model.AuthSession.Cookie ?: return
        if (s.bduss.isBlank()) return
        val url = "https://pan.baidu.com/".toHttpUrl()
        val existing = cookieJar.loadForRequest(url).map { it.name }.toSet()
        val toAdd = mutableListOf<Cookie>()
        if ("BDUSS" !in existing) {
            toAdd += Cookie.Builder().name("BDUSS").value(s.bduss).domain("pan.baidu.com").path("/").build()
        }
        val stoken = s.stoken.orEmpty()
        if (stoken.isNotBlank() && "STOKEN" !in existing) {
            toAdd += Cookie.Builder().name("STOKEN").value(stoken).domain("pan.baidu.com").path("/").build()
        }
        if (toAdd.isNotEmpty()) {
            cookieJar.saveFromResponse(url, toAdd)
            apiLog.append("share", "注入登录 Cookie BDUSS=${s.bduss.take(6)}… stoken=${stoken.isNotBlank()}")
        }
    }

    // ---------- 文件列表 ----------

    /**
     * 列分享内容：root=true 列根目录 / false 列 dir 子目录。
     * 主通道 wxlist（weixin 通道，一次返回 列表+shareid+uk+seckey，免登录标准链路）；
     * share/list 需要 shareid+uk 而 wxlist 失败时拿不到，仅作最后兜底。
     */
    suspend fun list(key: String, pwd: String, dir: String, root: Boolean): Pair<Session, List<PanItem>> =
        withContext(Dispatchers.IO) {
            runCatching { seedAccountCookies() }
            val viaWxlist = runCatching { listViaWxlist(key, pwd, dir, root) }
            if (viaWxlist.isSuccess) {
                val (session, items) = viaWxlist.getOrThrow()
                apiLog.append("share/list", "wxlist 主通道成功 key=$key dir=$dir root=$root items=${items.size} shareid=${session.shareid} uk=${session.uk}")
                return@withContext viaWxlist.getOrThrow()
            }
            apiLog.append("share/list", "wxlist 失败，改走 share/list 兜底: ${viaWxlist.exceptionOrNull()?.message}")
            val randsk = ensureSession(key, pwd)
            val urlBuilder = "https://pan.baidu.com/share/list?channel=chunlei&web=1&app_id=250528&clienttype=0&page=1&num=1000"
                .toHttpUrl().newBuilder()
            if (root) {
                urlBuilder.addQueryParameter("shorturl", "1$key")
                urlBuilder.addQueryParameter("root", "1")
            } else {
                urlBuilder.addQueryParameter("dir", dir)
                urlBuilder.addQueryParameter("root", "0")
            }
            val referer = "https://pan.baidu.com/s/1$key${if (pwd.isNotBlank()) "?pwd=$pwd" else ""}"
            val req = Request.Builder().url(urlBuilder.build()).get()
                .header("User-Agent", BaiduConstants.UA_WEB)
                .header("Referer", referer)
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                    ?: throw IOException("分享列表响应异常（HTTP ${resp.code}）：${body.take(120)}")
                val errno = obj["errno"]?.jsonPrimitive?.intOrNull ?: -1
                if (errno != 0) throw shareError(errno, pwd, body)
                val data = obj["data"] as? JsonObject ?: obj
                val arr = runCatching { data["list"]!!.jsonArray }.getOrDefault(JsonArray(emptyList()))
                val session = Session(
                    surlKey = key,
                    pwd = pwd,
                    shareid = data["shareid"]?.jsonPrimitive?.longOrNull ?: 0L,
                    uk = data["uk"]?.jsonPrimitive?.longOrNull ?: 0L,
                    seckey = randsk,
                )
                val items = arr.mapNotNull { el ->
                    val o = el as? JsonObject ?: return@mapNotNull null
                    val isDir = (o["isdir"]?.jsonPrimitive?.intOrNull ?: 0) == 1
                    val cat = o["category"]?.jsonPrimitive?.intOrNull ?: 0
                    PanItem(
                        fsId = o["fs_id"]?.jsonPrimitive?.longOrNull ?: 0L,
                        name = o["server_filename"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        path = o["path"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        isDir = isDir,
                        size = o["size"]?.jsonPrimitive?.longOrNull ?: 0L,
                        modifiedAt = 0L,
                        category = if (isDir) PanCategory.FOLDER else categoryOf(cat),
                        thumbUrl = o["thumb_url"]?.jsonPrimitive?.contentOrNull,
                    )
                }
                apiLog.append("share/list", "share/list 兜底成功 key=$key dir=$dir root=$root items=${items.size} shareid=${session.shareid} uk=${session.uk}")
                session to items
            }
        }

    /** wxlist 通道（weixin 客户端）：免登录标准链路第一步，shorturl 带 1 前缀 + pwd 直传。 */
    private suspend fun listViaWxlist(key: String, pwd: String, dir: String, root: Boolean): Pair<Session, List<PanItem>> =
        withContext(Dispatchers.IO) {
            val url = "https://pan.baidu.com/share/wxlist?channel=weixin&version=2.2.2&clienttype=25&web=1"
            val form = FormBody.Builder()
                .add("shorturl", "1$key")
                .add("dir", dir)
                .add("root", if (root) "1" else "0")
                .add("pwd", pwd)
                .add("page", "1")
                .add("num", "1000")
                .add("order", "time")
                .build()
            val req = Request.Builder().url(url).post(form)
                .header("User-Agent", BaiduConstants.UA_NETDISK)
                .header("Referer", "https://pan.baidu.com/disk/home")
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                    ?: throw IOException("分享列表响应异常（HTTP ${resp.code}）")
                val errno = obj["errno"]?.jsonPrimitive?.intOrNull ?: -1
                if (errno != 0) throw shareError(errno, pwd, body)
                val data = obj["data"] as? JsonObject ?: obj
                val arr = runCatching { data["list"]!!.jsonArray }.getOrDefault(JsonArray(emptyList()))
                val session = Session(
                    surlKey = key,
                    pwd = pwd,
                    shareid = data["shareid"]?.jsonPrimitive?.longOrNull ?: 0L,
                    uk = data["uk"]?.jsonPrimitive?.longOrNull ?: 0L,
                    seckey = data["seckey"]?.jsonPrimitive?.contentOrNull ?: "",
                )
                val items = arr.mapNotNull { el ->
                    val o = el as? JsonObject ?: return@mapNotNull null
                    val isDir = (o["isdir"]?.jsonPrimitive?.intOrNull ?: 0) == 1
                    val cat = o["category"]?.jsonPrimitive?.intOrNull ?: 0
                    PanItem(
                        fsId = o["fs_id"]?.jsonPrimitive?.longOrNull ?: 0L,
                        name = o["server_filename"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        path = o["path"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        isDir = isDir,
                        size = o["size"]?.jsonPrimitive?.longOrNull ?: 0L,
                        modifiedAt = 0L,
                        category = if (isDir) PanCategory.FOLDER else categoryOf(cat),
                        thumbUrl = o["thumb_url"]?.jsonPrimitive?.contentOrNull,
                    )
                }
                apiLog.append("share/wxlist", "key=$key dir=$dir root=$root errno=0 items=${items.size}")
                session to items
            }
        }

    // ---------- 限时签名 ----------

    /** tplconfig 取 sign/timestamp（约 5 分钟有效），每次下载前现取，绝不能缓存跨任务复用。 */
    suspend fun fetchSign(key: String): Pair<String, Long> = withContext(Dispatchers.IO) {
        val url = "https://pan.baidu.com/share/tplconfig?surl=1$key&fields=sign,timestamp&channel=chunlei&web=1&app_id=250528&clienttype=0"
        val req = Request.Builder().url(url).get()
            .header("User-Agent", BaiduConstants.UA_NETDISK_PAN)
            .header("Referer", "https://pan.baidu.com/share/init?surl=1$key")
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                ?: throw IOException("下载签名响应异常（HTTP ${resp.code}）：${body.take(120)}")
            val errno = obj["errno"]?.jsonPrimitive?.intOrNull ?: -1
            if (errno != 0) throw shareError(errno, "", body)
            val data = obj["data"] as? JsonObject ?: obj
            val sign = data["sign"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val ts = data["timestamp"]?.jsonPrimitive?.longOrNull ?: (System.currentTimeMillis() / 1000)
            if (sign.isBlank()) throw IOException(tx("下载签名为空，无法解析分享下载"))
            apiLog.append("share/tplconfig", "key=$key sign=${sign.take(8)}… ts=$ts")
            sign to ts
        }
    }

    // ---------- 下载直链 ----------

    /** sharedownload 换 dlink。sekey 候选逐个尝试（randsk 形式不符会 9019 need verify）。 */
    suspend fun resolveDlink(session: Session, fsId: Long, fileName: String = ""): String = withContext(Dispatchers.IO) {
        // 下载是账号级接口：先注入登录 Cookie（未登录则保持纯免登录流程）
        runCatching { seedAccountCookies() }
        // CookieJar 里没有 BDCLND（进程重启过）时先用任务里带的 pwd 重建会话
        if (session.pwd.isNotBlank()) ensureSession(session.surlKey, session.pwd)
        val attempts = buildList {
            if (session.seckey.isNotBlank()) {
                addAll(seckeyCandidates(session.seckey))
            } else add("")
        }
        var lastBody = ""
        attempts.forEach { sekey ->
            val (sign, ts) = fetchSign(session.surlKey)
            val url = "https://pan.baidu.com/api/sharedownload?app_id=250528&channel=chunlei&clienttype=12&web=1&sign=$sign&timestamp=$ts"
            val form = FormBody.Builder()
                .add("encrypt", "0")
                .add("product", "share")
                .add("type", "nolimit")
                .add("uk", session.uk.toString())
                .add("primaryid", session.shareid.toString())
                .add("fid_list", "[$fsId]")
                .apply { if (sekey.isNotBlank()) add("extra", buildJsonObject { put("sekey", sekey) }.toString()) }
                .build()
            // 请求头按 Alist 官方驱动配方：UA=netdisk、无 Referer
            val req = Request.Builder().url(url).post(form)
                .header("User-Agent", BaiduConstants.UA_NETDISK)
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                lastBody = body
                val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                val errno = obj?.get("errno")?.jsonPrimitive?.intOrNull ?: -1
                val dlink = obj?.get("list")?.jsonArray?.firstOrNull()?.jsonObject?.get("dlink")?.jsonPrimitive?.contentOrNull
                    ?: obj?.get("dlink")?.jsonPrimitive?.contentOrNull
                if (dlink.isNullOrBlank()) {
                    apiLog.append("share/sharedownload", "errno=$errno fsId=$fsId body=${body.take(160)}")
                    return@use
                }
                apiLog.append("share/sharedownload", "fsId=$fsId errno=0 dlink=${dlink.take(120)}")
                return@withContext dlink
            }
        }
        val err = shareError(runCatching { json.parseToJsonElement(lastBody).jsonObject["errno"]!!.jsonPrimitive.intOrNull }.getOrNull() ?: -1, session.pwd, lastBody)
        // 9019（账号风控）时自动降级：转存到自己网盘 → 走已验证可用的登录下载通道
        val isRisk = err.message?.contains("9019") == true || err.message?.contains("风控") == true
        if (isRisk) {
            runCatching { transferFallback(session, fsId, fileName) }.getOrElse { throw err }.let { return@withContext it }
        }
        throw err
    }

    /**
     * 转存核心（BaiduPCS-Go 配方）：把分享文件转存到自己网盘（/来自分享/），返回网盘 fs_id。
     * 供两条链路共用：① 下载被账号风控(9019)挡住时的降级（[transferFallback]）；
     * ② 用户在「打开分享」页主动点「转存到网盘」（[transferToNetdisk]）。
     * 关键点：body 参数名是 fsidlist（不是 fid_list），query 带 bdstoken，
     * 不发 sekey（靠 verify 后的 BDCLND Cookie），STOKEN 必须新鲜（24h 时效）。
     * errno=2「文件已存在」不是失败：文件此前已转存成功，直接去网盘定位原文件。
     */
    private suspend fun transferCore(session: Session, fsId: Long, fileName: String): Long = withContext(Dispatchers.IO) {
        if (session.pwd.isNotBlank()) ensureSession(session.surlKey, session.pwd)

        // 1. 分享页拿 bdstoken（UA=netdisk 放行，参考 BaiduPCS-Go #534）
        val pageUrl = "https://pan.baidu.com/s/1${session.surlKey}?pwd=${session.pwd}"
        val pageBody = client.newCall(
            Request.Builder().url(pageUrl).get()
                .header("User-Agent", BaiduConstants.UA_NETDISK)
                .header("Referer", "https://pan.baidu.com/disk/home")
                .build()
        ).execute().use { it.body?.string().orEmpty() }
        val bdstoken = extractBdstoken(pageBody)
        if (bdstoken.isBlank()) {
            throw IOException(tx("转存失败：无法从分享页获取凭证（STOKEN 可能已过期，请重新登录）"))
        }
        apiLog.append("share/transfer", "bdstoken=${bdstoken.take(8)}…")

        // 2. 建目标目录（已存在则忽略错误）
        runCatching {
            client.newCall(
                Request.Builder().url("https://pan.baidu.com/api/create?a=commit").post(
                    FormBody.Builder().add("path", TRANSFER_DIR).add("isdir", "1")
                        .add("block_list", "[]").build()
                ).header("User-Agent", BaiduConstants.UA_NETDISK_PAN)
                    .header("Referer", "https://pan.baidu.com/disk/main").build()
            ).execute().use { }
        }

        // 3. 转存（fsidlist + bdstoken，无 sekey；BDCLND 已在 CookieJar）
        //    errno=2「文件已存在」= 该文件此前已转存成功过（如上次任务或并发任务已转），
        //    不算失败：直接去网盘定位已转存的文件拿 fs_id。定位不到再转存到时间戳子目录兜底。
        val transferUrl = "https://pan.baidu.com/share/transfer?app_id=250528&channel=chunlei&clienttype=0&web=1" +
                "&shareid=${session.shareid}&from=${session.uk}&bdstoken=$bdstoken"
        val doTransfer: (String) -> Pair<Int, Long> = { path ->
            client.newCall(
                Request.Builder().url(transferUrl)
                    .post(FormBody.Builder().add("fsidlist", "[$fsId]").add("path", path).build())
                    .header("User-Agent", UA_CHROME_TRANSFER)
                    .header("Referer", "https://pan.baidu.com/s/1${session.surlKey}")
                    .build()
            ).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                val errno = obj?.get("errno")?.jsonPrimitive?.intOrNull ?: -1
                val toFsId = obj?.get("info")?.jsonArray?.firstOrNull()?.jsonObject?.get("to_fs_id")
                    ?.jsonPrimitive?.longOrNull ?: 0L
                if (errno != 0 && errno != 2) {
                    apiLog.append("share/transfer", "errno=$errno body=${body.take(160)}")
                    throw IOException(
                        when (errno) {
                            12 -> tx("转存失败：目标目录文件数超限或同名冲突")
                            else -> tx("转存失败(errno={0})：{1}", errno, body.take(100))
                        }
                    )
                }
                apiLog.append("share/transfer", "errno=$errno path=$path fsId=$fsId toFsId=$toFsId")
                errno to toFsId
            }
        }

        val (errno, transferredFsId) = doTransfer(TRANSFER_DIR)
        val toFsId = when {
            errno == 0 && transferredFsId != 0L -> transferredFsId
            errno == 2 -> {
                // 文件已在网盘：按文件名在 /来自分享 里找（拿不到名字则整个目录搜）
                val located = locateTransferredFile(fileName)
                if (located != null) {
                    apiLog.append("share/transfer", "文件已存在，网盘定位到 fs_id=$located")
                    located
                } else {
                    // 兜底：转存到时间戳子目录（保证不重名），从响应拿 to_fs_id
                    val uniqueDir = "$TRANSFER_DIR/${System.currentTimeMillis() / 1000}"
                    runCatching {
                        client.newCall(
                            Request.Builder().url("https://pan.baidu.com/api/create?a=commit").post(
                                FormBody.Builder().add("path", uniqueDir).add("isdir", "1")
                                    .add("block_list", "[]").build()
                            ).header("User-Agent", BaiduConstants.UA_NETDISK_PAN)
                                .header("Referer", "https://pan.baidu.com/disk/main").build()
                        ).execute().use { }
                    }
                    val (errno2, toFsId2) = doTransfer(uniqueDir)
                    if (errno2 == 0 && toFsId2 != 0L) toFsId2
                    else throw IOException(tx("转存失败：目标文件已存在但无法定位，请到网盘「来自分享」目录手动确认"))
                }
            }
            else -> throw IOException(tx("转存失败：响应未返回新文件 id"))
        }
        toFsId
    }

    /**
     * 风控降级专用：转存到自己网盘后，用登录账号 filemetas 拿 dlink 继续下载。
     * 保留原有 resolveDlink 的 9019 降级行为，不受主动转存改动影响。
     */
    private suspend fun transferFallback(session: Session, fsId: Long, fileName: String = ""): String = withContext(Dispatchers.IO) {
        val toFsId = transferCore(session, fsId, fileName)
        dlinkOfTransferred(toFsId)
    }

    /**
     * 用户主动转存（「打开分享」页菜单）：把分享文件/目录保存到自己网盘的 /来自分享 目录。
     * 与下载链路解耦——只做转存，不换 dlink。需要已登录（cookie），未登录时拿不到 bdstoken
     * 会抛明确错误。返回目标目录路径供提示。
     */
    suspend fun transferToNetdisk(session: Session, fsId: Long, fileName: String = ""): String = withContext(Dispatchers.IO) {
        runCatching { seedAccountCookies() }
        transferCore(session, fsId, fileName)
        TRANSFER_DIR
    }

    /** 已转存到自家网盘的文件，用登录账号 filemetas 拿 dlink（自己的文件，已验证可用）。 */
    private suspend fun dlinkOfTransferred(toFsId: Long): String = withContext(Dispatchers.IO) {
        val metaReq = Request.Builder()
            .url("https://pan.baidu.com/api/filemetas?fsids=%5B$toFsId%5D&dlink=1&app_id=250528")
            .get().header("User-Agent", BaiduConstants.UA_NETDISK)
            .header("Referer", "https://pan.baidu.com/disk/main").build()
        client.newCall(metaReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            val metaErrno = obj?.get("errno")?.jsonPrimitive?.intOrNull ?: -1
            val dlink = obj?.get("list")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("dlink")?.jsonPrimitive?.contentOrNull
            if (metaErrno != 0 || dlink.isNullOrBlank()) {
                apiLog.append("share/filemetas", "errno=$metaErrno body=${body.take(160)}")
                throw IOException(tx("转存成功但获取下载链接失败(errno={0})", metaErrno))
            }
            apiLog.append("share/filemetas", "toFsId=$toFsId dlink=${dlink.take(100)}")
            dlink
        }
    }

    /**
     * 在网盘 /来自分享 目录按文件名定位已转存文件的 fs_id（web filelist，走 BDUSS Cookie）。
     * fileName 为空时取目录里最新的一个文件；找不到返回 null。
     */
    private suspend fun locateTransferredFile(fileName: String): Long? = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://pan.baidu.com/api/list?app_id=250528&web=1&dir=${URLEncoder.encode(TRANSFER_DIR, "UTF-8")}"
            val req = Request.Builder().url(url).get()
                .header("User-Agent", BaiduConstants.UA_NETDISK)
                .header("Referer", "https://pan.baidu.com/disk/main").build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                val errno = obj?.get("errno")?.jsonPrimitive?.intOrNull ?: -1
                if (errno != 0) {
                    apiLog.append("share/locate", "errno=$errno body=${body.take(120)}")
                    return@use null
                }
                val arr = runCatching { obj?.get("list")!!.jsonArray }.getOrDefault(JsonArray(emptyList()))
                val entries = arr.mapNotNull { el ->
                    val o = el as? JsonObject ?: return@mapNotNull null
                    Triple(
                        o["server_filename"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        o["fs_id"]?.jsonPrimitive?.longOrNull ?: 0L,
                        o["local_mtime"]?.jsonPrimitive?.longOrNull ?: 0L,
                    )
                }.filter { it.second != 0L && !it.first.endsWith(".meta") }
                apiLog.append("share/locate", "dir=$TRANSFER_DIR items=${entries.size} find=$fileName")
                if (fileName.isNotBlank()) {
                    entries.firstOrNull { it.first == fileName }?.second
                } else {
                    entries.maxByOrNull { it.third }?.second
                }
            }
        }.getOrNull()
    }

    // ---------- 直链下载 ----------

    /** dlink 下载（UA=netdisk；不跟随 302，手动换 CDN 保留 UA；支持 Range 断点续传）。 */
    suspend fun openDownload(dlink: String, rangeStart: Long = 0): Response = withContext(Dispatchers.IO) {
        val entryReq = Request.Builder().url(dlink).get()
            .header("User-Agent", BaiduConstants.UA_NETDISK)
            .apply { if (rangeStart > 0) header("Range", "bytes=$rangeStart-") }
            .build()
        val entry = noRedirectClient.newCall(entryReq).execute()
        val target = when (entry.code) {
            301, 302, 303, 307, 308 -> entry.header("Location")?.let { loc ->
                if (loc.startsWith("http")) loc else java.net.URL(java.net.URL(dlink), loc).toString()
            }
            else -> null
        }
        if (target == null) {
            apiLog.append("share/download", "直出 HTTP=${entry.code} ctype=${entry.header("Content-Type")}")
            return@withContext entry
        }
        entry.close()
        apiLog.append("share/download", "302 -> ${target.take(120)}")
        val cdnReq = Request.Builder().url(target).get()
            .header("User-Agent", BaiduConstants.UA_NETDISK)
            .apply { if (rangeStart > 0) header("Range", "bytes=$rangeStart-") }
            .build()
        noRedirectClient.newCall(cdnReq).execute()
    }

    // ---------- 任务编码（给 TransferWorker 用） ----------

    /**
     * 把分享下载会话编码进任务的 remotePath（share://d?…），Worker 执行时解码现取 sign 再换 dlink。
     * BDCLND Cookie 若因进程重启丢失，resolveDlink 内会用任务里带的 pwd 自动重建会话。
     */
    fun encodeShareTask(key: String, pwd: String, shareid: Long, uk: Long, seckey: String, fsId: Long, name: String = ""): String {
        fun enc(v: String) = URLEncoder.encode(v, "UTF-8")
        return "share://d?surl=${enc(key)}&pwd=${enc(pwd)}&shareid=$shareid&uk=$uk&seckey=${enc(seckey)}&fsid=$fsId" +
                if (name.isNotBlank()) "&name=${enc(name)}" else ""
    }

    /** 解码 encodeShareTask 生成的任务串并解析出 dlink（sign 在此刻现取，保证未过期）。 */
    suspend fun resolveShareDownloadLink(encoded: String): String {
        val query = encoded.removePrefix("share://d?")
        val params = query.split('&').mapNotNull { seg ->
            val i = seg.indexOf('=')
            if (i <= 0) null else seg.take(i) to URLDecoder.decode(seg.substring(i + 1), "UTF-8")
        }.toMap()
        val session = Session(
            surlKey = params["surl"].orEmpty(),
            pwd = params["pwd"].orEmpty(),
            shareid = params["shareid"]?.toLongOrNull() ?: 0L,
            uk = params["uk"]?.toLongOrNull() ?: 0L,
            seckey = params["seckey"].orEmpty(),
        )
        val fsId = params["fsid"]?.toLongOrNull() ?: 0L
        if (session.surlKey.isBlank() || fsId == 0L) throw IOException(tx("分享下载任务参数缺失"))
        return resolveDlink(session, fsId, params["name"].orEmpty())
    }

    // ---------- 工具 ----------

    /**
     * seckey → extra.sekey 候选列表。
     * wxlist 返回的 seckey 是 base64url 变体：= 写成 ~、+ 写成 -、/ 写成 _。
     * Alist 官方驱动的做法是直接发原始 seckey（带 ~）——沙箱实测与 %3D、= 形式等效，
     * 三种形式全部取决于账号风控而非编码。候选按序：原文(带~) → 替换版(=) → URL编码版(%3D)。
     */
    internal fun seckeyCandidates(k: String): List<String> {
        val replaced = k.replace('~', '=').replace('-', '+').replace('_', '/')
        val candidates = mutableListOf(k, replaced)
        runCatching { candidates += URLEncoder.encode(replaced, "UTF-8") }
        return candidates.distinct()
    }

    private fun categoryOf(cat: Int): PanCategory = when (cat) {
        1 -> PanCategory.VIDEO
        2 -> PanCategory.AUDIO
        3 -> PanCategory.IMAGE
        4 -> PanCategory.DOCUMENT
        7 -> PanCategory.ARCHIVE
        else -> PanCategory.OTHER
    }

    private fun shareError(errno: Int, pwd: String, body: String): IOException {
        apiLog.append("share", "errno=$errno hasPwd=${pwd.isNotBlank()} body=${body.take(200)}")
        val hint = when (errno) {
            -9 -> if (pwd.isBlank()) tx("该分享需要提取码") else tx("提取码不对，或链接已失效")
            -20, 9019 -> tx("百度风控(9019)：请在手机浏览器打开该分享并手动下载/转存一次，完成安全验证后再试")
            2 -> tx("链接格式不对（检查是否缺 1 前缀/提取码是否正确）")
            105, -105 -> tx("分享链接已失效或已被取消")
            else -> tx("分享访问失败（errno={0}）", errno)
        }
        return IOException(hint)
    }
}
