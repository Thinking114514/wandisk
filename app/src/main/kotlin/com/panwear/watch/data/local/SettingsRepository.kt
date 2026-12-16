package com.panwear.watch.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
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
    /** 是否已同意《用户服务协议》与《隐私政策》（首次启动强制同意；同意时同时置位 disclaimerAccepted）。 */
    val legalAccepted: Boolean = false,
    val shizukuGuideDone: Boolean = false,
    val accentColor: String = "#D7FF3F",
    // 屏幕形状：auto=自动检测（默认）/ round / square 手动覆盖。
    val screenShapeMode: String = "auto",
    // 首次启动形状选择引导是否已完成（未完成时启动时弹一次选择）。
    val screenShapeOnboarded: Boolean = false,
    // 弹弹拉满：按钮按压与滑块形变的幅度、回弹过冲整体加大（默认关）。
    val bouncyEnabled: Boolean = false,
    // 界面动效：列表错落入场、容量条/数字增长等（默认关，用户选开才生效）。
    val uiMotionEnabled: Boolean = false,
    // 液态玻璃总开关：AGSL 实时折射 + 按钮/滑块/开关玻璃（需 Android 13 / Wear OS 4+），默认开。
    val liquidGlassEnabled: Boolean = true,
    /** 玻璃模糊强度倍数：0 = 只折射不模糊（水晶感），1 = 默认，2.5 = 磨砂。 */
    val glassBlur: Float = 1f,
    /**
     * 液态玻璃性能档位：full = 全部效果（实时折射+模糊）；balanced = 关实时折射、保留模糊；
     * power = 关实时折射与模糊、只留增艳/高光。用于降低性能消耗。默认 full。
     */
    val glassPerfTier: String = "full",
    /** 用户是否已选过性能档位（首次打开液态玻璃时弹菜单选档，选过后不再自动弹）。 */
    val glassPerfTierChosen: Boolean = false,
    // ---- 自定义背景（图片由应用私有目录保存，path 为空表示用默认氛围光） ----
    val bgPath: String = "",
    /** 缩放倍数：1 = 铺满全屏的最小覆盖比例。 */
    val bgScale: Float = 1f,
    /** 水平/垂直位移，单位是屏宽/屏高的比例（-1..1）。 */
    val bgOffsetX: Float = 0f,
    val bgOffsetY: Float = 0f,
    /** 旋转角度（0..360）。 */
    val bgRotation: Float = 0f,
    /** 亮度倍数（0.2..2）。 */
    val bgBrightness: Float = 1f,
    /** 高斯模糊半径（dp，0..40）。 */
    val bgBlur: Float = 0f,
    /** 界面语言 BCP-47 标签（zh-CN / zh-TW / en / ja / ko / es / pt / it / ar）。 */
    val language: String = "zh-CN",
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
        val legalAccepted = booleanPreferencesKey("legal_accepted_v1")
        val shizukuGuideDone = booleanPreferencesKey("shizuku_guide_done")
        val accentColor = stringPreferencesKey("accent_color")
        val screenShapeMode = stringPreferencesKey("screen_shape_mode")
        val screenShapeOnboarded = booleanPreferencesKey("screen_shape_onboarded")
        val bouncyEnabled = booleanPreferencesKey("bouncy_enabled")
        val uiMotionEnabled = booleanPreferencesKey("ui_motion_enabled")
        val liquidGlassEnabled = booleanPreferencesKey("liquid_glass_enabled")
        val glassBlur = floatPreferencesKey("glass_blur")
        val glassPerfTier = stringPreferencesKey("glass_perf_tier")
        val glassPerfTierChosen = booleanPreferencesKey("glass_perf_tier_chosen")
        val bgPath = stringPreferencesKey("bg_path")
        val bgScale = floatPreferencesKey("bg_scale")
        val bgOffsetX = floatPreferencesKey("bg_offset_x")
        val bgOffsetY = floatPreferencesKey("bg_offset_y")
        val bgRotation = floatPreferencesKey("bg_rotation")
        val bgBrightness = floatPreferencesKey("bg_brightness")
        val bgBlur = floatPreferencesKey("bg_blur")
        val language = stringPreferencesKey("language")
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
            legalAccepted = p[Keys.legalAccepted] ?: false,
            shizukuGuideDone = p[Keys.shizukuGuideDone] ?: false,
            accentColor = p[Keys.accentColor] ?: "#D7FF3F",
            screenShapeMode = (p[Keys.screenShapeMode] ?: "auto").let { v ->
                if (v in setOf("auto", "round", "square")) v else "auto"
            },
            screenShapeOnboarded = p[Keys.screenShapeOnboarded] ?: false,
            bouncyEnabled = p[Keys.bouncyEnabled] ?: false,
            uiMotionEnabled = p[Keys.uiMotionEnabled] ?: false,
            liquidGlassEnabled = p[Keys.liquidGlassEnabled] ?: true,
            glassBlur = (p[Keys.glassBlur] ?: 1f).coerceIn(0f, 2.5f),
            glassPerfTier = (p[Keys.glassPerfTier] ?: "full").let { v ->
                if (v in setOf("full", "balanced", "power")) v else "full"
            },
            glassPerfTierChosen = p[Keys.glassPerfTierChosen] ?: false,
            bgPath = p[Keys.bgPath] ?: "",
            bgScale = (p[Keys.bgScale] ?: 1f).coerceIn(0.4f, 4f),
            bgOffsetX = (p[Keys.bgOffsetX] ?: 0f).coerceIn(-1f, 1f),
            bgOffsetY = (p[Keys.bgOffsetY] ?: 0f).coerceIn(-1f, 1f),
            bgRotation = (p[Keys.bgRotation] ?: 0f).let { if (it.isNaN()) 0f else ((it % 360f) + 360f) % 360f },
            bgBrightness = (p[Keys.bgBrightness] ?: 1f).coerceIn(0.2f, 2f),
            bgBlur = (p[Keys.bgBlur] ?: 0f).coerceIn(0f, 40f),
            language = p[Keys.language]?.takeIf { it.isNotBlank() } ?: "zh-CN",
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
    /** 同意《用户服务协议》与《隐私政策》：一并视为已阅免责声明，首次启动只弹这一个合并弹窗。 */
    suspend fun setLegalAccepted() = context.settingsDataStore.edit {
        it[Keys.legalAccepted] = true
        it[Keys.disclaimerAccepted] = true
    }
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
    suspend fun setUiMotionEnabled(value: Boolean) = context.settingsDataStore.edit { it[Keys.uiMotionEnabled] = value }
    suspend fun setLiquidGlassEnabled(value: Boolean) = context.settingsDataStore.edit { it[Keys.liquidGlassEnabled] = value }
    suspend fun setGlassBlur(value: Float) = context.settingsDataStore.edit { it[Keys.glassBlur] = value.coerceIn(0f, 2.5f) }
    suspend fun setGlassPerfTier(value: String) = context.settingsDataStore.edit {
        it[Keys.glassPerfTier] = if (value in setOf("full", "balanced", "power")) value else "full"
        it[Keys.glassPerfTierChosen] = true
    }

    /** 一次性写入背景图路径并把位置/缩放/旋转/亮度/模糊复位到默认值。 */
    suspend fun setBackgroundImage(path: String) = context.settingsDataStore.edit {
        it[Keys.bgPath] = path
        it[Keys.bgScale] = 1f
        it[Keys.bgOffsetX] = 0f
        it[Keys.bgOffsetY] = 0f
        it[Keys.bgRotation] = 0f
        it[Keys.bgBrightness] = 1f
        it[Keys.bgBlur] = 0f
    }

    suspend fun clearBackgroundImage() = context.settingsDataStore.edit {
        it[Keys.bgPath] = ""
        it[Keys.bgScale] = 1f
        it[Keys.bgOffsetX] = 0f
        it[Keys.bgOffsetY] = 0f
        it[Keys.bgRotation] = 0f
        it[Keys.bgBrightness] = 1f
        it[Keys.bgBlur] = 0f
    }

    suspend fun setBgScale(value: Float) = context.settingsDataStore.edit { it[Keys.bgScale] = value.coerceIn(0.4f, 4f) }
    suspend fun setBgOffset(x: Float, y: Float) = context.settingsDataStore.edit {
        it[Keys.bgOffsetX] = x.coerceIn(-1f, 1f)
        it[Keys.bgOffsetY] = y.coerceIn(-1f, 1f)
    }
    suspend fun setBgRotation(value: Float) = context.settingsDataStore.edit {
        it[Keys.bgRotation] = ((value % 360f) + 360f) % 360f
    }
    suspend fun setBgBrightness(value: Float) = context.settingsDataStore.edit { it[Keys.bgBrightness] = value.coerceIn(0.2f, 2f) }
    suspend fun setLanguage(tag: String) = context.settingsDataStore.edit { it[Keys.language] = tag }

    suspend fun setBgBlur(value: Float) = context.settingsDataStore.edit { it[Keys.bgBlur] = value.coerceIn(0f, 40f) }
}
