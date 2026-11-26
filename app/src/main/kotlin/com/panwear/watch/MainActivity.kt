package com.panwear.watch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.navigation.compose.rememberNavController
import androidx.wear.ambient.AmbientLifecycleObserver
import androidx.wear.compose.material3.AppScaffold
import com.panwear.watch.ui.navigation.PanNavHost
import com.panwear.watch.ui.theme.AmbientState
import com.panwear.watch.ui.theme.PanWearTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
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
            PanWearTheme {
                AppScaffold {
                    val navController = rememberNavController()
                    PanNavHost(navController)
                }
            }
        }
    }
}
