package com.example

import com.example.model.FollowedVj
import com.example.model.PublishedMovie
import com.example.model.TasteProfile
import com.example.model.WatchlistMovie
import com.google.firebase.firestore.PropertyName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class PostSignInCrashRegressionTest {

    @Test
    fun `Firestore models preserve no-arg constructors and isPublished PropertyName annotation`() {
        assertNotNull(PublishedMovie())
        assertNotNull(WatchlistMovie())
        assertNotNull(FollowedVj())
        assertNotNull(TasteProfile())

        val getter = PublishedMovie::class.java.getMethod("isPublished")
        val getterAnnotation = getter.getAnnotation(PropertyName::class.java)
        assertEquals("isPublished", getterAnnotation?.value)
    }
}
