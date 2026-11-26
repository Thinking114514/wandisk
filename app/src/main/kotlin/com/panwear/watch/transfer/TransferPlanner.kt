package com.panwear.watch.transfer

import java.security.MessageDigest

object TransferPlanner {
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
