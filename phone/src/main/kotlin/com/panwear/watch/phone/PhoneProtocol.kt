package com.panwear.watch.phone

/**
 * 手机 ↔ 手表数据层协议，与手表端
 * com.panwear.watch.data.wear.DataLayerListenerService / PhoneBridge 严格对应。
 */
object PhoneProtocol {
    // 消息路径（MessageClient）
    const val PATH_CREDENTIALS = "/baidu/credentials"   // 手机 → 手表：BDUSS/STOKEN 下发
    const val PATH_LOGOUT = "/baidu/logout"             // 手机 → 手表：通知登出
    const val PATH_REQUEST_SEARCH = "/baidu/request_search" // 手表 → 手机：请求远程输入
    const val PATH_OPEN = "/baidu/open"                 // 手表 → 手机：发送到手机查看
    // 数据路径（DataClient）
    const val PATH_SEARCH = "/baidu/search"             // 手机 → 手表：搜索词回传
    const val PATH_OPEN_FILE = "/baidu/open_file"       // 手表 → 手机：打开文件（DataItem）
    const val PATH_CRASH = "/baidu/crash"               // 手表 → 手机：崩溃堆栈上报

    const val PREFS = "pan_phone"
    const val KEY_SEARCH_PENDING = "search_pending"
    const val KEY_BDUSS = "bduss"
    const val KEY_STOKEN = "stoken"
    const val KEY_LAST_SENT_AT = "last_sent_at"

    const val EXTRA_BDUSS = "extra_bduss"
    const val EXTRA_STOKEN = "extra_stoken"
    const val EXTRA_FOCUS_SEARCH = "extra_focus_search"
    /** 登录页收到此标志时先清空 WebView 旧 Cookie，避免旧 BDUSS 被立刻抓到导致「闪一下就返回」。 */
    const val EXTRA_FORCE_RELOGIN = "extra_force_relogin"

    // 手机版登录页：登录后跳回网盘域，BDUSS/STOKEN 落在 .baidu.com cookie。
    const val LOGIN_URL =
        "https://wappass.baidu.com/passport/?login&tpl=netdisk&u=https%3A%2F%2Fpan.baidu.com%2F"
    // 手机 WebView 用完整手机 UA，避免百度判为异常客户端。
    const val UA_PHONE =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Version/4.0 Chrome/124.0.0.0 Mobile Safari/537.36"
}
