package com.panwear.watch.tile

import androidx.wear.protolayout.ModifiersBuilders.Clickable
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.modifiers.clickable
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.guava.future
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject

/**
 * 腕盘的系统级 Tile（表盘左滑「添加卡片」列表里的那一张）。
 *
 * 布局构建已抽到 [TileLayoutBuilder]，并有 Robolectric 测试逐层驱动，避免真机上静默降级。
 * 这里只负责注入快照、构造跳转 Action、管理图片资源协商、分级降级与错误日志。
 *
 * v2.4.47 根因：protolayout 1.4.2 的 Image 必须带 ProtoLayoutScope 构造并注册图片资源，
 * 否则 setImageResource 抛异常 → 前两级全崩 → 只剩纯文字兜底。因此每次构建新建 scope，
 * 把 collectResources() 按版本缓存，并在 [onTileResourcesRequest] 返回，配合非空 resourcesVersion。
 *
 * 构建分三级，任何一级抛异常都写 filesDir/tile_error.txt 再退到下一级：
 * 1. [TileLayoutBuilder.buildM3e]       完整 M3E 风格（头像 + 容量 + 最近文件）
 * 2. [TileLayoutBuilder.buildFullCard]  基础 API 完整卡片
 * 3. [TileLayoutBuilder.buildFallback]  极简纯文字，仅作最后兜底，绝不黑屏。
 */
@AndroidEntryPoint
class PanTileService : TileService() {
    @Inject lateinit var snapshot: TileSnapshotStore

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** resourcesVersion -> 该次构建收集到的图片资源。只保留最近若干版本，避免无限增长。 */
    private val resourcesCache = ConcurrentHashMap<String, ResourceBuilders.Resources>()
    private val versionCounter = AtomicLong(0)

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        scope.future { buildTileSafe(requestParams) }

    /** 分级降级：每一级都记录异常，便于在设置页诊断日志里定位真机上的失败原因。 */
    private fun buildTileSafe(requestParams: RequestBuilders.TileRequest): TileBuilders.Tile {
        val snap = snapshot.load()
        val openClick = launchClick("open")
        val protoScope = androidx.wear.protolayout.ProtoLayoutScope()
        val version = "v${versionCounter.incrementAndGet()}"
        val tile = try {
            TileLayoutBuilder.buildM3e(
                this, protoScope, requestParams.deviceConfiguration, snap, openClick, version
            )
        } catch (e: Throwable) {
            logTileError("buildM3e", e)
            try {
                TileLayoutBuilder.buildFullCard(protoScope, snap, openClick, version)
            } catch (e2: Throwable) {
                logTileError("buildFullCard", e2)
                // 兜底无图片，走空版本，无需资源协商。
                return TileLayoutBuilder.buildFallback(snap)
            }
        }
        // 前两级含头像，注册了图片资源且用了非空版本，必须缓存供系统回取。
        runCatching { resourcesCache[version] = protoScope.collectResources() }
        trimResourcesCache()
        return tile
    }

    /** 系统按 tile 的 resourcesVersion 回取图片资源。 */
    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest,
    ): ListenableFuture<ResourceBuilders.Resources> = scope.future {
        val version = requestParams.version
        val cached = resourcesCache[version]
        val builder = ResourceBuilders.Resources.Builder().setVersion(version)
        cached?.idToImageMapping?.forEach { (id, image) ->
            builder.addIdToImageMapping(id, image)
        }
        builder.build()
    }

    private fun trimResourcesCache() {
        if (resourcesCache.size <= 8) return
        val sorted = resourcesCache.keys.mapNotNull { key ->
            key.removePrefix("v").toLongOrNull()?.let { it to key }
        }.sortedBy { it.first }
        sorted.take(resourcesCache.size - 8).forEach { resourcesCache.remove(it.second) }
    }

    private fun logTileError(stage: String, e: Throwable) {
        runCatching {
            java.io.File(filesDir, "tile_error.txt").appendText(
                "[${System.currentTimeMillis()}] $stage\n${e.stackTraceToString()}\n\n"
            )
        }
    }

    /** 生成一个打开 App 对应页面的 Clickable。 */
    private fun launchClick(target: String): Clickable {
        val extra = androidx.wear.protolayout.ActionBuilders.AndroidStringExtra.Builder()
            .setValue(target)
            .build()
        val action = androidx.wear.protolayout.ActionBuilders.LaunchAction.Builder()
            .setAndroidActivity(
                androidx.wear.protolayout.ActionBuilders.AndroidActivity.Builder()
                    .setPackageName(packageName)
                    .setClassName("$packageName.MainActivity")
                    .addKeyToExtraMapping(EXTRA_TILE_TARGET, extra)
                    .build()
            )
            .build()
        return clickable(action = action, id = "open_$target")
    }

    companion object {
        const val EXTRA_TILE_TARGET = "tile_target"
    }
}
