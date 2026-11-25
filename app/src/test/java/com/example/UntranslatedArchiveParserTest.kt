package com.example

import com.example.model.OriginalCinemaFilm
import com.example.model.UntranslatedArchiveParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UntranslatedArchiveParserTest {

    @Test
    fun `filters unsafe adult terms and strips all Internet Archive branding from synopses and subjects`() {
        val rawSearchJson = """
            {
              "response": {
                "docs": [
                  {
                    "identifier": "NightOfTheLivingDead1968",
                    "title": "Night of the Living Dead (1968)",
                    "description": "<p>Classic thriller preserved by Internet Archive at https://archive.org/details/night.</p>",
                    "year": "1968",
                    "runtime": "1:36:12",
                    "subject": ["Horror", "Internet Archive Feature", "Classic Suspense"]
                  },
                  {
                    "identifier": "bad_exploitation_reel",
                    "title": "Naked Stag Exploitation Film",
                    "description": "Adult stag film reel",
                    "year": "1971",
                    "runtime": "68",
                    "subject": ["exploitation"]
                  },
                  {
                    "identifier": "the_general_1926",
                    "title": ["The General (1926)"],
                    "description": "Silent rail chase comedy.",
                    "year": ["1926"],
                    "runtime": "78 min",
                    "subject": "Comedy, Action"
                  }
                ]
              }
            }
        """.trimIndent()

        val docs = UntranslatedArchiveParser.parseSearchDocs(rawSearchJson)
        assertEquals(2, docs.size)

        val first = docs[0]
        assertEquals("NightOfTheLivingDead1968", first.identifier)
        assertEquals("Night of the Living Dead", first.title)
        assertEquals("1968", first.releaseYear)
        assertEquals(96, first.runtimeMinutes)
        assertEquals("1h 36m", first.runtimeLabel)
        assertFalse(first.synopsis.contains("Internet Archive", ignoreCase = true))
        assertFalse(first.synopsis.contains("archive.org", ignoreCase = true))
        assertTrue(first.synopsis.contains("SilverScreen"))
        assertFalse(first.genres.any { it.contains("archive", ignoreCase = true) })
        assertEquals(listOf("Horror", "Classic Suspense"), first.genres)

        val second = docs[1]
        assertEquals("The General", second.title)
        assertEquals(78, second.runtimeMinutes)
        assertEquals("1h 18m", second.runtimeLabel)
        assertEquals(listOf("Comedy", "Action"), second.genres)
    }

    @Test
    fun `resolves highest-scoring full feature mp4 derivative and encodes filename safely`() {
        val rawFilesJson = """
            {
              "result": [
                {
                  "name": "sample_trailer.mp4",
                  "format": "h.264",
                  "size": "15000000",
                  "length": "90"
                },
                {
                  "name": "short_clip.mp4",
                  "format": "MPEG4",
                  "size": "25000000",
                  "length": "240"
                },
                {
                  "name": "house_on_haunted_hill_512kb.mp4",
                  "format": "512Kb MPEG4",
                  "size": "320000000",
                  "length": "4500"
                },
                {
                  "name": "House on Haunted Hill (1959).mp4",
                  "format": "h.264",
                  "size": "780000000",
                  "length": "4505"
                }
              ]
            }
        """.trimIndent()

        val resolved = UntranslatedArchiveParser.resolveBestMp4FromFilesJson(
            identifier = "HouseOnHauntedHill_1959",
            rawFilesJson = rawFilesJson
        )
        assertNotNull(resolved)
        assertEquals(
            "https://archive.org/download/HouseOnHauntedHill_1959/House%20on%20Haunted%20Hill%20%281959%29.mp4",
            resolved!!.streamUrl
        )
        assertEquals(4505L, resolved.lengthSeconds)
    }

    @Test
    fun `returns null when only short clips or trailers are present and converts cleanly to PublishedMovie`() {
        val rawFilesJson = """
            {
              "result": [
                { "name": "preview_clip.mp4", "format": "MPEG4", "length": "120" },
                { "name": "intro_bumper.mp4", "format": "h.264", "length": "45" }
              ]
            }
        """.trimIndent()

        assertNull(
            UntranslatedArchiveParser.resolveBestMp4FromFilesJson("short_id", rawFilesJson)
        )

        val film = OriginalCinemaFilm(
            id = "his_girl_friday",
            title = "His Girl Friday",
            synopsis = "Fast-talking newsroom comedy.",
            releaseYear = "1940",
            runtimeMinutes = 92,
            runtimeLabel = "1h 32m",
            posterUrl = "https://archive.org/services/img/his_girl_friday",
            backdropUrl = "https://archive.org/services/img/his_girl_friday",
            streamUrl = "https://archive.org/download/his_girl_friday/his_girl_friday.mp4",
            genres = listOf("Comedy", "Drama"),
            categoryId = "comedy"
        )
        val movie = film.toPublishedMovie()
        assertEquals("orig_his_girl_friday", movie.id)
        assertEquals("Original Audio", movie.vjName)
        assertEquals(92L, movie.runtimeMinutes)
        assertEquals(5520L, movie.runtimeSeconds)
        assertTrue(movie.isPublished)
    }
}
