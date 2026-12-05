package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.model.WatchPartyMessage
import com.example.model.WatchPartyReaction
import com.example.ui.components.WatchPartyChatCard
import com.example.ui.theme.SilverScreenTheme
import com.google.firebase.firestore.FieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WatchPartyTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `WatchPartyMessage payload matches deployed kibandaRooms rules and uses real emojis without canned text`() {
        val safeRoom = WatchPartyMessage.matchRoomId("epl:ars vs mci 2026/12/04!")
        assertTrue(safeRoom.matches(Regex("^[a-zA-Z0-9_-]{1,128}$")))

        // Blank message must not inject fake predetermined words
        assertThrows(IllegalArgumentException::class.java) {
            WatchPartyMessage.createPayload(
                roomId = safeRoom,
                userId = "uid_123",
                senderName = "Kampala Film Fan",
                reactionType = WatchPartyReaction.CHAT,
                messageText = "   "
            )
        }

        val payload = WatchPartyMessage.createPayload(
            roomId = safeRoom,
            userId = "uid_123",
            senderName = "  Kampala Film Fan  ",
            reactionType = WatchPartyReaction.CHAT,
            messageText = "What a strike ⚽🔥"
        )

        val expectedKeys = setOf(
            "roomId", "userId", "senderName", "reactionType",
            "message", "cheersCount", "isPublic", "createdAt", "updatedAt"
        )
        assertEquals(expectedKeys, payload.keys)
        assertEquals(safeRoom, payload["roomId"])
        assertEquals("uid_123", payload["userId"])
        assertEquals("Kampala Film Fan", payload["senderName"])
        assertEquals("GOAL", payload["reactionType"])
        assertEquals("What a strike ⚽🔥", payload["message"])
        assertEquals(0, payload["cheersCount"])
        assertEquals(true, payload["isPublic"])
        assertTrue(payload["createdAt"] is FieldValue)
        assertTrue(payload["updatedAt"] is FieldValue)
    }

    @Test
    fun `WatchPartyChatCard inserts real emojis via quick bar and picker and sends user message`() {
        var sentText = ""
        var sentReaction: WatchPartyReaction? = null
        var cheeredMessageId = ""

        val sampleMsg = WatchPartyMessage(
            id = "msg_1",
            roomId = "movie_vj_mov_1",
            userId = "uid_9",
            senderName = "Grace K",
            reactionType = "VJ_CLASSIC",
            message = "That scene had everyone cheering 🎬😂",
            cheersCount = 4L,
            isPublic = true
        )

        composeRule.setContent {
            SilverScreenTheme {
                Box(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    WatchPartyChatCard(
                        roomId = "movie_vj_mov_1",
                        targetTitle = "Mission Kampala",
                        messages = listOf(sampleMsg),
                        isSignedIn = true,
                        currentUserName = "David",
                        onSendMessage = { text, reaction ->
                            sentText = text
                            sentReaction = reaction
                        },
                        onCheerMessage = { id -> cheeredMessageId = id },
                        onPromptSignIn = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("watch_party_chat_card").assertIsDisplayed()
        composeRule.onNodeWithTag("watch_party_messages_list").assertIsDisplayed()
        composeRule.onNodeWithText("Grace K").assertIsDisplayed()
        composeRule.onNodeWithText("4").performClick()
        assertEquals("msg_1", cheeredMessageId)

        // Send button stays disabled while input is blank (no fake predetermined words)
        composeRule.onNodeWithTag("watch_party_send_button").performScrollTo().assertIsNotEnabled()

        // User types text, opens emoji picker, picks a real emoji, and sends
        composeRule.onNodeWithTag("watch_party_input_field").performScrollTo().performTextInput("Top scene!")
        composeRule.onNodeWithTag("watch_party_emoji_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("watch_party_emoji_picker").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("watch_party_picker_emoji_🔥").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("watch_party_send_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("Top scene!🔥", sentText)
        assertEquals(WatchPartyReaction.FIRE, sentReaction)
    }

    @Test
    fun `WatchPartyChatCard prompts Google Sign-In when signed out`() {
        var prompted = false
        composeRule.setContent {
            SilverScreenTheme {
                WatchPartyChatCard(
                    roomId = "match_1",
                    targetTitle = "Arsenal vs Chelsea",
                    messages = emptyList(),
                    isSignedIn = false,
                    currentUserName = "",
                    onSendMessage = { _, _ -> },
                    onPromptSignIn = { prompted = true }
                )
            }
        }

        composeRule.onNodeWithTag("watch_party_signin_button").assertIsDisplayed().performClick()
        assertTrue(prompted)
    }
}
