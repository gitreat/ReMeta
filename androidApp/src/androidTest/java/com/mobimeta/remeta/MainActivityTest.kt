package com.mobimeta.remeta

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MainActivityTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun homeStartsWithoutDesktopDragDescription() {
        assertEquals(1, composeRule.onAllNodesWithText("ReMeta").fetchSemanticsNodes().size)
        assertEquals(1, composeRule.onAllNodesWithText("Open book").fetchSemanticsNodes().size)
        composeRule.onNodeWithText("Open a MOBI, AZW, or AZW3 book.").assertDoesNotExist()
        composeRule.onNodeWithText("You can also drop book files onto this window.").assertDoesNotExist()
        composeRule.onNodeWithText("也可以将书籍文件拖放到此窗口。").assertDoesNotExist()
    }

    @Test
    fun settingsUsesSiblingAccordionSections() {
        composeRule.onNodeWithText("Settings").performClick()
        composeRule.onNodeWithText("Language").assertExists()
        composeRule.onNodeWithText("Theme").assertExists()
        composeRule.onNodeWithText("Appearance").assertExists()

        composeRule.onNodeWithText("Theme").performClick()
        composeRule.onNodeWithText("Text size").assertExists()
        composeRule.onNodeWithText("Appearance").performClick()
        composeRule.onNodeWithText("Follow system").assertExists()
        composeRule.onNodeWithText("Text size").assertDoesNotExist()
    }
}
