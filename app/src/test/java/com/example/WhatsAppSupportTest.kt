package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.ui.components.WhatsAppSupportWidget
import com.example.ui.theme.SilverScreenTheme
import com.example.util.WhatsAppSupportHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WhatsAppSupportTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `WhatsAppSupportHelper targets expected Uganda support number`() {
        val nativeUri = WhatsAppSupportHelper.buildWhatsAppNativeUri()
        assertEquals("whatsapp", nativeUri.scheme)
        assertEquals("send", nativeUri.host)
        assertEquals("256789368436", nativeUri.getQueryParameter("phone"))

        val webUrl = WhatsAppSupportHelper.buildWhatsAppWebUrl()
        assertTrue(webUrl.startsWith("https://wa.me/256789368436"))
    }

    @Test
    fun `WhatsAppSupportWidget triggers chat click without displaying phone number`() {
        var clicked = false
        composeRule.setContent {
            SilverScreenTheme {
                WhatsAppSupportWidget(onClick = { clicked = true })
            }
        }

        composeRule.onNodeWithTag("whatsapp_support_widget")
            .assertIsDisplayed()
            .performClick()

        assertTrue(clicked)
        assertTrue(
            composeRule.onAllNodesWithText("0789368436", substring = true)
                .fetchSemanticsNodes()
                .isEmpty()
        )
        assertTrue(
            composeRule.onAllNodesWithText("256789368436", substring = true)
                .fetchSemanticsNodes()
                .isEmpty()
        )
    }
}
