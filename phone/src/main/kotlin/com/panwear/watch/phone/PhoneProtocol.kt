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

    const val LOGIN_URL = "https://pan.baidu.com/"
    // 手机 WebView 登录用普通手机 UA；手表请求走手表端 BaiduConstants.UA_WEB（两通道互不混用）。
    const val UA_PHONE = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
}
