package com.panwear.watch.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.MaterialTheme

/**
 * 应用统一按钮：尺寸、点击、涟漪全部沿用 Wear [Button]。
 *
 * 这里保留一层轻量 wrapper，只为给各调用点提供 containerColor/contentColor
 * 动态变色参数（标准 Wear Button 只接受 ButtonColors）。按压回弹由调用点的
 * iosPress 负责，与按钮外观无关。
 *
 * 液态玻璃也在这里统一接管：所有按钮都会变成真玻璃，调用点不必逐个改。
 *  - 中性色（灰/底面色）→ 透明玻璃 + 白色高光；
 *  - 有颜色（青柠/天蓝/珊瑚…）→ 染色玻璃，高光/暗边换成该颜色的明暗变体；
 *  - 关掉「按钮玻璃」开关或设备不支持 AGSL → 原样实心，外观与旧版一致。
 *
 * @param containerColor 主体色，null 时用主题 primary；PanChip 传选中态色以动态变色
 * @param contentColor 内容色，null 时用主题 onPrimary
 */
@Composable
fun JellyButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape? = null,
    containerColor: Color? = null,
    contentColor: Color? = null,
    contentPadding: PaddingValues? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val container = containerColor ?: MaterialTheme.colorScheme.primary
    val onContainer = contentColor ?: MaterialTheme.colorScheme.onPrimary
    val buttonShape = shape ?: ButtonDefaults.shape

    val glassOn = enabled && rememberControlGlassActive()
    val chromatic = glassOn && isChromatic(container)
    val glassMod = if (glassOn) {
        rememberControlGlass(
            shape = buttonShape,
            solid = container,
            tint = if (chromatic) container else null,
        )
    } else {
        Modifier
    }

    Button(
        onClick = onClick,
        modifier = modifier.then(glassMod),
        enabled = enabled,
        shape = buttonShape,
        colors = ButtonDefaults.buttonColors(
            // 玻璃生效时容器必须透明，否则实心底色会把折射盖住。
            containerColor = if (glassOn) Color.Transparent else container,
            contentColor = onContainer,
            disabledContainerColor = container.copy(alpha = 0.35f),
            disabledContentColor = onContainer.copy(alpha = 0.5f),
        ),
        contentPadding = contentPadding ?: ButtonDefaults.ContentPadding,
        content = content,
    )
}
