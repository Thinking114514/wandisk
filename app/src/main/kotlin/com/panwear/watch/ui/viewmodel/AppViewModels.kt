package com.panwear.watch.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.panwear.watch.data.local.HomeLayoutRepository
import com.panwear.watch.data.local.SettingsRepository
import com.panwear.watch.data.local.TokenStore
import com.panwear.watch.data.model.AccountInfo
import com.panwear.watch.data.model.AuthSession
import com.panwear.watch.data.model.HomeTile
import com.panwear.watch.data.model.HomeTileShape
import com.panwear.watch.data.model.HomeTileSize
import com.panwear.watch.data.model.HomeTileSpan
import com.panwear.watch.data.model.PanCategory
import com.panwear.watch.data.model.QuotaInfo
import com.panwear.watch.data.model.UiError
import com.panwear.watch.data.repository.PanRepository
import com.panwear.watch.tile.TileSnapshotStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.panwear.watch.ui.i18n.tx

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val repository: PanRepository,
    private val tokenStore: TokenStore,
    private val settings: SettingsRepository,
) : ViewModel() {
    val session: StateFlow<AuthSession> = tokenStore.session
    // 免责声明：null = 尚未从 DataStore 加载完成（不显示弹窗，避免占位值闪窗）；false = 需要展示；true = 已同意。
    val disclaimerAccepted: StateFlow<Boolean?> = settings.settings
        .map { it.disclaimerAccepted as Boolean? }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)
    // 首次启动法律协议同意状态：null = 尚未从 DataStore 加载完成，不弹窗避免闪烁。
    val legalAccepted: StateFlow<Boolean?> = settings.settings
        .map { it.legalAccepted as Boolean? }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()
    /** 登录成功事件：由「本次登录动作」驱动页面返回，不依赖 session 状态推断
     * （否则已登录用户点「重新登录」进来会因 session 已是登录态而被立刻弹回）。 */
    private val _loginSuccess = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val loginSuccess = _loginSuccess.asSharedFlow()

    fun acceptDisclaimer() = viewModelScope.launch { settings.setDisclaimerAccepted() }

    /** 同意《用户服务协议》与《隐私政策》（同时视为同意原有免责声明）。 */
    fun acceptLegal() = viewModelScope.launch { settings.setLegalAccepted() }

    fun loginWithCookies(bduss: String, stoken: String?) = viewModelScope.launch {
        runCatching { repository.loginWithCookies(bduss, stoken) }
            .onSuccess { _loginSuccess.emit(Unit) }
            .onFailure { _messages.emit(tx("登录失败：{0}", it.message ?: "")) }
    }

    fun logout() = viewModelScope.launch {
        repository.logout()
    }
}

data class HomeUiState(
    val isLoading: Boolean = true,
    val quota: QuotaInfo? = null,
    val account: AccountInfo? = null,
    val error: UiError? = null,
    val isLoggedIn: Boolean = false,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: PanRepository,
    private val tokenStore: TokenStore,
    private val homeLayout: HomeLayoutRepository,
    private val tileSnapshot: TileSnapshotStore,
) : ViewModel() {
    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    // 主页自定义布局：开关 + 卡片列表。主页据此决定用固定默认布局还是用户自定义布局。
    val layout: StateFlow<HomeLayoutRepository.Layout> = homeLayout.layout
        .stateIn(viewModelScope, SharingStarted.Eagerly, HomeLayoutRepository.Layout())

    init {
        viewModelScope.launch {
            // 仅在「登录态发生翻转」时刷新：冷启动首次发射交给下面的延迟首刷，
            // 避免同一帧重复请求；之后登录成功 / 退出登录立即反映到容量区。
            var prevLogged: Boolean? = null
            tokenStore.session.collect { s ->
                val logged = s !is AuthSession.Anonymous
                val changed = prevLogged != null && prevLogged != logged
                prevLogged = logged
                _state.value = _state.value.copy(isLoggedIn = logged, quota = null, account = null, error = null)
                if (changed) refresh()
            }
        }
        // 激进启动优化：网络请求（容量+账号，含 JSON 解析）推迟到首帧渲染完成后，
        // 冷启动第一屏完全不被网络阻塞，同时避免与首屏 Compose 测量/绘制争抢主线程。
        viewModelScope.launch {
            delay(400)
            refresh()
        }
    }

    fun refresh() = viewModelScope.launch {
        // 「不登录继续」：未登录时不发任何网络请求，直接展示干净的未登录引导，
        // 避免无效请求把整页染成红色错误态，也不写入无意义的 api_log。
        if (tokenStore.session.value is AuthSession.Anonymous) {
            _state.value = _state.value.copy(isLoading = false, quota = null, account = null, error = null, isLoggedIn = false)
            return@launch
        }
        _state.value = _state.value.copy(isLoading = true, error = null, isLoggedIn = true)
        // 首屏只拉容量，拿到即渲染，绝不被会员探测拖慢（会员接口可能 404/超时）。
        runCatching { repository.quota() }
            .onSuccess { quota ->
                _state.value = _state.value.copy(isLoading = false, quota = quota, error = null)
                // 同步到系统 Tile 的本地快照（Tile 不能联网，只能读这里）。
                tileSnapshot.saveQuota(quota.used, quota.total)
                tileSnapshot.requestRefresh()
            }
            .onFailure { _state.value = _state.value.copy(isLoading = false, error = com.panwear.watch.data.remote.BaiduErrorMapper.toUi(it)) }
        // 会员等级独立异步补充：成功回填 quota.vipLevel（主页读的就是这个字段），
        // 失败静默保持 UNKNOWN，不影响容量显示。
        launch {
            val account = runCatching { repository.account() }.getOrNull() ?: return@launch
            val q = _state.value.quota ?: return@launch
            _state.value = _state.value.copy(quota = q.copy(vipLevel = account.vipLevel), account = account)
            // 昵称/VIP/头像同步到 Tile 快照，头像在 IO 下载后落盘，再请求 Tile 刷新。
            tileSnapshot.saveAccount(account.displayName, account.vipLevel)
            tileSnapshot.downloadAvatar(account.avatarUrl)
            tileSnapshot.requestRefresh()
        }
    }

    // ===== 主页就地编辑（vivo 橘子风格：长按抖动 + 拖拽改大小/横竖 + 排序）=====

    private fun saveTiles(tiles: List<HomeTile>) = viewModelScope.launch { homeLayout.saveTiles(tiles) }

    fun setSpan(id: String, span: HomeTileSpan) =
        saveTiles(layout.value.tiles.map { if (it.id == id) it.copy(span = span) else it })

    fun setSize(id: String, size: HomeTileSize) =
        saveTiles(layout.value.tiles.map { if (it.id == id) it.copy(size = size) else it })

    fun setShape(id: String, shape: HomeTileShape) =
        saveTiles(layout.value.tiles.map { if (it.id == id) it.copy(shape = shape) else it })

    fun setVisible(id: String, visible: Boolean) =
        saveTiles(layout.value.tiles.map { if (it.id == id) it.copy(visible = visible) else it })

    /** 横放(半宽) ↔ 竖放(整行) 切换，供拖拽手柄调用。 */
    fun toggleSpan(id: String) {
        val cur = layout.value.tiles.firstOrNull { it.id == id } ?: return
        setSpan(id, if (cur.span == HomeTileSpan.HALF) HomeTileSpan.FULL else HomeTileSpan.HALF)
    }

    /** 大小按 COMPACT→NORMAL→LARGE 步进（delta=±1），供拖拽手柄调用。 */
    fun stepSize(id: String, delta: Int) {
        val cur = layout.value.tiles.firstOrNull { it.id == id } ?: return
        val vals = HomeTileSize.entries
        val next = vals[(cur.size.ordinal + delta).coerceIn(0, vals.lastIndex)]
        setSize(id, next)
    }

    /** 与相邻卡片交换位置（delta=-1 上移 / +1 下移）。 */
    fun moveTile(id: String, delta: Int) {
        val list = layout.value.tiles.toMutableList()
        val from = list.indexOfFirst { it.id == id }
        val to = from + delta
        if (from < 0 || to < 0 || to >= list.size) return
        val tmp = list[from]
        list[from] = list[to]
        list[to] = tmp
        saveTiles(list)
    }
}

data class SearchUiState(
    val query: String = "",
    val items: List<com.panwear.watch.data.model.PanItem> = emptyList(),
    val isLoading: Boolean = false,
    val error: UiError? = null,
)

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val repository: PanRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    fun setQuery(q: String) { _state.value = _state.value.copy(query = q) }
    fun search(q: String) = viewModelScope.launch {
        if (q.isBlank()) return@launch
        _state.value = _state.value.copy(query = q, isLoading = true, error = null)
        runCatching { repository.search(q, 1, 100) }
            .onSuccess { _state.value = _state.value.copy(items = it.items, isLoading = false) }
            .onFailure { _state.value = _state.value.copy(isLoading = false, error = com.panwear.watch.data.remote.BaiduErrorMapper.toUi(it)) }
    }

    fun consumePending() = viewModelScope.launch {
        val pending = settings.settings.first().pendingSearch
        if (!pending.isNullOrBlank()) {
            _state.value = _state.value.copy(query = pending)
            settings.clearPendingSearch()
            search(pending)
        }
    }
}

data class SettingsUiState(
    val concurrency: Int = 2,
    val chunkSizeMb: Int = 0,
    val isLoggedIn: Boolean = false,
    val accentColor: String = "#D7FF3F",
    val screenShapeMode: String = "auto",
    val bouncyEnabled: Boolean = false,
    val uiMotionEnabled: Boolean = false,
    val liquidGlassEnabled: Boolean = true,
    val glassBlur: Float = 1f,
    val glassPerfTier: String = "full",
    val glassPerfTierChosen: Boolean = false,
    val homeCustomEnabled: Boolean = false,
    val language: String = "zh-CN",
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val tokenStore: TokenStore,
    private val repository: PanRepository,
    private val homeLayout: HomeLayoutRepository,
) : ViewModel() {
    val state: StateFlow<SettingsUiState> = combine(
        settings.settings,
        tokenStore.session,
        homeLayout.layout,
    ) { s, session, layout ->
        SettingsUiState(
            concurrency = s.concurrency,
            chunkSizeMb = s.chunkSizeMb, isLoggedIn = session !is AuthSession.Anonymous,
            accentColor = s.accentColor,
            screenShapeMode = s.screenShapeMode,
            bouncyEnabled = s.bouncyEnabled,
            uiMotionEnabled = s.uiMotionEnabled,
            liquidGlassEnabled = s.liquidGlassEnabled,
            glassBlur = s.glassBlur,
            glassPerfTier = s.glassPerfTier,
            glassPerfTierChosen = s.glassPerfTierChosen,
            homeCustomEnabled = layout.customEnabled,
            language = s.language,
        )
    }.stateIn(viewModelScope, SharingStarted.Lazily, SettingsUiState())

    fun setConcurrency(v: Int) = viewModelScope.launch { settings.setConcurrency(v) }
    fun setChunkSizeMb(v: Int) = viewModelScope.launch { settings.setChunkSizeMb(v) }
    fun setAccentColor(v: String) = viewModelScope.launch { settings.setAccentColor(v) }
    fun setScreenShapeMode(v: String) = viewModelScope.launch { settings.setScreenShapeMode(v) }
    fun setBouncyEnabled(v: Boolean) = viewModelScope.launch { settings.setBouncyEnabled(v) }
    fun setUiMotionEnabled(v: Boolean) = viewModelScope.launch { settings.setUiMotionEnabled(v) }
    fun setLanguage(tag: String) = viewModelScope.launch { settings.setLanguage(tag) }
    fun setLiquidGlassEnabled(v: Boolean) = viewModelScope.launch { settings.setLiquidGlassEnabled(v) }
    fun setGlassBlur(v: Float) = viewModelScope.launch { settings.setGlassBlur(v) }
    fun setGlassPerfTier(v: String) = viewModelScope.launch { settings.setGlassPerfTier(v) }
    fun setHomeCustomEnabled(v: Boolean) = viewModelScope.launch { homeLayout.setCustomEnabled(v) }
    fun logout() = viewModelScope.launch { repository.logout() }
    fun clearCache() {
        // Coil 磁盘缓存由 Application 生命周期管理，这里仅清 Room 索引（见 Screen 的 fileIndexDao 清理）。
    }
}

/** 主页自定义编辑页：卡片增删改、位置移动、大小/形状设置、文件快捷方式。 */
@HiltViewModel
class HomeLayoutViewModel @Inject constructor(
    private val homeLayout: HomeLayoutRepository,
    private val repository: PanRepository,
) : ViewModel() {
    val layout: StateFlow<HomeLayoutRepository.Layout> = homeLayout.layout
        .stateIn(viewModelScope, SharingStarted.Eagerly, HomeLayoutRepository.Layout())

    private fun save(tiles: List<HomeTile>) = viewModelScope.launch { homeLayout.saveTiles(tiles) }

    fun setVisible(id: String, visible: Boolean) = save(layout.value.tiles.map { if (it.id == id) it.copy(visible = visible) else it })
    fun setSize(id: String, size: HomeTileSize) = save(layout.value.tiles.map { if (it.id == id) it.copy(size = size) else it })
    fun setShape(id: String, shape: HomeTileShape) = save(layout.value.tiles.map { if (it.id == id) it.copy(shape = shape) else it })
    fun setSpan(id: String, span: HomeTileSpan) = save(layout.value.tiles.map { if (it.id == id) it.copy(span = span) else it })

    /** 位置移动：把 id 对应的卡片与相邻卡片交换（delta=-1 上移 / +1 下移）。 */
    fun move(id: String, delta: Int) {
        val list = layout.value.tiles.toMutableList()
        val from = list.indexOfFirst { it.id == id }
        val to = from + delta
        if (from < 0 || to < 0 || to >= list.size) return
        val tmp = list[from]
        list[from] = list[to]
        list[to] = tmp
        save(list)
    }

    fun remove(id: String) = save(layout.value.tiles.filterNot { it.id == id })

    /** 添加一个文件快捷方式（文件/文件夹都支持）。id 用 fsId 保证唯一。 */
    fun addShortcut(fsId: Long, name: String, path: String, isDir: Boolean, cat: PanCategory, size: Long) {
        val id = "shortcut_$fsId"
        val cur = layout.value.tiles.toMutableList()
        if (cur.any { it.id == id }) return
        cur += HomeTile(
            id = id,
            kind = com.panwear.watch.data.model.HomeTileKind.SHORTCUT,
            label = name,
            subtitle = if (isDir) "文件夹快捷方式" else "文件快捷方式",
            iconRes = if (isDir) com.panwear.watch.R.drawable.ic_win11_folder else com.panwear.watch.R.drawable.ic_win11_local,
            actionKey = "shortcut",
            fsId = fsId,
            path = path,
            isDir = isDir,
            cat = cat.name,
            fileSize = size,
        )
        save(cur)
    }

    fun reset() = viewModelScope.launch { homeLayout.resetTiles() }
}

/** 文件快捷方式选择器：列出网盘目录，点文件/文件夹即添加为首页快捷方式。 */
@HiltViewModel
class ShortcutPickerViewModel @Inject constructor(
    private val repository: PanRepository,
) : ViewModel() {
    data class PickerUiState(
        val path: String = "/",
        val items: List<com.panwear.watch.data.model.PanItem> = emptyList(),
        val isLoading: Boolean = false,
        val error: UiError? = null,
    )

    private val _state = MutableStateFlow(PickerUiState())
    val state: StateFlow<PickerUiState> = _state.asStateFlow()

    fun load(path: String) = viewModelScope.launch {
        _state.value = _state.value.copy(path = path, isLoading = true, error = null)
        runCatching { repository.list(path, 0, 100, "name") }
            .onSuccess { _state.value = _state.value.copy(path = path, items = it.items, isLoading = false, error = null) }
            .onFailure {
                _state.value = if (_state.value.items.isEmpty())
                    _state.value.copy(isLoading = false, error = com.panwear.watch.data.remote.BaiduErrorMapper.toUi(it))
                else _state.value.copy(isLoading = false)
            }
    }
}

/**
 * 自定义背景：从相册选图 → 导入私有目录 → 存参数（位置/大小/旋转/亮度/模糊）。
 *
 * 图片本体放文件，参数放 DataStore：参数变化走 Flow，主页背景会实时重绘。
 */
@HiltViewModel
class BackgroundViewModel @Inject constructor(
    private val settings: SettingsRepository,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
) : ViewModel() {

    val state: StateFlow<PanSettingsView> = settings.settings
        .map { s ->
            PanSettingsView(
                path = s.bgPath,
                scale = s.bgScale,
                offsetX = s.bgOffsetX,
                offsetY = s.bgOffsetY,
                rotation = s.bgRotation,
                brightness = s.bgBrightness,
                blur = s.bgBlur,
            )
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, PanSettingsView())

    /** 正在导入大图：选择页显示遮罩，避免用户连点。 */
    var busy by androidx.compose.runtime.mutableStateOf(false)
        private set

    fun pick(uri: android.net.Uri, onDone: () -> Unit = {}) = viewModelScope.launch {
        if (busy) return@launch
        busy = true
        val path = com.panwear.watch.util.BackgroundImageStore.import(context, uri)
        if (path != null) settings.setBackgroundImage(path)
        busy = false
        if (path != null) {
            onDone()
        } else {
            com.panwear.watch.ui.components.RoundToast.show(tx("这张图读不出来，换一张试试"))
        }
    }

    fun pickFile(file: java.io.File, onDone: () -> Unit = {}) = viewModelScope.launch {
        if (busy) return@launch
        busy = true
        val path = com.panwear.watch.util.BackgroundImageStore.importFile(context, file)
        if (path != null) settings.setBackgroundImage(path)
        busy = false
        if (path != null) {
            onDone()
        } else {
            com.panwear.watch.ui.components.RoundToast.show(tx("这张图读不出来，换一张试试"))
        }
    }

    fun setScale(v: Float) = viewModelScope.launch { settings.setBgScale(v) }
    fun setOffset(x: Float, y: Float) = viewModelScope.launch { settings.setBgOffset(x, y) }
    fun setRotation(v: Float) = viewModelScope.launch { settings.setBgRotation(v) }
    fun setBrightness(v: Float) = viewModelScope.launch { settings.setBgBrightness(v) }
    fun setBlur(v: Float) = viewModelScope.launch { settings.setBgBlur(v) }
    fun reset() = viewModelScope.launch {
        settings.setBgScale(1f)
        settings.setBgOffset(0f, 0f)
        settings.setBgRotation(0f)
        settings.setBgBrightness(1f)
        settings.setBgBlur(0f)
    }
    fun clear() = viewModelScope.launch {
        com.panwear.watch.util.BackgroundImageStore.delete(context)
        settings.clearBackgroundImage()
    }
}

/** 背景参数快照（UI 用）。 */
data class PanSettingsView(
    val path: String = "",
    val scale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val rotation: Float = 0f,
    val brightness: Float = 1f,
    val blur: Float = 0f,
)
