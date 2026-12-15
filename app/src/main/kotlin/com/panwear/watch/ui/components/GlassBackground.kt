package com.panwear.watch.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import com.panwear.watch.util.BackgroundImageStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max

/**
 * 背景参数快照。
 *
 * 由 MainActivity 从 DataStore 读出后放进 [LocalBgSpec]，
 * 每个页面在自己内部画背景——不再在 AppScaffold 层画。
 *
 * 为什么必须在页面内部画：
 * NavHost 会在自己的内容槽下面铺一层 `colorScheme.background`（本项目是纯黑），
 * 页面内容压在它上面。背景若画成 NavHost 的**兄弟节点**（AppScaffold 内容槽），
 * 就会被那层黑盖住——而玻璃卡片采样的是录好的图层副本，不经过这层遮挡，
 * 于是表现为「背景只在玻璃按钮里，按钮外全黑」。放进页面内部就永远在它之上。
 */
data class BgSpec(
    val path: String = "",
    /** 缩放倍数：1 = 铺满全屏的最小覆盖比例。 */
    val scale: Float = 1f,
    /** 水平/垂直位移，单位是屏宽/屏高的比例（-1..1）。 */
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    /** 旋转角度（0..360）。 */
    val rotation: Float = 0f,
    /** 亮度倍数（0.2..2）。 */
    val brightness: Float = 1f,
    /** 高斯模糊半径（dp）。 */
    val blur: Float = 0f,
)

/** 全局背景参数：所有页面共用一份，换图/调参立即全应用生效。 */
val LocalBgSpec = compositionLocalOf { BgSpec() }

// 全应用只保留一份解码结果。背景现在每页都会画，若每页各自解码，
// 454px 表上翻页会明显顿一下。
private var cachedPath: String? = null
private var cachedBitmap: ImageBitmap? = null

/** 读取背景图（带单条缓存），path 为空返回 null。 */
@Composable
fun rememberBgImage(path: String): ImageBitmap? {
    val initial = if (path.isNotBlank() && path == cachedPath) cachedBitmap else null
    val image by produceState<ImageBitmap?>(initialValue = initial, path) {
        value = when {
            path.isBlank() -> null
            path == cachedPath -> cachedBitmap
            else -> withContext(Dispatchers.IO) {
                BackgroundImageStore.load(path)?.also {
                    cachedPath = path
                    cachedBitmap = it
                }
            }
        }
    }
    return image
}

/**
 * 背景绘制本体：图片按「铺满屏幕的最小比例」做基准，再叠用户缩放。
 *
 * 没设图时退回氛围光——纯黑背景上的玻璃折射出来还是黑，等于看不见。
 */
@Composable
fun PanBackgroundCanvas(
    spec: BgSpec,
    bitmap: ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    val brightnessFilter = remember(spec.brightness) {
        if (abs(spec.brightness - 1f) < 0.01f) {
            null
        } else {
            val matrix = ColorMatrix().apply { setToScale(spec.brightness, spec.brightness, spec.brightness, 1f) }
            ColorFilter.colorMatrix(matrix)
        }
    }
    val blurModifier = if (spec.blur > 0.5f) Modifier.blur(spec.blur.dp) else Modifier

    Canvas(modifier.then(blurModifier)) {
        if (bitmap == null) {
            panAmbientBackground()
            return@Canvas
        }
        drawBackgroundImage(bitmap, spec.scale, spec.offsetX, spec.offsetY, spec.rotation, brightnessFilter)
        // 压一层很淡的黑，保证玻璃卡片和白字在任何亮度的照片上都读得清。
        drawRect(Color.Black.copy(alpha = 0.16f))
    }
}

/** 把图片按 cover 基准铺满、再应用位移/旋转/缩放。单独抽出来供预览复用。 */
internal fun DrawScope.drawBackgroundImage(
    bitmap: ImageBitmap,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    rotation: Float,
    colorFilter: ColorFilter?,
    alpha: Float = 1f,
) {
    val w = size.width
    val h = size.height
    val cover = max(w / bitmap.width, h / bitmap.height)
    val s = cover * scale.coerceAtLeast(0.01f)
    withTransform({
        translate(w / 2f + offsetX * w, h / 2f + offsetY * h)
        rotate(rotation, Offset.Zero)
        scale(s, s, Offset.Zero)
    }) {
        drawImage(
            image = bitmap,
            topLeft = Offset(-bitmap.width / 2f, -bitmap.height / 2f),
            alpha = alpha,
            colorFilter = colorFilter,
        )
    }
}

/**
 * 兼容旧调用（背景编辑页的预览窗用它）。
 *
 * @param scale 1 = 刚好铺满（cover），>1 放大，<1 露出底色
 * @param offsetX/offsetY 相对屏宽/屏高的位移比例
 * @param brightness 亮度倍数（用 ColorMatrix 整体缩放 RGB，比叠加半透明白更接近真实亮度）
 * @param blurRadius 高斯模糊半径（dp）
 */
@Composable
fun PanGlassBackground(
    imagePath: String,
    scale: Float = 1f,
    offsetX: Float = 0f,
    offsetY: Float = 0f,
    rotation: Float = 0f,
    brightness: Float = 1f,
    blurRadius: Float = 0f,
    modifier: Modifier = Modifier,
) {
    PanBackgroundCanvas(
        spec = BgSpec(
            path = imagePath,
            scale = scale,
            offsetX = offsetX,
            offsetY = offsetY,
            rotation = rotation,
            brightness = brightness,
            blur = blurRadius,
        ),
        bitmap = rememberBgImage(imagePath),
        modifier = modifier,
    )
}

/** 主页/设置页顶部用的方形缩略预览。 */
@Composable
fun BgThumb(spec: BgSpec, modifier: Modifier = Modifier) {
    PanBackgroundCanvas(spec = spec, bitmap = rememberBgImage(spec.path), modifier = modifier)
}
