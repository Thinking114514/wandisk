package com.panwear.watch.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.panwear.watch.data.local.SettingsRepository
import com.panwear.watch.data.local.TokenStore
import com.panwear.watch.data.model.AuthSession
import com.panwear.watch.data.model.PanItem
import com.panwear.watch.data.remote.BaiduShareGuestApi
import com.panwear.watch.transfer.TransferScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.panwear.watch.ui.i18n.tx

data class ShareOpenUiState(
    /** 已识别的 surl key（空 = 还没打开过链接，显示输入入口） */
    val surlKey: String = "",
    val pwd: String = "",
    /** 链接里没带提取码，需要用户补输 */
    val needsPwd: Boolean = false,
    val items: List<PanItem> = emptyList(),
    /** 目录栈：pathStack[0] 恒为 "/" */
    val pathStack: List<String> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
)

/**
 * 「打开分享」：粘贴别人的分享链接（pan.baidu.com/s/1xxx?pwd=xxxx），
 * 免登录浏览分享内容并把文件下载到手表本地。
 */
@HiltViewModel
class ShareOpenViewModel @Inject constructor(
    private val shareApi: BaiduShareGuestApi,
    private val scheduler: TransferScheduler,
    private val settings: SettingsRepository,
    private val tokenStore: TokenStore,
) : ViewModel() {

    private val _state = MutableStateFlow(ShareOpenUiState())
    val state: StateFlow<ShareOpenUiState> = _state.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var session: BaiduShareGuestApi.Session? = null

    /** 入口：解析粘贴的文本（链接里可以带 ?pwd=xxxx），缺提取码时进入补输状态。 */
    fun open(text: String) = viewModelScope.launch {
        val (key, pwd) = runCatching { shareApi.parseLink(text) }
            .getOrElse { _messages.emit(it.message ?: tx("链接格式不对")); return@launch }
        if (pwd == null) {
            session = null
            _state.value = ShareOpenUiState(surlKey = key, needsPwd = true)
            _messages.emit(tx("已识别链接，请输入提取码"))
        } else {
            loadRoot(key, pwd)
        }
    }

    fun submitPwd(pwd: String) = viewModelScope.launch {
        loadRoot(_state.value.surlKey, pwd.trim())
    }

    private fun loadRoot(key: String, pwd: String) = viewModelScope.launch {
        _state.value = _state.value.copy(isLoading = true, error = null, needsPwd = false, surlKey = key)
        runCatching { shareApi.list(key, pwd, "/", root = true) }
            .onSuccess { (s, items) ->
                session = s
                _state.value = ShareOpenUiState(surlKey = key, pwd = pwd, items = items, pathStack = listOf("/"))
                if (items.isEmpty()) _messages.emit(tx("分享内容为空"))
            }
            .onFailure {
                session = null
                _state.value = _state.value.copy(isLoading = false, error = it.message ?: tx("打开失败"))
            }
    }

    /** 进入分享内的子目录。 */
    fun enterDir(item: PanItem) = viewModelScope.launch {
        val s = session ?: return@launch
        _state.value = _state.value.copy(isLoading = true, error = null)
        runCatching { shareApi.list(s.surlKey, s.pwd, item.path, root = false) }
            .onSuccess { (ns, items) ->
                session = ns
                _state.value = _state.value.copy(isLoading = false, items = items, pathStack = _state.value.pathStack + item.path)
            }
            .onFailure { _state.value = _state.value.copy(isLoading = false, error = it.message ?: tx("读取失败")) }
    }

    /** 分享内返回上一级；已在根目录时不动（App 级返回交给导航）。 */
    fun goUp() = viewModelScope.launch {
        val stack = _state.value.pathStack.toMutableList()
        if (stack.size <= 1) return@launch
        stack.removeAt(stack.lastIndex)
        val dir = stack.last()
        val s = session ?: return@launch
        _state.value = _state.value.copy(isLoading = true, error = null)
        runCatching { shareApi.list(s.surlKey, s.pwd, dir, root = dir == "/") }
            .onSuccess { (ns, items) ->
                session = ns
                _state.value = _state.value.copy(isLoading = false, items = items, pathStack = stack)
            }
            .onFailure { _state.value = _state.value.copy(isLoading = false, error = it.message ?: tx("读取失败")) }
    }

    /** 点文件直接入队：下载走 share:// 编码任务，Worker 执行时现取 sign 换 dlink。 */
    fun download(item: PanItem) = viewModelScope.launch {
        val s = session ?: return@launch
        val dir = settings.settings.first().downloadDir
        val encoded = shareApi.encodeShareTask(s.surlKey, s.pwd, s.shareid, s.uk, s.seckey, item.fsId, item.name)
        runCatching { scheduler.enqueueDownload(encoded, item.name, dir, item.size, item.fsId) }
            .onSuccess { _messages.emit(tx("已加入下载队列：{0}", item.name)) }
            .onFailure { _messages.emit(tx("入队失败：{0}", it.message ?: "")) }
    }

    /**
     * 转存到自己的网盘（/来自分享）。转存是账号级操作，必须已登录并注入 cookie，
     * 否则百度会返回 bdstoken 无效。未登录时给出明确提示，不发请求。
     */
    fun transfer(item: PanItem) = viewModelScope.launch {
        if (tokenStore.session.value is AuthSession.Anonymous) {
            _messages.emit(tx("转存需要先登录网盘账号"))
            return@launch
        }
        val s = session ?: return@launch
        _messages.emit(tx("正在转存：{0}", item.name))
        runCatching { shareApi.transferToNetdisk(s, item.fsId, item.name) }
            .onSuccess { _messages.emit(tx("已转存到网盘「来自分享」：{0}", item.name)) }
            .onFailure { _messages.emit(tx("转存失败：{0}", it.message ?: "")) }
    }

    /** 换个链接：清空当前会话回到输入态。 */
    fun reset() {
        session = null
        _state.value = ShareOpenUiState()
    }
}
