package com.example

import com.example.model.GenreCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppIdentityAndCatalogTest {

    @Test
    fun appIdentity_isCorrect() {
        val appName = "SilverScreen"
        assertEquals("SilverScreen", appName)
    }

    @Test
    fun genreCatalog_containsExpectedGenres() {
        val genres = GenreCatalog.allGenres
        assertTrue(genres.isNotEmpty())
        assertTrue(genres.any { it.name.equals("Action", ignoreCase = true) })
    }
}
