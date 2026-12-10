package com.panwear.watch.transfer

import java.security.MessageDigest

object TransferPlanner {
    /**
     * 百度 superfile2（分片上传）要求每片 >= 4MB（最后一片除外），
     * 分片小于 4MB 会被服务端拒绝：error_code=31299 "Invalid param size"。
     *
     * 因此 4MB 是唯一稳定可用的分片大小，也是百度网页端/官方客户端的默认值。
     * - setting <= 0 表示「自动」：按文件大小决策，统一采用标准 4MB。
     * - 手动指定的值若小于 4MB，强制抬到 4MB，避免旧设置里的 1M 再次踩坑。
     */
    fun effectiveChunkSizeBytes(settingMb: Int, totalBytes: Long): Long {
        val chosen = if (settingMb <= 0) 4 else settingMb
        val safeMb = if (chosen < 4) 4 else chosen
        return safeMb * 1024L * 1024L
    }

    fun chunkOffsets(total: Long, chunkSizeBytes: Long): List<LongRange> {
        if (total <= 0L) return listOf(0L..0L)
        val ranges = mutableListOf<LongRange>()
        var start = 0L
        while (start < total) {
            val end = minOf(start + chunkSizeBytes - 1, total - 1)
            ranges.add(start..end)
            start = end + 1
        }
        return ranges
    }

    fun md5Hex(bytes: ByteArray): String = MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }

    fun chunkMd5s(source: (Long, Int) -> ByteArray, total: Long, chunkSizeBytes: Long): List<String> =
        chunkOffsets(total, chunkSizeBytes).map { range ->
            val len = (range.last - range.first + 1).toInt()
            md5Hex(source(range.first, len))
        }
}
