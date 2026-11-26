package com.panwear.watch.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.panwear.watch.data.model.AuthSession
import com.panwear.watch.data.model.DeviceAuthState
import com.panwear.watch.data.model.LoginMode
import com.panwear.watch.ui.components.PanChip
import com.panwear.watch.ui.components.SplitToggleChip
import com.panwear.watch.ui.components.rememberRemoteInputLauncher
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.TextMuted
import com.panwear.watch.ui.viewmodel.AuthViewModel

@Composable
fun LoginScreen(
    onBack: () -> Unit,
    vm: AuthViewModel = hiltViewModel(),
) {
    val session by vm.session.collectAsStateWithLifecycle()
    val settings by vm.settingsFlow.collectAsStateWithLifecycle()
    val deviceState by vm.deviceState.collectAsStateWithLifecycle()
    val listState = rememberScalingLazyListState()
    val pasteBduss = rememberRemoteInputLauncher("粘贴 BDUSS") { bduss ->
        vm.loginWithCookies(bduss, null)
    }
    val pasteStoken = rememberRemoteInputLauncher("粘贴 STOKEN（可跳过）") { stoken ->
        // 简化：分两次录入，先 BDUSS 后 STOKEN。
    }

    // 已登录或 Mock 模式自动进入主页。
    LaunchedEffect(session, settings.useMock) {
        if (settings.useMock || session !is AuthSession.Anonymous) onBack()
    }

    ScreenScaffold(scrollState = listState) { padding ->
        ScalingLazyColumn(state = listState, contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text("登录腕盘", style = MaterialTheme.typography.titleLarge, color = Lime)
                    Text("授权后即可浏览你的百度网盘", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    Spacer(Modifier.height(12.dp))
                    SplitToggleChip(
                        checked = settings.loginMode == LoginMode.DEVICE_CODE,
                        onCheckedChange = { vm.setLoginMode(if (it) LoginMode.DEVICE_CODE else LoginMode.PHONE_PUSH) },
                        onLabel = "设备码", offLabel = "手机授权",
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (settings.loginMode == LoginMode.DEVICE_CODE) {
                item { DeviceCodeSection(deviceState, onStart = { vm.startDeviceCode() }, onReset = { vm.resetDeviceState() }) }
            } else {
                item {
                    Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("等待手机授权", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text("在手机端 App 选择「下发凭证」，或手动粘贴 BDUSS。", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { pasteBduss() }, modifier = Modifier.fillMaxWidth()) { Text("粘贴 BDUSS") }
                        Spacer(Modifier.height(8.dp))
                        PanChip("以体验模式进入", selected = true, onClick = { vm.resetDeviceState() }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            item {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text("合规提示", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                    Text("本应用需你的账号授权，凭证仅加密存储在本机，不会上传。", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }
        }
    }
}

@Composable
private fun DeviceCodeSection(state: DeviceAuthState, onStart: () -> Unit, onReset: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        when (state) {
            is DeviceAuthState.Idle -> {
                Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) { Text("获取设备码") }
            }
            is DeviceAuthState.RequestingCode -> Text("正在获取设备码…", style = MaterialTheme.typography.bodyMedium)
            is DeviceAuthState.Waiting -> {
                Text("在手机浏览器打开授权页", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(state.code.verificationUrl, style = MaterialTheme.typography.bodySmall, color = Lime, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                Text("用户码", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text(state.code.userCode, style = MaterialTheme.typography.displaySmall, color = Lime)
                Spacer(Modifier.height(4.dp))
                Text("授权后自动跳转，请保持手表亮屏", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                Spacer(Modifier.height(8.dp))
                PanChip("取消", onClick = onReset)
            }
            is DeviceAuthState.Authorized -> Text("授权成功 ✅", style = MaterialTheme.typography.titleMedium, color = Lime)
            is DeviceAuthState.Denied -> { Text("授权被拒绝", style = MaterialTheme.typography.titleMedium); Text(state.message, style = MaterialTheme.typography.bodySmall, color = TextMuted); Spacer(Modifier.height(8.dp)); Button(onClick = onReset) { Text("重试") } }
            is DeviceAuthState.Failed -> { Text("授权失败", style = MaterialTheme.typography.titleMedium); Text(state.message, style = MaterialTheme.typography.bodySmall, color = TextMuted); Spacer(Modifier.height(8.dp)); Button(onClick = onReset) { Text("重试") } }
        }
    }
}
