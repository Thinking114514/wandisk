package com.panwear.watch

import android.graphics.Bitmap
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.panwear.watch.ui.components.BgSpec
import com.panwear.watch.ui.components.GlassAlertDialog
import com.panwear.watch.ui.components.GlassDialogSurface
import com.panwear.watch.ui.components.JellyButton as Button
import com.panwear.watch.ui.components.LocalBgSpec
import com.panwear.watch.ui.components.OptionsMenu
import com.panwear.watch.ui.components.RoundToastCard
import com.panwear.watch.ui.components.ScreenShapeOnboardingDialog
import com.panwear.watch.ui.components.iosPress
import com.panwear.watch.ui.theme.Coral
import com.panwear.watch.ui.theme.PanWearTheme
import com.panwear.watch.ui.theme.ScreenShape
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * 弹层离屏截图（开发辅助，不做断言）：
 * 用 Robolectric 原生图形把真实 Compose 弹层渲染成 PNG，供人工核对自定义背景 + 液态玻璃效果。
 * 运行时只跑本类，输出到 /workspace/弹层截图/。
 */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w227dp-h227dp-notround-watch-xhdpi")
class DialogScreenshotTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir = File("/workspace/弹层截图").apply { mkdirs() }

    private val bgPath: String by lazy {
        File(javaClass.classLoader!!.getResource("bg_shot.png")!!.toURI()).absolutePath
    }

    private fun settle() {
        // 背景图在 Dispatchers.IO 解码，多等几轮让它回主线程重组。
        repeat(8) {
            Thread.sleep(60)
            rule.mainClock.advanceTimeBy(80)
            rule.waitForIdle()
        }
    }

    private fun shoot(name: String) {
        settle()
        // captureToImage 依赖真机绘制回调（Robolectric 下会超时），这里直接把窗口 decorView
        // 软件绘制到 Bitmap。弹层是独立 Dialog 窗口，优先取它。
        val view: android.view.View = org.robolectric.shadows.ShadowDialog.getLatestDialog()
            ?.takeIf { it.isShowing }
            ?.window?.decorView
            ?: rule.activity.window.decorView
        val dm = view.resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        if (view.width != w || view.height != h) {
            view.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, w, h)
        }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.draw(SafeCanvas(bmp))
        File(outDir, "$name.png").outputStream().use {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        Log.i("Shot", "$name saved ${bmp.width}x${bmp.height} view=${view.javaClass.simpleName}")
    }

    @Test fun batchMenu() {
        val spec = BgSpec(path = bgPath)
        rule.setContent {
            PanWearTheme {
                CompositionLocalProvider(LocalBgSpec provides spec) {
                    OptionsMenu(
                        visible = true,
                        title = "批量操作（已选 3 项）",
                        options = listOf(
                            "全选（12 项）" to {},
                            "删除到回收站" to {},
                            "下载" to {},
                            "分享" to {},
                            "重命名" to {},
                            "移动" to {},
                            "复制" to {},
                        ),
                        onDismiss = {},
                    )
                }
            }
        }
        shoot("01-批量操作菜单")
    }

    @Test fun tierMenu() {
        val spec = BgSpec(path = bgPath)
        rule.setContent {
            PanWearTheme {
                CompositionLocalProvider(LocalBgSpec provides spec) {
                    OptionsMenu(
                        visible = true,
                        title = "性能档位（降低功耗）",
                        options = listOf(
                            "完整·全部效果" to {},
                            "均衡·关折射" to {},
                            "省电·关折射与模糊" to {},
                        ),
                        onDismiss = {},
                    )
                }
            }
        }
        shoot("02-性能档位菜单")
    }

    @Test fun deleteDialog() {
        val spec = BgSpec(path = bgPath)
        rule.setContent {
            PanWearTheme {
                CompositionLocalProvider(LocalBgSpec provides spec) {
                    GlassAlertDialog(
                        visible = true,
                        onDismissRequest = {},
                        title = { Text("删除到回收站") },
                        text = { Text("确认删除已选 3 项？") },
                        confirmButton = {
                            Button(onClick = {}, modifier = Modifier.iosPress()) { Text("确认") }
                        },
                        dismissButton = {
                            Button(onClick = {}, modifier = Modifier.iosPress()) { Text("取消") }
                        },
                    )
                }
            }
        }
        shoot("03-删除确认弹窗")
    }

    @Test fun cancelShareDialog() {
        val spec = BgSpec(path = bgPath)
        rule.setContent {
            PanWearTheme {
                CompositionLocalProvider(LocalBgSpec provides spec) {
                    GlassAlertDialog(
                        visible = true,
                        onDismissRequest = {},
                        title = { Text("取消分享？", color = Coral) },
                        text = {
                            Text(
                                "产品设计图.zip\n取消后链接立即失效",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        confirmButton = {
                            Button(onClick = {}, modifier = Modifier.iosPress()) {
                                Text("确认取消", color = Coral)
                            }
                        },
                    )
                }
            }
        }
        shoot("04-取消分享弹窗")
    }

    @Test fun screenShapeDialog() {
        val spec = BgSpec(path = bgPath)
        rule.setContent {
            PanWearTheme {
                CompositionLocalProvider(LocalBgSpec provides spec) {
                    ScreenShapeOnboardingDialog(detected = ScreenShape.ROUND, onConfirm = {})
                }
            }
        }
        shoot("05-屏幕形状引导弹窗")
    }

    @Test fun updateDialog() {
        val spec = BgSpec(path = bgPath)
        rule.setContent {
            PanWearTheme {
                CompositionLocalProvider(LocalBgSpec provides spec) {
                    androidx.wear.compose.material3.Dialog(visible = true, onDismissRequest = {}) {
                        GlassDialogSurface {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                            ) {
                                Text("发现新版本 · v2.4.53", style = MaterialTheme.typography.titleSmall)
                                androidx.compose.foundation.layout.Spacer(Modifier.padding(3.dp))
                                Text(
                                    "包含若干改进与问题修复。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = com.panwear.watch.ui.theme.TextMuted,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                androidx.compose.foundation.layout.Spacer(Modifier.padding(5.dp))
                                com.panwear.watch.ui.components.PanChip(
                                    text = "立即下载",
                                    iconRes = R.drawable.ic_win11_download,
                                    selected = true,
                                    onClick = {},
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                androidx.compose.foundation.layout.Spacer(Modifier.padding(3.dp))
                                com.panwear.watch.ui.components.PanChip(
                                    text = "稍后再说",
                                    onClick = {},
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }
        shoot("06-发现新版本弹窗")
    }

    @Test fun toastCard() {
        val spec = BgSpec(path = bgPath)
        rule.setContent {
            PanWearTheme {
                CompositionLocalProvider(LocalBgSpec provides spec) {
                    GlassDialogSurface {
                        RoundToastCard(onDismiss = {}) {
                            Text("分享成功", color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
        shoot("07-结果提示卡片")
    }

    @Test fun legalConsentDialog() {
        val spec = BgSpec(path = bgPath)
        rule.setContent {
            PanWearTheme {
                CompositionLocalProvider(LocalBgSpec provides spec) {
                    GlassAlertDialog(
                        visible = true,
                        onDismissRequest = {},
                        title = { Text("用户协议与隐私政策") },
                        text = {
                            Column {
                                Text(
                                    "本应用是第三方非官方百度网盘客户端，与百度公司无关联，免费、无广告。\n\n" +
                                        "登录需自行提供 BDUSS / STOKEN（等同登录态），仅加密保存在本机，不上传任何服务器。\n\n" +
                                        "接口非官方开放，可能失效或触发风控，建议用小号；请遵守网盘协议与法律法规，使用风险自负。",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                androidx.compose.foundation.layout.Spacer(Modifier.padding(3.dp))
                                Text(
                                    "继续使用前，请阅读并同意《用户服务协议》和《隐私政策》。",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                com.panwear.watch.ui.components.PanChip(
                                    text = "查看协议全文",
                                    iconRes = R.drawable.ic_win11_globe,
                                    onClick = {},
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        },
                        confirmButton = { Button(onClick = {}, modifier = Modifier.iosPress()) { Text("同意并继续") } },
                        dismissButton = { Button(onClick = {}, modifier = Modifier.iosPress()) { Text("不同意并退出") } },
                    )
                }
            }
        }
        shoot("08-首次启动协议同意弹窗")
    }

    @Test fun legalScreen() {
        val spec = BgSpec(path = bgPath)
        rule.setContent {
            PanWearTheme {
                CompositionLocalProvider(LocalBgSpec provides spec) {
                    com.panwear.watch.ui.screens.LegalScreen(onBack = {})
                }
            }
        }
        settle()
        // 资产在 IO 线程读取，多等几轮
        settle()
        shoot("09-法律与协议页")
    }
}

/**
 * 软件 Canvas 不支持 AGSL RuntimeShader（高光/折射都在用），Robolectric 会直接抛异常。
 * 截图时遇到这种 paint 就把 shader 摘掉按纯色重画——布局、背景、模糊以外的玻璃底仍在，
 * 足以核对弹层的背景铺设与布局。
 */
private class SafeCanvas(bitmap: Bitmap) : android.graphics.Canvas(bitmap) {
    private inline fun guard(paint: android.graphics.Paint, block: () -> Unit) {
        try {
            block()
        } catch (e: IllegalArgumentException) {
            if (paint.shader != null) {
                paint.shader = null
                block()
            } else throw e
        }
    }

    override fun drawRect(left: Float, top: Float, right: Float, bottom: Float, paint: android.graphics.Paint) {
        guard(paint) { super.drawRect(left, top, right, bottom, paint) }
    }

    override fun drawRect(rect: android.graphics.RectF, paint: android.graphics.Paint) {
        guard(paint) { super.drawRect(rect, paint) }
    }

    override fun drawRect(rect: android.graphics.Rect, paint: android.graphics.Paint) {
        guard(paint) { super.drawRect(rect, paint) }
    }

    override fun drawRoundRect(left: Float, top: Float, right: Float, bottom: Float, rx: Float, ry: Float, paint: android.graphics.Paint) {
        guard(paint) { super.drawRoundRect(left, top, right, bottom, rx, ry, paint) }
    }

    override fun drawRoundRect(rect: android.graphics.RectF, rx: Float, ry: Float, paint: android.graphics.Paint) {
        guard(paint) { super.drawRoundRect(rect, rx, ry, paint) }
    }

    override fun drawPath(path: android.graphics.Path, paint: android.graphics.Paint) {
        guard(paint) { super.drawPath(path, paint) }
    }

    override fun drawCircle(cx: Float, cy: Float, radius: Float, paint: android.graphics.Paint) {
        guard(paint) { super.drawCircle(cx, cy, radius, paint) }
    }

    override fun drawOval(left: Float, top: Float, right: Float, bottom: Float, paint: android.graphics.Paint) {
        guard(paint) { super.drawOval(left, top, right, bottom, paint) }
    }

    override fun drawOval(rect: android.graphics.RectF, paint: android.graphics.Paint) {
        guard(paint) { super.drawOval(rect, paint) }
    }

    override fun drawArc(left: Float, top: Float, right: Float, bottom: Float, startAngle: Float, sweepAngle: Float, useCenter: Boolean, paint: android.graphics.Paint) {
        guard(paint) { super.drawArc(left, top, right, bottom, startAngle, sweepAngle, useCenter, paint) }
    }

    override fun drawText(text: CharSequence, start: Int, end: Int, x: Float, y: Float, paint: android.graphics.Paint) {
        guard(paint) { super.drawText(text, start, end, x, y, paint) }
    }

    override fun drawText(text: String, x: Float, y: Float, paint: android.graphics.Paint) {
        guard(paint) { super.drawText(text, x, y, paint) }
    }
}
