package com.panwear.watch.data.remote

import com.panwear.watch.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import com.panwear.watch.ui.i18n.tx

/**
 * 更新清单：托管成一个静态 JSON 文件即可，无需后端。
 *
 * ```json
 * {
 *   "versionCode": 231,
 *   "versionName": "2.5.0",
 *   "notes": "1. 新增 xxx\n2. 修复 xxx",
 *   "url": "https://example.com/腕盘-v2.5.0-universal.apk",
 *   "minVersionCode": 0
 * }
 * ```
 *
 * 所有字段都有默认值，服务端后续加字段不会导致老客户端解析失败。
 */
@Serializable
data class UpdateManifest(
    val versionCode: Int = 0,
    val versionName: String = "",
    val notes: String = "",
    val url: String = "",
    /** 低于该 versionCode 时强制更新，0 表示不强制。 */
    val minVersionCode: Int = 0,
)

/**
 * 在线更新检查。
 *
 * 整个应用只有这一个检查器，设置页的静默检查与关于页的手动检查共享同一份结果，
 * 避免每次进页面都打一次网络。检查失败**不写缓存时间戳**，下次进入页面还会重试。
 */
object UpdateChecker {

    /**
     * 更新清单地址。改成你自己的静态托管地址即可（GitHub / Gitee raw、对象存储、自建静态站都行）。
     * 留空表示不启用在线更新检查，此时按钮会提示「未配置更新地址」。
     */
    const val MANIFEST_URL = "https://github.com/Thinking114514/wandisk-update/releases/latest/download/update.json"

    /** 静默检查的缓存有效期：6 小时内不重复请求。 */
    private const val CACHE_MS = 6 * 60 * 60 * 1000L

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    // 独立 client：更新检查不应被网盘的 Cookie / Referer 拦截器污染，超时也要短。
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    /** 最近一次成功检查到的「比本机新」的版本；无更新或尚未检查时为 null。 */
    @Volatile
    var latest: UpdateManifest? = null
        private set

    @Volatile
    private var lastCheckAt = 0L

    val currentCode: Int get() = BuildConfig.VERSION_CODE
    val currentName: String get() = BuildConfig.VERSION_NAME
    val configured: Boolean get() = MANIFEST_URL.isNotBlank()

    /** 缓存过期才真正发请求，用于进入设置页时的静默检查。 */
    suspend fun checkIfStale(): UpdateManifest? {
        if (lastCheckAt > 0 && System.currentTimeMillis() - lastCheckAt < CACHE_MS) return latest
        return refresh()
    }

    /** 强制检查一次。网络或解析异常直接抛出，由调用方决定怎么提示。 */
    suspend fun refresh(): UpdateManifest? = withContext(Dispatchers.IO) {
        val manifest = fetch()
        lastCheckAt = System.currentTimeMillis()
        latest = if (manifest.versionCode > currentCode) manifest else null
        latest
    }

    private fun fetch(): UpdateManifest {
        check(configured) { tx("未配置更新地址") }
        val request = Request.Builder()
            .url(MANIFEST_URL)
            .header("Cache-Control", "no-cache")
            .build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error(tx("服务器返回 {0}", response.code))
            val body = response.body?.string().orEmpty()
            require(body.isNotBlank()) { tx("响应为空") }
            json.decodeFromString(UpdateManifest.serializer(), body)
        }
    }
}
