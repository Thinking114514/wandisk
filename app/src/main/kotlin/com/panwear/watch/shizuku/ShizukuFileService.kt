package com.panwear.watch.shizuku

import androidx.annotation.Keep
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.system.exitProcess

/**
 * 运行在 Shizuku user service 进程（shell/root 身份）的文件访问服务。
 *
 * @Keep 必须保留：Shizuku 通过类名反射实例化该类，R8 混淆后类名会变导致找不到。
 * 注意：此进程不是合法 Android 应用进程，不能用 Context/ContentResolver 等，
 * 只能用纯 java.io 文件 API —— 这正好满足列目录/复制文件的需求。
 */
@Keep
class ShizukuFileService @Keep constructor() : IFileService.Stub() {

    /**
     * Shizuku v13 优先尝试带 Context 的构造函数，旧服务端用无参构造。
     * Context 在无 UI 的 user service 进程不可用，这里不接受也不使用它。
     */
    @Keep constructor(@Suppress("UNUSED_PARAMETER") context: android.content.Context) : this()

    init {
        // 诊断标记：user service 进程由 shell/root 身份启动，能写 /data/local/tmp。
        // 若诊断日志里没有这条标记文件，说明进程根本没起来（Application.onCreate 崩溃或系统拦截）。
        runCatching {
            File("/data/local/tmp/panwear_fs_started").writeText(
                "uid=${android.os.Process.myUid()} pid=${android.os.Process.myPid()} t=${System.currentTimeMillis()}"
            )
        }
    }

    override fun listDir(path: String): String {
        val arr = JSONArray()
        runCatching {
            val dir = File(path)
            val files = dir.listFiles() ?: return arr.toString()
            files
                .filter { !it.name.startsWith(".") }
                .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
                .forEach { f ->
                    val o = JSONObject()
                    o.put("name", f.name)
                    o.put("path", f.absolutePath)
                    o.put("isDir", f.isDirectory)
                    o.put("size", if (f.isDirectory) 0L else f.length())
                    o.put("canRead", f.canRead())
                    arr.put(o)
                }
        }
        return arr.toString()
    }

    override fun copyToAppReadable(src: String, dest: String): Boolean = runCatching {
        val from = File(src)
        val to = File(dest)
        to.parentFile?.mkdirs()
        FileInputStream(from).use { input ->
            FileOutputStream(to).use { out ->
                val buf = ByteArray(256 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                }
                out.flush()
            }
        }
        to.exists() && to.length() > 0
    }.getOrDefault(false)

    override fun readText(path: String, maxBytes: Int): String = runCatching {
        val f = File(path)
        if (!f.exists() || f.length() > 10 * 1024 * 1024) return@runCatching ""
        FileInputStream(f).use { input ->
            val bytes = ByteArray(maxBytes.coerceIn(1, 1024 * 1024))
            val n = input.read(bytes)
            if (n <= 0) "" else String(bytes, 0, n, Charsets.UTF_8)
        }
    }.getOrDefault("")

    override fun deleteFile(path: String): Boolean = runCatching {
        val f = File(path)
        if (f.isDirectory) false else f.delete()
    }.getOrDefault(false)

    override fun uid(): Int = android.os.Process.myUid()

    /**
     * Shizuku 解绑时用于结束 user service 进程。文档约定事务码 16777115（AIDL 侧写 16777114）。
     */
    override fun onTransact(code: Int, data: android.os.Parcel, reply: android.os.Parcel?, flags: Int): Boolean {
        if (code == 16777115) {
            exitProcess(0)
            return true
        }
        return super.onTransact(code, data, reply, flags)
    }
}
