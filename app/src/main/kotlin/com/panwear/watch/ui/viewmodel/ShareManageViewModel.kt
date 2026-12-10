package com.panwear.watch.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.panwear.watch.data.model.ShareRecord
import com.panwear.watch.data.repository.PanRepository
import com.panwear.watch.data.remote.BaiduErrorMapper
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ShareManageUiState(
    val items: List<ShareRecord> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class ShareManageViewModel @Inject constructor(
    private val repository: PanRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ShareManageUiState())
    val state: StateFlow<ShareManageUiState> = _state.asStateFlow()

    /** 加载分享列表，并逐条查回提取码（接口不含 pwd，需按 shareId 单独查）。 */
    fun load() = viewModelScope.launch {
        _state.value = _state.value.copy(isLoading = true, error = null)
        runCatching { repository.listShares(1) }
            .onSuccess { records ->
                _state.value = ShareManageUiState(items = records, isLoading = false)
                // 逐条补提取码与真实分享短链（列表接口的 typicalPath 是文件路径，不是链接）
                records.forEach { record ->
                    runCatching { repository.shareSurlInfo(record.shareId) }
                        .onSuccess { (pwd, link) ->
                            if (pwd != null || link != null) {
                                _state.value = _state.value.copy(
                                    items = _state.value.items.map {
                                        if (it.shareId == record.shareId) {
                                            it.copy(pwd = pwd ?: it.pwd, link = link ?: it.link)
                                        } else it
                                    },
                                )
                            }
                        }
                }
            }
            .onFailure {
                _state.value = ShareManageUiState(
                    isLoading = false,
                    error = BaiduErrorMapper.toUi(it).message,
                )
            }
    }

    /** 取消分享：成功后从列表移除。 */
    fun cancel(shareId: Long) = viewModelScope.launch {
        runCatching { repository.cancelShares(listOf(shareId)) }
            .onSuccess {
                _state.value = _state.value.copy(items = _state.value.items.filterNot { it.shareId == shareId })
            }
            .onFailure {
                _state.value = _state.value.copy(error = BaiduErrorMapper.toUi(it).message)
            }
    }

    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }
}
