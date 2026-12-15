package com.panwear.watch.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.panwear.watch.shizuku.ShizukuManager
import com.panwear.watch.shizuku.ShizukuState
import com.panwear.watch.transfer.DownloadPaths
import com.panwear.watch.transfer.TransferScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import javax.inject.Inject
import com.panwear.watch.ui.i18n.tx

data class FsEntry(
    val name: String,
    val path: String,
    val isDir: Boolean,
    val size: Long,
    val canRead: Boolean,
)

data class FileManagerUiState(
    val path: String = FileManagerViewModel.INTERNAL_ROOT,
    /** 当前列表是否来自 Shizuku 全盘服务（false=降级到应用私有目录，只能看到极少数文件）。 */
    val fullDisk: Boolean = false,
    val entries: List<FsEntry> = emptyList(),
    val isLoading: Boolean = false,
    val shizuku: ShizukuState = ShizukuState(),
    val message: String? = null,
)

/**
 * 自建文件管理器：Wear OS 无系统文件选择器、也无「所有文件访问」设置项，
 * 因此通过 Shizuku 的 shell/root 进程列目录；未授权时仅能浏览应用自身可读目录。
 */
@HiltViewModel
class FileManagerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val scheduler: TransferScheduler,
    private val shizuku: ShizukuManager,
) : ViewModel() {

    private val _state = MutableStateFlow(FileManagerUiState())
    val state: StateFlow<FileManagerUiState> = _state.asStateFlow()
    val shizukuState: StateFlow<ShizukuState> = shizuku.state

    companion object {
        /** 用户视角的"根目录"：内部存储根，Shizuku 授权后可浏览其下全部文件。 */
        const val INTERNAL_ROOT = "/storage/emulated/0"
    }

    init {
        viewModelScope.launch {
            shizuku.state.collect { s ->
                val wasFullDisk = _state.value.fullDisk
                _state.value = _state.value.copy(shizuku = s)
                // 全盘服务刚连上（从受限视图切到全盘视图）：回到真正的用户根目录，
                // 而不是停留在降级时的应用私有目录（那样看起来像「定位不到根目录」）。
                if (s.granted && s.bound && !wasFullDisk) {
                    open(INTERNAL_ROOT)
                }
            }
        }
    }

    fun requestPermission() = shizuku.requestPermission()
    /** 框架层 API_V23 运行时权限是否已授予 */
    fun frameworkGranted() = shizuku.frameworkGranted()
    fun onFrameworkGrantResult(granted: Boolean) = shizuku.onFrameworkGrantResult(granted)

    fun refresh() = open(_state.value.path)

    /** 主动重连 Shizuku 全盘服务并重新列当前目录（UI「重试全盘」按钮）。 */
    fun retryFullDisk() = viewModelScope.launch {
        shizuku.retryBind()
        open(INTERNAL_ROOT)
    }

    fun open(path: String) = viewModelScope.launch {
        _state.value = _state.value.copy(isLoading = true, path = path)
        // 先尝试绑定 Shizuku 全盘服务：granted=true 但 bound=false 时服务可能仍在连接，
        // fileService() 会等待最多 5 秒；连上后 uid 才有意义（不再是 -1）。
        val svc = withContext(Dispatchers.IO) { shizuku.fileService() }
        if (svc != null) {
            // Shizuku shell 进程列全盘目录：path 是真实绝对路径，parent/enter 正常导航。
            val list = withContext(Dispatchers.IO) {
                runCatching { parseEntries(svc.listDir(path)) }.getOrDefault(emptyList())
            }
            _state.value = _state.value.copy(path = path, entries = list, fullDisk = true, isLoading = false)
        } else {
            // 降级：Shizuku 全盘未连接，只能读应用自身目录。
            // 关键修复：把显示的 path 改成真实目录，不再伪装成 /storage/emulated/0，
            // 否则用户点「上级」会走到 /storage/emulated、/storage、/ 这些无权访问的空目录，
            // 表现为「定位不到根目录」。
            val dir: File = if (path == INTERNAL_ROOT || path == "/" || path.isBlank()) {
                DownloadPaths.root(context, "")
            } else File(path)
            val list = withContext(Dispatchers.IO) {
                runCatching {
                    val files: Array<File> = dir.listFiles() ?: emptyArray()
                    files
                        .filter { !it.name.startsWith(".") }
                        .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
                        .map { f -> FsEntry(f.name, f.absolutePath, f.isDirectory, if (f.isDirectory) 0L else f.length(), f.canRead()) }
                }.getOrDefault(emptyList())
            }
            _state.value = _state.value.copy(
                path = dir.absolutePath,
                entries = list,
                fullDisk = false,
                isLoading = false,
            )
        }
    }

    fun enter(entry: FsEntry) {
        if (entry.isDir) open(entry.path)
    }

    fun parent() {
        val cur = _state.value.path.trimEnd('/')
        val idx = cur.lastIndexOf('/')
        when {
            idx <= 0 -> open("/")
            else -> open(cur.substring(0, idx).ifEmpty { "/" })
        }
    }

    /** 上传：若文件应用进程读不到，先让 Shizuku 复制到应用可读目录，再入队。 */
    fun upload(entry: FsEntry) = viewModelScope.launch {
        if (entry.isDir) return@launch
        // 0 字节文件（常为下载失败留下的空壳）百度 precreate 会返回 errno=2，直接拦截并说明。
        if (entry.size <= 0L) {
            _state.value = _state.value.copy(message = tx("「{0}」是空文件（0 字节），无法上传", entry.name))
            return@launch
        }
        val ok = withContext(Dispatchers.IO) {
            val src = File(entry.path)
            if (src.canRead()) {
                scheduler.enqueueUpload(Uri.fromFile(src).toString(), entry.name, "/${entry.name}", entry.size)
                true
            } else {
                val svc = shizuku.fileService()
                if (svc == null) return@withContext false
                // 目标放在应用外部私有目录：shell 进程可写，应用进程可读。
                val destDir = File(DownloadPaths.root(context, ""), ".upload_stage") 
                destDir.mkdirs()
                val dest = File(destDir, entry.name)
                if (!svc.copyToAppReadable(entry.path, dest.absolutePath) || !dest.exists()) return@withContext false
                scheduler.enqueueUpload(Uri.fromFile(dest).toString(), entry.name, "/${entry.name}", dest.length())
                true
            }
        }
        _state.value = _state.value.copy(
            message = if (ok) tx("已加入上传队列：{0}", entry.name) else tx("读取失败，请确认 Shizuku 已授权")
        )
    }

    /** 删除：应用可读则直接删，否则交给 Shizuku shell 进程。 */
    fun delete(entry: FsEntry) = viewModelScope.launch {
        if (entry.isDir) return@launch
        val ok = withContext(Dispatchers.IO) {
            val f = File(entry.path)
            if (f.canWrite() && f.delete()) true
            else shizuku.fileService()?.deleteFile(entry.path) ?: false
        }
        _state.value = _state.value.copy(message = if (ok) tx("已删除：{0}", entry.name) else tx("删除失败（无权限）"))
        if (ok) refresh()
    }

    fun consumeMessage() {
        if (_state.value.message != null) _state.value = _state.value.copy(message = null)
    }

    private fun parseEntries(json: String): List<FsEntry> = runCatching {
        val arr = JSONArray(json)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            FsEntry(
                name = o.getString("name"),
                path = o.getString("path"),
                isDir = o.optBoolean("isDir", false),
                size = o.optLong("size", 0L),
                canRead = o.optBoolean("canRead", false),
            )
        }
    }.getOrDefault(emptyList())
}
