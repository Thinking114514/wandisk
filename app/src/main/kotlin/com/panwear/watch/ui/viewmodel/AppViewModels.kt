package com.panwear.watch.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.panwear.watch.data.local.SettingsRepository
import com.panwear.watch.data.local.TokenStore
import com.panwear.watch.data.model.AccountInfo
import com.panwear.watch.data.model.AuthSession
import com.panwear.watch.data.model.DeviceAuthState
import com.panwear.watch.data.model.DeviceCode
import com.panwear.watch.data.model.LoginMode
import com.panwear.watch.data.model.QuotaInfo
import com.panwear.watch.data.model.UiError
import com.panwear.watch.data.repository.PanRepository
import com.panwear.watch.data.repository.PollOutcome
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
    // Lazily：登录页不常驻时不必提前拉起 DataStore 读盘。
    val settingsFlow = settings.settings.stateIn(viewModelScope, SharingStarted.Lazily, com.panwear.watch.data.local.PanSettings())
    // 免责声明：null = 尚未从 DataStore 加载完成（不显示弹窗，避免占位值闪窗）；false = 需要展示；true = 已同意。
    val disclaimerAccepted: StateFlow<Boolean?> = settings.settings
        .map { it.disclaimerAccepted as Boolean? }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)
    private val _deviceState = MutableStateFlow<DeviceAuthState>(DeviceAuthState.Idle)
    val deviceState: StateFlow<DeviceAuthState> = _deviceState.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    fun setLoginMode(mode: LoginMode) = viewModelScope.launch { settings.setLoginMode(mode) }

    fun acceptDisclaimer() = viewModelScope.launch { settings.setDisclaimerAccepted() }

    fun setUseMock(value: Boolean) = viewModelScope.launch { settings.setUseMock(value) }

    fun startDeviceCode() = viewModelScope.launch {
        _deviceState.value = DeviceAuthState.RequestingCode
        runCatching {
            val code = repository.requestDeviceCode()
            _deviceState.value = DeviceAuthState.Waiting(code)
            pollLoop(code)
        }.onFailure {
            _deviceState.value = DeviceAuthState.Failed(it.message ?: "获取设备码失败")
        }
    }

    private suspend fun pollLoop(code: DeviceCode) {
        val interval = (code.interval.coerceAtLeast(5) * 1000L)
        val deadline = System.currentTimeMillis() + code.expiresIn * 1000L
        while (System.currentTimeMillis() < deadline) {
            delay(interval)
            when (val outcome = repository.pollDeviceToken(code.deviceCode)) {
                is PollOutcome.Pending -> Unit
                is PollOutcome.Success -> {
                    _deviceState.value = DeviceAuthState.Authorized
                    _messages.emit("设备码授权成功")
                    return
                }
                is PollOutcome.Denied -> { _deviceState.value = DeviceAuthState.Denied(outcome.message); return }
                is PollOutcome.Failed -> { _deviceState.value = DeviceAuthState.Failed(outcome.message); return }
            }
        }
        _deviceState.value = DeviceAuthState.Failed("设备码已过期，请重新获取")
    }

    fun loginWithCookies(bduss: String, stoken: String?) = viewModelScope.launch {
        runCatching { repository.loginWithCookies(bduss, stoken) }
            .onSuccess {
                // 真实凭证验证通过 = 用户明确要用自己的网盘，自动退出体验模式，
                // 否则登录成功后浏览页仍是内置演示数据，令人困惑（v1.5.4 用户反馈）。
                settings.setUseMock(false)
            }
            .onFailure { _messages.emit("登录失败：${it.message}") }
    }

    fun logout() = viewModelScope.launch {
        repository.logout()
        _deviceState.value = DeviceAuthState.Idle
    }

    fun resetDeviceState() { _deviceState.value = DeviceAuthState.Idle }
}

data class HomeUiState(
    val isLoading: Boolean = true,
    val quota: QuotaInfo? = null,
    val account: AccountInfo? = null,
    val error: UiError? = null,
    val useMock: Boolean = true,
    val isLoggedIn: Boolean = false,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: PanRepository,
    private val settings: SettingsRepository,
    private val tokenStore: TokenStore,
) : ViewModel() {
    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            settings.settings.collect { s -> _state.value = _state.value.copy(useMock = s.useMock) }
        }
        viewModelScope.launch {
            tokenStore.session.collect { s -> _state.value = _state.value.copy(isLoggedIn = s !is AuthSession.Anonymous) }
        }
        // 激进启动优化：网络请求（容量+账号，含 JSON 解析）推迟到首帧渲染完成后，
        // 冷启动第一屏完全不被网络阻塞，同时避免与首屏 Compose 测量/绘制争抢主线程。
        viewModelScope.launch {
            delay(400)
            refresh()
        }
    }

    fun refresh() = viewModelScope.launch {
        _state.value = _state.value.copy(isLoading = true, error = null)
        runCatching {
            // 容量与账号信息并行请求，避免首页头部串行等待两次网络往返。
            coroutineScope {
                val quota = async { repository.quota() }
                // 账号信息单独兜底：接口失败只影响昵称/会员显示，不让整页报错。
                val account = async { runCatching { repository.account() }.getOrNull() }
                quota.await() to account.await()
            }
        }.onSuccess { (quota, account) ->
            _state.value = _state.value.copy(isLoading = false, quota = quota, account = account)
        }.onFailure {
            _state.value = _state.value.copy(isLoading = false, error = com.panwear.watch.data.remote.BaiduErrorMapper.toUi(it))
        }
    }

    fun setUseMock(value: Boolean) = viewModelScope.launch {
        settings.setUseMock(value)
        refresh()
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
    val useMock: Boolean = true,
    val loginMode: LoginMode = LoginMode.DEVICE_CODE,
    val concurrency: Int = 2,
    val chunkSizeMb: Int = 4,
    val isLoggedIn: Boolean = false,
    val accentColor: String = "#D7FF3F",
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
            useMock = s.useMock, loginMode = s.loginMode, concurrency = s.concurrency,
            chunkSizeMb = s.chunkSizeMb, isLoggedIn = session !is AuthSession.Anonymous,
            accentColor = s.accentColor,
        )
    }.stateIn(viewModelScope, SharingStarted.Lazily, SettingsUiState())

    fun setUseMock(v: Boolean) = viewModelScope.launch { settings.setUseMock(v) }
    fun setLoginMode(m: LoginMode) = viewModelScope.launch { settings.setLoginMode(m) }
    fun setConcurrency(v: Int) = viewModelScope.launch { settings.setConcurrency(v) }
    fun setChunkSizeMb(v: Int) = viewModelScope.launch { settings.setChunkSizeMb(v) }
    fun setAccentColor(v: String) = viewModelScope.launch { settings.setAccentColor(v) }
    fun logout() = viewModelScope.launch { repository.logout() }
    fun clearCache() {
        // Coil 磁盘缓存由 Application 生命周期管理，这里仅清 Room 索引（见 Screen 的 fileIndexDao 清理）。
    }
}
