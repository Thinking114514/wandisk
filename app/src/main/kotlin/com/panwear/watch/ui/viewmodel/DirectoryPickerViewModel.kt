package com.panwear.watch.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.panwear.watch.data.model.PanItem
import com.panwear.watch.data.remote.BaiduErrorMapper
import com.panwear.watch.data.repository.PanRepository
import com.panwear.watch.util.normalizeDir
import com.panwear.watch.util.parentPath
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DirectoryPickerState(
    val path: String = "/",
    val dirs: List<PanItem> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
)

/**
 * 移动/复制目标目录选择器：只加载文件夹，支持进入子目录与返回上级。
 * 当前所在路径本身就是可选项（"移动到当前目录"）。
 */
@HiltViewModel
class DirectoryPickerViewModel @Inject constructor(
    private val repository: PanRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(DirectoryPickerState())
    val state: StateFlow<DirectoryPickerState> = _state.asStateFlow()

    fun open(startPath: String) {
        load(normalizeDir(startPath))
    }

    private fun load(path: String) = viewModelScope.launch {
        _state.value = _state.value.copy(path = path, isLoading = true, error = null, dirs = emptyList())
        runCatching { repository.list(path, 0, 200, "name") }
            .onSuccess { page ->
                _state.value = _state.value.copy(
                    dirs = page.items.filter { it.isDir },
                    isLoading = false,
                )
            }
            .onFailure {
                _state.value = _state.value.copy(isLoading = false, error = BaiduErrorMapper.toUi(it).message)
            }
    }

    fun enter(item: PanItem) {
        if (item.isDir) load(item.path)
    }

    fun up() {
        val parent = parentPath(_state.value.path) ?: return
        load(parent)
    }

    fun root() = load("/")
}
