package com.panwear.watch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import androidx.wear.ambient.AmbientLifecycleObserver
import androidx.wear.compose.material3.AppScaffold
import com.panwear.watch.data.local.SettingsRepository
import com.panwear.watch.ui.navigation.PanNavHost
import com.panwear.watch.ui.theme.AmbientState
import com.panwear.watch.ui.theme.PanWearTheme
import com.panwear.watch.ui.theme.applyAccent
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
            PanWearTheme {
                AppScaffold {
                    val navController = rememberNavController()
                    PanNavHost(navController)
                }
            }
        }
    }
}
