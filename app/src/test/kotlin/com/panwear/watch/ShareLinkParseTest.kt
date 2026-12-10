package com.panwear.watch

import androidx.test.core.app.ApplicationProvider
import com.panwear.watch.data.remote.BaiduShareGuestApi
import com.panwear.watch.util.ApiLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 免登录分享：链接解析与 seckey 解码的纯逻辑测试（不发网络请求）。
 */
@RunWith(RobolectricTestRunner::class)
class ShareLinkParseTest {

    private val api = BaiduShareGuestApi(
        ApiLog(ApplicationProvider.getApplicationContext()),
        com.panwear.watch.data.local.TokenStore(ApplicationProvider.getApplicationContext()),
    )

    private fun parse(s: String) = api.parseLink(s)

    @Test
    fun `完整链接带pwd`() {
        val (key, pwd) = parse("https://pan.baidu.com/s/1AbCdefGhijKLMnop?pwd=5bkc")
        assertEquals("AbCdefGhijKLMnop", key)
        assertEquals("5bkc", pwd)
    }

    @Test
    fun `完整链接无pwd`() {
        val (key, pwd) = parse("https://pan.baidu.com/s/1AbCdefGhijKLMnop 提取码：8xqz")
        assertEquals("AbCdefGhijKLMnop", key)
        assertEquals("8xqz", pwd)
    }

    @Test
    fun `share_init_短链形式`() {
        val (key, pwd) = parse("https://pan.baidu.com/share/init?surl=1AbCdEf12345")
        assertEquals("AbCdEf12345", key)
        assertNull(pwd)
    }

    @Test
    fun `纯key输入`() {
        val (key, pwd) = parse("AbCdefGhijKLMnop")
        assertEquals("AbCdefGhijKLMnop", key)
        assertNull(pwd)
    }

    @Test
    fun `中文提取码标签`() {
        val (key, pwd) = parse("链接 https://pan.baidu.com/s/1ZzzzYyyyXxxxWwww 密码: ab12")
        assertEquals("ZzzzYyyyXxxxWwww", key)
        assertEquals("ab12", pwd)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `垃圾文本报错`() {
        parse("这不是一个链接")
    }

    @Test
    fun `seckey还原randsk候选`() {
        // wxlist 返回的 seckey 是 base64url 变体：= 写成 ~、+ 写成 -、/ 写成 _
        // Alist 官方驱动直接发原始 seckey（带 ~）；候选按序：原文 → 替换版(=) → URL编码版(%3D)
        val cands = api.seckeyCandidates("b2s~")
        assertEquals("b2s~", cands.first())
        assertEquals("b2s=", cands[1])
        // 真实形态：随机 randsk，~ 结尾
        val real = api.seckeyCandidates("gfM2YnUDl5hRe3VXIoZX6XT5YHPwmsME13R8rDATUc8~")
        assertEquals(
            "gfM2YnUDl5hRe3VXIoZX6XT5YHPwmsME13R8rDATUc8=",
            real[1]
        )
        // URL 编码版候选存在且 %3D 结尾
        assertEquals(
            "gfM2YnUDl5hRe3VXIoZX6XT5YHPwmsME13R8rDATUc8%3D",
            real.last()
        )
        // 候选去重且绝不为空
        assert(api.seckeyCandidates("!!!not-base64").isNotEmpty())
    }

    @Test
    fun `任务编码往返一致`() {
        val encoded = api.encodeShareTask("AbCdEf", "5bkc", 123456L, 789L, "b2s~", 42L)
        assert(encoded.startsWith("share://d?"))
        // 通过 resolveShareDownloadLink 的解析逻辑校验（会失败在 network，只验证参数不缺失）
        val query = encoded.removePrefix("share://d?")
        val params = query.split('&').associate {
            val i = it.indexOf('=')
            it.take(i) to java.net.URLDecoder.decode(it.substring(i + 1), "UTF-8")
        }
        assertEquals("AbCdEf", params["surl"])
        assertEquals("5bkc", params["pwd"])
        assertEquals("123456", params["shareid"])
        assertEquals("789", params["uk"])
        assertEquals("b2s~", params["seckey"])
        assertEquals("42", params["fsid"])
    }

    @Test
    fun `分享页bdstoken提取`() {
        // 真实页面形态：locals.mset({...,"bdstoken":"ee0c65ff4d3c1b1d07359ef590d18baa",...})
        val html = """locals.mset({"csrf":"7bIpMCZZ","uk":0,"loginstate":0,
            "bdstoken":"ee0c65ff4d3c1b1d07359ef590d18baa","now":"2026-12-07T01:18:52.498Z"});"""
        assertEquals("ee0c65ff4d3c1b1d07359ef590d18baa", BaiduShareGuestApi.extractBdstoken(html))
        // 单引号/带空格变体
        assertEquals("abc123abc123abc123abc123abc123ab", BaiduShareGuestApi.extractBdstoken("bdstoken : 'abc123abc123abc123abc123abc123ab'"))
        // 提取不到时返回空串，绝不为 null
        assertEquals("", BaiduShareGuestApi.extractBdstoken("<html>无凭证</html>"))
    }
}
