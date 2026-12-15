package com.panwear.watch.ui.components

import androidx.compose.ui.Modifier
import com.panwear.watch.ui.i18n.tx
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

/**
 * 纯按下反馈监听器：手指落下的第一帧就回调 [onPress](true)，抬起时回调 false。
 *
 * 实现刻意写得极简——不在 Initial 阶段 awaitFirstDown，也不判断事件是否被消费，
 * 而是每来一个指针事件就把按下态同步一次：
 *  - 不消费任何事件，不干扰同节点上的 draggable / detectTapGestures，
 *    也不吃掉父级 ScalingLazyColumn 的滚动；
 *  - 只认 `change.pressed`（手指是否还按着）。之前的 waitForUpOrCancellation 会因为
 *    父级列表消费过事件而判定取消，导致按住时玻璃闪一帧就缩回去；
 *  - 不依赖 down 事件的派发阶段，避免某些机型上 Initial/Main 时序差异导致收不到 down。
 */
fun Modifier.pressFeedback(onPress: (Boolean) -> Unit): Modifier = this.pointerInput(Unit) {
    awaitPointerEventScope {
        var pressed = false
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.changes.isEmpty()) {
                if (pressed) {
                    pressed = false
                    onPress(false)
                }
                continue
            }
            val down = event.changes.any { it.pressed }
            if (down != pressed) {
                pressed = down
                onPress(down)
            }
        }
    }
}
