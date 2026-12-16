package com.panwear.watch.ui.navigation

import android.net.Uri

object Routes {
    // relogin 参数：冷启动/更新后进入登录页为 false（凭证恢复后自动进主页）；
    // 用户在主页/设置主动点「重新登录」为 true（停留登录页，不被自动弹回）。
    const val LOGIN = "login?relogin={relogin}"
    fun login(relogin: Boolean) = "login?relogin=$relogin"
    const val HOME = "home"
    const val BROWSE = "browse/{path}"
    const val PREVIEW = "preview/{fsId}?name={name}&path={path}&dir={dir}&cat={cat}&size={size}"
    const val SEARCH = "search"
    const val TRANSFERS = "transfers"
    const val LOCAL_FILES = "local_files"
    const val FILE_MANAGER = "file_manager"
    const val TRASH = "trash"
    const val SHARE_MANAGE = "share_manage"
    const val SHARE_OPEN = "share_open"
    const val FAVORITES = "favorites"
    const val RECENTS = "recents"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
    const val LEGAL = "legal"
    const val CAPACITY = "capacity"
    const val HOME_EDITOR = "home_editor"
    const val SHORTCUT_PICKER = "shortcut_picker"
    const val IMAGE_PICKER = "image_picker"
    const val BACKGROUND_EDITOR = "background_editor"

    fun browse(path: String) = "browse/" + Uri.encode(path)
    fun preview(fsId: Long, name: String, path: String, isDir: Boolean, cat: String, size: Long) =
        "preview/$fsId?name=${Uri.encode(name)}&path=${Uri.encode(path)}&dir=${if (isDir) 1 else 0}&cat=$cat&size=$size"
}
