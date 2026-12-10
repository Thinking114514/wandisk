package com.panwear.watch.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class BaiduEnvelope(val errno: Int = 0, @SerialName("errmsg") val errMsg: String? = null)

@Serializable
data class BaiduListDto(
    val errno: Int = 0,
    val list: List<FNode> = emptyList(),
    val sign: String? = null,
    val timestamp: Long? = null,
    val has_more: Int = 0,
    val total: Int = 0,
)

@Serializable
data class FNode(
    @SerialName("fs_id") val fsId: Long = 0,
    @SerialName("server_filename") val serverFilename: String = "",
    val path: String = "",
    val isdir: Int = 0,
    val size: Long = 0,
    @SerialName("server_mtime") val serverMtime: Long = 0,
    val category: Int = -1,
    val md5: String? = null,
    val thumbs: Thumbs? = null,
)

@Serializable
data class Thumbs(
    val url1: String? = null,
    val url2: String? = null,
    val url3: String? = null,
)

@Serializable
data class QuotaDto(
    val errno: Int = 0,
    val total: Long = 0,
    val used: Long = 0,
    val free: Long = 0,
    val expire: Boolean = false,
)

@Serializable
data class TemplateDto(
    val errno: Int = 0,
    val result: TemplateResult? = null,
)

@Serializable
data class TemplateResult(
    val bdstoken: String? = null,
    val sign: String? = null,
    val timestamp: Long? = null,
    val uk: Long? = null,
)

@Serializable
data class DownloadDto(
    val errno: Int = 0,
    val dlink: String? = null,
)

@Serializable
data class ShareSetDto(
    val errno: Int = 0,
    val link: String? = null,
    @SerialName("shorturl") val shortUrl: String? = null,
    @SerialName("shareid") val shareId: String? = null,
)

@Serializable
data class ShareCancelDto(val errno: Int = 0)

/** 我的分享列表条目（GET /share/record，字段名以百度实际返回为准）。 */
@Serializable
data class ShareRecordDto(
    @SerialName("shareId") val shareId: Long = 0,
    @SerialName("fsIds") val fsIds: List<Long> = emptyList(),
    val typicalPath: String? = null,
    val shortlink: String? = null,
    val status: Int = 0,
    val public: Int = 0,
    @SerialName("expiredType") val expiredType: Int = 0,
    @SerialName("expiredTime") val expiredTime: Long = 0,
    @SerialName("vCnt") val viewCount: Int = 0,
)

@Serializable
data class ShareRecordListDto(
    val errno: Int = 0,
    val list: List<ShareRecordDto> = emptyList(),
)

/** 分享详情（GET /share/surlinfoinrecord，可查回提取码）。 */
@Serializable
data class ShareSurlDto(
    val errno: Int = 0,
    val pwd: String? = null,
    @SerialName("shorturl") val shortUrl: String? = null,
)

@Serializable
data class OpResultDto(val errno: Int = 0)

@Serializable
data class PrecreateDto(
    val errno: Int = 0,
    val uploadid: String? = null,
    @SerialName("return_type") val returnType: Int = 0,
    @SerialName("block_list") val blockList: List<Int> = emptyList(),
)

@Serializable
data class NasDto(
    val errno: Int = 0,
    @SerialName("baidu_name") val baiduName: String? = null,
    @SerialName("netdisk_name") val netdiskName: String? = null,
    @SerialName("vip_type") val vipType: Int = 0,
    val used: Long = 0,
    val total: Long = 0,
    @SerialName("avatar_url") val avatarUrl: String? = null,
)

// TODO: verify —— 网页会员状态接口并非官方公开文档，字段以浏览器抓包为准：
// 在已登录 Chrome 打开 pan.baidu.com，F12 Network 过滤 membership/user，观察响应 JSON。
@Serializable
data class MembershipDto(
    val errno: Int = 0,
    val level: String? = null,
    @SerialName("is_vip") val isVip: Boolean = false,
    @SerialName("expire_time") val expireTime: Long? = null,
)

@Serializable
data class OAuthTokenDto(
    @SerialName("access_token") val accessToken: String? = null,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("expires_in") val expiresIn: Int = 0,
    val scope: String? = null,
    val error: String? = null,
    @SerialName("error_description") val errorDescription: String? = null,
)
