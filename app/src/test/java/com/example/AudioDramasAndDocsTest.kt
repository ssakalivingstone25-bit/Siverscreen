package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.data.repository.AudioDramaCategory
import com.example.data.repository.AudioDramaRepository
import com.example.data.repository.AudioDramaShow
import com.example.data.repository.AudioDramasUiState
import com.example.data.repository.DocumentariesRepository
import com.example.data.repository.DocumentariesUiState
import com.example.data.repository.DocumentaryCategory
import com.example.model.LiveNewsBroadcast
import com.example.player.RadioPlaybackState
import com.example.ui.screens.AudioDramasScreen
import com.example.ui.screens.DocumentariesScreen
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
class AudioDramasAndDocsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `Documentary filter keeps docs and science channels and blocks geo-blocked, adult, sports, and cartoons`() {
        val nasa = LiveNewsBroadcast(
            id = "doc_1",
            title = "NASA TV Live",
            broadcasterName = "NASA TV",
            category = "Science",
            streamUrl = "https://example.com/nasa/master.m3u8"
        )
        val nature = LiveNewsBroadcast(
            id = "doc_2",
            title = "Wild Earth Safari Live",
            broadcasterName = "Wild Earth",
            category = "Documentary",
            streamUrl = "https://example.com/wildearth/index.m3u8"
        )
        val sports = LiveNewsBroadcast(
            id = "s1",
            title = "Football Live TV",
            broadcasterName = "Goal Sport",
            category = "Documentary",
            streamUrl = "https://example.com/sport/index.m3u8"
        )
        val geoBlocked = LiveNewsBroadcast(
            id = "g1",
            title = "Nature [Geo-blocked] Live",
            broadcasterName = "Nature Geo",
            category = "Documentary",
            streamUrl = "https://example.com/geo/index.m3u8"
        )
        val cartoon = LiveNewsBroadcast(
            id = "c1",
            title = "Cartoon Kids TV",
            broadcasterName = "Cartoon Kids",
            category = "Documentary",
            streamUrl = "https://example.com/kids/index.m3u8"
        )

        assertTrue(DocumentariesRepository.isPublicDocumentaryChannel(nasa, fromCuratedCategory = false))
        assertTrue(DocumentariesRepository.isPublicDocumentaryChannel(nature, fromCuratedCategory = true))
        assertFalse(DocumentariesRepository.isPublicDocumentaryChannel(sports, fromCuratedCategory = true))
        assertFalse(DocumentariesRepository.isPublicDocumentaryChannel(geoBlocked, fromCuratedCategory = true))
        assertFalse(DocumentariesRepository.isPublicDocumentaryChannel(cartoon, fromCuratedCategory = true))

        assertEquals(DocumentaryCategory.SCIENCE_SPACE, DocumentariesRepository.classifyCategory(nasa))
        assertEquals(DocumentaryCategory.NATURE_WILDLIFE, DocumentariesRepository.classifyCategory(nature))
    }

    @Test
    fun `AudioDramaRepository parses iTunes JSON and real RSS MP3 enclosures`() {
        val sampleJson = """
            {
              "results": [
                {
                  "collectionId": 42,
                  "collectionName": "Savannah Tales Drama",
                  "artistName": "Kampala Voices",
                  "primaryGenreName": "Fiction",
                  "feedUrl": "http://example.com/savannah/rss.xml",
                  "artworkUrl600": "https://example.com/art.jpg",
                  "trackCount": 14,
                  "collectionExplicitness": "notExplicit"
                },
                {
                  "collectionId": 99,
                  "collectionName": "Late Night Explicit",
                  "artistName": "Anon",
                  "feedUrl": "https://example.com/explicit/rss.xml",
                  "collectionExplicitness": "explicit"
                }
              ]
            }
        """.trimIndent()

        val shows = AudioDramaRepository.parseItunesResponse(sampleJson, AudioDramaCategory.KIDS)
        assertEquals(1, shows.size)
        assertEquals("Savannah Tales Drama", shows.first().title)
        assertTrue(shows.first().feedUrl.startsWith("https://"))

        val sampleRss = """
            <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd">
              <channel>
                <item>
                  <title>Episode 1: Night Train</title>
                  <description><![CDATA[<p>A suspenseful tale across East Africa.</p>]]></description>
                  <enclosure url="http://cdn.example.com/ep1.mp3" type="audio/mpeg" length="12345" />
                  <itunes:duration>18:30</itunes:duration>
                  <pubDate>Mon, 01 Dec 2026 08:00:00 GMT</pubDate>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val episodes = AudioDramaRepository.parseRssFeedEpisodes(sampleRss, shows.first())
        assertEquals(1, episodes.size)
        assertEquals("Episode 1: Night Train", episodes.first().title)
        assertEquals("https://cdn.example.com/ep1.mp3", episodes.first().audioUrl)
        assertEquals("18m 30s", episodes.first().durationLabel)
        assertEquals((18 * 60 + 30) * 1000L, episodes.first().durationMs)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
    fun `DocumentariesScreen and AudioDramasScreen render and handle item taps`() {
        var clickedDocId: String? = null
        val doc = LiveNewsBroadcast(
            id = "doc_main_nasa",
            title = "NASA TV Live",
            broadcasterName = "NASA TV",
            category = "Science & Space • Free TV",
            streamUrl = "https://example.com/nasa/master.m3u8"
        )
        composeRule.setContent {
            SilverScreenTheme {
                DocumentariesScreen(
                    uiState = DocumentariesUiState(channels = listOf(doc)),
                    onWatchChannel = { clickedDocId = it.id },
                    onRefresh = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("documentaries_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("doc_channel_card_doc_main_nasa").assertIsDisplayed().performClick()
        assertEquals("doc_main_nasa", clickedDocId)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
    fun `AudioDramasScreen displays show card and fires open callback`() {
        var openedShowId: String? = null
        val show = AudioDramaShow(
            id = "pod_42",
            title = "Savannah Tales",
            author = "Kampala Voices",
            genre = "Fiction",
            category = AudioDramaCategory.AFRICAN,
            artworkUrl = "",
            feedUrl = "https://example.com/rss.xml",
            episodeCount = 12,
            sourceLabel = "Podcast Drama"
        )
        composeRule.setContent {
            SilverScreenTheme {
                AudioDramasScreen(
                    uiState = AudioDramasUiState(shows = listOf(show)),
                    playbackState = RadioPlaybackState(),
                    onSelectCategory = {},
                    onSearchQueryChange = {},
                    onRefresh = {},
                    onOpenShow = { openedShowId = it.id },
                    onCloseShow = {},
                    onPlayEpisode = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_dramas_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("drama_show_card_pod_42").assertIsDisplayed().performClick()
        assertEquals("pod_42", openedShowId)
    }
}
