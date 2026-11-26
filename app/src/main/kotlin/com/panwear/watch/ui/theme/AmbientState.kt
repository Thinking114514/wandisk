package com.panwear.watch.ui.theme

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 全局常亮（AOD/Ambient）状态；进入 Ambient 后应只保留关键进度、停止大面积动画。 */
object AmbientState {
    private val _ambient = MutableStateFlow(false)
    val ambient: StateFlow<Boolean> = _ambient.asStateFlow()
    fun set(value: Boolean) { _ambient.value = value }
}
