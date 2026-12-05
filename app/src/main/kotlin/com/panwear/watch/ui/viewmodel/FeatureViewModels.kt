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
import com.panwear.watch.data.remote.BaiduErrorMapper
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
import javax.inject.Inject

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

    fun setSort(sortBy: String) = viewModelScope.launch {
        settings.setSort(sortBy, "asc")
        _state.value = _state.value.copy(sortBy = sortBy, start = 0)
        load(reset = true)
    }

    fun createFolder(name: String) = viewModelScope.launch {
        val path = joinPath(_state.value.path, name)
        runCatching { repository.createFolder(path) }
            .onSuccess { _messages.emit("已创建 $name"); refresh() }
            .onFailure { _messages.emit(BaiduErrorMapper.toUi(it).message) }
    }

    fun rename(item: PanItem, newName: String) = viewModelScope.launch {
        runCatching { repository.rename(item.path, newName) }
            .onSuccess { _messages.emit("已重命名"); refresh() }
            .onFailure { _messages.emit(BaiduErrorMapper.toUi(it).message) }
    }

    fun deleteSelected() = viewModelScope.launch {
        val items = _state.value.items.filter { it.fsId in _state.value.selection }
        if (items.isEmpty()) return@launch
        runCatching { repository.delete(items.map { it.path }) }
            .onSuccess { _messages.emit("已删除到回收站"); clearSelection(); refresh() }
            .onFailure { _messages.emit(BaiduErrorMapper.toUi(it).message) }
    }

    fun moveSelected(dest: String) = viewModelScope.launch {
        val items = _state.value.items.filter { it.fsId in _state.value.selection }
        runCatching { repository.move(items.map { it.path }, normalizeDir(dest)) }
            .onSuccess { _messages.emit("已移动"); clearSelection(); refresh() }
            .onFailure { _messages.emit(BaiduErrorMapper.toUi(it).message) }
    }

    fun copySelected(dest: String) = viewModelScope.launch {
        val items = _state.value.items.filter { it.fsId in _state.value.selection }
        runCatching { repository.copy(items.map { it.path }, normalizeDir(dest)) }
            .onSuccess { _messages.emit("已复制"); clearSelection(); refresh() }
            .onFailure { _messages.emit(BaiduErrorMapper.toUi(it).message) }
    }

    fun download(item: PanItem, localDir: String) = viewModelScope.launch {
        val id = scheduler.enqueueDownload(item.path, item.name, "$localDir/${item.name}", item.size, item.fsId)
        _messages.emit("已加入下载队列 #$id")
    }

    fun share(paths: List<String>, password: String?, periodDays: Int) = viewModelScope.launch {
        runCatching { repository.createShare(paths, password, periodDays) }
            .onSuccess { _messages.emit("分享链接：${it.link}") }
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
    val isLoading: Boolean = false,
    val error: UiError? = null,
)

@HiltViewModel
class PreviewViewModel @Inject constructor(
    private val repository: PanRepository,
    private val settings: SettingsRepository,
    private val scheduler: TransferScheduler,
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

    /** 手表本地下载（替代旧「发送到手机」）：走 WorkManager 断点续传队列。 */
    fun download(item: PanItem) = viewModelScope.launch {
        val dir = settings.settings.first().downloadDir
        val id = scheduler.enqueueDownload(item.path, item.name, dir, item.size, item.fsId)
        _messages.emit("已加入下载队列 #$id")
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
