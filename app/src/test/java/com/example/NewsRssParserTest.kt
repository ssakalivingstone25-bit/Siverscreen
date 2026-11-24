package com.example

import com.example.data.repository.ArticleHtmlExtractor
import com.example.data.repository.NewsRepository
import com.example.data.repository.NewsRssParser
import com.example.model.NewsCategory
import com.example.model.NewsFeedSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsRssParserTest {

    @Test
    fun `parses Uganda RSS feed items, extracts media images, strips source suffix, and preserves full multi-paragraph text`() {
        val source = NewsFeedSource(
            id = "independent_ug",
            name = "The Independent UG",
            url = "https://www.independent.co.ug/feed/",
            category = NewsCategory.UGANDA,
            isUgandaFocus = true
        )

        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:media="http://search.yahoo.com/mrss/" xmlns:content="http://purl.org/rss/1.0/modules/content/">
              <channel>
                <item>
                  <title><![CDATA[Kampala Launches New Film &amp; Digital Hub - The Independent UG]]></title>
                  <link>https://www.independent.co.ug/kampala-film-hub</link>
                  <pubDate>Tue, 24 Nov 2026 09:00:00 +0300</pubDate>
                  <description><![CDATA[<p>Creative studios across Uganda celebrate a new production hub.</p>]]></description>
                  <content:encoded><![CDATA[
                    <p>Creative studios across Uganda celebrate a major new production hub launched in Kampala today.</p>
                    <p>Filmmakers, sound engineers, and local animators will share soundstages and post-production suites supported by regional arts grants.</p>
                    <p>The post Kampala Launches New Film & Digital Hub appeared first on The Independent Uganda.</p>
                  ]]></content:encoded>
                  <media:content url="https://www.independent.co.ug/uploads/film-hub.jpg" type="image/jpeg" />
                </item>
                <item>
                  <title><![CDATA[New Solar Grid Opens in Northern Uganda]]></title>
                  <link>https://www.independent.co.ug/solar-grid-uganda</link>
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
        assertEquals("https://www.independent.co.ug/uploads/film-hub.jpg", sorted[1].imageUrl)
        assertNull(sorted[0].imageUrl)
        assertTrue(sorted.all { it.isUgandaFocus })

        // Verify full multi-paragraph story preserved without the WordPress RSS footer
        val fullStory = sorted[1]
        assertTrue(fullStory.hasEmbeddedFullText)
        assertTrue(fullStory.fullText.contains("\n\n"))
        assertTrue(fullStory.fullText.contains("soundstages and post-production suites"))
        assertFalse(fullStory.fullText.contains("appeared first on"))
    }

    @Test
    fun `extracts clean multi-paragraph article text from web HTML while stripping captions and navigation noise`() {
        val bbcLikeHtml = """
            <html>
              <body>
                <nav><p>Skip to content navigation links that must not appear</p></nav>
                <article>
                  <figure>
                    <figcaption><p>Image caption, Getty Images photo description inside figure.</p></figcaption>
                  </figure>
                  <p>Image source, Getty Images</p>
                  <p>Uganda's national parks recorded a strong surge in eco-tourism arrivals during the third quarter of the year.</p>
                  <p>Conservation officials say community-led lodges and upgraded road links helped boost visitor stays across western regions.</p>
                  <p>Regional tourism boards expect continued growth heading into the festive travel season next month.</p>
                </article>
              </body>
            </html>
        """.trimIndent()

        val extracted = ArticleHtmlExtractor.extractFromWebPage(bbcLikeHtml)
        assertTrue(extracted.contains("eco-tourism arrivals"))
        assertTrue(extracted.contains("community-led lodges"))
        assertTrue(extracted.contains("Regional tourism boards"))
        assertFalse(extracted.contains("Image source"))
        assertFalse(extracted.contains("Getty Images"))
        assertFalse(extracted.contains("Skip to content"))

        val alJazeeraLikeHtml = """
            <html>
              <body>
                <main>
                  <div class="wysiwyg wysiwyg--all-content">
                    <p>Delegates from East African nations convened in Kampala to finalize cross-border clean power trade rules.</p>
                    <p>Energy ministers agreed on shared grid transmission standards aimed at cutting outages across industrial zones.</p>
                    <p>Implementation begins early next year following final ratification by partner utilities.</p>
                  </div>
                </main>
              </body>
            </html>
        """.trimIndent()

        val ajExtracted = ArticleHtmlExtractor.extractFromWebPage(alJazeeraLikeHtml)
        assertTrue(ajExtracted.contains("cross-border clean power trade rules"))
        assertTrue(ajExtracted.contains("shared grid transmission standards"))
        assertTrue(ajExtracted.contains("\n\n"))
    }

    @Test
    fun `deduplicates matching links and formats relative timestamps cleanly`() {
        val source = NewsFeedSource(
            id = "observer_ug",
            name = "The Observer UG",
            url = "https://observer.ug/feed/",
            category = NewsCategory.UGANDA,
            isUgandaFocus = true
        )

        val xml = """
            <rss version="2.0">
              <channel>
                <item>
                  <title>Uganda Cranes Advance in Qualifiers - The Observer UG</title>
                  <link>https://observer.ug/sports/cranes-advance</link>
                  <pubDate>Tue, 24 Nov 2026 12:00:00 GMT</pubDate>
                  <description>Uganda Cranes secure a crucial away victory in qualifier action.</description>
                </item>
                <item>
                  <title>Uganda Cranes Advance in Qualifiers - The Observer UG</title>
                  <link>https://observer.ug/sports/cranes-advance</link>
                  <pubDate>Tue, 24 Nov 2026 12:00:00 GMT</pubDate>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val sorted = NewsRepository.deduplicateAndSort(NewsRssParser.parse(xml, source))
        assertEquals(1, sorted.size)
        assertEquals("The Observer UG", sorted[0].sourceName)
        assertEquals("Uganda Cranes Advance in Qualifiers", sorted[0].title)
        assertEquals("Uganda Cranes secure a crucial away victory in qualifier action.", sorted[0].summary)

        val now = 1_795_520_000_000L
        assertEquals("Just now", NewsRepository.formatRelativeTime(now - 30_000L, now))
        assertEquals("20m ago", NewsRepository.formatRelativeTime(now - 20 * 60_000L, now))
        assertEquals("3h ago", NewsRepository.formatRelativeTime(now - 3 * 3_600_000L, now))
    }
}
