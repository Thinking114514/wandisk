package com.panwear.watch.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * 自定义背景图的存取。
 *
 * Wear OS 没有系统文件选择器（多数固件连 DocumentsUI 都没有），
 * 所以图片统一走：选择器（MediaStore 缩略图）→ 这里解码缩放 → JPEG 落到应用私有目录。
 * 存私有目录的原因：不需要长期持有 content:// 的读取权限，卸载/清缓存也干净。
 */
object BackgroundImageStore {

    private const val DIR = "background"
    private const val FILE_PREFIX = "bg_"
    private const val FILE_EXT = ".jpg"

    /** 目标最长边：手表屏幕约 450px，1080 足够 2 倍缩放 + 旋转后不糊。 */
    private const val MAX_SIDE = 1080

    private fun dir(context: Context): File = File(context.filesDir, DIR).apply { mkdirs() }

    /**
     * 每次导入都用全新的文件名。
     *
     * 以前固定写 bg.jpg，换图后 DataStore 里的 path 没变，Compose 侧按 path 缓存的
     * rememberBgImage 不会重新解码，界面就仍显示上一张图。用时间戳命名让 path 每次变化。
     */
    private fun newFile(context: Context): File {
        val d = dir(context)
        var stamp = System.currentTimeMillis()
        var f = File(d, "$FILE_PREFIX$stamp$FILE_EXT")
        while (f.exists()) {
            stamp++
            f = File(d, "$FILE_PREFIX$stamp$FILE_EXT")
        }
        return f
    }

    /** 新图落盘成功后清掉旧背景文件（含历史版本的 bg.jpg），只保留当前这一张。 */
    private fun removeOld(context: Context, keep: File) {
        runCatching {
            dir(context).listFiles()?.forEach { f ->
                if (f.isFile && f != keep) f.delete()
            }
        }
    }

    /** 把选择器给的 content:// 图片导入私有目录，返回文件绝对路径；失败返回 null。 */
    suspend fun import(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver

            // 先只解码尺寸，避免大图直接进内存把表的内存撑爆。
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return@runCatching null

            var sample = 1
            while (max(srcW, srcH) / (sample * 2) >= MAX_SIDE * 2) sample *= 2

            val bmp = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(
                    stream,
                    null,
                    BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    },
                )
            } ?: return@runCatching null

            // 再等比缩放到 MAX_SIDE，控制显存与解码开销。
            val ratio = min(1f, MAX_SIDE.toFloat() / max(bmp.width, bmp.height))
            val scaled = if (ratio < 0.999f) {
                Bitmap.createScaledBitmap(
                    bmp,
                    (bmp.width * ratio).toInt().coerceAtLeast(1),
                    (bmp.height * ratio).toInt().coerceAtLeast(1),
                    true,
                )
            } else {
                bmp
            }

            val dst = newFile(context)
            FileOutputStream(dst).use { out -> scaled.compress(Bitmap.CompressFormat.JPEG, 92, out) }
            if (scaled !== bmp) bmp.recycle()
            scaled.recycle()
            removeOld(context, dst)

            dst.absolutePath
        }.getOrNull()
    }

    /**
     * 从本地文件导入（下载目录里的图片走这条）。
     * 不走 content:// 是因为应用专属外部目录本身免权限，直接读文件更稳。
     */
    suspend fun importFile(context: Context, src: File): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(src.absolutePath, bounds)
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return@runCatching null

            var sample = 1
            while (max(srcW, srcH) / (sample * 2) >= MAX_SIDE * 2) sample *= 2

            val bmp = BitmapFactory.decodeFile(
                src.absolutePath,
                BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                },
            ) ?: return@runCatching null

            val ratio = min(1f, MAX_SIDE.toFloat() / max(bmp.width, bmp.height))
            val scaled = if (ratio < 0.999f) {
                Bitmap.createScaledBitmap(
                    bmp,
                    (bmp.width * ratio).toInt().coerceAtLeast(1),
                    (bmp.height * ratio).toInt().coerceAtLeast(1),
                    true,
                )
            } else {
                bmp
            }

            val dst = newFile(context)
            FileOutputStream(dst).use { out -> scaled.compress(Bitmap.CompressFormat.JPEG, 92, out) }
            if (scaled !== bmp) bmp.recycle()
            scaled.recycle()
            removeOld(context, dst)

            dst.absolutePath
        }.getOrNull()
    }

    /** 读取已保存的背景图（按需降采样），失败返回 null。 */
    fun load(path: String): ImageBitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val longest = max(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return@runCatching null

        var sample = 1
        while (longest / (sample * 2) >= 1600) sample *= 2

        BitmapFactory.decodeFile(
            path,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        )?.asImageBitmap()
    }.getOrNull()

    fun delete(context: Context) {
        runCatching {
            dir(context).listFiles()?.forEach { if (it.isFile) it.delete() }
        }
    }
}
