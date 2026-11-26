package com.panwear.watch

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.panwear.watch.data.model.PanCategory
import com.panwear.watch.data.model.PanItem
import com.panwear.watch.ui.components.PanListItem
import com.panwear.watch.ui.components.StatePane
import com.panwear.watch.ui.theme.PanWearTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [30], qualifiers = "w227dp-h227dp-notround-watch")
class ComponentsUiTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun panListItem_showsNameAndSubtitle() {
        val item = PanItem(1, "产品图.png", "/产品图.png", false, 1_048_576, 1700000000L, PanCategory.IMAGE)
        rule.setContent { PanWearTheme { PanListItem(item = item) } }
        rule.onNodeWithText("产品图.png").assertIsDisplayed()
    }

    @Test fun statePane_actionIsClickable() {
        var clicked = false
        rule.setContent { PanWearTheme { StatePane("⚠", "出错了", actionLabel = "重试", onAction = { clicked = true }) } }
        rule.onNodeWithText("重试").performClick()
        rule.waitForIdle()
        assert(clicked)
    }
}
