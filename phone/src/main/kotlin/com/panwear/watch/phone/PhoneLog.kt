package com.panwear.watch.phone

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 手机端诊断日志：写入 filesDir/phone_login_log.txt，供主界面「查看日志」读取/导出。
 * 只记录流程节点与 cookie 键名，绝不写入 BDUSS/STOKEN 的值（避免凭证明文落盘）。
 * 追加写，超过上限时截断保留最近的记录。
 */
object PhoneLog {
    private const val FILE_NAME = "phone_login_log.txt"
    private const val MAX_CHARS = 64_000
    private val stamp = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.getDefault())

    private fun file(ctx: Context): File = File(ctx.filesDir, FILE_NAME)

    @Synchronized
    fun d(ctx: Context, msg: String) {
        runCatching {
            val f = file(ctx)
            val line = "${stamp.format(Date())} $msg\n"
            val prev = if (f.exists()) f.readText() else ""
            val next = prev + line
            f.writeText(if (next.length > MAX_CHARS) next.takeLast(MAX_CHARS) else next)
        }
    }

    fun read(ctx: Context): String = runCatching {
        val f = file(ctx)
        if (!f.exists()) "（暂无日志）" else f.readText().ifBlank { "（暂无日志）" }
    }.getOrDefault("（读取日志失败）")

    fun clear(ctx: Context) {
        runCatching { file(ctx).writeText("") }
    }
}
