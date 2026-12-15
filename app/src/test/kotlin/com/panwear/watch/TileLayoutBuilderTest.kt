package com.panwear.watch

import androidx.wear.protolayout.DeviceParametersBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ProtoLayoutScope
import com.panwear.watch.data.model.VipLevel
import com.panwear.watch.tile.TileLayoutBuilder
import com.panwear.watch.tile.TileSnapshotStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/**
 * 系统 Tile 布局的防降级测试。
 *
 * 背景：v2.4.46 一级 M3E / 二级基础卡片双双在真机抛异常，静默降级成纯文字兜底
 * （用户截图只有文字，无头像/容量/最近文件）。根因有三：
 *  1. Image.Builder 无参构造 + setImageResource 抛异常（第一凶手）；
 *  2. Arc 嵌 Box 非法；
 *  3. Background 只设 corner 未设 color。
 * 这里逐层构建并调用 toLayoutElementProto() 强制序列化——任何非法节点都会当场抛异常，
 * 从而把「真机上才知道的降级」提前到单元测试阶段拦截。
 */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [30], qualifiers = "w227dp-h227dp-round-watch")
class TileLayoutBuilderTest {

    private fun deviceParams() = DeviceParametersBuilders.DeviceParameters.Builder()
        .setScreenWidthDp(227)
        .setScreenHeightDp(227)
        .setScreenDensity(2f)
        .setFontScale(1f)
        .setDevicePlatform(DeviceParametersBuilders.DEVICE_PLATFORM_WEAR_OS)
        .setScreenShape(DeviceParametersBuilders.SCREEN_SHAPE_ROUND)
        .build()

    private fun openClick() = ModifiersBuilders.Clickable.Builder()
        .setId("test_open")
        .setOnClick(
            ActionBuilders.LaunchAction.Builder()
                .setAndroidActivity(
                    ActionBuilders.AndroidActivity.Builder()
                        .setPackageName("com.panwear.watch")
                        .setClassName("com.panwear.watch.MainActivity")
                        .build()
                )
                .build()
        )
        .build()

    private fun snap() = TileSnapshotStore.Snapshot(
        displayName = "Thinking114514",
        vipLevel = VipLevel.SVIP,
        used = 64L * 1024 * 1024 * 1024,
        total = 6L * 1024 * 1024 * 1024 * 1024,
        avatarBytes = null,
        avatarW = 0,
        avatarH = 0,
        recentNames = listOf("期中报告.pdf", "照片_001.jpg", "backup.zip"),
    )

    /**
     * 强制序列化，非法节点（如 Arc 嵌 Box、Image 无 scope）会在此抛异常。
     * 用反射调用 toLayoutElementProto()，避免测试 classpath 直接引用未暴露的 proto 生成类。
     */
    private fun assertSerializable(name: String, tile: androidx.wear.tiles.TileBuilders.Tile) {
        val entry = tile.tileTimeline?.timelineEntries?.single()
        val root = entry?.layout?.root
        assertNotNull("$name root should not be null", root)
        val proto = root!!.javaClass.getMethod("toLayoutElementProto").invoke(root)
        assertNotNull("$name should serialize to a proto", proto)
    }

    @Test
    fun `level1 M3E builds serializes and registers avatar resource`() {
        val scope = ProtoLayoutScope()
        val tile = TileLayoutBuilder.buildM3e(
            RuntimeEnvironment.getApplication(), scope, deviceParams(), snap(), openClick(), "v1"
        )
        assertSerializable("M3E", tile)
        assertEquals("v1", tile.resourcesVersion)
        // 头像注册进 scope：collectResources 必须含资源，否则真机上头像空白。
        val resources = scope.collectResources()
        assertTrue("M3E should register avatar image resource", resources.idToImageMapping.isNotEmpty())
    }

    @Test
    fun `level2 full card builds serializes and registers avatar resource`() {
        val scope = ProtoLayoutScope()
        val tile = TileLayoutBuilder.buildFullCard(scope, snap(), openClick(), "v2")
        assertSerializable("fullCard", tile)
        assertEquals("v2", tile.resourcesVersion)
        assertTrue(
            "fullCard should register avatar image resource",
            scope.collectResources().idToImageMapping.isNotEmpty()
        )
    }

    @Test
    fun `level3 fallback builds and serializes`() {
        val tile = TileLayoutBuilder.buildFallback(snap())
        assertSerializable("fallback", tile)
    }

    @Test
    fun `level1 works with empty recents and missing account`() {
        val emptySnap = TileSnapshotStore.Snapshot(
            displayName = null,
            vipLevel = VipLevel.UNKNOWN,
            used = -1L,
            total = -1L,
            avatarBytes = null,
            avatarW = 0,
            avatarH = 0,
            recentNames = emptyList(),
        )
        val tile = TileLayoutBuilder.buildM3e(
            RuntimeEnvironment.getApplication(), ProtoLayoutScope(), deviceParams(), emptySnap, openClick(), "v3"
        )
        assertSerializable("M3E-empty", tile)
    }
}
