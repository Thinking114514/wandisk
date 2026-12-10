package com.panwear.watch.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import com.panwear.watch.util.ApiLog
import javax.inject.Inject
import javax.inject.Singleton

data class ShizukuState(
    /** Shizuku/Sui 服务已安装且 binder 可用 */
    val available: Boolean = false,
    /** 已授予本应用 Shizuku 权限 */
    val granted: Boolean = false,
    /** 文件 user service 已连接 */
    val bound: Boolean = false,
    /** 服务进程 UID（0=root, 2000=shell, -1=未知） */
    val uid: Int = -1,
)

/**
 * Shizuku 封装：权限申请 + 绑定运行在 shell/root 身份的 [ShizukuFileService]。
 * Wear OS 无「所有文件访问」设置项，全盘文件浏览靠这里。
 */
@Singleton
class ShizukuManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val apiLog: ApiLog,
) {
    private val _state = MutableStateFlow(ShizukuState())
    val state: StateFlow<ShizukuState> = _state

    private val _service = MutableStateFlow<IFileService?>(null)

    /**
     * 授权回调的权威结果。实测部分场景（App 更新 / Shizuku 服务重启后重新授权）
     * 回调返回 0=允许，但 checkSelfPermission 仍读到过期的拒绝记录（perm=-1），
     * 若只信 checkSelfPermission 会永远绑不上服务。回调 0 优先。
     */
    @Volatile private var callbackGranted = false

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == REQ_CODE) {
            callbackGranted = grantResult == PackageManager.PERMISSION_GRANTED
            apiLog.append("shizuku", "授权回调 grantResult=$grantResult (0=允许, -1=拒绝) | ${diag()}")
            refresh()
            if (callbackGranted) bindService()
            // 延时复查一次：确认 checkSelfPermission 是否最终收敛（用于诊断"回调允许但查询仍拒绝"）。
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ refresh() }, 1500)
        }
    }
    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refresh()
        if (isGranted()) bindService()
    }
    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        _service.value = null
        callbackGranted = false
        refresh()
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            _service.value = IFileService.Stub.asInterface(binder)
            failStreak = 0
            apiLog.append("shizuku", "user service 已连接 uid=${runCatching { _service.value?.uid() }.getOrDefault(-1)}")
            refresh()
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            _service.value = null
            apiLog.append("shizuku", "user service 断开，安排重连")
            refresh()
            // 断开后自动重连一次（低内存手表上 user service 进程可能被回收）
            if (isGranted()) scheduleRebind(800)
        }
    }

    /** 主线程 Handler：Shizuku.bindUserService 要求主线程调用。 */
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var rebindScheduled = false
    @Volatile private var lastBindAt = 0L
    /** 连续 bind 未成功的次数：驱动指数退避（1.5s→3s→6s→12s 封顶），连上后清零。 */
    @Volatile private var failStreak = 0

    private fun scheduleRebind(delayMs: Long) {
        if (rebindScheduled) return
        rebindScheduled = true
        mainHandler.postDelayed({
            rebindScheduled = false
            if (isGranted()) {
                apiLog.append("shizuku", "定时重连 bindService | ${diag()}")
                bindService()
            }
        }, delayMs)
    }

    init {
        runCatching {
            Shizuku.addRequestPermissionResultListener(permissionListener)
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
        }
        refresh()
    }

    fun isAvailable(): Boolean = runCatching {
        !Shizuku.isPreV11() && Shizuku.pingBinder()
    }.getOrDefault(false)

    fun isGranted(): Boolean = runCatching {
        isAvailable() && (callbackGranted ||
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED)
    }.getOrDefault(false)

    fun shouldShowRationale(): Boolean = runCatching {
        isAvailable() && Shizuku.shouldShowRequestPermissionRationale()
    }.getOrDefault(false)

    /** 各项 Shizuku 检测的原始结果，写入诊断日志用于远程定位"授权了却连不上"。 */
    private fun diag(): String =
        "ping=${runCatching { Shizuku.pingBinder() }.getOrElse { "ERR:${it.message}" }}" +
        " preV11=${runCatching { Shizuku.isPreV11() }.getOrDefault(true)}" +
        " serverVer=${runCatching { Shizuku.getVersion() }.getOrDefault(-1)}" +
        " sui=${runCatching { rikka.sui.Sui.isSui() }.getOrDefault(false)}" +
        " fw=${frameworkGranted()}" +
        " perm=${runCatching { Shizuku.checkSelfPermission() }.getOrElse { "ERR:${it.javaClass.simpleName}:${it.message}" }}"

    /**
     * 框架层 API_V23 运行时权限状态。
     * 该权限 protectionLevel=dangerous，仅声明不会自动授予；管理器开关也只在
     * 应用 requestedPermissions 包含它时才会真正 grantRuntimePermission。
     * 应用可通过系统运行时权限弹窗自行申请（与申请相机权限同一机制）。
     */
    fun frameworkGranted(): Boolean = runCatching {
        androidx.core.content.ContextCompat.checkSelfPermission(context, PERM) ==
            PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun refresh() {
        val available = isAvailable()
        val granted = isGranted()
        val bound = _service.value != null
        val uid = if (bound) runCatching { _service.value?.uid() ?: -1 }.getOrDefault(-1) else -1
        val prev = _state.value
        _state.value = ShizukuState(available, granted, bound, uid)
        // 状态变化才记录，避免 binder 监听器高频刷屏。
        if (available != prev.available || granted != prev.granted || bound != prev.bound) {
            apiLog.append("shizuku", "状态 available=$available granted=$granted bound=$bound | ${diag()}")
        }
    }

    /** 请求权限。结果通过 state 回调，调用方监听 state.granted 即可。 */
    fun requestPermission() {
        if (!isAvailable()) {
            apiLog.append("shizuku", "申请中止：binder 不可用 | ${diag()}")
            return
        }
        if (isGranted()) {
            // 管理器里已授权但 UI 状态过期：刷新并绑定，不再重复申请。
            apiLog.append("shizuku", "已授权，刷新状态并绑定服务")
            refresh()
            bindService()
            return
        }
        if (!frameworkGranted()) {
            // 框架层 API_V23 未授予：服务端一律拒绝，申请也不会生效。
            // 提示走系统运行时权限弹窗（UI 层用 rememberLauncherForActivityResult 触发）。
            apiLog.append("shizuku", "申请中止：框架权限 API_V23 未授予，应改走系统运行时弹窗 | ${diag()}")
            return
        }
        apiLog.append("shizuku", "发起权限申请 | ${diag()}")
        runCatching { Shizuku.requestPermission(REQ_CODE) }
            .onFailure { apiLog.append("shizuku", "申请异常 ${it.javaClass.simpleName}: ${it.message}") }
    }

    /** UI 主动重连：清掉过期状态，强制重新 bind 一次（用于「重试全盘」按钮）。 */
    fun retryBind() {
        apiLog.append("shizuku", "UI 主动重连 | ${diag()}")
        refresh()
        bindService(force = true)
    }

    /** 系统运行时权限弹窗（API_V23）的结果回调。 */
    fun onFrameworkGrantResult(granted: Boolean) {
        apiLog.append("shizuku", "框架权限弹窗结果 granted=$granted | ${diag()}")
        refresh()
        if (granted) {
            // 框架权限到位后再走一次 Shizuku 申请，让服务端记录 FLAG_ALLOWED 持久化。
            runCatching { Shizuku.requestPermission(REQ_CODE) }
                .onFailure { apiLog.append("shizuku", "申请异常 ${it.javaClass.simpleName}: ${it.message}") }
        }
    }

    /**
     * 绑定文件服务（需在已授权后调用）。
     * 统一 post 到主线程调用（Shizuku 官方要求主线程）；并加最小间隔节流，
     * 防止 UI 连点「重试」+ 定时重连 + 超时重连叠加导致 bindUserService 风暴。
     */
    private fun bindService(force: Boolean = false) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { bindService(force) }
            return
        }
        if (_service.value != null || !isGranted()) return
        val now = System.currentTimeMillis()
        // force 也必须节流：连点「重试全盘」曾造成每 150ms 一次的 bindUserService 风暴。
        // 普通重连按失败次数指数退避（1.5s→3s→6s→12s 封顶），连上后 failStreak 清零。
        val minGap = if (force) 1000L else 1500L shl failStreak.coerceAtMost(3)
        if (now - lastBindAt < minGap) return
        lastBindAt = now
        val args = Shizuku.UserServiceArgs(
            ComponentName(context.packageName, ShizukuFileService::class.java.name),
        )
            .daemon(false) // 非守护：app 进程结束即停止，避免残留进程
            .processNameSuffix("panwear_fs") // 必须设置，否则 Shizuku requireNonNull 崩溃
            .version(1)
            .tag("panwear_file_service") // 稳定 tag，R8 混淆类名也能识别
        apiLog.append("shizuku", "发起 bindUserService | ${diag()}")
        runCatching { Shizuku.bindUserService(args, connection) }
            .onFailure {
                apiLog.append("shizuku", "绑定服务失败 ${it.javaClass.simpleName}: ${it.message}")
                scheduleRebind(1000) // 绑定异常时安排一次重试
            }
    }

    /** 确保服务已绑定并等待连接完成，返回文件服务接口（未授权/超时返回 null）。 */
    suspend fun fileService(timeoutMs: Long = 5000): IFileService? {
        if (!isGranted()) return null
        bindService()
        if (_service.value != null) return _service.value
        // 轮询等待连接（user service 首次启动较慢，尤其低内存手表）
        val svc = withTimeoutOrNull(timeoutMs) {
            while (_service.value == null) delay(100)
            _service.value
        }
        if (svc == null) {
            apiLog.append("shizuku", "fileService 等待连接超时（granted=true 但 bound=false）| ${diag()}")
            failStreak++
            scheduleRebind(1500L shl failStreak.coerceAtMost(3)) // 指数退避，避免超时风暴自我维持
        }
        return svc
    }

    companion object {
        /** Shizuku 服务端要求的运行时权限（dangerous），需通过系统弹窗授予 */
        const val PERM = "moe.shizuku.manager.permission.API_V23"
        const val REQ_CODE = 20251
    }
}
