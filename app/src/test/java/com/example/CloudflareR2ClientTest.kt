package com.example

import com.example.data.remote.CloudflareR2Client
import com.example.data.remote.R2Config
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class CloudflareR2ClientTest {

    private val sampleConfig = R2Config(
        accountIdOrEndpoint = "0123456789abcdef0123456789abcdef",
        bucketName = "silverscreen-movies",
        accessKeyId = "AKIAEXAMPLE12345",
        secretAccessKey = "secret-example-key-987654321",
        publicBaseUrl = "https://pub-demo123.r2.dev/"
    )

    @Test
    fun `R2Config normalizes account ID, S3 endpoint URL, and public URLs`() {
        assertEquals(
            "0123456789abcdef0123456789abcdef.r2.cloudflarestorage.com",
            sampleConfig.s3Host
        )
        assertEquals(
            "0123456789abcdef0123456789abcdef.r2.cloudflarestorage.com",
            R2Config.extractS3Host("https://0123456789abcdef0123456789abcdef.r2.cloudflarestorage.com/silverscreen-movies")
        )
        assertEquals(
            "0123456789abcdef0123456789abcdef.eu.r2.cloudflarestorage.com",
            R2Config.extractS3Host("https://0123456789abcdef0123456789abcdef.eu.r2.cloudflarestorage.com")
        )
        assertEquals("", R2Config.extractS3Host("https://google.com"))
        assertTrue(sampleConfig.isComplete)
        assertEquals(
            "https://pub-demo123.r2.dev/movies/my%20film.mp4",
            sampleConfig.buildPublicUrl("movies/my film.mp4")
        )
    }

    @Test
    fun `sanitizeObjectKey and suggestTitleFromFileName produce clean values`() {
        val key = R2Config.sanitizeObjectKey("movies", "Black Panther (Luganda VJ).mp4", "mp4")
        assertTrue(key.startsWith("movies/black_panther_luganda_vj_"))
        assertTrue(key.endsWith(".mp4"))
        assertFalse(key.contains(" "))

        assertEquals(
            "Black Panther Luganda",
            R2Config.suggestTitleFromFileName("black_panther-luganda.mp4")
        )
    }

    @Test
    fun `buildSignedRequest formats SigV4 headers and multipart query parameters`() {
        val req = CloudflareR2Client.buildSignedRequest(
            config = sampleConfig,
            method = "POST",
            objectKey = "movies/test.mp4",
            queryParams = listOf("uploads" to ""),
            payloadBytes = ByteArray(0),
            contentType = "video/mp4",
            now = Date(1700000000000L)
        )

        assertEquals(
            "https://0123456789abcdef0123456789abcdef.r2.cloudflarestorage.com/silverscreen-movies/movies/test.mp4?uploads=",
            req.url.toString()
        )
        val auth = req.header("Authorization").orEmpty()
        assertTrue(auth.startsWith("AWS4-HMAC-SHA256 Credential=AKIAEXAMPLE12345/"))
        assertTrue(auth.contains("/auto/s3/aws4_request"))
        assertTrue(auth.contains("SignedHeaders=content-type;host;x-amz-content-sha256;x-amz-date"))
        assertTrue(auth.contains("Signature="))
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            req.header("x-amz-content-sha256")
        )
    }

    @Test
    fun `parseListObjectsXml and parseUploadIdXml parse Cloudflare R2 responses`() {
        val listXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <ListBucketResult>
              <Name>silverscreen-movies</Name>
              <Contents>
                <Key>movies/action_film.mp4</Key>
                <LastModified>2026-11-23T01:00:00.000Z</LastModified>
                <Size>734003200</Size>
              </Contents>
              <Contents>
                <Key>posters/action_film.jpg</Key>
                <LastModified>2026-11-23T00:50:00.000Z</LastModified>
                <Size>204800</Size>
              </Contents>
            </ListBucketResult>
        """.trimIndent()

        val objects = CloudflareR2Client.parseListObjectsXml(listXml, sampleConfig)
        assertEquals(2, objects.size)
        assertEquals("movies/action_film.mp4", objects[0].key)
        assertTrue(objects[0].isVideoFile)
        assertEquals("https://pub-demo123.r2.dev/movies/action_film.mp4", objects[0].publicUrl)
        assertFalse(objects[1].isVideoFile)

        val initXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <InitiateMultipartUploadResult>
              <Bucket>silverscreen-movies</Bucket>
              <Key>movies/action_film.mp4</Key>
              <UploadId>upload_id_abc_123</UploadId>
            </InitiateMultipartUploadResult>
        """.trimIndent()
        assertEquals("upload_id_abc_123", CloudflareR2Client.parseUploadIdXml(initXml))
    }
}
