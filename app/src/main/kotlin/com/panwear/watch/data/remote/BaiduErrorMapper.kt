package com.panwear.watch.data.remote

import com.panwear.watch.data.model.ErrorAction
import com.panwear.watch.data.model.UiError
import java.io.IOException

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
        -6 -> BaiduApiException(-6, httpStatus, raw, ErrorAction.LOGIN, "登录凭证被拒（-6）：请重新粘贴 BDUSS，并建议同时带上 STOKEN", false)
        -9 -> BaiduApiException(-9, httpStatus, raw, ErrorAction.NONE, "文件或目录不存在，可能已被删除或移动", false)
        2 -> BaiduApiException(2, httpStatus, raw, ErrorAction.RETRY, "请求参数错误，请刷新后重试", false)
        -62 -> BaiduApiException(-62, httpStatus, raw, ErrorAction.VERIFY, "触发验证码校验，请到手机百度网盘完成验证后再试", false)
        31045, 31066 -> BaiduApiException(errno, httpStatus, raw, ErrorAction.LOGIN, "账号触发风控，请稍后重试，必要时退出登录后重新授权", false)
        -1 -> BaiduApiException(-1, httpStatus, raw, ErrorAction.NONE, "账号权益已过期", false)
        -7 -> BaiduApiException(-7, httpStatus, raw, ErrorAction.NONE, "文件或目录名错误，或无权访问", false)
        -8 -> BaiduApiException(-8, httpStatus, raw, ErrorAction.NONE, "同名文件已存在", false)
        else -> BaiduApiException(errno, httpStatus, raw, ErrorAction.RETRY, "百度网盘返回错误 $errno，可稍后重试", true)
    }

    fun fromHttp(status: Int, raw: String? = null): BaiduApiException = when (status) {
        401, 403 -> BaiduApiException(null, status, raw, ErrorAction.LOGIN, "登录凭证被拒绝，请重新登录", false)
        429 -> BaiduApiException(null, status, raw, ErrorAction.RETRY, "请求太频繁，请稍后再试", true)
        in 500..599 -> BaiduApiException(null, status, raw, ErrorAction.RETRY, "百度网盘服务暂时不可用，请重试", true)
        else -> {
            val hint = raw?.take(80)?.takeIf { it.isNotBlank() && !it.trimStart().startsWith('{') && !it.trimStart().startsWith('<') }?.let { "：$it" } ?: ""
            BaiduApiException(null, status, raw, ErrorAction.RETRY, "网络请求失败（HTTP $status）$hint", true)
        }
    }

    fun fromIo(e: IOException): BaiduApiException =
        BaiduApiException(null, null, null, ErrorAction.RETRY, "网络连接失败，请检查 Wi-Fi 或重试", true)

    fun toUi(e: Throwable): UiError = when (e) {
        is BaiduApiException -> UiError(e.code, e.message, e.action)
        is IOException -> UiError(null, "网络断开或超时，请检查连接后重试", ErrorAction.RETRY)
        else -> UiError(null, e.message ?: "操作失败，请重试", ErrorAction.RETRY)
    }
}
