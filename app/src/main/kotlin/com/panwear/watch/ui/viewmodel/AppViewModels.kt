package com.panwear.watch.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.panwear.watch.data.local.SettingsRepository
import com.panwear.watch.data.local.TokenStore
import com.panwear.watch.data.model.AccountInfo
import com.panwear.watch.data.model.AuthSession
import com.panwear.watch.data.model.QuotaInfo
import com.panwear.watch.data.model.UiError
import com.panwear.watch.data.repository.PanRepository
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
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()
    /** 登录成功事件：由「本次登录动作」驱动页面返回，不依赖 session 状态推断
     * （否则已登录用户点「重新登录」进来会因 session 已是登录态而被立刻弹回）。 */
    private val _loginSuccess = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val loginSuccess = _loginSuccess.asSharedFlow()

    fun acceptDisclaimer() = viewModelScope.launch { settings.setDisclaimerAccepted() }

    fun loginWithCookies(bduss: String, stoken: String?) = viewModelScope.launch {
        runCatching { repository.loginWithCookies(bduss, stoken) }
            .onSuccess { _loginSuccess.emit(Unit) }
            .onFailure { _messages.emit("登录失败：${it.message}") }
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
) : ViewModel() {
    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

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
            .onSuccess { quota -> _state.value = _state.value.copy(isLoading = false, quota = quota, error = null) }
            .onFailure { _state.value = _state.value.copy(isLoading = false, error = com.panwear.watch.data.remote.BaiduErrorMapper.toUi(it)) }
        // 会员等级独立异步补充：成功回填 quota.vipLevel（主页读的就是这个字段），
        // 失败静默保持 UNKNOWN，不影响容量显示。
        launch {
            val account = runCatching { repository.account() }.getOrNull() ?: return@launch
            val q = _state.value.quota ?: return@launch
            _state.value = _state.value.copy(quota = q.copy(vipLevel = account.vipLevel), account = account)
        }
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
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val tokenStore: TokenStore,
    private val repository: PanRepository,
) : ViewModel() {
    val state: StateFlow<SettingsUiState> = combine(
        settings.settings,
        tokenStore.session,
    ) { s, session ->
        SettingsUiState(
            concurrency = s.concurrency,
            chunkSizeMb = s.chunkSizeMb, isLoggedIn = session !is AuthSession.Anonymous,
            accentColor = s.accentColor,
            screenShapeMode = s.screenShapeMode,
            bouncyEnabled = s.bouncyEnabled,
        )
    }.stateIn(viewModelScope, SharingStarted.Lazily, SettingsUiState())

    fun setConcurrency(v: Int) = viewModelScope.launch { settings.setConcurrency(v) }
    fun setChunkSizeMb(v: Int) = viewModelScope.launch { settings.setChunkSizeMb(v) }
    fun setAccentColor(v: String) = viewModelScope.launch { settings.setAccentColor(v) }
    fun setScreenShapeMode(v: String) = viewModelScope.launch { settings.setScreenShapeMode(v) }
    fun setBouncyEnabled(v: Boolean) = viewModelScope.launch { settings.setBouncyEnabled(v) }
    fun logout() = viewModelScope.launch { repository.logout() }
    fun clearCache() {
        // Coil 磁盘缓存由 Application 生命周期管理，这里仅清 Room 索引（见 Screen 的 fileIndexDao 清理）。
    }
}
