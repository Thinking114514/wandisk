package com.panwear.watch.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.panwear.watch.data.local.SettingsRepository
import com.panwear.watch.transfer.DownloadPaths
import com.panwear.watch.transfer.TransferScheduler
import com.panwear.watch.util.ApiLog
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

data class LocalFile(
    val name: String,
    val relDir: String,
    val size: Long,
    val isDir: Boolean,
    val lastModified: Long,
)

data class LocalFilesUiState(
    val path: String = "",
    /** 下载目录的绝对路径（如 /storage/emulated/0/Android/data/.../files/Download）。 */
    val rootPath: String = "",
    val files: List<LocalFile> = emptyList(),
    val isLoading: Boolean = false,
)

/** 本地下载文件浏览 + 上传到网盘。目录与下载 Worker 共用 [DownloadPaths]。 */
@HiltViewModel
class LocalFilesViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val scheduler: TransferScheduler,
    private val apiLog: ApiLog,
) : ViewModel() {

    private val _state = MutableStateFlow(LocalFilesUiState())
    val state: StateFlow<LocalFilesUiState> = _state.asStateFlow()

    /** 当前浏览目录（相对下载根目录的子路径，"" 表示根目录）。 */
    private var subDir = ""

    private suspend fun downloadRoot(): File =
        DownloadPaths.root(context, settings.settings.first().downloadDir)

    fun open(path: String = "") = viewModelScope.launch {
        subDir = path
        _state.value = _state.value.copy(isLoading = true, path = if (path.isBlank()) "/" else "/$path")
        val root = downloadRoot()
        val rootPath = root.absolutePath
        val list = withContext(Dispatchers.IO) {
            val dir = File(root, path)
            runCatching {
                (dir.listFiles() ?: emptyArray())
                    .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
                    .map {
                        LocalFile(
                            name = it.name,
                            relDir = path,
                            isDir = it.isDirectory,
                            size = if (it.isDirectory) 0L else it.length(),
                            lastModified = it.lastModified(),
                        )
                    }
            }.getOrDefault(emptyList())
        }
        _state.value = LocalFilesUiState(path = if (path.isBlank()) "/" else "/$path", rootPath = rootPath, files = list, isLoading = false)
    }

    fun enter(file: LocalFile) {
        if (file.isDir) open(if (file.relDir.isBlank()) file.name else "${file.relDir}/${file.name}")
    }

    fun parent() {
        val idx = subDir.lastIndexOf('/')
        open(if (idx < 0) "" else subDir.substring(0, idx))
    }

    /** 取文件绝对路径，供 FileProvider 生成 content Uri 用系统应用打开。 */
    suspend fun absolutePath(file: LocalFile): String {
        val base = File(downloadRoot(), file.relDir)
        return File(base, file.name).absolutePath
    }

    /** 把本地下载文件加入上传队列（上传到网盘根目录）。 */
    fun upload(file: LocalFile) = viewModelScope.launch {
        val path = absolutePath(file)
        val uri = Uri.fromFile(File(path)).toString()
        scheduler.enqueueUpload(uri, file.name, "/${file.name}", file.size)
    }

    /** 删除本地下载文件（仅限下载目录内，防止误删）。返回是否成功。 */
    suspend fun delete(file: LocalFile): Boolean = withContext(Dispatchers.IO) {
        if (file.isDir) return@withContext false
        val ok = runCatching {
            val base = File(downloadRoot(), file.relDir).canonicalFile
            val target = File(base, file.name).canonicalFile
            // 安全校验：目标必须在下载根目录内，且不是目录。
            val rootCanonical = downloadRoot().canonicalFile
            val inRoot = target.path.startsWith(rootCanonical.path + File.separator)
            apiLog.append("deleteLocal", "relDir=${file.relDir} name=${file.name} target=${target.path} root=${rootCanonical.path} exists=${target.exists()} inRoot=$inRoot isDir=${target.isDirectory}")
            if (!inRoot) return@runCatching false
            if (target.isDirectory) return@runCatching false
            target.delete()
        }.getOrDefault(false)
        apiLog.append("deleteLocal", "结果 ok=$ok")
        ok
    }

    /** 从系统文件选择器选中的 Uri 上传（ACTION_OPEN_DOCUMENT）。 */
    fun uploadUri(uri: Uri) = viewModelScope.launch {
        val (name, size) = queryUri(uri)
        // 授予持久读权限，后台 Worker 才能读取该 Uri。
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        scheduler.enqueueUpload(uri.toString(), name, "/$name", size)
    }

    private fun queryUri(uri: Uri): Pair<String, Long> {
        var name = "upload_${System.currentTimeMillis()}"
        var size = 0L
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                if (c.moveToFirst()) {
                    if (nameIdx >= 0) c.getString(nameIdx)?.let { name = it }
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) size = c.getLong(sizeIdx)
                }
            }
        }
        return name to size
    }
}
