package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.data.repository.KidsCartoonCategory
import com.example.data.repository.KidsCartoonChannelRepository
import com.example.data.repository.KidsCartoonsUiState
import com.example.model.LiveNewsBroadcast
import com.example.ui.screens.KidsCartoonsScreen
import com.example.ui.theme.SilverScreenTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KidsCartoonChannelTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `Akili Kids East Africa is always pinned first with valid HTTPS stream`() {
        val pinned = KidsCartoonChannelRepository.PINNED_CARTOON_CHANNELS
        assertTrue(pinned.isNotEmpty())
        val akili = pinned.first()
        assertEquals(KidsCartoonChannelRepository.AKILI_KIDS_ID, akili.id)
        assertTrue(akili.broadcasterName.contains("Akili Kids", ignoreCase = true))
        assertTrue(akili.streamUrl.startsWith("https://"))
        assertTrue(akili.streamUrl.contains(".m3u8"))
    }

    @Test
    fun `Strict kid-safety filter keeps cartoons only and blocks unsafe or non-cartoon streams`() {
        val cartoon = LiveNewsBroadcast(
            id = "c1",
            title = "SuperToons TV Live",
            broadcasterName = "SuperToons TV",
            category = "Cartoons",
            streamUrl = "https://example.com/supertoons/playlist.m3u8"
        )
        val animationItem = LiveNewsBroadcast(
            id = "c2",
            title = "Classic Animation Live",
            broadcasterName = "Classic Animation",
            category = "Animation",
            streamUrl = "https://example.com/anim/index.m3u8"
        )
        val newsChannel = LiveNewsBroadcast(
            id = "b1",
            title = "BBC News Live",
            broadcasterName = "BBC News",
            category = "Kids;News",
            streamUrl = "https://example.com/news/playlist.m3u8"
        )
        val geoBlocked = LiveNewsBroadcast(
            id = "b2",
            title = "Cartoons [Geo-blocked] Live",
            broadcasterName = "Cartoons",
            category = "Animation",
            streamUrl = "https://example.com/geo/playlist.m3u8"
        )
        val adultChannel = LiveNewsBroadcast(
            id = "b3",
            title = "Adult Swim 18+ Live",
            broadcasterName = "Adult Channel",
            category = "Animation",
            streamUrl = "https://example.com/adult/playlist.m3u8"
        )

        val animalPlanet = LiveNewsBroadcast(
            id = "b4",
            title = "Animal Planet Live",
            broadcasterName = "Animal Planet",
            category = "Documentary",
            streamUrl = "https://example.com/animal/playlist.m3u8"
        )
        val popCulture = LiveNewsBroadcast(
            id = "b5",
            title = "K-Pop Culture TV Live",
            broadcasterName = "K-Pop Culture",
            category = "Entertainment",
            streamUrl = "https://example.com/kpop/playlist.m3u8"
        )

        assertTrue(KidsCartoonChannelRepository.isStrictKidSafeCartoonChannel(cartoon, fromAnimationList = false))
        assertTrue(KidsCartoonChannelRepository.isStrictKidSafeCartoonChannel(animationItem, fromAnimationList = true))
        assertFalse(KidsCartoonChannelRepository.isStrictKidSafeCartoonChannel(newsChannel, fromAnimationList = false))
        assertFalse(KidsCartoonChannelRepository.isStrictKidSafeCartoonChannel(geoBlocked, fromAnimationList = true))
        assertFalse(KidsCartoonChannelRepository.isStrictKidSafeCartoonChannel(adultChannel, fromAnimationList = true))
        assertFalse(KidsCartoonChannelRepository.isStrictKidSafeCartoonChannel(animalPlanet, fromAnimationList = false))
        assertFalse(KidsCartoonChannelRepository.isStrictKidSafeCartoonChannel(popCulture, fromAnimationList = false))
    }

    @Test
    fun `Cartoon category classifier groups Akili, Anime, Preschool, and 24-7 Cartoons accurately`() {
        val akili = KidsCartoonChannelRepository.PINNED_CARTOON_CHANNELS.first()
        val anime = LiveNewsBroadcast(id = "a", title = "Anime Action Live", broadcasterName = "Anime Action")
        val preschool = LiveNewsBroadcast(id = "p", title = "PBS Kids Live", broadcasterName = "PBS Kids")
        val general = LiveNewsBroadcast(id = "g", title = "Toons 24/7 Live", broadcasterName = "Toons 24/7")

        assertEquals(KidsCartoonCategory.EAST_AFRICA, KidsCartoonChannelRepository.classifyCategory(akili))
        assertEquals(KidsCartoonCategory.ANIME_ACTION, KidsCartoonChannelRepository.classifyCategory(anime))
        assertEquals(KidsCartoonCategory.PRESCHOOL, KidsCartoonChannelRepository.classifyCategory(preschool))
        assertEquals(KidsCartoonCategory.CARTOONS_24_7, KidsCartoonChannelRepository.classifyCategory(general))
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
    fun `KidsCartoonsScreen displays Akili hero card filters by search and launches playback`() {
        var launchedChannel: LiveNewsBroadcast? = null
        val sampleChannels = KidsCartoonChannelRepository.PINNED_CARTOON_CHANNELS + listOf(
            LiveNewsBroadcast(
                id = "toon_1",
                title = "Kartoon Classics Live",
                broadcasterName = "Kartoon Classics",
                category = "Cartoons 24/7 • Cartoons Only",
                streamUrl = "https://example.com/kartoon/index.m3u8"
            )
        )
        composeRule.setContent {
            SilverScreenTheme {
                KidsCartoonsScreen(
                    uiState = KidsCartoonsUiState(channels = sampleChannels),
                    onWatchChannel = { launchedChannel = it },
                    onRefresh = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("kids_cartoons_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("kids_akili_hero_play").assertIsDisplayed().performClick()
        assertEquals(KidsCartoonChannelRepository.AKILI_KIDS_ID, launchedChannel?.id)

        composeRule.onNodeWithTag("kids_search_input").performTextInput("Kartoon")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("kids_channel_card_toon_1").assertIsDisplayed().performClick()
        assertEquals("toon_1", launchedChannel?.id)
    }
}
