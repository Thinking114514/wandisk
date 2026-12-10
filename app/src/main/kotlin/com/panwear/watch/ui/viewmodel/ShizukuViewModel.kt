package com.panwear.watch.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.panwear.watch.data.local.SettingsRepository
import com.panwear.watch.shizuku.ShizukuManager
import com.panwear.watch.shizuku.ShizukuState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ShizukuViewModel @Inject constructor(
    private val manager: ShizukuManager,
    private val settings: SettingsRepository,
) : ViewModel() {
    val state: StateFlow<ShizukuState> = manager.state
    /** 首次引导标记：null=加载中，true=已引导过，false=需要弹引导 */
    val guideDone: StateFlow<Boolean?> = settings.settings
        .map { it.shizukuGuideDone as Boolean? }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    fun request() = manager.requestPermission()
    fun refresh() = manager.refresh()
    /** 框架层 API_V23 运行时权限是否已授予（未授予时应先走系统权限弹窗） */
    fun frameworkGranted() = manager.frameworkGranted()
    fun onFrameworkGrantResult(granted: Boolean) = manager.onFrameworkGrantResult(granted)
    fun markGuideDone() = viewModelScope.launch { settings.setShizukuGuideDone() }
    suspend fun fileService() = manager.fileService()
}
