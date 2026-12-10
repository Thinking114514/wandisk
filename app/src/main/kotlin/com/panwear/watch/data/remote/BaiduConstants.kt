package com.panwear.watch.data.remote

object BaiduConstants {
    const val PAN_BASE = "https://pan.baidu.com"
    const val OAUTH_BASE = "https://openapi.baidu.com"
    const val PCS_BASE = "https://d.pcs.baidu.com"
    const val PAN_APP_ID = "250528"
    const val CHANNEL = "chunlei"
    // 网页通道 UA + 站内 Referer（不可与 App 通道的 netdisk UA 混用，见 README 抓包说明）。
    const val UA_WEB = "Mozilla/5.0 (Linux; Android 11; Wear OS) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
    // PCS/CDN 下载直链强制要求此 UA（浏览器 UA 会返回 31326 hitcode:119 user is not authorized）。
    // OpenList/BaiduPCS-Go 下载官方通道均用 pan.baidu.com 作为 UA。仅用于 dlink/CDN 下载，网页 api 通道仍用 UA_WEB。
    const val UA_PAN = "pan.baidu.com"
    const val REFERER_WEB = "https://pan.baidu.com/disk/main"
    const val ORIGIN = "https://pan.baidu.com"
    // 分享免登录通道 UA：wxlist/dlink 用 netdisk，tplconfig/sharedownload 必须 netdisk;pan.baidu.com
    const val UA_NETDISK = "netdisk"
    const val UA_NETDISK_PAN = "netdisk;pan.baidu.com"
    const val SCOPE = "basic,netdisk"
    // TODO: verify —— 下载直链通常还需 channel=chunlei&web=1&app_id=250528&clienttype=0；
    // 用 curl -b "BDUSS=..." "https://pan.baidu.com/api/download?sign=...&timestamp=...&fidlist=[fs_id]&type=dlink" 抓包核对。
    const val DOWNLOAD_ENDPOINT = "/api/download"
}
