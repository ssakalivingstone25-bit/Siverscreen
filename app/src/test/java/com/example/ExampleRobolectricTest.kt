package com.example

import com.example.data.remote.TmdbMovieListResponse
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class TmdbDtoMoshiTest {

    @Test
    fun appIdentity_isCorrect() {
        val appName = "SilverScreen"
        assertEquals("SilverScreen", appName)
    }

    @Test
    fun moshiDeserializesTmdbResponseWithoutKsp() {
        val json = """
            {
              "page": 1,
              "total_pages": 3,
              "results": [
                {
                  "id": 157336,
                  "title": "Interstellar",
                  "poster_path": "/poster.jpg",
                  "vote_average": 8.4,
                  "genre_ids": [878, 18]
                }
              ]
            }
        """.trimIndent()
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val parsed = moshi.adapter(TmdbMovieListResponse::class.java).fromJson(json)
        assertNotNull(parsed)
        assertEquals(3, parsed?.totalPages)
        assertEquals("Interstellar", parsed?.results?.firstOrNull()?.title)
        assertEquals("/poster.jpg", parsed?.results?.firstOrNull()?.posterPath)
    }
}
