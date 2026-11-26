package com.panwear.watch.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.MotionScheme
import androidx.wear.compose.material3.Shapes
import androidx.wear.compose.material3.Typography

// M3E 强调色：荧光青柠 + 珊瑚 + 天蓝；底色保持 OLED 纯黑。
val Lime = Color(0xFFD7FF3F)
val LimeDim = Color(0xFF9CCB16)
val LimeContainer = Color(0xFF263200)
val Coral = Color(0xFFFF8A65)
val CoralDim = Color(0xFFD85B38)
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

private val PanColors = ColorScheme(
    primary = Lime,
    primaryDim = LimeDim,
    primaryContainer = LimeContainer,
    onPrimary = Color.Black,
    onPrimaryContainer = Lime,
    secondary = Coral,
    secondaryDim = CoralDim,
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
        colorScheme = PanColors,
        typography = PanTypography,
        shapes = PanShapes,
        motionScheme = MotionScheme.expressive(),
        content = content,
    )
}
