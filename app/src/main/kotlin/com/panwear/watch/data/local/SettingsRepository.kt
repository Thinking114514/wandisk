package com.panwear.watch.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore("pan_settings")

data class PanSettings(
    val concurrency: Int = 2,
    // 分片大小：0=自动（百度标准 4MB）；4/8=手动。旧的 1/2/3 会在读取时迁移为 0。
    val chunkSizeMb: Int = 0,
    val maxRetries: Int = 2,
    val retryBaseMs: Long = 800L,
    val sortBy: String = "name",
    val sortOrder: String = "asc",
    val pendingSearch: String? = null,
    val downloadDir: String = "",
    val clearCacheOnExit: Boolean = false,
    val disclaimerAccepted: Boolean = false,
    val shizukuGuideDone: Boolean = false,
    val accentColor: String = "#D7FF3F",
    // 屏幕形状：auto=自动检测（默认）/ round / square 手动覆盖。
    val screenShapeMode: String = "auto",
    // 首次启动形状选择引导是否已完成（未完成时启动时弹一次选择）。
    val screenShapeOnboarded: Boolean = false,
    // 弹弹拉满：按钮按压与滑块形变的幅度、回弹过冲整体加大（默认关）。
    val bouncyEnabled: Boolean = false,
)

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val concurrency = intPreferencesKey("concurrency")
        val chunkSizeMb = intPreferencesKey("chunk_size_mb")
        val maxRetries = intPreferencesKey("max_retries")
        val retryBaseMs = stringPreferencesKey("retry_base_ms")
        val sortBy = stringPreferencesKey("sort_by")
        val sortOrder = stringPreferencesKey("sort_order")
        val pendingSearch = stringPreferencesKey("pending_search")
        val downloadDir = stringPreferencesKey("download_dir")
        val clearCacheOnExit = booleanPreferencesKey("clear_cache_on_exit")
        // 文案改版后换键名：老用户升级后会重新看到一次新版声明（社区分发需要明确告知）。
        val disclaimerAccepted = booleanPreferencesKey("disclaimer_accepted_v2")
        val shizukuGuideDone = booleanPreferencesKey("shizuku_guide_done")
        val accentColor = stringPreferencesKey("accent_color")
        val screenShapeMode = stringPreferencesKey("screen_shape_mode")
        val screenShapeOnboarded = booleanPreferencesKey("screen_shape_onboarded")
        val bouncyEnabled = booleanPreferencesKey("bouncy_enabled")
    }

    val settings: Flow<PanSettings> = context.settingsDataStore.data.map { p ->
        PanSettings(
            concurrency = (p[Keys.concurrency] ?: 2).coerceIn(1, 2),
            // 兼容旧版本：1/2/3M 会报 31299，统一迁移为「自动」(0)；手动值最低 4M。
            chunkSizeMb = (p[Keys.chunkSizeMb] ?: 0).let { v ->
                when {
                    v < 4 -> 0
                    else -> v.coerceIn(4, 16)
                }
            },
            maxRetries = (p[Keys.maxRetries] ?: 2).coerceIn(0, 5),
            retryBaseMs = (p[Keys.retryBaseMs]?.toLongOrNull() ?: 800L).coerceIn(300L, 5000L),
            sortBy = p[Keys.sortBy] ?: "name",
            sortOrder = p[Keys.sortOrder] ?: "asc",
            pendingSearch = p[Keys.pendingSearch],
            downloadDir = p[Keys.downloadDir] ?: "",
            clearCacheOnExit = p[Keys.clearCacheOnExit] ?: false,
            disclaimerAccepted = p[Keys.disclaimerAccepted] ?: false,
            shizukuGuideDone = p[Keys.shizukuGuideDone] ?: false,
            accentColor = p[Keys.accentColor] ?: "#D7FF3F",
            screenShapeMode = (p[Keys.screenShapeMode] ?: "auto").let { v ->
                if (v in setOf("auto", "round", "square")) v else "auto"
            },
            screenShapeOnboarded = p[Keys.screenShapeOnboarded] ?: false,
            bouncyEnabled = p[Keys.bouncyEnabled] ?: false,
        )
    }

    suspend fun setConcurrency(value: Int) = context.settingsDataStore.edit { it[Keys.concurrency] = value.coerceIn(1, 2) }
    suspend fun setChunkSizeMb(value: Int) = context.settingsDataStore.edit { it[Keys.chunkSizeMb] = if (value < 4) 0 else value.coerceIn(4, 16) }
    suspend fun setSort(sortBy: String, sortOrder: String) = context.settingsDataStore.edit {
        it[Keys.sortBy] = sortBy
        it[Keys.sortOrder] = sortOrder
    }
    suspend fun setPendingSearch(query: String?) = context.settingsDataStore.edit {
        if (query == null) it.remove(Keys.pendingSearch) else it[Keys.pendingSearch] = query
    }
    suspend fun setDownloadDir(dir: String) = context.settingsDataStore.edit { it[Keys.downloadDir] = dir }
    suspend fun setClearCacheOnExit(value: Boolean) = context.settingsDataStore.edit { it[Keys.clearCacheOnExit] = value }
    suspend fun setDisclaimerAccepted() = context.settingsDataStore.edit { it[Keys.disclaimerAccepted] = true }
    suspend fun setShizukuGuideDone() = context.settingsDataStore.edit { it[Keys.shizukuGuideDone] = true }
    suspend fun setAccentColor(value: String) = context.settingsDataStore.edit { it[Keys.accentColor] = value }
    suspend fun setScreenShapeMode(value: String) = context.settingsDataStore.edit {
        it[Keys.screenShapeMode] = if (value in setOf("auto", "round", "square")) value else "auto"
        it[Keys.screenShapeOnboarded] = true
    }
    /** 仅标记引导完成，保留当前模式（用于用户直接确认自动检测结果）。 */
    suspend fun markScreenShapeOnboarded() = context.settingsDataStore.edit { it[Keys.screenShapeOnboarded] = true }
    suspend fun clearPendingSearch() = context.settingsDataStore.edit { it.remove(Keys.pendingSearch) }
    suspend fun setBouncyEnabled(value: Boolean) = context.settingsDataStore.edit { it[Keys.bouncyEnabled] = value }
}
