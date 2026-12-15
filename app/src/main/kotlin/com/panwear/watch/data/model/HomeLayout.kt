package com.panwear.watch.data.model

import com.panwear.watch.R

/** 主页自定义卡片的种类：用户卡片 / 容量 / 内置功能按钮 / 文件快捷方式。 */
enum class HomeTileKind { USER_CARD, CAPACITY, ACTION, SHORTCUT }

/** 卡片大小：紧凑 / 标准 / 大（影响内边距、图标与字号）。 */
enum class HomeTileSize { COMPACT, NORMAL, LARGE }

/** 卡片形状：胶囊（全圆角）/ 圆角矩形 / 方形（小圆角）。 */
enum class HomeTileShape { CAPSULE, ROUNDED, SQUARE }

/** 卡片宽度跨度：HALF=半宽（与相邻半宽卡并排，横向放）/ FULL=整行（竖着占满）。 */
enum class HomeTileSpan { HALF, FULL }

/**
 * 主页的一块卡片配置。
 * - ACTION 用 actionKey 映射到具体导航动作；
 * - SHORTCUT 用 fsId/path/isDir/cat/fileSize 记录指向的网盘文件。
 */
data class HomeTile(
    val id: String,
    val kind: HomeTileKind,
    val label: String,
    val subtitle: String = "",
    val iconRes: Int = 0,
    val accentHex: String = "#D7FF3F",
    val actionKey: String = "",
    val visible: Boolean = true,
    val size: HomeTileSize = HomeTileSize.NORMAL,
    val shape: HomeTileShape = HomeTileShape.ROUNDED,
    val span: HomeTileSpan = HomeTileSpan.FULL,
    // SHORTCUT 专用
    val fsId: Long = 0L,
    val path: String = "",
    val isDir: Boolean = false,
    val cat: String = "OTHER",
    val fileSize: Long = 0L,
)

/** 默认布局：与未开启自定义时的主页保持一致（用户卡片 + 容量在最前，其后 13 个功能按钮）。 */
object DefaultHomeTiles {
    fun build(): List<HomeTile> = listOf(
        HomeTile("userCard", HomeTileKind.USER_CARD, "用户卡片", "当前账号"),
        HomeTile("capacity", HomeTileKind.CAPACITY, "容量", "空间使用", iconRes = R.drawable.ic_win11_capacity),
        action("browse", "浏览文件", "查看我的网盘", R.drawable.ic_win11_browse, "#D7FF3F"),
        action("search", "搜索", "手表键盘 / 语音", R.drawable.ic_win11_search, "#7DD3FC"),
        action("transfers", "传输队列", "下载与上传", R.drawable.ic_win11_transfer, "#FF8A65"),
        action("local", "本地下载", "打开已下载", R.drawable.ic_win11_local, "#D7FF3F"),
        action("filemanager", "文件管理", "浏览手表存储 · 选文件上传", R.drawable.ic_win11_folder, "#7DD3FC"),
        action("favorites", "收藏", "已收藏", R.drawable.ic_win11_favorite, "#D7FF3F"),
        action("recents", "最近", "打开记录", R.drawable.ic_win11_recent, "#7DD3FC"),
        action("trash", "回收站", "恢复 / 删除", R.drawable.ic_win11_delete, "#FF8A65"),
        action("shareOpen", "打开分享", "链接 · 提取码 · 下载", R.drawable.ic_win11_openshare, "#D7FF3F"),
        action("shareManage", "管理分享", "链接 · 提取码 · 取消", R.drawable.ic_win11_manageshare, "#FF8A65"),
        action("settings", "设置", "登录方式 · 并发 · 缓存", R.drawable.ic_win11_settings, "#7DD3FC"),
        action("login", "切换账号 / 登录", "登录百度网盘", R.drawable.ic_win11_login, "#D7FF3F"),
    )

    private fun action(key: String, label: String, subtitle: String, icon: Int, accent: String) =
        HomeTile(key, HomeTileKind.ACTION, label, subtitle, iconRes = icon, accentHex = accent, actionKey = key, span = HomeTileSpan.HALF)
}
