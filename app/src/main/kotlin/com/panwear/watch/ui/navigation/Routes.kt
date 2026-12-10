package com.panwear.watch.ui.navigation

import android.net.Uri

object Routes {
    const val LOGIN = "login"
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
    const val CAPACITY = "capacity"

    fun browse(path: String) = "browse/" + Uri.encode(path)
    fun preview(fsId: Long, name: String, path: String, isDir: Boolean, cat: String, size: Long) =
        "preview/$fsId?name=${Uri.encode(name)}&path=${Uri.encode(path)}&dir=${if (isDir) 1 else 0}&cat=$cat&size=$size"
}
