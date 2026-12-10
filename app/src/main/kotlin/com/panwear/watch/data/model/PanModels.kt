package com.panwear.watch.data.model

enum class PanCategory { FOLDER, IMAGE, VIDEO, AUDIO, DOCUMENT, ARCHIVE, OTHER }

/** 压缩包内的一条文件条目（来自 /api/zipfile/list）。 */
data class ArchiveEntry(
    val name: String,
    val subpath: String,
    val isDir: Boolean,
    val size: Long,
)

/** 云端解压任务状态。 */
data class UnzipTask(
    val taskId: Long,
    val status: String, // pending / running / success / failed
    val progress: Int = 0,
    val error: String? = null,
)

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
    val avatarUrl: String? = null,
    val vipLevel: VipLevel = VipLevel.UNKNOWN,
)

data class ShareInfo(
    val link: String,
    val password: String?,
    val periodDays: Int,
    val shareId: String? = null,
)

/** 我的分享列表条目（管理分享页）。 */
data class ShareRecord(
    val shareId: Long,
    /** 分享的文件路径（typicalPath）。 */
    val path: String,
    /** 完整分享链接（不含提取码）。 */
    val link: String,
    /** 提取码（接口按需返回，可能为 null）。 */
    val pwd: String? = null,
    /** 过期时间戳（秒），0 表示永久。 */
    val expiredTime: Long = 0,
    /** 浏览次数。 */
    val viewCount: Int = 0,
) {
    val isExpired: Boolean get() = expiredTime in 1..System.currentTimeMillis() / 1000
    val fileName: String get() = path.trimEnd('/').substringAfterLast('/').ifBlank { path }
}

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
