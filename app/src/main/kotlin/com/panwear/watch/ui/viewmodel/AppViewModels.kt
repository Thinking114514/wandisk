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
import com.panwear.watch.data.wear.PhoneBridge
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
    val settingsFlow = settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, com.panwear.watch.data.local.PanSettings())
    private val _deviceState = MutableStateFlow<DeviceAuthState>(DeviceAuthState.Idle)
    val deviceState: StateFlow<DeviceAuthState> = _deviceState.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    fun setLoginMode(mode: LoginMode) = viewModelScope.launch { settings.setLoginMode(mode) }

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
        refresh()
    }

    fun refresh() = viewModelScope.launch {
        _state.value = _state.value.copy(isLoading = true, error = null)
        runCatching {
            val quota = repository.quota()
            val account = repository.account()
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
    private val phoneBridge: PhoneBridge,
) : ViewModel() {
    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { phoneBridge.searchQueries.collect { search(it) } }
    }

    fun setQuery(q: String) { _state.value = _state.value.copy(query = q) }
    fun search(q: String) = viewModelScope.launch {
        if (q.isBlank()) return@launch
        _state.value = _state.value.copy(query = q, isLoading = true, error = null)
        runCatching { repository.search(q, 1, 100) }
            .onSuccess { _state.value = _state.value.copy(items = it.items, isLoading = false) }
            .onFailure { _state.value = _state.value.copy(isLoading = false, error = com.panwear.watch.data.remote.BaiduErrorMapper.toUi(it)) }
    }

    fun requestFromPhone() = viewModelScope.launch { phoneBridge.requestSearchFromPhone() }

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
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SettingsUiState())

    fun setUseMock(v: Boolean) = viewModelScope.launch { settings.setUseMock(v) }
    fun setLoginMode(m: LoginMode) = viewModelScope.launch { settings.setLoginMode(m) }
    fun setConcurrency(v: Int) = viewModelScope.launch { settings.setConcurrency(v) }
    fun setChunkSizeMb(v: Int) = viewModelScope.launch { settings.setChunkSizeMb(v) }
    fun logout() = viewModelScope.launch { repository.logout() }
    fun clearCache() {
        // Coil 磁盘缓存由 Application 生命周期管理，这里仅清 Room 索引（见 Screen 的 fileIndexDao 清理）。
    }
}

@HiltViewModel
class PhoneViewModel @Inject constructor(
    private val phoneBridge: PhoneBridge,
) : ViewModel() {
    fun sendToPhone(item: com.panwear.watch.data.model.PanItem) = viewModelScope.launch {
        phoneBridge.sendToPhoneOpenFile(item.fsId, item.name, item.path)
    }
}
