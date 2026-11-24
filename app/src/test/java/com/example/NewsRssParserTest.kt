package com.example

import com.example.data.repository.NewsRepository
import com.example.data.repository.NewsRssParser
import com.example.model.NewsCategory
import com.example.model.NewsFeedSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsRssParserTest {

    @Test
    fun `parses Uganda RSS feed items, extracts media images, strips source suffix, and sorts newest first`() {
        val source = NewsFeedSource(
            id = "nile_post_ug",
            name = "Nile Post",
            url = "https://nilepost.co.ug/feed",
            category = NewsCategory.UGANDA,
            isUgandaFocus = true
        )

        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:media="http://search.yahoo.com/mrss/">
              <channel>
                <item>
                  <title><![CDATA[Kampala Launches New Film &amp; Digital Hub - Nile Post]]></title>
                  <link>https://nilepost.co.ug/news/101</link>
                  <pubDate>Tue, 24 Nov 2026 09:00:00 +0300</pubDate>
                  <description><![CDATA[<p>Creative studios across Uganda celebrate &amp; expand.</p>]]></description>
                  <media:content url="https://nilepost.co.ug/uploads/film-hub.jpg" type="image/jpeg" />
                </item>
                <item>
                  <title><![CDATA[New Solar Grid Opens in Northern Uganda]]></title>
                  <link>https://nilepost.co.ug/news/102</link>
                  <pubDate>Tue, 24 Nov 2026 11:30:00 +0300</pubDate>
                  <description><![CDATA[Clean energy reaches 15,000 rural homes.]]></description>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val parsed = NewsRssParser.parse(xml, source)
        assertEquals(2, parsed.size)

        val sorted = NewsRepository.deduplicateAndSort(parsed)
        assertEquals("New Solar Grid Opens in Northern Uganda", sorted[0].title)
        assertEquals("Kampala Launches New Film & Digital Hub", sorted[1].title)
        assertEquals("https://nilepost.co.ug/uploads/film-hub.jpg", sorted[1].imageUrl)
        assertNull(sorted[0].imageUrl)
        assertTrue(sorted.all { it.isUgandaFocus })
    }

    @Test
    fun `deduplicates matching links and formats relative timestamps cleanly`() {
        val gnewsSource = NewsFeedSource(
            id = "google_news_uganda",
            name = "Uganda Headlines",
            url = "https://news.google.com/rss?hl=en-UG&gl=UG&ceid=UG:en",
            category = NewsCategory.UGANDA,
            isUgandaFocus = true
        )

        val xml = """
            <rss version="2.0">
              <channel>
                <item>
                  <title>Uganda Cranes Advance in Qualifiers - NewVision.co.ug</title>
                  <link>https://news.google.com/rss/articles/abc</link>
                  <pubDate>Tue, 24 Nov 2026 12:00:00 GMT</pubDate>
                  <description>&lt;ol&gt;&lt;li&gt;Duplicate list&lt;/li&gt;&lt;/ol&gt;</description>
                  <source url="https://www.newvision.co.ug">NewVision.co.ug</source>
                </item>
                <item>
                  <title>Uganda Cranes Advance in Qualifiers - NewVision.co.ug</title>
                  <link>https://news.google.com/rss/articles/abc</link>
                  <pubDate>Tue, 24 Nov 2026 12:00:00 GMT</pubDate>
                  <source url="https://www.newvision.co.ug">NewVision.co.ug</source>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val sorted = NewsRepository.deduplicateAndSort(NewsRssParser.parse(xml, gnewsSource))
        assertEquals(1, sorted.size)
        assertEquals("NewVision.co.ug", sorted[0].sourceName)
        assertEquals("Uganda Cranes Advance in Qualifiers", sorted[0].title)
        assertEquals("", sorted[0].summary)

        val now = 1_795_520_000_000L
        assertEquals("Just now", NewsRepository.formatRelativeTime(now - 30_000L, now))
        assertEquals("20m ago", NewsRepository.formatRelativeTime(now - 20 * 60_000L, now))
        assertEquals("3h ago", NewsRepository.formatRelativeTime(now - 3 * 3_600_000L, now))
    }
}
