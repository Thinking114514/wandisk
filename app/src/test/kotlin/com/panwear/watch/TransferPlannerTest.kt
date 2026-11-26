package com.panwear.watch

import com.panwear.watch.transfer.TransferPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferPlannerTest {
    @Test fun `chunk offsets cover whole file`() {
        val ranges = TransferPlanner.chunkOffsets(10_000_000L, 4L * 1024 * 1024)
        assertEquals(3, ranges.size)
        assertEquals(0L, ranges.first().first)
        assertEquals(9_999_999L, ranges.last().last)
        assertEquals(0L, ranges.first().first)
    }

    @Test fun `md5 hex is 32 lowercase chars`() {
        val h = TransferPlanner.md5Hex("hello".toByteArray())
        assertEquals(32, h.length)
        assertTrue(h.all { it in '0'..'9' || it in 'a'..'f' })
    }
}
