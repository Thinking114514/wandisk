package com.panwear.watch.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.panwear.watch.data.local.FileIndexDao
import com.panwear.watch.data.local.LibraryRepository
import com.panwear.watch.data.local.SettingsRepository
import com.panwear.watch.data.local.TransferDao
import com.panwear.watch.data.model.PanItem
import com.panwear.watch.data.model.PanPage
import com.panwear.watch.data.model.ShareInfo
import com.panwear.watch.data.model.TransferTask
import com.panwear.watch.data.model.TransferStatus
import com.panwear.watch.data.model.TransferType
import com.panwear.watch.data.model.UiError
import com.panwear.watch.data.model.ArchiveEntry
import com.panwear.watch.data.model.UnzipTask
import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import com.panwear.watch.data.remote.BaiduErrorMapper
import com.panwear.watch.data.remote.BaiduPanApi.DocTooLargeException
import com.panwear.watch.data.repository.PanRepository
import com.panwear.watch.transfer.TransferScheduler
import com.panwear.watch.util.joinPath
import com.panwear.watch.util.normalizeDir
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import com.panwear.watch.ui.i18n.tx

data class BrowseUiState(
    // 哨兵：初始为空串表示「尚未定位到任何目录」。
    // 不能默认 "/"——从主页「浏览文件」传入的 path 恰好也是 "/"，原判断
    // state.path != path 会为 false，导致首次进入根本不发请求，直接渲染空态。
    val path: String = "",
    val items: List<PanItem> = emptyList(),
    // 初始即为加载中：首次进入渲染 LoadingState，避免 LaunchedEffect 触发前
    // 抢先渲染「此目录为空」的空态（v1.5.16 及之前首屏必闪空目录）。
    val isLoading: Boolean = true,
    val hasMore: Boolean = false,
    val start: Int = 0,
    val error: UiError? = null,
    val selection: Set<Long> = emptySet(),
    val sortBy: String = "name",
    val sortOrder: String = "asc",
) {
    val multiSelect: Boolean get() = selection.isNotEmpty()
}

@HiltViewModel
class BrowseViewModel @Inject constructor(
    private val repository: PanRepository,
    private val library: LibraryRepository,
    private val settings: SettingsRepository,
    private val scheduler: TransferScheduler,
    private val fileIndexDao: FileIndexDao,
) : ViewModel() {
    private val _state = MutableStateFlow(BrowseUiState())
    val state: StateFlow<BrowseUiState> = _state.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()
    // 已经发起过加载的路径。LaunchedEffect 在重组/返回时会再次触发，
    // 靠它避免对同一目录重复请求；refresh() 与 setSort() 会显式清标记以强制重载。
    private var loadedPath: String? = null

    fun open(path: String) {
        val dir = normalizeDir(path)
        if (loadedPath == dir && !_state.value.isLoading) return
        loadedPath = dir
        viewModelScope.launch {
            _state.value = _state.value.copy(path = dir, items = emptyList(), start = 0, hasMore = false, selection = emptySet())
            load(reset = true)
        }
    }

    fun refresh() = viewModelScope.launch {
        loadedPath = _state.value.path
        load(reset = true)
    }

    fun load(reset: Boolean = false) = viewModelScope.launch {
        val cur = _state.value
        val start = if (reset) 0 else cur.start
        _state.value = cur.copy(isLoading = true, error = null)
        val order = if (cur.sortBy == "size") "size" else if (cur.sortBy == "time") "time" else "name"
        runCatching { repository.list(cur.path, start, 100, order) }
            .onSuccess { page ->
                val merged = if (reset) page.items else (cur.items + page.items).distinctBy { it.fsId }
                _state.value = _state.value.copy(items = merged, start = start + page.items.size, hasMore = page.hasMore, isLoading = false)
                cacheIndex(cur.path, merged)
            }
            .onFailure {
                // 先读 Room 缓存索引兜底；保留 error 标记，UI 会标注"以下为缓存内容"。
                val cached = fileIndexDao.list(cur.path).map { it.toItem() }
                _state.value = if (cached.isEmpty()) _state.value.copy(isLoading = false, error = BaiduErrorMapper.toUi(it))
                else _state.value.copy(items = cached, isLoading = false, hasMore = false, error = BaiduErrorMapper.toUi(it))
            }
    }

    private suspend fun cacheIndex(path: String, items: List<PanItem>) {
        fileIndexDao.clear(path)
        fileIndexDao.insertAll(items.mapIndexed { i, it ->
            com.panwear.watch.data.local.FileIndexEntity(
                parentPath = path, fsId = it.fsId, name = it.name, size = it.size, isDir = it.isDir,
                modifiedAt = it.modifiedAt, category = it.category.name, thumbUrl = it.thumbUrl, position = i,
            )
        })
    }

    fun enter(item: PanItem) {
        if (item.isDir) viewModelScope.launch {
            library.recordRecent(item)
            open(item.path)
        } else {
            viewModelScope.launch { library.recordRecent(item) }
        }
    }

    fun toggleSelect(fsId: Long) {
        val sel = _state.value.selection
        _state.value = _state.value.copy(selection = if (fsId in sel) sel - fsId else sel + fsId)
    }

    fun clearSelection() { _state.value = _state.value.copy(selection = emptySet()) }

    fun selectAll() {
        _state.value = _state.value.copy(selection = _state.value.items.map { it.fsId }.toSet())
    }

    fun setSort(sortBy: String) = viewModelScope.launch {
        settings.setSort(sortBy, "asc")
        _state.value = _state.value.copy(sortBy = sortBy, start = 0)
        load(reset = true)
    }

    fun createFolder(name: String) = viewModelScope.launch {
        val path = joinPath(_state.value.path, name)
        runCatching { repository.createFolder(path) }
            .onSuccess { _messages.emit(tx("已创建 {0}", name)); refresh() }
            .onFailure { _messages.emit(BaiduErrorMapper.toUi(it).message) }
    }

    fun rename(item: PanItem, newName: String) = viewModelScope.launch {
        runCatching { repository.rename(item.path, newName) }
            .onSuccess { _messages.emit(tx("已重命名")); refresh() }
            .onFailure { _messages.emit(BaiduErrorMapper.toUi(it).message) }
    }

    fun deleteSelected() = viewModelScope.launch {
        val items = _state.value.items.filter { it.fsId in _state.value.selection }
        if (items.isEmpty()) return@launch
        runCatching { repository.delete(items.map { it.path }) }
            .onSuccess { _messages.emit(tx("已删除到回收站")); clearSelection(); refresh() }
            .onFailure { _messages.emit(BaiduErrorMapper.toUi(it).message) }
    }

    fun moveSelected(dest: String) = viewModelScope.launch {
        val items = _state.value.items.filter { it.fsId in _state.value.selection }
        if (items.isEmpty()) { _messages.emit(tx("请先选中文件")); return@launch }
        val target = normalizeDir(dest)
        runCatching { repository.move(items.map { it.path }, target) }
            .onSuccess { _messages.emit(tx("已移动 {0} 项到 {1}", items.size, target)); clearSelection(); refresh() }
            .onFailure { _messages.emit(BaiduErrorMapper.toUi(it).message) }
    }

    fun copySelected(dest: String) = viewModelScope.launch {
        val items = _state.value.items.filter { it.fsId in _state.value.selection }
        if (items.isEmpty()) { _messages.emit(tx("请先选中文件")); return@launch }
        val target = normalizeDir(dest)
        runCatching { repository.copy(items.map { it.path }, target) }
            .onSuccess { _messages.emit(tx("已复制 {0} 项到 {1}", items.size, target)); clearSelection(); refresh() }
            .onFailure { _messages.emit(BaiduErrorMapper.toUi(it).message) }
    }

    fun download(item: PanItem, localDir: String) = viewModelScope.launch {
        // localDir 即目标目录（空则用默认下载目录）；enqueueDownload 内部会拼文件名，
        // 切勿在此再次拼 item.name，否则会得到 ".../文件名/文件名" 的死路径。
        val id = scheduler.enqueueDownload(item.path, item.name, localDir, item.size, item.fsId)
        _messages.emit(tx("已加入下载队列 #{0}", id))
    }

    fun share(fsIds: List<Long>, password: String?, periodDays: Int) = viewModelScope.launch {
        runCatching { repository.createShare(fsIds, password, periodDays) }
            .onSuccess {
                // 有提取码时拼到链接后，用户能直接复制完整分享链接。
                val full = if (it.password.isNullOrBlank()) it.link else "${it.link}?pwd=${it.password}"
                _messages.emit(tx("分享成功：{0}", full))
            }
            .onFailure { _messages.emit(BaiduErrorMapper.toUi(it).message) }
    }

    private fun com.panwear.watch.data.local.FileIndexEntity.toItem() = PanItem(
        fsId = fsId, name = name, path = if (isDir) joinPath(parentPath, name) else joinPath(parentPath, name),
        isDir = isDir, size = size, modifiedAt = modifiedAt,
        category = runCatching { com.panwear.watch.data.model.PanCategory.valueOf(category) }.getOrDefault(com.panwear.watch.data.model.PanCategory.OTHER),
        thumbUrl = thumbUrl,
    )
}

data class PreviewUiState(
    val text: String? = null,
    /** 图片真实字节（走已鉴权下载通道），绝不返回占位图。 */
    val imageBytes: ByteArray? = null,
    val isLoading: Boolean = false,
    val error: UiError? = null,
    // 压缩包在线内容
    val archiveEntries: List<ArchiveEntry>? = null,
    /** 当前压缩包内目录路径（"/" 为根），用于下钻与面包屑。 */
    val archiveSubpath: String = "/",
    /** 压缩包内目录栈：记录从根目录到当前目录的每一级（含根 "/"）。 */
    val archiveStack: List<String> = listOf("/"),
    /** 该压缩包在线列表是否支持目录下钻（部分格式/账号不支持）。 */
    val archiveBrowseSupported: Boolean = true,
    // 文档全屏预览：按需渲染当前页（不缓存全部页，省手表内存）
    val docPage: Bitmap? = null,
    val docPageIndex: Int = 0,
    val docTotalPages: Int = 0,
    val docPageLoading: Boolean = false,
    val docUnsupported: Boolean = false,
    /** PDF 超过在线预览大小上限，UI 文案引导「下载后查看」。 */
    val docTooLarge: Boolean = false,
    // 云端解压任务
    val unzipTask: UnzipTask? = null,
)

@HiltViewModel
class PreviewViewModel @Inject constructor(
    private val repository: PanRepository,
    private val settings: SettingsRepository,
    private val scheduler: TransferScheduler,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val _state = MutableStateFlow(PreviewUiState())
    val state: StateFlow<PreviewUiState> = _state.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    fun loadText(item: PanItem) = viewModelScope.launch {
        _state.value = PreviewUiState(isLoading = true)
        runCatching { repository.previewText(item, 256 * 1024) }
            .onSuccess { _state.value = PreviewUiState(text = it, isLoading = false) }
            .onFailure { _state.value = PreviewUiState(isLoading = false, error = BaiduErrorMapper.toUi(it)) }
    }

    /** 加载图片真实字节用于预览（上限 6MB，避免手表 OOM）。 */
    fun loadImage(item: PanItem) = viewModelScope.launch {
        _state.value = PreviewUiState(isLoading = true)
        runCatching { repository.previewImageBytes(item, 6L * 1024 * 1024) }
            .onSuccess { _state.value = PreviewUiState(imageBytes = it, isLoading = false) }
            .onFailure { _state.value = PreviewUiState(isLoading = false, error = BaiduErrorMapper.toUi(it)) }
    }

    /** 当前正在浏览的压缩包（供目录下钻/返回复用，避免重复传参）。 */
    private var archiveItem: PanItem? = null

    /** 列出压缩包根目录（云端，不下载整包）。 */
    fun loadArchive(item: PanItem) {
        archiveItem = item
        loadArchiveDir("/", listOf("/"))
    }

    /** 进入压缩包内的某个文件夹。 */
    fun enterArchiveDir(entry: ArchiveEntry) {
        if (!entry.isDir) return
        // 优先用解析出的纯文件名 entry.name（可靠），基于当前目录栈累积出完整包内路径。
        // 不再用 entry.subpath——百度该字段可能是完整网盘路径，直接拿来当下钻 subpath 会错。
        val seg = entry.name.trim().trim('/')
        if (seg.isBlank()) return
        val cur = _state.value.archiveSubpath
        val nextSub = if (cur == "/") "/$seg/" else "${cur.trimEnd('/')}/$seg/"
        val stack = _state.value.archiveStack + nextSub
        loadArchiveDir(nextSub, stack)
    }

    /** 返回压缩包内上一级目录；已在根目录时无动作。 */
    fun navigateArchiveUp() {
        val stack = _state.value.archiveStack
        if (stack.size <= 1) return
        val parent = stack[stack.size - 2]
        loadArchiveDir(parent, stack.dropLast(1))
    }

    /** 实际发起某子目录的列表请求，保留解压任务状态。 */
    private fun loadArchiveDir(subpath: String, stack: List<String>) = viewModelScope.launch {
        val item = archiveItem ?: return@launch
        _state.value = _state.value.copy(isLoading = true, error = null)
        runCatching { repository.archiveList(item.path, subpath) }
            .onSuccess { list ->
                val atRoot = stack.size <= 1
                // 子目录列出为空：百度 web 端对部分子路径确实无法在线列出。
                // 明确引导用户用解压，而不是显示误导性的「压缩包内没有文件」。
                if (!atRoot && list.isEmpty()) {
                    _messages.emit(tx("此文件夹云端无法在线列出，请用「解压到网盘」查看"))
                }
                _state.value = _state.value.copy(
                    archiveEntries = list,
                    archiveSubpath = subpath,
                    archiveStack = stack,
                    archiveBrowseSupported = true,
                    isLoading = false,
                )
            }
            .onFailure { e ->
                // 目录下钻不被支持时（部分格式/接口），保留根目录列表并明确提示，而不是清空成空白。
                val atRoot = stack.size <= 1
                _state.value = _state.value.copy(
                    isLoading = false,
                    archiveBrowseSupported = atRoot,
                    error = if (atRoot) BaiduErrorMapper.toUi(e) else null,
                )
                if (!atRoot) _messages.emit(tx("该目录暂不支持在线浏览，请解压后查看"))
            }
    }

    // ===== PDF 全屏阅读器：Renderer 跨翻页复用，按需渲染当前页 =====
    // 旧实现一次性渲染全部 60 页（每页 ARGB_8888 ~1.3MB，共 ~78MB）且在主线程，
    // 导致首屏要等十几秒又卡；现改为只渲染当前页 + 后台线程，首屏秒开。
    private var pdfRenderer: PdfRenderer? = null
    private var pdfPfd: ParcelFileDescriptor? = null
    private var pdfTmp: File? = null
    private val renderMutex = Mutex()

    private fun closePdf() {
        runCatching { pdfRenderer?.close() }
        runCatching { pdfPfd?.close() }
        // 不删除临时文件：作为预览缓存复用（弱网下反复打开同一 PDF 不必重下）。
        // 文件位于 cacheDir，系统存储紧张时会自动清理；损坏文件在 loadDocument 里校验删除。
        pdfRenderer = null
        pdfPfd = null
        pdfTmp = null
    }

    /** 把 PDF 指定页渲染成位图（IO 线程调用）。PdfRenderer 只接受 ARGB_8888。 */
    private fun renderPdfPage(renderer: PdfRenderer, index: Int): Bitmap? {
        if (index < 0 || index >= renderer.pageCount) return null
        val page = renderer.openPage(index)
        return try {
            // 全屏预览：宽度按 900px（缩放仍清晰），等比高度，单页内存约 4MB。
            val h = (page.height * (900f / page.width.toFloat())).toInt().coerceIn(1, 1400)
            val bmp = Bitmap.createBitmap(900, h, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(android.graphics.Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bmp
        } finally {
            page.close()
        }
    }

    /**
     * 文档在线预览：下载字节 → 打开 PdfRenderer → 只渲染第 1 页即显示。
     * 下载与渲染都在 IO 线程，不阻塞 UI；Renderer 保留供翻页复用。
     * Office（doc/docx/...）本地无法渲染，标记 unsupported 引导下载。
     */
    fun loadDocument(item: PanItem) = viewModelScope.launch {
        _state.value = PreviewUiState(isLoading = true)
        val ext = item.name.substringAfterLast('.', "").lowercase()
        if (ext != "pdf") {
            _state.value = PreviewUiState(docUnsupported = true, isLoading = false)
            return@launch
        }
        withContext(Dispatchers.IO) {
            closePdf()
            // 缓存按 fsId + size 命名：同一文件重复打开（日志里曾连下十几次）直接复用，
            // 弱网下不再反复下载。打开新文件时 closePdf 会删掉上一份缓存。
            val tmp = File(context.cacheDir, "preview_doc_${item.fsId}_${item.size}.pdf")
            fun isValidPdf(f: File): Boolean = runCatching {
                if (!f.exists() || f.length() < 1024L) return@runCatching false
                // 校验 PDF 魔数 %PDF，避免复用网络中断残留的半截损坏文件。
                f.inputStream().use { s ->
                    val magic = ByteArray(4)
                    s.read(magic, 0, 4) == 4 && magic.contentEquals("%PDF".toByteArray())
                }
            }.getOrDefault(false)
            try {
                if (!isValidPdf(tmp)) {
                    repository.downloadDocTo(item, tmp, 60L * 1024 * 1024)
                }
                val pfd = ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = try {
                    PdfRenderer(pfd)
                } catch (e: Exception) {
                    // 缓存可能是损坏文件，删除后让下次强制重下。
                    runCatching { tmp.delete() }
                    throw e
                }
                pdfTmp = tmp
                pdfPfd = pfd
                pdfRenderer = renderer
                val total = renderer.pageCount
                val first = renderPdfPage(renderer, 0)
                if (first == null) {
                    _state.value = PreviewUiState(isLoading = false, docUnsupported = true)
                } else {
                    _state.value = PreviewUiState(
                        docPage = first, docTotalPages = total, docPageIndex = 0, isLoading = false,
                    )
                }
            } catch (e: DocTooLargeException) {
                // 超大文件：明确引导下载，而不是误报网络断开。
                _state.value = PreviewUiState(isLoading = false, docUnsupported = true, docTooLarge = true)
            } catch (e: OutOfMemoryError) {
                _state.value = PreviewUiState(isLoading = false, docUnsupported = true)
            } catch (e: Exception) {
                _state.value = PreviewUiState(isLoading = false, error = BaiduErrorMapper.toUi(e))
            }
        }
    }

    /** 翻页：后台渲染目标页，成功后替换当前页位图。 */
    fun setDocPage(index: Int) = viewModelScope.launch {
        val renderer = pdfRenderer ?: return@launch
        val total = _state.value.docTotalPages
        if (total <= 0) return@launch
        val target = index.coerceIn(0, total - 1)
        if (target == _state.value.docPageIndex) return@launch
        _state.value = _state.value.copy(docPageLoading = true)
        withContext(Dispatchers.IO) {
            renderMutex.withLock {
                val bmp = try {
                    renderPdfPage(renderer, target)
                } catch (e: OutOfMemoryError) {
                    null
                } catch (e: Exception) {
                    null
                }
                if (bmp != null) {
                    _state.value = _state.value.copy(
                        docPage = bmp, docPageIndex = target, docPageLoading = false,
                    )
                } else {
                    _state.value = _state.value.copy(docPageLoading = false)
                }
            }
        }
    }

    override fun onCleared() {
        closePdf()
        super.onCleared()
    }

    /** 触发云端解压到指定网盘目录。 */
    fun unzip(item: PanItem, destDir: String) = viewModelScope.launch {
        _state.value = _state.value.copy(unzipTask = UnzipTask(0, "pending"), error = null)
        runCatching { repository.unzip(item.path, destDir) }
            .onSuccess { id ->
                _state.value = _state.value.copy(unzipTask = UnzipTask(id, "running"))
                _messages.emit(tx("已提交解压任务 #{0}", id))
                pollUnzip(id)
            }
            .onFailure {
                _state.value = _state.value.copy(unzipTask = null, error = BaiduErrorMapper.toUi(it))
            }
    }

    private suspend fun pollUnzip(taskId: Long) {
        var consecutiveFailures = 0
        // 最多轮询 60 次 × 2s ≈ 2 分钟。
        // 关键：不能再把查询异常静默吞掉（旧代码 getOrNull() 后直接跳过 → 风控/网络抖动时永远停在「解压中」且无任何完成提示）。
        // 百度 taskquery 的 success 状态只保留一次查询、大小写也可能不同，这里统一 lowercase 并对异常做容错。
        repeat(60) {
            kotlinx.coroutines.delay(2000)
            val r = runCatching { repository.unzipTaskStatus(taskId) }.getOrNull()
            if (r == null) {
                consecutiveFailures++
                // 连续 6 次查询失败（≈12s），多半是风控或接口不可用：停止无意义轮询，给出明确、不吓人的提示。
                if (consecutiveFailures >= 6) {
                    _messages.emit(tx("解压已提交到网盘，请稍后到目标目录查看结果"))
                    return // 非局部返回，直接退出 pollUnzip（repeat 是 inline）
                }
                return@repeat
            }
            consecutiveFailures = 0
            _state.value = _state.value.copy(unzipTask = r)
            when (r.status.lowercase()) {
                "success" -> {
                    _messages.emit(tx("解压完成，文件已存入网盘"))
                    return
                }
                "failed" -> {
                    _messages.emit(tx("解压失败：{0}", r.error ?: tx("请稍后重试")))
                    return
                }
            }
        }
        _messages.emit(tx("解压已提交到网盘，请稍后到目标目录查看结果"))
    }

    /** 手表本地下载（替代旧「发送到手机」）：走 WorkManager 断点续传队列。 */
    fun download(item: PanItem) = viewModelScope.launch {
        val dir = settings.settings.first().downloadDir
        val id = scheduler.enqueueDownload(item.path, item.name, dir, item.size, item.fsId)
        _messages.emit(tx("已加入下载队列 #{0}", id))
    }
}

@HiltViewModel
class TransfersViewModel @Inject constructor(
    private val dao: TransferDao,
    private val scheduler: TransferScheduler,
) : ViewModel() {
    val tasks: StateFlow<List<TransferTask>> = dao.observeAll()
        .map { list -> list.map { it.toTask() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun pause(id: Long) = viewModelScope.launch { scheduler.pause(id) }
    fun resume(id: Long) = viewModelScope.launch { scheduler.resume(id) }
    fun cancel(id: Long) = viewModelScope.launch { scheduler.cancel(id) }
    fun remove(id: Long) = viewModelScope.launch { scheduler.remove(id) }

    private fun com.panwear.watch.data.local.TransferEntity.toTask() = TransferTask(
        id = id, type = runCatching { TransferType.valueOf(type) }.getOrDefault(TransferType.DOWNLOAD),
        remotePath = remotePath, displayName = displayName, localPath = localPath,
        totalBytes = totalBytes, bytesDone = bytesDone,
        status = runCatching { TransferStatus.valueOf(status) }.getOrDefault(TransferStatus.QUEUED),
        speedBytesPerSec = speedBytesPerSec, error = error,
        errorAction = runCatching { com.panwear.watch.data.model.ErrorAction.valueOf(errorAction) }.getOrDefault(com.panwear.watch.data.model.ErrorAction.NONE),
        createdAt = createdAt, fsId = fsId, sourceUri = sourceUri,
    )
}

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val library: LibraryRepository,
) : ViewModel() {
    val favorites = library.favorites.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val recents = library.recents.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun removeFavorite(fsId: Long) = viewModelScope.launch { library.removeFavorite(fsId) }
    fun removeRecent(fsId: Long) = viewModelScope.launch { library.removeRecent(fsId) }
    fun restoreRecent(item: PanItem) = viewModelScope.launch { library.recordRecent(item) }
    fun clearRecents() = viewModelScope.launch { library.clearRecents() }
}

data class TrashUiState(
    val items: List<PanItem> = emptyList(),
    val isLoading: Boolean = false,
    val error: UiError? = null,
    val selection: Set<Long> = emptySet(),
)

@HiltViewModel
class TrashViewModel @Inject constructor(
    private val repository: PanRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(TrashUiState())
    val state: StateFlow<TrashUiState> = _state.asStateFlow()

    fun load() = viewModelScope.launch {
        _state.value = _state.value.copy(isLoading = true, error = null)
        runCatching { repository.recycleList(1, 100) }
            .onSuccess { _state.value = _state.value.copy(items = it.items, isLoading = false) }
            .onFailure { _state.value = _state.value.copy(isLoading = false, error = BaiduErrorMapper.toUi(it)) }
    }

    fun toggleSelect(fsId: Long) {
        val sel = _state.value.selection
        _state.value = _state.value.copy(selection = if (fsId in sel) sel - fsId else sel + fsId)
    }

    fun restoreSelected() = viewModelScope.launch {
        val items = _state.value.items.filter { it.fsId in _state.value.selection }
        runCatching { repository.restore(items.map { it.path }) }.onSuccess { load() }
    }

    fun purgeSelected() = viewModelScope.launch {
        val items = _state.value.items.filter { it.fsId in _state.value.selection }
        runCatching { repository.purge(items.map { it.path }) }
            .onSuccess { _state.value = _state.value.copy(selection = emptySet()); load() }
    }
}
