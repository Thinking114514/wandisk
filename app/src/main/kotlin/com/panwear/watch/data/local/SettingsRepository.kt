package com.panwear.watch.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.panwear.watch.data.model.LoginMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore("pan_settings")

data class PanSettings(
    val useMock: Boolean = true,
    val loginMode: LoginMode = LoginMode.DEVICE_CODE,
    val concurrency: Int = 2,
    val chunkSizeMb: Int = 4,
    val maxRetries: Int = 2,
    val retryBaseMs: Long = 800L,
    val sortBy: String = "name",
    val sortOrder: String = "asc",
    val pendingSearch: String? = null,
    val downloadDir: String = "",
    val clearCacheOnExit: Boolean = false,
    val disclaimerAccepted: Boolean = false,
    val accentColor: String = "#D7FF3F",
)

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val fileIndexDao: FileIndexDao,
) {
    private object Keys {
        val useMock = booleanPreferencesKey("use_mock")
        val loginMode = stringPreferencesKey("login_mode")
        val concurrency = intPreferencesKey("concurrency")
        val chunkSizeMb = intPreferencesKey("chunk_size_mb")
        val maxRetries = intPreferencesKey("max_retries")
        val retryBaseMs = stringPreferencesKey("retry_base_ms")
        val sortBy = stringPreferencesKey("sort_by")
        val sortOrder = stringPreferencesKey("sort_order")
        val pendingSearch = stringPreferencesKey("pending_search")
        val downloadDir = stringPreferencesKey("download_dir")
        val clearCacheOnExit = booleanPreferencesKey("clear_cache_on_exit")
        val disclaimerAccepted = booleanPreferencesKey("disclaimer_accepted")
        val accentColor = stringPreferencesKey("accent_color")
    }

    val settings: Flow<PanSettings> = context.settingsDataStore.data.map { p ->
        PanSettings(
            useMock = p[Keys.useMock] ?: true,
            loginMode = runCatching { LoginMode.valueOf(p[Keys.loginMode] ?: "DEVICE_CODE") }.getOrDefault(LoginMode.DEVICE_CODE),
            concurrency = (p[Keys.concurrency] ?: 2).coerceIn(1, 2),
            chunkSizeMb = (p[Keys.chunkSizeMb] ?: 4).coerceIn(1, 16),
            maxRetries = (p[Keys.maxRetries] ?: 2).coerceIn(0, 5),
            retryBaseMs = (p[Keys.retryBaseMs]?.toLongOrNull() ?: 800L).coerceIn(300L, 5000L),
            sortBy = p[Keys.sortBy] ?: "name",
            sortOrder = p[Keys.sortOrder] ?: "asc",
            pendingSearch = p[Keys.pendingSearch],
            downloadDir = p[Keys.downloadDir] ?: "",
            clearCacheOnExit = p[Keys.clearCacheOnExit] ?: false,
            disclaimerAccepted = p[Keys.disclaimerAccepted] ?: false,
            accentColor = p[Keys.accentColor] ?: "#D7FF3F",
        )
    }

    suspend fun setUseMock(value: Boolean) {
        context.settingsDataStore.edit { it[Keys.useMock] = value }
        // 切换数据源（体验模式 ↔ 真实网盘）时清空浏览缓存索引，
        // 避免真实模式下网络抖动回退缓存时，展示出体验模式遗留的演示文件。
        fileIndexDao.clearAll()
    }
    suspend fun setLoginMode(mode: LoginMode) = context.settingsDataStore.edit { it[Keys.loginMode] = mode.name }
    suspend fun setConcurrency(value: Int) = context.settingsDataStore.edit { it[Keys.concurrency] = value.coerceIn(1, 2) }
    suspend fun setChunkSizeMb(value: Int) = context.settingsDataStore.edit { it[Keys.chunkSizeMb] = value.coerceIn(1, 16) }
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
    suspend fun setAccentColor(value: String) = context.settingsDataStore.edit { it[Keys.accentColor] = value }
    suspend fun clearPendingSearch() = context.settingsDataStore.edit { it.remove(Keys.pendingSearch) }
}
