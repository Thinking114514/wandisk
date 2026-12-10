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
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = buttonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = onContainer,
            disabledContainerColor = container.copy(alpha = 0.35f),
            disabledContentColor = onContainer.copy(alpha = 0.5f),
        ),
        contentPadding = contentPadding ?: ButtonDefaults.ContentPadding,
        content = content,
    )
}
