package com.kyant.backdrop.internal

import android.graphics.BlurMaskFilter
import androidx.compose.ui.graphics.AndroidPaint
import androidx.compose.ui.graphics.Paint
import com.kyant.backdrop.RuntimeShader
import com.kyant.backdrop.asAndroidRuntimeShader

// 上游 Compose 1.9 用 Paint.nativePaint；本项目 1.8 只有 AndroidPaint.asFrameworkPaint()。
internal fun Paint.blur(radius: Float) {
    val native = (this as? AndroidPaint)?.asFrameworkPaint() ?: return
    native.maskFilter =
        if (radius > 0f) BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL)
        else null
}

internal fun Paint.setRuntimeShader(runtimeShader: RuntimeShader?) {
    val native = (this as? AndroidPaint)?.asFrameworkPaint() ?: return
    native.shader = runtimeShader?.asAndroidRuntimeShader()
}
