package com.panwear.watch.ui.components

import android.app.Activity
import android.app.RemoteInput
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.wear.input.RemoteInputIntentHelper

/**
 * 统一使用系统 RemoteInput 拉起键盘/语音，不自绘输入法。
 * 返回 (launch) -> Unit：调用即弹出系统输入；onResult 收到非空文本。
 */
@Composable
fun rememberRemoteInputLauncher(
    label: String,
    onResult: (String) -> Unit,
): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val text = result.data?.let { RemoteInput.getResultsFromIntent(it)?.getCharSequence(EXTRA_INPUT)?.toString() }
            if (!text.isNullOrBlank()) onResult(text)
        }
    }
    return remember(label) {
        {
            val remoteInput = RemoteInput.Builder(EXTRA_INPUT).setLabel(label).build()
            val intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
            RemoteInputIntentHelper.putRemoteInputsExtra(intent, listOf(remoteInput))
            launcher.launch(intent)
        }
    }
}

const val EXTRA_INPUT = "pan_remote_input"
