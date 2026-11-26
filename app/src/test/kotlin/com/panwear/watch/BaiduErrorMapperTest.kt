package com.panwear.watch

import com.panwear.watch.data.model.ErrorAction
import com.panwear.watch.data.remote.BaiduErrorMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BaiduErrorMapperTest {
    @Test fun `-6 maps to login action`() {
        val e = BaiduErrorMapper.fromErrno(-6)
        assertEquals(ErrorAction.LOGIN, e.action)
        assertTrue(e.message.contains("登录"))
    }

    @Test fun `risk control codes map to login`() {
        for (c in listOf(31045, 31066)) {
            assertEquals(ErrorAction.LOGIN, BaiduErrorMapper.fromErrno(c).action)
        }
    }

    @Test fun `captcha code maps to verify`() {
        assertEquals(ErrorAction.VERIFY, BaiduErrorMapper.fromErrno(-62).action)
    }

    @Test fun `http 401 maps to login`() {
        assertEquals(ErrorAction.LOGIN, BaiduErrorMapper.fromHttp(401).action)
    }

    @Test fun `5xx is retryable`() {
        val e = BaiduErrorMapper.fromHttp(503)
        assertTrue(e.retryable)
        assertEquals(ErrorAction.RETRY, e.action)
    }
}
