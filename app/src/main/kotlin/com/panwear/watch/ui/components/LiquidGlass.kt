package com.panwear.watch.ui.components

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.runtimeShaderEffect
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.isRuntimeShaderSupported
import com.panwear.watch.ui.theme.Coral
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.LocalIsWatch
import com.panwear.watch.ui.theme.Sky
import com.panwear.watch.ui.theme.SurfaceHigh
import kotlin.math.PI

/**
 * 液态玻璃（Kyant0/AndroidLiquidGlass · Backdrop 2.0.2，源码内联）。
 *
 * 真实实现是 AGSL RuntimeShader 逐像素采样背景做折射（lens）+ RenderEffect 模糊，
 * 也就是 iOS 26 那种「玻璃把背后画面掰弯」的效果，不是渐变糊出来的假玻璃。
 *
 * 硬性前提：AGSL 需要 Android 13（API 33 / Wear OS 4）以上。
 * 低版本上 shader 会静默失效，玻璃退化成「原样透出背景」，文字将不可读，
 * 所以在低版本直接不启用（调用方拿到的是原来的实心底）。
 */
val LocalLiquidGlass = staticCompositionLocalOf { false }

/** 按钮/滑块/开关等控件是否也套玻璃（总开关下的二级开关，设置里可选开）。 */
val LocalButtonGlass = staticCompositionLocalOf { true }

/** 当前页面可采样的背景图层；为 null 表示这个页面没有玻璃背景。 */
val LocalLiquidBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

/**
 * 当前页面背景图层的全局镜像。
 *
 * RoundToastHost 挂在 MainActivity 根层，不在任何 PanGlassScaffold 的 LocalLiquidBackdrop
 * 作用域内，拿不到页面 backdrop。这里让每个页面把自己创建的 backdrop 同步到这个全局状态，
 * 根层浮层（toast）即可借它采样背景做真玻璃。页面销毁时若仍指向自己则清空。
 */
val CurrentPageBackdrop = mutableStateOf<LayerBackdrop?>(null)

/**
 * 纯背景层（只录氛围背景，不含页面内容）的全局镜像。
 *
 * 顶部时间的 slot 由最外层 AppScaffold 绘制，位于 NavHost / PanGlassScaffold 之外，
 * 取不到页面的 LocalLiquidBackdrop（恒为 null），导致时间玻璃永远走原生分支。
 * 这里让每个页面把纯背景层同步出来供顶层时间采样。时间在录层范围之外，采样不会自采样。
 */
val CurrentPagePureBackdrop = mutableStateOf<LayerBackdrop?>(null)

/** 设备是否支持 AGSL 实时折射。 */
val liquidGlassSupported: Boolean
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

/**
 * 玻璃模糊强度倍数：0 = 只折射不模糊（水晶感），1 = 默认，2.5 = 磨砂。
 *
 * 这里用 Snapshot 状态而不是 CompositionLocal，原因在设置页的滑块：
 * 拖动时每一帧都要立刻看到模糊变化，但每一帧写 DataStore 会造成主线程磁盘 IO 卡顿。
 * 所以拖动期间只改这个内存值（玻璃直接读它），松手时才落库；
 * 冷启动时由 MainActivity 把存下来的值同步进来。
 */
val glassBlurScale = mutableFloatStateOf(1f)

/**
 * 液态玻璃性能档位（降低性能消耗，用户在开关打开时选、记忆到 DataStore）：
 *  - "full"     完整：实时折射(lens) + 模糊(blur) 全开，最耗性能；
 *  - "balanced" 均衡：关掉最耗性能的 AGSL 实时折射，保留模糊，仍有玻璃质感；
 *  - "power"    省电：折射与模糊都关，只留增艳 + 边缘高光，最省。
 *
 * 用 Snapshot 状态（同 glassBlurScale）：MainActivity 冷启动同步一次；设置页改档即时生效。
 * 玻璃效果在组合期读它，改档会自动重组重绘。
 */
val glassPerfTier = mutableStateOf("full")

/** 是否启用实时折射（AGSL lens / arcLens）——最耗性能的一项，均衡/省电档关闭。 */
fun glassRefractionEnabled(): Boolean = glassPerfTier.value != "balanced" && glassPerfTier.value != "power"

/** 是否启用模糊（blur）——省电档关闭。 */
fun glassBlurEnabled(): Boolean = glassPerfTier.value != "power"

/**
 * 折射强度系数：跟随「玻璃模糊」滑条反向联动，让滑条统一控制通透度。
 * 滑条 0（水晶）→ 1.15 倍折射（边缘掰弯最明显）；滑条 2.5（磨砂）→ 0.50 倍。
 * 所有玻璃 effect（卡片、toast、滚动条）共用此系数，观感一致。
 */
fun glassLensScale(): Float = (1.15f - 0.26f * glassBlurScale.floatValue).coerceIn(0.45f, 1.15f)

/**
 * 液态玻璃开关的「显现程度」：0 = 完全实心（旧外观），1 = 完全玻璃。
 *
 * 开关是布尔量，直接切换会在「实心底」与「drawBackdrop 玻璃」两条路径间瞬间跳变，很生硬。
 * MainActivity 用一段 spring 动画把开关值平滑驱动到 0/1，再经本 CompositionLocal 下发；
 * 各玻璃组件按本值连续缩放效果强度、并把实心底按 (1-amount) 淡出，实现实心↔玻璃交叉淡化。
 *
 * ⚠️ 必须是 CompositionLocal，不能改成「MainActivity 里 SideEffect 写一个全局
 * mutableFloatStateOf」：v2.4.36 那样写过，结果 `SideEffect { glassAmount.floatValue = anim }`
 * 里的读取发生在 apply 阶段、不算组合期依赖 → 动画推进时那个作用域不会重组、SideEffect 不再重跑
 * → 全局值卡在动画第一帧（≈0）→ 开关显示「开」但界面永远是实心、显示「关」反而是玻璃
 * （用户反馈「开的时候是关、关的时候是开，判定反了」，v2.4.36~v2.4.38 三版都栽在这）。
 * 用 CompositionLocal 后，`animateFloatAsState` 的值在组合期被读取，每帧正常重组并只失效读者。
 */
val LocalGlassAmount = compositionLocalOf { 1f }

/**
 * 页面级玻璃容器：先画氛围光背景并录成 backdrop 图层，再把 backdrop 下发给内容。
 *
 * 顺序很关键——`layerBackdrop` 必须只挂在**背景**上，玻璃元素是它的兄弟节点。
 * 如果挂在包住玻璃的父节点上，玻璃会采样到自己，画面会糊成一团。
 */
/**
 * 内容视口：手表上就是原样全屏（零变化）；手机等非手表设备上把页面内容限制在
 * 360dp 宽、顶部居中，避免手表布局在 400dp+ 的宽屏手机上被横向拉得很散。
 * 背景图仍由外层 fillMaxSize 铺满整屏，两侧自然露出背景。
 */
@Composable
private fun WatchViewport(content: @Composable () -> Unit) {
    if (LocalIsWatch.current) {
        content()
        return
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = 360.dp).fillMaxHeight().fillMaxWidth()) { content() }
    }
}

@Composable
fun PanGlassScaffold(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    // 嵌套的脚手架（页面里再套一层）只铺内容，避免背景被重复画好几遍。
    if (LocalLiquidBackdrop.current != null) {
        Box(modifier.fillMaxSize()) { WatchViewport { content() } }
        return
    }
    val spec = LocalBgSpec.current
    val bitmap = rememberBgImage(spec.path)
    // 关闭动画期间 glassAmount 从 1 平滑降到 0，这期间必须保留采样层，
    // 否则玻璃还没淡完图层就被销毁、画面会闪断。完全淡到 0 后才走纯实心分支。
    val amountNow = LocalGlassAmount.current
    val enabled = liquidGlassSupported &&
        (LocalLiquidGlass.current || amountNow > 0f)
    if (!enabled) {
        SideEffect {
            CurrentPageBackdrop.value = null
            CurrentPagePureBackdrop.value = null
        }
        Box(modifier.fillMaxSize()) {
            PanBackgroundCanvas(spec, bitmap, Modifier.fillMaxSize())
            WatchViewport { content() }
        }
        return
    }
    val backdrop = rememberLayerBackdrop()
    // 整页层：录「背景 + 页面内容」的最终画面，专供根层 toast 采样折射。
    // 与 backdrop（只录背景、给页面玻璃卡片）必须分开——若让页面玻璃卡片采样整页层，
    // 它们会采样到自己，整屏糊成一团。toast 挂在 MainActivity 根层、不在本页 content 里，
    // 所以采样整页层不会自采样，能折射到列表文字、卡片等真实内容。
    val toastBackdrop = rememberLayerBackdrop()
    // 同步给根层的 RoundToastHost：toast 不在本页的 LocalLiquidBackdrop 作用域内，
    // 靠这个全局镜像拿到整页层做真玻璃采样。关闭玻璃时清空。
    SideEffect {
        CurrentPageBackdrop.value = toastBackdrop
        CurrentPagePureBackdrop.value = backdrop
    }
    DisposableEffect(toastBackdrop, backdrop) {
        onDispose {
            if (CurrentPageBackdrop.value === toastBackdrop) CurrentPageBackdrop.value = null
            if (CurrentPagePureBackdrop.value === backdrop) CurrentPagePureBackdrop.value = null
        }
    }
    // layerBackdrop(toastBackdrop) 挂在最外层：先把「背景+内容」正常画上屏，
    // 再把同一份内容录进 toastBackdrop。两份重合不影响观感，代价是内容每帧多画一遍。
    Box(modifier.fillMaxSize().layerBackdrop(toastBackdrop)) {
        // ① 屏幕上真正看得见的那一份：普通绘制，不录层。
        PanBackgroundCanvas(spec, bitmap, Modifier.fillMaxSize())
        // ② 供页面玻璃卡片采样的一份：录进 backdrop 图层。
        //    它自己也会把同样的内容画到屏幕上（与①完全重合，看不出差别）。
        PanBackgroundCanvas(spec, bitmap, Modifier.fillMaxSize().layerBackdrop(backdrop))
        CompositionLocalProvider(LocalLiquidBackdrop provides backdrop) {
            WatchViewport { content() }
        }
    }
}

/**
 * 氛围光背景（没有设置自定义图片时的默认背景）。
 *
 * 这不是装饰——纯黑背景上的玻璃折射出来还是黑，等于看不见；而且整屏纯黑时，
 * 玻璃卡片看起来像几块发光的色块浮在虚空里（用户的原话：「只有按钮有背景」）。
 * 所以这里铺一层覆盖全屏的彩色渐变：几个大光斑互相交叠，任何位置都不是纯黑，
 * 玻璃才有东西可以折射。整体仍压得比较暗（峰值约 0.30），不影响文字可读性。
 */
@Composable
fun PanAmbientBackground(modifier: Modifier = Modifier) {
    Canvas(modifier) { panAmbientBackground() }
}

/** 氛围光的实际绘制：默认背景与「自定义背景图为空」时共用。 */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.panAmbientBackground() {
    drawRect(Color(0xFF07070A))
    val w = size.width
    val h = size.height
    val r = size.minDimension

    // 左上青柠（主光）、右侧天蓝（补光）、左下珊瑚（暖补）、右下青柠（收边）。
    // 半径都大于屏宽，保证光斑互相咬合，屏幕四角也不会掉成纯黑。
    drawGlassGlow(Lime, w * 0.10f, h * 0.02f, r * 1.25f, 0.30f)
    drawGlassGlow(Sky, w * 1.06f, h * 0.58f, r * 1.10f, 0.24f)
    drawGlassGlow(Coral, w * 0.22f, h * 1.06f, r * 0.95f, 0.18f)
    drawGlassGlow(Lime, w * 0.92f, h * 1.04f, r * 0.72f, 0.13f)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGlassGlow(
    color: Color,
    cx: Float,
    cy: Float,
    radius: Float,
    alpha: Float,
) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = alpha), Color.Transparent),
            center = Offset(cx, cy),
            radius = radius,
        ),
        radius = radius,
        center = Offset(cx, cy),
    )
}

/** 当前上下文里玻璃是否正在显现（开关动画进度 > 0 + 设备支持 + 页面有背景层）。 */
@Composable
fun rememberGlassActive(): Boolean {
    val backdrop = LocalLiquidBackdrop.current
    return LocalGlassAmount.current > 0f && backdrop != null && liquidGlassSupported
}

/**
 * 控件级玻璃是否正在显现。
 *
 * 用 [LocalGlassAmount] 而非开关布尔，让控件玻璃跟随总开关的淡入淡出；
 * [LocalButtonGlass] 在 MainActivity 中已与总开关合并为同一值，这里不再单独判断。
 */
@Composable
fun rememberControlGlassActive(): Boolean {
    val backdrop = LocalLiquidBackdrop.current
    return LocalGlassAmount.current > 0f && backdrop != null && liquidGlassSupported
}

/**
 * 判断一个容器色是否算「有颜色」。
 *
 * 用来决定玻璃高光用什么色：灰/黑/白这类中性色走默认白色高光，
 * 强调色（青柠/天蓝/珊瑚…）则把高光染成它自己的颜色，避免彩色按钮上挂一道白边。
 */
fun isChromatic(color: Color): Boolean {
    if (color.alpha < 0.3f) return false
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(color.toArgb(), hsv)
    return hsv[1] >= 0.18f
}

/**
 * 一块玻璃表面。
 *
 * 玻璃生效时返回 `drawBackdrop`（折射 + 模糊 + 增艳 + 边缘高光）；
 * 不生效时退化成原来的实心底色，调用方无需分支。
 *
 * @param lensHeight 折射带高度，越大边缘弯曲越明显
 * @param lensAmount 折射位移强度
 * @param tint 染色玻璃：给彩色按钮用，底色、高光、暗边全部取这个颜色的明暗变体
 * @param tintAlpha 染色的不透明度。0.62 适合按钮（要保证文字可读）；
 *        滑块那种「变成玻璃」的凸起可以压到 0.25 左右，透出背后的画面才像玻璃。
 */
@Composable
fun rememberGlassSurface(
    shape: Shape,
    solid: Color = SurfaceHigh,
    lensHeight: Dp = 16.dp,
    lensAmount: Dp = 34.dp,
    blurRadius: Dp = 6.dp,
    surfaceTint: Color = Color.White.copy(alpha = 0.06f),
    tint: Color? = null,
    tintAlpha: Float = 0.62f,
    backdropOverride: Backdrop? = null,
): Modifier {
    // 默认是页面级背景图层；控件（开关/分段滑块）可传入自己的局部图层，
    // 这样玻璃就能折射到录进该图层的文字，而不只是背景。
    val backdrop = backdropOverride ?: LocalLiquidBackdrop.current
    val amount = LocalGlassAmount.current.coerceIn(0f, 1f)
    // 关闭开关且已完全淡出（amount=0）时才退回纯实心；淡出动画期间仍走玻璃路径，
    // 用 amount 把玻璃效果连续地收掉，避免「实心底/drawBackdrop」两路径瞬间跳变。
    if (backdrop == null || !liquidGlassSupported || amount <= 0f) {
        return Modifier.background(tint ?: solid, shape)
    }
    // 全局模糊强度（设置里可调）。读 Snapshot 状态，拖动滑块时这里会重组。
    // 滑条统一控制「通透度」：模糊随滑条增大（越磨砂），折射随滑条减小（越通透折射越强）。
    val blurScale = glassBlurScale.floatValue
    val lensScale = glassLensScale()
    // 性能档位：读 Snapshot 状态，改档即时生效。均衡档关折射、省电档连模糊一起关。
    val refractionOn = glassRefractionEnabled()
    val blurOn = glassBlurEnabled()
    return Modifier
        // 染色层是整块矩形渐变，必须裁到形状里，否则胶囊的四个角会露出彩色直角。
        .then(if (tint != null) Modifier.clip(shape) else Modifier)
        .drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                // 增艳无需调强度：onDrawSurface 的实心底按 (1-amount) 盖在采样层之上，
                // amount=0 时实心底完全不透明，vibrancy 自然被遮住，不会残留色偏。
                vibrancy()
                // 强度乘 amount：blur/lens 在参数<=0 时库内部会安全跳过，不会出错。
                // 性能档位：均衡档跳过最耗性能的 AGSL lens，省电档连 blur 也跳过。
                if (blurOn) blur(blurRadius.toPx() * blurScale * amount)
                if (refractionOn) lens(lensHeight.toPx(), lensAmount.toPx() * lensScale * amount)
            },
            // 白色描边随进度淡入淡出（高光自身有 alpha 通道）。
            highlight = if (tint == null && amount > 0f) ({ Highlight.Default.copy(alpha = amount) }) else null,
            // 关掉库自带的 24dp 黑色投影。列表页一屏叠着好几张玻璃卡，
            // 每张卡的四边各投一圈 24dp 黑，卡片之间的缝会被两三层黑糊成一条纯黑横带，
            // 看着就是「列表项之间夹着黑条」。深色背景 + 氛围光本来也不需要投影，
            // 层次由高光和折射负责。
            shadow = null,
            onDrawSurface = {
                if (tint == null) {
                    // 实心底随玻璃淡出而显现：amount=1 时完全透明（纯玻璃），
                    // amount=0 时完全不透明（旧版实心底），中间平滑交叉淡化。
                    drawRect(solid.copy(alpha = 1f - amount))
                    // 玻璃表面层整体乘 amount，玻璃淡出时这些高光也一起收掉。
                    drawRect(surfaceTint.copy(alpha = surfaceTint.alpha * amount))
                    // 玻璃「厚度」：顶面收一道窄高光、底边压一道极淡的内暗边。
                    // 只平铺 6% 白的话，遇到壁纸本身就是浅色（亮区背后）时，
                    // 卡片的亮度和背景几乎相等，边界整块消失，看着像糊在壁纸上。
                    // 这两道渐变不改整体明暗（顶亮底暗互相抵消），只是把边缘重新定义出来，
                    // 也不会像描边那样在圆角处勾出一圈白线。
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = 0.10f * amount),
                            0.16f to Color.White.copy(alpha = 0.02f * amount),
                            0.34f to Color.Transparent,
                        )
                    )
                    drawRect(
                        Brush.verticalGradient(
                            0.78f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.14f * amount),
                        )
                    )
                } else {
                    val lit = lerp(tint, Color.White, 0.55f)
                    val deep = lerp(tint, Color.Black, 0.42f)
                    // 高光/暗边跟着染色浓度一起缩放，否则淡染时这道渐变仍会把玻璃压成实心。
                    val g = (tintAlpha / 0.62f).coerceIn(0f, 1.4f) * amount
                    drawRect(tint.copy(alpha = tintAlpha * amount))
                    // 染色玻璃关掉时退回同色实心底（与 !active 分支外观一致）。
                    drawRect(tint.copy(alpha = 1f - amount))
                    drawRect(
                        Brush.verticalGradient(
                            0f to lit.copy(alpha = 0.55f * g),
                            0.40f to lit.copy(alpha = 0.10f * g),
                            0.74f to Color.Transparent,
                            1f to deep.copy(alpha = 0.30f * g),
                        )
                    )
                }
            },
        )
}

/** 小控件（胶囊按钮）用的轻量玻璃：折射带更窄，避免 32dp 高度被扭曲吃掉。 */
@Composable
fun rememberGlassCapsule(shape: Shape, solid: Color = SurfaceHigh, tint: Color? = null): Modifier =
    rememberGlassSurface(
        shape = shape,
        solid = solid,
        lensHeight = 10.dp,
        lensAmount = 22.dp,
        blurRadius = 4.dp,
        surfaceTint = Color.White.copy(alpha = 0.08f),
        tint = tint,
    )

/**
 * 控件统一入口：按钮、分段开关、滑块的轨道与滑块都走这里。
 *
 * 关掉「按钮玻璃」时自动退回原来的实心底色（`solid` / `tint`），
 * 调用方不用自己写 if，也不会有半玻璃半实心的拼接感。
 */
@Composable
fun rememberControlGlass(
    shape: Shape,
    solid: Color = SurfaceHigh,
    tint: Color? = null,
): Modifier {
    // 不再用布尔早退：淡出动画期间也要走玻璃路径，由 rememberGlassSurface 按 amount 收尾。
    // 完全没有 backdrop / 设备不支持时，rememberGlassSurface 内部会自然退回实心底。
    return rememberGlassCapsule(shape = shape, solid = solid, tint = tint)
}

/**
 * 弧带（圆头描边弧）专用折射 AGSL shader。
 *
 * 库的 lens() 只对圆角矩形算 SDF，弧带用会抛异常，所以这里单独写一个环扇区 SDF：
 * 点到弧中线（半径 radius 的圆）上「角度被夹在 [startAngle, endAngle] 的最近点」的距离，
 * 再减半带宽 halfBand 得到有符号距离，梯度方向即折射位移方向——与库 lens 完全同源，
 * 只是把 RoundedRect 的 SDF 换成圆环扇区的 SDF。这样圆屏 toast 也能像玻璃卡片一样
 * 把背后画面沿着弧带边缘「掰弯」，而不再只有 blur + vibrancy（那两者不产生折射位移）。
 */
private const val ArcBandRefractionShaderString = """
uniform shader content;

uniform float2 center;
uniform float radius;
uniform float halfBand;
uniform float startAngle;
uniform float endAngle;
uniform float refractionHeight;
uniform float refractionAmount;

float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}

// 圆头弧带的近似 SDF + 梯度：
// 先把点相对圆心的角度夹到弧的 [startAngle, endAngle]，得到弧上最近点，
// 再算点到该最近点的距离。这不是数学上严格的 SDF（弧内侧会略有偏差），
// 但作为折射位移的近似足够，且梯度天然指向弧的法线方向，观感与圆角矩形 lens 一致。
float2 arcClosest(float2 p) {
    float2 v = p - center;
    float a = atan(v.y, v.x);
    float c = clamp(a, startAngle, endAngle);
    return center + radius * float2(cos(c), sin(c));
}

half4 main(float2 coord) {
    float2 closest = arcClosest(coord);
    float2 dv = coord - closest;
    float dist = length(dv);
    float sd = dist - halfBand;  // 带内为负
    if (-sd >= refractionHeight) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);

    float d = circleMap(1.0 - (-sd) / refractionHeight) * refractionAmount;
    float2 grad = dist > 0.0001 ? dv / dist : float2(0.0, 0.0);
    float2 refractedCoord = coord + d * grad;
    return content.eval(refractedCoord);
}
"""

/**
 * 给弧带形状加真折射——与库 lens() 同源，只是把 SDF 换成圆环扇区。
 * 用于在圆屏弧形 toast 上复刻玻璃卡片的「掰弯背景」效果。
 */
fun BackdropEffectScope.arcLens(
    centerX: Float,
    centerY: Float,
    radius: Float,
    halfBand: Float,
    startAngleRad: Float,
    endAngleRad: Float,
    refractionHeight: Float,
    refractionAmount: Float,
) {
    if (!isRuntimeShaderSupported()) return
    if (refractionHeight <= 0f || refractionAmount <= 0f) return

    if (padding > 0f) {
        padding = (padding - refractionHeight).coerceAtLeast(0f)
    }

    runtimeShaderEffect(
        key = "ArcBandRefraction",
        shaderString = ArcBandRefractionShaderString,
        uniformShaderName = "content",
    ) {
        setFloatUniform("center", centerX, centerY)
        setFloatUniform("radius", radius)
        setFloatUniform("halfBand", halfBand)
        setFloatUniform("startAngle", startAngleRad)
        setFloatUniform("endAngle", endAngleRad)
        setFloatUniform("refractionHeight", refractionHeight)
        setFloatUniform("refractionAmount", -refractionAmount)
    }
}
