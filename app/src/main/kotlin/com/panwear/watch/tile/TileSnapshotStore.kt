package com.panwear.watch.tile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.wear.tiles.TileService
import com.panwear.watch.data.model.VipLevel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.nio.ByteBuffer
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 系统 Tile 的本地快照缓存。
 *
 * Tile 是系统短命服务、有严格超时，绝不能在 onTileRequest 里联网或做重 IO。
 * 所以在主页刷新（有网络、有协程）时把「昵称 / VIP / 容量 / 头像」写到这里，
 * Tile 只读这份本地快照构建布局。头像下载后转成 RGB_565 字节落盘，
 * 与官方 sample 的 Bitmap.toImageResource() 处理方式一致。
 */
@Singleton
class TileSnapshotStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val prefs = context.getSharedPreferences("tile_snapshot", Context.MODE_PRIVATE)
    private val avatarFile = File(context.filesDir, "tile_avatar.bin")
    private val http = OkHttpClient()

    data class Snapshot(
        val displayName: String?,
        val vipLevel: VipLevel,
        val used: Long,
        val total: Long,
        val avatarBytes: ByteArray?,
        val avatarW: Int,
        val avatarH: Int,
        /** 最近打开的文件名（最多 3 个），由主页/浏览页写入快照，供系统 Tile 展示。 */
        val recentNames: List<String>,
    )

    fun load(): Snapshot = Snapshot(
        displayName = prefs.getString(KEY_NAME, null),
        vipLevel = runCatching { VipLevel.valueOf(prefs.getString(KEY_VIP, null) ?: "UNKNOWN") }
            .getOrDefault(VipLevel.UNKNOWN),
        used = prefs.getLong(KEY_USED, -1L),
        total = prefs.getLong(KEY_TOTAL, -1L),
        avatarBytes = if (avatarFile.exists()) runCatching { avatarFile.readBytes() }.getOrNull() else null,
        avatarW = prefs.getInt(KEY_AVATAR_W, 0),
        avatarH = prefs.getInt(KEY_AVATAR_H, 0),
        // 用控制字符 U+0001 分隔：正常文件名不可能包含它，避免与常见分隔符冲突。
        recentNames = prefs.getString(KEY_RECENTS, null)
            ?.split('\u0001')?.map { it.trim() }?.filter { it.isNotEmpty() }?.take(3)
            ?: emptyList(),
    )

    /** 保存最近打开的文件名（最多 3 个），并请求 Tile 刷新。 */
    fun saveRecents(names: List<String>) {
        val kept = names.filter { it.isNotBlank() }.take(3)
        prefs.edit().putString(KEY_RECENTS, kept.joinToString("\u0001")).apply()
        requestRefresh()
    }

    fun saveAccount(displayName: String?, vip: VipLevel) {
        prefs.edit()
            .putString(KEY_NAME, displayName)
            .putString(KEY_VIP, vip.name)
            .apply()
    }

    fun saveQuota(used: Long, total: Long) {
        prefs.edit()
            .putLong(KEY_USED, used)
            .putLong(KEY_TOTAL, total)
            .apply()
    }

    /** 下载头像并转成定长 RGB_565 字节（方形，最大 96px），落盘供 Tile 读取。 */
    suspend fun downloadAvatar(url: String?) {
        if (url.isNullOrBlank()) return
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder().url(url).build()
                val resp = http.newCall(req).execute()
                resp.use { r ->
                    if (!r.isSuccessful) return@withContext
                    val body = r.body?.bytes() ?: return@withContext
                    val src = BitmapFactory.decodeByteArray(body, 0, body.size) ?: return@withContext
                    val size = 96.coerceAtMost(src.width).coerceAtMost(src.height)
                    val sq = cropSquare(src, size)
                    val rgb = sq.copy(Bitmap.Config.RGB_565, false)
                    val buf = ByteBuffer.allocate(rgb.byteCount)
                    rgb.copyPixelsToBuffer(buf)
                    avatarFile.writeBytes(buf.array())
                    prefs.edit()
                        .putInt(KEY_AVATAR_W, rgb.width)
                        .putInt(KEY_AVATAR_H, rgb.height)
                        .apply()
                    if (src !== sq) src.recycle()
                    sq.recycle()
                    rgb.recycle()
                }
            }
        }
    }

    private fun cropSquare(src: Bitmap, size: Int): Bitmap {
        val side = size.coerceAtMost(src.width).coerceAtMost(src.height)
        val x = (src.width - side) / 2
        val y = (src.height - side) / 2
        return Bitmap.createBitmap(src, x, y, side, side)
    }

    /** 通知系统重新拉取 Tile（快照更新后调用）。 */
    fun requestRefresh() {
        try {
            TileService.getUpdater(context).requestUpdate(PanTileService::class.java)
        } catch (_: Throwable) {
            // 个别固件上 Tile updater 不可用，忽略即可，不影响 App 主流程。
        }
    }

    private companion object {
        const val KEY_NAME = "name"
        const val KEY_VIP = "vip"
        const val KEY_USED = "used"
        const val KEY_TOTAL = "total"
        const val KEY_AVATAR_W = "avatar_w"
        const val KEY_AVATAR_H = "avatar_h"
        const val KEY_RECENTS = "recents"
    }
}
