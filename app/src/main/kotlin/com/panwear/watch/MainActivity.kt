package com.panwear.watch

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import androidx.wear.ambient.AmbientLifecycleObserver
import androidx.wear.compose.material3.AppScaffold
import com.panwear.watch.data.local.SettingsRepository
import com.panwear.watch.ui.components.LocalBouncy
import com.panwear.watch.ui.components.LocalButtonGlass
import com.panwear.watch.ui.i18n.AppLang
import com.panwear.watch.ui.i18n.setUiLanguage
import com.panwear.watch.ui.components.glassBlurScale
import com.panwear.watch.ui.components.glassPerfTier
import com.panwear.watch.ui.components.LocalGlassAmount
import com.panwear.watch.ui.components.LocalLiquidGlass
import com.panwear.watch.ui.components.BgSpec
import com.panwear.watch.ui.components.LocalBgSpec
import com.panwear.watch.ui.components.LocalUiMotion
import com.panwear.watch.ui.components.RoundToastHost
import com.panwear.watch.ui.components.ScreenShapeOnboardingDialog
import com.panwear.watch.ui.navigation.PanNavHost
import com.panwear.watch.ui.theme.AmbientState
import com.panwear.watch.ui.theme.LocalIsWatch
import com.panwear.watch.ui.theme.LocalScreenShape
import com.panwear.watch.ui.theme.PanWearTheme
import com.panwear.watch.ui.theme.applyAccent
import com.panwear.watch.ui.theme.detectScreenShape
import com.panwear.watch.ui.theme.resolveScreenShape
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var settingsRepository: SettingsRepository

    // 从系统 Tile 点击进来时携带的目标（browse/search/transfers/capacity）。
    // 用 mutableStateOf 让 Composable 能观察到后续 onNewIntent 带来的更新。
    private val tileTarget = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tileTarget.value = intent?.getStringExtra("tile_target")
        // singleTask：Activity 已在前台时点击 Tile 会走 onNewIntent 而非 onCreate。
        // AmbientLifecycleObserver 依赖手表的 com.google.android.wearable 共享库，手机上
        // 注册后会在生命周期回调里抛 IllegalStateException（Could not find wearable shared
        // library classes）导致启动即崩，且 runCatching 捕获不到异步回调里的异常。
        // 因此只在真正的手表设备上启用 AOD 监听。
        val isWatchDevice = packageManager.hasSystemFeature(PackageManager.FEATURE_WATCH)
        if (isWatchDevice) {
            runCatching {
                lifecycle.addObserver(
                    AmbientLifecycleObserver(this, object : AmbientLifecycleObserver.AmbientLifecycleCallback {
                        override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) { AmbientState.set(true) }
                        override fun onExitAmbient() { AmbientState.set(false) }
                    })
                )
            }
        }
        setContent {
            // 莫奈取色 / 自定义强调色：随设置实时应用，全局（芯片/按钮/标题等）立即变色。
            val settings by settingsRepository.settings.collectAsStateWithLifecycle(initialValue = null)
            val context = LocalContext.current
            LaunchedEffect(settings?.accentColor) { applyAccent(settings?.accentColor, context) }
            // 玻璃模糊强度：把存下来的值同步进全局状态（设置页拖动时改的是同一份内存值）。
            LaunchedEffect(settings?.glassBlur) {
                glassBlurScale.floatValue = settings?.glassBlur ?: 1f
            }
            // 性能档位：把存下来的档位同步进全局状态（设置页改档时也走这里，各玻璃组件即时重绘）。
            LaunchedEffect(settings?.glassPerfTier) {
                glassPerfTier.value = settings?.glassPerfTier ?: "full"
            }
            // 液态玻璃开关的显现程度：用 spring 把布尔开关平滑驱动到 0/1，
            // 所有玻璃组件按它做实心↔玻璃交叉淡化，切换不再瞬间跳变。
            // 阻尼略高、刚度中低，过渡约 0.4s，柔和但不拖沓。
            // ⚠️ 必须经 CompositionLocal 下发（在组合期读取本值），不能用 SideEffect 写全局状态：
            // 那样动画推进时不会重组、全局值会卡在第一帧（见 LocalGlassAmount 注释）。
            val glassTarget = if (settings?.liquidGlassEnabled == true) 1f else 0f
            val glassAnim by animateFloatAsState(
                targetValue = glassTarget,
                animationSpec = spring(
                    stiffness = Spring.StiffnessMediumLow,
                    dampingRatio = 0.92f,
                ),
                label = "glassAmount",
            )
            // 界面语言：写进全局 Snapshot 状态，所有调用 tx(...) 的地方会自动重组。
            LaunchedEffect(settings?.language) {
                setUiLanguage(AppLang.of(settings?.language))
            }

            // 屏幕形状：系统自动检测 + 设置里手动覆盖，结果下发给所有屏幕（方屏用紧凑 padding）。
            val detected = remember { detectScreenShape(context) }
            val shape = resolveScreenShape(settings?.screenShapeMode ?: "auto", detected)
            val scope = rememberCoroutineScope()

            CompositionLocalProvider(
                LocalIsWatch provides isWatchDevice,
                LocalScreenShape provides shape,
                LocalBouncy provides (settings?.bouncyEnabled ?: false),
                LocalUiMotion provides (settings?.uiMotionEnabled ?: false),
                LocalLiquidGlass provides (settings?.liquidGlassEnabled ?: false),
                LocalGlassAmount provides glassAnim,
                // 按钮/滑块/开关的玻璃跟随液态玻璃总开关，两者已合并为一个。
                LocalButtonGlass provides (settings?.liquidGlassEnabled ?: false),
            ) {
                PanWearTheme {
                    AppScaffold {
                        // 背景参数下发到每个页面：背景由页面自己画（见 PanGlassScaffold）。
                        // 不能在 AppScaffold 这一层画——AppScaffold 会先铺一层纯黑的
                        // colorScheme.background，page 内部的绘制节点也会盖上来，
                        // 结果背景只剩玻璃卡片里能看到。
                        CompositionLocalProvider(
                            LocalBgSpec provides BgSpec(
                                path = settings?.bgPath ?: "",
                                scale = settings?.bgScale ?: 1f,
                                offsetX = settings?.bgOffsetX ?: 0f,
                                offsetY = settings?.bgOffsetY ?: 0f,
                                rotation = settings?.bgRotation ?: 0f,
                                brightness = settings?.bgBrightness ?: 1f,
                                blur = settings?.bgBlur ?: 0f,
                            )
                        ) {
                            // 必须用 Wear 版控制器：内含 wear-navigator，SwipeDismissableNavHost 依赖它注册
                            val navController = rememberSwipeDismissableNavController()
                            PanNavHost(
                                navController = navController,
                                tileTarget = tileTarget.value,
                                onTileTargetConsumed = { tileTarget.value = null },
                            )
                        }
                    }
                }
                // 首次启动：展示形状确认（默认选中自动检测结果，可手动纠正），确认后不再弹出。
                // 手机等非手表设备没有圆/方表盘概念，不弹。
                if (isWatchDevice && settings?.screenShapeOnboarded == false) {
                    ScreenShapeOnboardingDialog(
                        detected = detected,
                        onConfirm = { mode -> scope.launch { settingsRepository.setScreenShapeMode(mode) } },
                    )
                }
                // 全局药丸提示：置于最上层，覆盖页面和弹窗。
                RoundToastHost()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        tileTarget.value = intent.getStringExtra("tile_target")
    }
}
