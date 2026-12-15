package com.panwear.watch.data.remote

import com.panwear.watch.data.model.ErrorAction
import com.panwear.watch.data.model.UiError
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import com.panwear.watch.ui.i18n.tx

/**
 * 百度 errno 到可操作 UI 错误的唯一映射入口。
 * 参考: https://pan.baidu.com/union/doc/平台简介/错误码/
 */
class BaiduApiException(
    val code: Int?,
    val httpStatus: Int?,
    val raw: String?,
    val action: ErrorAction,
    override val message: String,
    val retryable: Boolean,
) : Exception(message)

object BaiduErrorMapper {
    fun fromErrno(errno: Int, raw: String? = null, httpStatus: Int? = 200): BaiduApiException = when (errno) {
        0 -> error("errno=0 不是错误")
        -6 -> BaiduApiException(-6, httpStatus, raw, ErrorAction.LOGIN, tx("登录凭证被拒（-6）：请重新粘贴 BDUSS，并建议同时带上 STOKEN"), false)
        -9 -> BaiduApiException(-9, httpStatus, raw, ErrorAction.NONE, tx("文件或目录不存在，可能已被删除或移动"), false)
        2 -> BaiduApiException(2, httpStatus, raw, ErrorAction.RETRY, tx("请求参数错误，请刷新后重试"), false)
        // errno 132 / -62 的官方含义：需在「浏览器」登录百度账号完成短信/验证码二次验证，
        // 不是手机 App。旧文案写「手机百度网盘」误导用户找不到入口，这里更正为浏览器。
        -62 -> BaiduApiException(-62, httpStatus, raw, ErrorAction.VERIFY, tx("请用浏览器完成验证码校验"), false)
        31045, 31066 -> BaiduApiException(errno, httpStatus, raw, ErrorAction.LOGIN, tx("账号触发风控，请稍后重试"), false)
        132 -> BaiduApiException(132, httpStatus, raw, ErrorAction.VERIFY, tx("请用浏览器登录百度网盘完成验证"), false)
        -1 -> BaiduApiException(-1, httpStatus, raw, ErrorAction.NONE, tx("账号权益已过期"), false)
        -7 -> BaiduApiException(-7, httpStatus, raw, ErrorAction.NONE, tx("文件或目录名错误，或无权访问"), false)
        -8 -> BaiduApiException(-8, httpStatus, raw, ErrorAction.NONE, tx("同名文件已存在"), false)
        else -> BaiduApiException(errno, httpStatus, raw, ErrorAction.RETRY, tx("百度网盘返回错误 {0}，可稍后重试", errno), true)
    }

    fun fromHttp(status: Int, raw: String? = null): BaiduApiException = when (status) {
        401, 403 -> BaiduApiException(null, status, raw, ErrorAction.LOGIN, tx("登录凭证被拒绝，请重新登录"), false)
        429 -> BaiduApiException(null, status, raw, ErrorAction.RETRY, tx("请求太频繁，请稍后再试"), true)
        in 500..599 -> BaiduApiException(null, status, raw, ErrorAction.RETRY, tx("百度网盘服务暂时不可用，请重试"), true)
        else -> {
            // 其余 4xx 是请求本身的问题（参数/路径/格式），重试也不会成功，标记不可重试。
            // JSON 错误体（如 superfile2 的 {"error_code":31299,"error_msg":"Invalid param size"}）
            // 也要把关键字段带出来，否则用户只能看到干巴巴的 HTTP 400。
            val jsonMsg = runCatching {
                raw?.trim()?.let {
                    if (it.startsWith('{')) {
                        val o = Json.parseToJsonElement(it).jsonObject
                        val code = o["error_code"]?.jsonPrimitive?.int
                        val msg = o["error_msg"]?.jsonPrimitive?.content
                        listOfNotNull(code?.let { c -> "code=$c" }, msg).joinToString(" ")
                    } else null
                }
            }.getOrNull()
            val hint = jsonMsg?.takeIf { it.isNotBlank() }?.let { "（$it）" }
                ?: raw?.take(80)?.takeIf { it.isNotBlank() && !it.trimStart().startsWith('{') && !it.trimStart().startsWith('<') }?.let { "：$it" }
                ?: ""
            BaiduApiException(null, status, raw, ErrorAction.RETRY, tx("网络请求失败（HTTP {0}）{1}", status, hint), false)
        }
    }

    fun fromIo(e: IOException): BaiduApiException =
        BaiduApiException(null, null, null, ErrorAction.RETRY, tx("网络连接失败，请检查 Wi-Fi 或重试"), true)

    fun toUi(e: Throwable): UiError = when (e) {
        is BaiduApiException -> UiError(e.code, e.message, e.action)
        is IOException -> UiError(null, tx("网络断开或超时，请检查连接后重试"), ErrorAction.RETRY)
        else -> UiError(null, e.message ?: tx("操作失败，请重试"), ErrorAction.RETRY)
    }
}
