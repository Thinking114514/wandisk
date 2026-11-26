package com.panwear.watch.data.repository

import com.panwear.watch.data.model.AccountInfo
import com.panwear.watch.data.model.DeviceCode
import com.panwear.watch.data.model.PanCategory
import com.panwear.watch.data.model.PanItem
import com.panwear.watch.data.model.PanPage
import com.panwear.watch.data.model.QuotaInfo
import com.panwear.watch.data.model.ShareInfo
import com.panwear.watch.data.model.VipLevel
import com.panwear.watch.util.categoryFor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 无真实账号也能跑通的演示数据源。目录树保存在内存，操作即时生效，
 * 分页 / 搜索 / 分享 / 设备码 / 容量均模拟，供 UI 全流程验证。
 */
@Singleton
class MockPanRepository @Inject constructor() : PanRepository {
    private val state: MutableStateFlow<MutableMap<String, MutableList<PanItem>>> = MutableStateFlow(buildTree())
    val tree: StateFlow<Map<String, List<PanItem>>> get() = state.asStateFlow()
    private var pollCount = 0

    override suspend fun list(path: String, start: Int, limit: Int, order: String): PanPage {
        delay(150)
        val normalized = com.panwear.watch.util.normalizeDir(path)
        val items = state.value[normalized].orEmpty().sortedWith(comparator(order))
        val page = items.drop(start).take(limit)
        return PanPage(page, start, items.size > start + limit)
    }

    override suspend fun search(keyword: String, page: Int, limit: Int): PanPage {
        delay(150)
        val all = state.value.values.flatten()
            .filter { it.name.contains(keyword, ignoreCase = true) }
            .sortedBy { it.name }
        return PanPage(all.drop((page - 1) * limit).take(limit), (page - 1) * limit, all.size > page * limit)
    }

    override suspend fun quota(): QuotaInfo = QuotaInfo(total = 2L * 1024 * 1024 * 1024 * 1024, used = 1280L * 1024 * 1024 * 1024, vipLevel = VipLevel.SVIP)

    override suspend fun account(): AccountInfo = AccountInfo(displayName = "体验用户", vipLevel = VipLevel.SVIP)

    override suspend fun createFolder(path: String) {
        state.value.getOrPut(com.panwear.watch.util.normalizeDir(path)) { mutableListOf() }
        ensureParent(path)
    }

    override suspend fun rename(path: String, newName: String) {
        val parent = com.panwear.watch.util.parentPath(path) ?: "/"
        val list = state.value[parent] ?: return
        val idx = list.indexOfFirst { it.path == path }
        if (idx >= 0) list[idx] = list[idx].copy(name = newName, path = com.panwear.watch.util.joinPath(parent, newName))
    }

    override suspend fun delete(paths: List<String>) {
        for (p in paths) {
            val parent = com.panwear.watch.util.parentPath(p) ?: continue
            state.value[parent]?.removeAll { it.path == p }
        }
    }

    override suspend fun move(paths: List<String>, dest: String) {
        val destList = state.value.getOrPut(dest) { mutableListOf() }
        for (p in paths) {
            val parent = com.panwear.watch.util.parentPath(p) ?: continue
            val item = state.value[parent]?.firstOrNull { it.path == p } ?: continue
            state.value[parent]?.remove(item)
            destList.add(item.copy(path = com.panwear.watch.util.joinPath(dest, item.name)))
        }
    }

    override suspend fun copy(paths: List<String>, dest: String) {
        val destList = state.value.getOrPut(dest) { mutableListOf() }
        for (p in paths) {
            val parent = com.panwear.watch.util.parentPath(p) ?: continue
            val item = state.value[parent]?.firstOrNull { it.path == p } ?: continue
            destList.add(item.copy(fsId = item.fsId * 1000 + destList.size, path = com.panwear.watch.util.joinPath(dest, item.name)))
        }
    }

    override suspend fun recycleList(page: Int, limit: Int): PanPage {
        val items = state.value.getOrPut("/__trash__") { mutableListOf() }
        return PanPage(items.drop((page - 1) * limit).take(limit), (page - 1) * limit, items.size > page * limit)
    }

    override suspend fun restore(paths: List<String>) {
        for (p in paths) {
            val item = state.value["/__trash__"]?.firstOrNull { it.path == p } ?: continue
            val home = state.value.getOrPut("/") { mutableListOf() }
            home.add(item.copy(path = com.panwear.watch.util.joinPath("/", item.name)))
        }
    }

    override suspend fun purge(paths: List<String>) {
        state.value["/__trash__"]?.removeAll { it.path in paths }
    }

    override suspend fun createShare(paths: List<String>, password: String?, periodDays: Int): ShareInfo =
        ShareInfo(link = "https://pan.baidu.com/s/mock-${paths.size}-${periodDays}", password = password, periodDays = periodDays)

    override suspend fun cancelShare(shareId: String) = Unit

    override suspend fun resolveDownload(fsId: Long): String = "https://mock.pan.baidu.com/file/$fsId"

    override suspend fun previewText(item: PanItem, maxBytes: Long): String {
        delay(100)
        return buildString {
            appendLine("# ${item.name}")
            appendLine()
            appendLine("这是 Mock 预览内容，用于验证文本 / Markdown 渲染。")
            appendLine("- 大小：${com.panwear.watch.util.formatBytes(item.size)}")
            appendLine("- 路径：${item.path}")
            appendLine()
            appendLine("**加粗**、*斜体*、`行内代码`、[链接](https://pan.baidu.com)。")
            appendLine()
            appendLine("> 引用块：真实账号下，此处会展示远端文件前 ${maxBytes / 1024} KB 内容。")
        }
    }

    override suspend fun requestDeviceCode(): DeviceCode {
        delay(120)
        return DeviceCode("MOCK-DEVICE", "MOCK-1234", "https://openapi.baidu.com/device", null, 600, 5)
    }

    override suspend fun pollDeviceToken(deviceCode: String): PollOutcome {
        delay(400)
        pollCount += 1
        return if (pollCount >= 3) PollOutcome.Success else PollOutcome.Pending
    }

    override suspend fun loginWithCookies(bduss: String, stoken: String?) {
        delay(120)
        if (bduss.isBlank()) throw IllegalArgumentException("BDUSS 不能为空")
    }

    override suspend fun logout() = Unit

    private fun comparator(order: String): Comparator<PanItem> = when {
        order.startsWith("size") -> compareByDescending<PanItem> { it.size }.thenBy { it.name }
        order.startsWith("time") -> compareByDescending<PanItem> { it.modifiedAt }.thenBy { it.name }
        else -> compareBy<PanItem> { it.name.lowercase() }
    }

    private fun ensureParent(childPath: String) {
        val parent = com.panwear.watch.util.parentPath(childPath) ?: return
        state.value.getOrPut(parent) { mutableListOf() }
    }

    companion object {
        fun item(fsId: Long, name: String, path: String, isDir: Boolean, size: Long, mtime: Long = 1700000000L): PanItem =
            PanItem(fsId, name, path, isDir, size, mtime, categoryFor(name, isDir))

        fun buildTree(): MutableMap<String, MutableList<PanItem>> {
            val root = mutableListOf(
                item(1, "工作文档", "/工作文档", true, 0),
                item(2, "照片", "/照片", true, 0),
                item(3, "视频", "/视频", true, 0),
                item(4, "学习资料", "/学习资料", true, 0),
                item(5, "项目计划.md", "/项目计划.md", false, 4096),
                item(6, "会议记录.txt", "/会议记录.txt", false, 2048),
                item(7, "产品图.png", "/产品图.png", false, 1_048_576, thumb = true),
                item(8, "演示视频.mp4", "/演示视频.mp4", false, 128_000_000),
                item(9, "归档.zip", "/归档.zip", false, 512_000_000),
            )
            val work = mutableListOf(
                item(101, "Q3 复盘.pptx", "/工作文档/Q3 复盘.pptx", false, 8_000_000),
                item(102, "报销单.pdf", "/工作文档/报销单.pdf", false, 2_000_000),
            )
            val photos = mutableListOf(
                item(201, "IMG_001.jpg", "/照片/IMG_001.jpg", false, 3_000_000, thumb = true),
                item(202, "IMG_002.jpg", "/照片/IMG_002.jpg", false, 3_200_000, thumb = true),
                item(203, "IMG_003.jpg", "/照片/IMG_003.jpg", false, 2_900_000, thumb = true),
            )
            // 100+ 条用于分页验证。
            val bulk = (1..130).map { i ->
                item(300L + i, "备份数据_%03d.bin".format(i), "/学习资料/备份数据_%03d.bin".format(i), false, 10_000_000L + i * 1000)
            }.toMutableList()
            return mutableMapOf(
                "/" to root,
                "/工作文档" to work,
                "/照片" to photos,
                "/视频" to mutableListOf(item(301, "旅行 Vlog.mp4", "/视频/旅行 Vlog.mp4", false, 640_000_000)),
                "/学习资料" to bulk,
                "/__trash__" to mutableListOf(item(999, "已删除的草稿.txt", "/__trash__/已删除的草稿.txt", false, 1024)),
            )
        }

        private fun item(fsId: Long, name: String, path: String, isDir: Boolean, size: Long, mtime: Long = 1700000000L, thumb: Boolean = false): PanItem =
            PanItem(fsId, name, path, isDir, size, mtime, categoryFor(name, isDir), thumbUrl = if (thumb) "https://picsum.photos/seed/$fsId/96/96" else null)
    }
}
