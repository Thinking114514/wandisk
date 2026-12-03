package com.panwear.watch.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import android.content.Context
import android.os.Build
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.MotionScheme
import androidx.wear.compose.material3.Shapes
import androidx.wear.compose.material3.Typography

// M3E 强调色：荧光青柠为默认；支持莫奈取色（Material You）与用户自定义，全局实时生效。
// Lime 声明为可变状态：修改后所有直接引用 Lime 的 Composable（芯片/按钮/标题等）自动重组刷新。
var Lime by mutableStateOf(Color(0xFFD7FF3F))

/** 等比压暗（用于 primaryDim / primaryContainer 等派生色）。 */
private fun Color.scale(f: Float) = Color(red * f, green * f, blue * f, 1f)

/** 依亮度决定强调色上的文字颜色：亮色底配黑字，深色底配白字。 */
private fun Color.onAccent(): Color =
    if (red * 0.2126f + green * 0.7152f + blue * 0.0722f > 0.56f) Color.Black else Color.White

val Coral = Color(0xFFFF8A65)
val CoralContainer = Color(0xFF3A170C)
val Sky = Color(0xFF7DD3FC)
val SkyContainer = Color(0xFF052F40)
val Ink = Color(0xFF050505)
val SurfaceLow = Color(0xFF121212)
val Surface = Color(0xFF1A1A1A)
val SurfaceHigh = Color(0xFF242424)
val TextMain = Color(0xFFF5F5F0)
val TextMuted = Color(0xFFA8A8A0)
val OutlineSoft = Color(0xFF4A4A44)

private fun panColorScheme(): ColorScheme = ColorScheme(
    primary = Lime,
    primaryDim = Lime.scale(0.62f),
    primaryContainer = Lime.scale(0.16f),
    onPrimary = Lime.onAccent(),
    onPrimaryContainer = Lime,
    secondary = Coral,
    secondaryDim = Coral.scale(0.72f),
    secondaryContainer = CoralContainer,
    onSecondary = Color.Black,
    onSecondaryContainer = Color(0xFFFFD9CC),
    tertiary = Sky,
    tertiaryDim = Color(0xFF3DA4CC),
    tertiaryContainer = SkyContainer,
    onTertiary = Color.Black,
    onTertiaryContainer = Color(0xFFC8F1FF),
    surfaceContainerLow = SurfaceLow,
    surfaceContainer = Surface,
    surfaceContainerHigh = SurfaceHigh,
    onSurface = TextMain,
    onSurfaceVariant = TextMuted,
    outline = Color(0xFF8A8A80),
    outlineVariant = OutlineSoft,
    background = Color.Black,
    onBackground = TextMain,
    error = Color(0xFFFF6B6B),
    errorDim = Color(0xFFCF3A3A),
    errorContainer = Color(0xFF3B0A0A),
    onError = Color.Black,
    onErrorContainer = Color(0xFFFFDAD6),
)

private val PanTypography = Typography().copy(
    displaySmall = Typography().displaySmall.copy(fontWeight = FontWeight.Black),
    titleLarge = Typography().titleLarge.copy(fontWeight = FontWeight.Black),
    titleMedium = Typography().titleMedium.copy(fontWeight = FontWeight.Bold),
    labelLarge = Typography().labelLarge.copy(fontWeight = FontWeight.Bold),
    labelMedium = Typography().labelMedium.copy(fontWeight = FontWeight.SemiBold),
    numeralLarge = Typography().numeralLarge.copy(fontWeight = FontWeight.Black),
)

private val PanShapes = Shapes().copy(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

@Composable
fun PanWearTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = panColorScheme(),
        typography = PanTypography,
        shapes = PanShapes,
        motionScheme = MotionScheme.expressive(),
        content = content,
    )
}

/**
 * 应用主题强调色。
 * @param setting "system"（莫奈取色，跟随壁纸动态色）/ "#RRGGBB"（用户自定义）/ 其他值回退默认青柠。
 * 莫奈取色需要 Android 12+（API 31）；取色失败静默回退默认色，不影响启动。
 */
fun applyAccent(setting: String?, context: Context) {
    when {
        setting == "system" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            runCatching {
                // Material You 动态取色：从系统壁纸主题色中取 primary 作为全局强调色。
                Lime = androidx.compose.material3.dynamicDarkColorScheme(context).primary
            }.onFailure { Lime = Color(0xFFD7FF3F) }
        }
        setting != null && setting.startsWith("#") -> {
            runCatching { Lime = Color(android.graphics.Color.parseColor(setting)) }
                .onFailure { Lime = Color(0xFFD7FF3F) }
        }
        else -> Lime = Color(0xFFD7FF3F)
    }
}
