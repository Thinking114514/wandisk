package com.panwear.watch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import androidx.wear.ambient.AmbientLifecycleObserver
import androidx.wear.compose.material3.AppScaffold
import com.panwear.watch.data.local.SettingsRepository
import com.panwear.watch.ui.components.LocalBouncy
import com.panwear.watch.ui.components.RoundToastHost
import com.panwear.watch.ui.components.ScreenShapeOnboardingDialog
import com.panwear.watch.ui.navigation.PanNavHost
import com.panwear.watch.ui.theme.AmbientState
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 部分设备 Ambient 支持异常，失败仅代表无 AOD 降级，不应阻止启动。
        runCatching {
            lifecycle.addObserver(
                AmbientLifecycleObserver(this, object : AmbientLifecycleObserver.AmbientLifecycleCallback {
                    override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) { AmbientState.set(true) }
                    override fun onExitAmbient() { AmbientState.set(false) }
                })
            )
        }
        setContent {
            // 莫奈取色 / 自定义强调色：随设置实时应用，全局（芯片/按钮/标题等）立即变色。
            val settings by settingsRepository.settings.collectAsStateWithLifecycle(initialValue = null)
            val context = LocalContext.current
            LaunchedEffect(settings?.accentColor) { applyAccent(settings?.accentColor, context) }

            // 屏幕形状：系统自动检测 + 设置里手动覆盖，结果下发给所有屏幕（方屏用紧凑 padding）。
            val detected = remember { detectScreenShape(context) }
            val shape = resolveScreenShape(settings?.screenShapeMode ?: "auto", detected)
            val scope = rememberCoroutineScope()

            CompositionLocalProvider(
                LocalScreenShape provides shape,
                LocalBouncy provides (settings?.bouncyEnabled ?: false),
            ) {
                PanWearTheme {
                    AppScaffold {
                        // 必须用 Wear 版控制器：内含 wear-navigator，SwipeDismissableNavHost 依赖它注册
                        val navController = rememberSwipeDismissableNavController()
                        PanNavHost(navController)
                    }
                }
                // 首次启动：展示形状确认（默认选中自动检测结果，可手动纠正），确认后不再弹出。
                if (settings?.screenShapeOnboarded == false) {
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
}
