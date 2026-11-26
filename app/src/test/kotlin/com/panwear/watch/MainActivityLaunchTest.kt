package com.panwear.watch

import androidx.test.core.app.ActivityScenario
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/**
 * 启动冒烟测试：完整走一遍「Application → Hilt 图 → MainActivity →
 * 登录页 → Mock 自动进入主页」的启动链路，验证设备外的启动崩溃
 * （含 TokenStore 加密失败降级路径）。
 */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [30], qualifiers = "w227dp-h227dp-notround-watch")
class MainActivityLaunchTest {

    @Test
    fun launch_startsWithoutCrash() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assert(activity != null)
            }
            // 等待 Compose 首帧、LaunchedEffect 自动跳转主页与首轮 Mock 数据加载。
            Thread.sleep(2000)
            scenario.onActivity { activity ->
                assert(activity.window != null)
            }
        }
    }
}
