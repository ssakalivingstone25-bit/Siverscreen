package com.example

import com.example.model.FavoriteMovie
import com.example.model.LiveMatchChannel
import com.example.model.MovieRating
import com.example.model.PublishedMovie
import com.example.model.WatchPartyMessage
import com.google.firebase.firestore.PropertyName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class PostSignInCrashRegressionTest {

    @Test
    fun `Firestore models preserve no-arg constructors and isPublished PropertyName annotation`() {
        assertNotNull(PublishedMovie())
        assertNotNull(FavoriteMovie())
        assertNotNull(MovieRating())
        assertNotNull(LiveMatchChannel())
        assertNotNull(WatchPartyMessage())

        val getter = PublishedMovie::class.java.getMethod("isPublished")
        val getterAnnotation = getter.getAnnotation(PropertyName::class.java)
        assertEquals("isPublished", getterAnnotation?.value)
    }
}
