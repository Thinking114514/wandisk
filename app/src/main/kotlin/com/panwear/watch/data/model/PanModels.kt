package com.panwear.watch.data.model

enum class PanCategory { FOLDER, IMAGE, VIDEO, AUDIO, DOCUMENT, ARCHIVE, OTHER }

data class PanItem(
    val fsId: Long,
    val name: String,
    val path: String,
    val isDir: Boolean,
    val size: Long,
    val modifiedAt: Long,
    val category: PanCategory,
    val thumbUrl: String? = null,
    val md5: String? = null,
)

data class PanPage(
    val items: List<PanItem>,
    val start: Int,
    val hasMore: Boolean,
)

data class QuotaInfo(
    val total: Long,
    val used: Long,
    val free: Long = (total - used).coerceAtLeast(0),
    val vipLevel: VipLevel = VipLevel.UNKNOWN,
    val vipExpireAt: Long? = null,
) {
    val usedRatio: Float get() = if (total <= 0L) 0f else (used.toDouble() / total).toFloat().coerceIn(0f, 1f)
}

enum class VipLevel { NORMAL, VIP, SVIP, UNKNOWN }

data class AccountInfo(
    val displayName: String? = null,
    val vipLevel: VipLevel = VipLevel.UNKNOWN,
)

data class ShareInfo(
    val link: String,
    val password: String?,
    val periodDays: Int,
    val shareId: String? = null,
)

data class DeviceCode(
    val deviceCode: String,
    val userCode: String,
    val verificationUrl: String,
    val qrCodeUrl: String?,
    val expiresIn: Int,
    val interval: Int,
)

sealed interface DeviceAuthState {
    data object Idle : DeviceAuthState
    data object RequestingCode : DeviceAuthState
    data class Waiting(val code: DeviceCode) : DeviceAuthState
    data object Authorized : DeviceAuthState
    data class Denied(val message: String) : DeviceAuthState
    data class Failed(val message: String, val canRetry: Boolean = true) : DeviceAuthState
}

// 登录方式：手表独立完成，不依赖手机伴侣。
// DEVICE_CODE —— openapi 设备码授权（在任意浏览器打开验证链接输入用户码）
// WATCH_WEBVIEW —— 手表内置 WebView 直接登录百度账号，捕获 BDUSS/STOKEN
enum class LoginMode { DEVICE_CODE, WATCH_WEBVIEW }

sealed interface AuthSession {
    data object Anonymous : AuthSession
    data class Cookie(
        val bduss: String,
        val stoken: String?,
        val displayName: String?,
        val vipLevel: VipLevel = VipLevel.UNKNOWN,
    ) : AuthSession
    data class OAuth(
        val accessToken: String,
        val refreshToken: String,
        val expiresAtMillis: Long,
        val displayName: String? = null,
        val vipLevel: VipLevel = VipLevel.UNKNOWN,
    ) : AuthSession
}

enum class TransferType { DOWNLOAD, UPLOAD }

enum class TransferStatus { QUEUED, RUNNING, PAUSED, COMPLETED, FAILED, CANCELLED }

data class TransferTask(
    val id: Long,
    val type: TransferType,
    val remotePath: String,
    val displayName: String,
    val localPath: String,
    val totalBytes: Long,
    val bytesDone: Long = 0,
    val status: TransferStatus = TransferStatus.QUEUED,
    val speedBytesPerSec: Long = 0,
    val error: String? = null,
    val errorAction: ErrorAction = ErrorAction.NONE,
    val createdAt: Long = System.currentTimeMillis(),
    val fsId: Long? = null,
    val sourceUri: String? = null,
)

enum class ErrorAction { NONE, RETRY, LOGIN, VERIFY }

data class UiError(
    val code: Int? = null,
    val message: String,
    val action: ErrorAction = ErrorAction.RETRY,
)

data class FavoriteRecord(
    val fsId: Long,
    val name: String,
    val path: String,
    val isDir: Boolean,
    val size: Long,
    val category: PanCategory,
    val thumbUrl: String?,
    val savedAt: Long,
)

data class RecentRecord(
    val fsId: Long,
    val name: String,
    val path: String,
    val isDir: Boolean,
    val size: Long,
    val category: PanCategory,
    val thumbUrl: String?,
    val openedAt: Long,
)
