package com.panwear.watch.tile

import android.content.Context
import androidx.wear.protolayout.ColorBuilders
import androidx.wear.protolayout.DeviceParametersBuilders
import androidx.wear.protolayout.DimensionBuilders
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ModifiersBuilders.Clickable
import androidx.wear.protolayout.ProtoLayoutScope
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material3.MaterialScope
import androidx.wear.protolayout.material3.Typography
import androidx.wear.protolayout.material3.card
import androidx.wear.protolayout.material3.materialScopeWithResources
import androidx.wear.protolayout.material3.primaryLayout
import androidx.wear.protolayout.material3.text
import androidx.wear.protolayout.types.layoutString
import androidx.wear.tiles.TileBuilders
import com.panwear.watch.R
import com.panwear.watch.data.model.VipLevel
import com.panwear.watch.ui.i18n.tx
import com.panwear.watch.util.formatBytes

/**
 * 系统 Tile 的布局构建，独立成对象以便单元测试直接驱动——真机上前两级一旦抛异常就会
 * 静默降级成纯文字兜底，无法定位。测试里逐层调用 [buildM3e]/[buildFullCard]/[buildFallback]
 * 并序列化，任何非法节点都会当场抛异常。
 *
 * v2.4.47 根因修复（用户截图只有纯文字，头像/容量/最近文件全丢）：
 *  1. **Image 必须用带 ProtoLayoutScope 的构造函数**：protolayout 1.4.2 里无参
 *     `Image.Builder().setImageResource(...)` 会抛
 *     "needs to be called with constructor that accepts ProtoLayoutScope"。这是前两级
 *     崩溃的**第一凶手**——头像一构建就抛，整卡降级成纯文字。改用
 *     `Image.Builder(scope)`，并用 `materialScopeWithResources`（普通 materialScope 无 scope）。
 *  2. **图片走资源协商**：setImageResource 会把图片注册进 scope，tile 用非空 resourcesVersion，
 *     TileService.onTileResourcesRequest 从缓存返回 scope.collectResources()。
 *  3. **绝不使用 Arc**：ProtoLayout 规定 Arc 只能作根布局直接子元素，嵌进 Box/Column 会抛
 *     异常——第二隐患。容量改用纯 Box + Background 横向进度条。
 *  4. **所有 Background 必须 setColor**：只设 corner 不设 color 在部分固件会抛异常。
 */
object TileLayoutBuilder {

    /** 一级：完整 M3E 风格（primaryLayout 标题+主内容 + card + 头像 + 容量 + 最近文件，无底部按钮）。 */
    fun buildM3e(
        context: Context,
        scope: ProtoLayoutScope,
        deviceParams: DeviceParametersBuilders.DeviceParameters,
        snap: TileSnapshotStore.Snapshot,
        openClick: Clickable,
        resourcesVersion: String,
    ): TileBuilders.Tile {
        // allowDynamicTheme=false：关闭动态取色，避免真机取色异常导致整卡黑屏。
        val root = materialScopeWithResources(context, scope, deviceParams, false) {
            primaryLayout(
                titleSlot = { text(tx("腕盘").layoutString) },
                mainSlot = { mainContent(scope, snap, openClick) },
            )
        }
        return tileFrom(root, resourcesVersion)
    }

    private fun MaterialScope.mainContent(
        scope: ProtoLayoutScope,
        snap: TileSnapshotStore.Snapshot,
        openClick: Clickable,
    ): LayoutElement = card(onClick = openClick) {
        androidx.wear.protolayout.layout.column(
            androidx.wear.protolayout.layout.row(
                avatarElement(scope, snap),
                androidx.wear.protolayout.layout.column(
                    text(profileName(snap).layoutString, typography = Typography.TITLE_MEDIUM),
                    text(vipTag(snap).layoutString, typography = Typography.BODY_SMALL),
                ),
                verticalAlignment = LayoutElementBuilders.VERTICAL_ALIGN_CENTER,
            ),
            capacityBlock(snap),
            recentsBlock(snap),
        )
    }

    /** 容量：标题 + 文字 + 横向进度条（纯 Box，无 Arc）。 */
    private fun MaterialScope.capacityBlock(snap: TileSnapshotStore.Snapshot): LayoutElement =
        androidx.wear.protolayout.layout.column(
            text(tx("空间使用").layoutString, typography = Typography.LABEL_SMALL),
            text(capacityText(snap).layoutString, typography = Typography.BODY_MEDIUM),
            capacityBar(snap),
        )

    /** 最近打开的文件：小节标题 + 最多 2 条文件名（小字、单行省略）。 */
    private fun MaterialScope.recentsBlock(snap: TileSnapshotStore.Snapshot): LayoutElement {
        val names = snap.recentNames.take(2)
        val items = mutableListOf<LayoutElement>(
            text(tx("最近访问").layoutString, typography = Typography.LABEL_SMALL),
        )
        if (names.isEmpty()) {
            items.add(text(tx("暂无最近文件").layoutString, typography = Typography.BODY_SMALL))
        } else {
            names.forEach { items.add(text(it.layoutString, typography = Typography.BODY_SMALL, maxLines = 1)) }
        }
        return androidx.wear.protolayout.layout.column(*items.toTypedArray())
    }

    // ===== 二级：基础 API 完整卡片（头像 + 容量条 + 最近文件，圆角卡片观感） =====

    fun buildFullCard(
        scope: ProtoLayoutScope,
        snap: TileSnapshotStore.Snapshot,
        openClick: Clickable,
        resourcesVersion: String,
    ): TileBuilders.Tile {
        val info = LayoutElementBuilders.Column.Builder()
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .addContent(avatarElement(scope, snap))
            .addContent(spacer(4f))
            .addContent(textElement(profileName(snap), 16f, 0xFFFFFFFF.toInt()))
            .addContent(textElement(vipTag(snap), 11f, 0xFFB8C0A8.toInt()))
            .addContent(spacer(5f))
            .addContent(textElement(tx("空间使用"), 10f, 0xFFA8A8A0.toInt()))
            .addContent(textElement(capacityText(snap), 13f, 0xFFFFFFFF.toInt()))
            .addContent(spacer(3f))
            .addContent(capacityBar(snap))
            .apply {
                val names = snap.recentNames.take(2)
                addContent(spacer(5f))
                addContent(textElement(tx("最近访问"), 10f, 0xFFA8A8A0.toInt()))
                if (names.isEmpty()) {
                    addContent(textElement(tx("暂无最近文件"), 11f, 0xFFA8A8A0.toInt()))
                } else {
                    names.forEach { addContent(textElement(it, 11f, 0xFFE0E0E0.toInt())) }
                }
            }
            .build()

        val cardBg = ModifiersBuilders.Modifiers.Builder()
            .setBackground(
                ModifiersBuilders.Background.Builder()
                    .setColor(ColorBuilders.argb(0xFF1A1C1F.toInt()))
                    .setCorner(
                        ModifiersBuilders.Corner.Builder()
                            .setRadius(dp(18f)).build()
                    )
                    .build()
            )
            .setPadding(ModifiersBuilders.Padding.Builder().setAll(dp(10f)).build())
            .setClickable(openClick)
            .build()

        val card = LayoutElementBuilders.Box.Builder()
            .setModifiers(cardBg)
            .addContent(info)
            .build()

        val root = LayoutElementBuilders.Box.Builder()
            .setWidth(DimensionBuilders.expand())
            .setHeight(DimensionBuilders.expand())
            .addContent(card)
            .build()

        return tileFrom(root, resourcesVersion)
    }

    // ===== 三级：极简纯文字兜底 =====

    fun buildFallback(snap: TileSnapshotStore.Snapshot?): TileBuilders.Tile {
        val name = snap?.displayName?.takeIf { it.isNotBlank() } ?: tx("百度网盘")
        val capText = if (snap != null && snap.used >= 0 && snap.total > 0) {
            tx("已用 {0} / {1}", formatBytes(snap.used), formatBytes(snap.total))
        } else {
            tx("打开腕盘查看")
        }
        val root = LayoutElementBuilders.Column.Builder()
            .addContent(textElement(name, 18f, 0xFFFFFFFF.toInt()))
            .addContent(textElement(fallbackVipTag(snap), 12f, 0xFFA8A8A0.toInt()))
            .addContent(textElement(tx("空间使用"), 12f, 0xFFA8A8A0.toInt()))
            .addContent(textElement(capText, 14f, 0xFFFFFFFF.toInt()))
            .build()
        return tileFrom(root, "")
    }

    // ===== 公共组件 =====

    private fun tileFrom(root: LayoutElement, resourcesVersion: String): TileBuilders.Tile {
        val layout = LayoutElementBuilders.Layout.Builder().setRoot(root).build()
        val timeline = TimelineBuilders.Timeline.Builder()
            .addTimelineEntry(TimelineBuilders.TimelineEntry.Builder().setLayout(layout).build())
            .build()
        return TileBuilders.Tile.Builder()
            .setResourcesVersion(resourcesVersion)
            .setFreshnessIntervalMillis(60_000L)
            .setTileTimeline(timeline)
            .build()
    }

    private fun capacityText(snap: TileSnapshotStore.Snapshot): String =
        if (snap.used >= 0 && snap.total > 0) {
            tx("已用 {0} / {1}", formatBytes(snap.used), formatBytes(snap.total))
        } else {
            tx("容量 · 打开腕盘查看")
        }

    /**
     * 容量进度条：外层轨道（暗）+ 内层填充（亮），均为固定宽度 Box + Background。
     * 不使用 Arc——Arc 只能作根布局直接子元素，嵌进 Box 会在序列化时抛异常。
     */
    private fun capacityBar(snap: TileSnapshotStore.Snapshot): LayoutElement {
        val ratio = if (snap.total > 0 && snap.used >= 0) {
            (snap.used.toDouble() / snap.total).coerceIn(0.0, 1.0).toFloat()
        } else 0f
        val fullWidth = 96f
        val fillWidth = (ratio * fullWidth).coerceAtLeast(0f)
        fun box(width: Float, color: Int) = LayoutElementBuilders.Box.Builder()
            .setWidth(dp(width))
            .setHeight(dp(8f))
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setBackground(
                        ModifiersBuilders.Background.Builder()
                            .setColor(ColorBuilders.argb(color))
                            .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(4f)).build())
                            .build()
                    )
                    .build()
            )
            .build()
        val builder = LayoutElementBuilders.Box.Builder()
            .setWidth(dp(fullWidth))
            .setHeight(dp(8f))
            .addContent(box(fullWidth, 0x33FFFFFF.toInt()))
        if (fillWidth > 0f) builder.addContent(box(fillWidth, 0xFFD7FF3F.toInt()))
        return builder.build()
    }

    private fun spacer(dp: Float): LayoutElementBuilders.Spacer =
        LayoutElementBuilders.Spacer.Builder()
            .setHeight(DimensionBuilders.dp(dp))
            .build()

    /**
     * 头像：inline ImageResource 内嵌，用带 scope 的 Image.Builder 注册到资源协商。
     * Background 必须 setColor——只设 corner 不设 color 在部分固件会抛异常。
     */
    private fun avatarElement(
        scope: ProtoLayoutScope,
        snap: TileSnapshotStore.Snapshot,
    ): LayoutElementBuilders.Image {
        val resource = snap.avatarBytes
            ?.takeIf { it.isNotEmpty() && snap.avatarW > 0 && snap.avatarH > 0 }
            ?.let { bytes ->
                ResourceBuilders.ImageResource.Builder()
                    .setInlineResource(
                        ResourceBuilders.InlineImageResource.Builder()
                            .setData(bytes)
                            .setWidthPx(snap.avatarW)
                            .setHeightPx(snap.avatarH)
                            .setFormat(ResourceBuilders.IMAGE_FORMAT_RGB_565)
                            .build()
                    )
                    .build()
            }
            ?: ResourceBuilders.ImageResource.Builder()
                .setAndroidResourceByResId(
                    ResourceBuilders.AndroidImageResourceByResId.Builder()
                        .setResourceId(R.drawable.ic_launcher)
                        .build()
                )
                .build()

        return LayoutElementBuilders.Image.Builder(scope)
            .setImageResource(resource)
            .setWidth(dp(34f))
            .setHeight(dp(34f))
            .setContentScaleMode(LayoutElementBuilders.CONTENT_SCALE_MODE_FILL_BOUNDS)
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setBackground(
                        ModifiersBuilders.Background.Builder()
                            .setColor(ColorBuilders.argb(0xFF3A3A3A.toInt()))
                            .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(17f)).build())
                            .build()
                    )
                    .build()
            )
            .build()
    }

    private fun profileName(snap: TileSnapshotStore.Snapshot): String =
        snap.displayName?.takeIf { it.isNotBlank() } ?: tx("百度网盘用户")

    private fun vipTag(snap: TileSnapshotStore.Snapshot): String = when (snap.vipLevel) {
        VipLevel.SVIP -> tx("SVIP 会员")
        VipLevel.VIP -> tx("VIP 会员")
        VipLevel.NORMAL -> tx("普通用户")
        VipLevel.UNKNOWN -> tx("百度网盘")
    }

    private fun fallbackVipTag(snap: TileSnapshotStore.Snapshot?): String = when (snap?.vipLevel) {
        VipLevel.SVIP -> tx("SVIP 会员")
        VipLevel.VIP -> tx("VIP 会员")
        VipLevel.NORMAL -> tx("普通用户")
        else -> tx("百度网盘")
    }

    private fun textElement(value: String, size: Float, color: Int): LayoutElementBuilders.Text =
        LayoutElementBuilders.Text.Builder()
            .setText(value)
            .setFontStyle(
                LayoutElementBuilders.FontStyle.Builder()
                    .setSize(DimensionBuilders.sp(size))
                    .setColor(ColorBuilders.argb(color))
                    .build()
            )
            .build()
}
