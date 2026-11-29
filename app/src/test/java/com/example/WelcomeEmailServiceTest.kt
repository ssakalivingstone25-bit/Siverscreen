package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.auth.WelcomeEmailService
import com.example.model.WelcomeEmailDispatchResult
import com.example.model.WelcomeEmailRecord
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
class WelcomeEmailServiceTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("silverscreen_welcome_email_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun `normalizeHttpsUrl requires https scheme and BuildConfig endpoint is configured`() {
        assertNull(WelcomeEmailService.normalizeHttpsUrl(null))
        assertNull(WelcomeEmailService.normalizeHttpsUrl(""))
        assertNull(WelcomeEmailService.normalizeHttpsUrl("http://insecure.example.com/send"))
        assertEquals(
            "https://sendwelcomeemail-xyz.a.run.app",
            WelcomeEmailService.normalizeHttpsUrl("  https://sendwelcomeemail-xyz.a.run.app  ")
        )
        assertEquals(
            "https://dry-lake-3e0d.sakalundinternational.workers.dev/",
            WelcomeEmailService.normalizeHttpsUrl(BuildConfig.WELCOME_EMAIL_BACKEND_URL)
        )
    }

    @Test
    fun `buildBackendPayloadJson omits all secrets and sets app defaults`() {
        val jsonStr = WelcomeEmailService.buildBackendPayloadJson(displayName = "   ")
        val root = JSONObject(jsonStr)
        assertEquals("SilverScreen Fan", root.getString("displayName"))
        assertEquals("SilverScreen", root.getString("appName"))
        assertEquals(7, root.getInt("trialDays"))
        assertFalseKeys(root)
    }

    @Test
    fun `sendWelcomeEmailIfNeeded posts Firebase Bearer token to backend once and deduplicates repeats`() = runBlocking {
        val callCount = AtomicInteger(0)
        var capturedAuthHeader: String? = null
        var capturedUrl: String? = null
        var capturedBody = ""
        val client = mockHttpClient { request ->
            callCount.incrementAndGet()
            capturedUrl = request.url.toString()
            capturedAuthHeader = request.header("Authorization")
            val buffer = Buffer()
            request.body?.writeTo(buffer)
            capturedBody = buffer.readUtf8()
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("""{"status":"sent"}""".toResponseBody("application/json".toMediaType()))
                .build()
        }

        val service = WelcomeEmailService(
            appContext = context,
            db = null,
            httpClient = client,
            endpointUrlProvider = { "https://sendwelcomeemail-example.a.run.app" },
            idTokenProvider = { "firebase_id_token_abc" }
        )

        val first = service.sendWelcomeEmailIfNeeded(
            uid = "uid_new_1",
            email = "alice@example.com",
            displayName = "Alice",
            isNewUser = true
        )
        assertEquals(WelcomeEmailDispatchResult.Sent, first)
        assertEquals(1, callCount.get())
        assertEquals("https://sendwelcomeemail-example.a.run.app/", capturedUrl)
        assertEquals("Bearer firebase_id_token_abc", capturedAuthHeader)

        val payload = JSONObject(capturedBody)
        assertEquals("Alice", payload.getString("displayName"))
        assertFalseKeys(payload)

        // Repeat call must not hit the backend again
        val second = service.sendWelcomeEmailIfNeeded(
            uid = "uid_new_1",
            email = "alice@example.com",
            displayName = "Alice",
            isNewUser = true
        )
        assertEquals(WelcomeEmailDispatchResult.AlreadySent, second)
        assertEquals(1, callCount.get())
    }

    @Test
    fun `sendWelcomeEmailIfNeeded skips returning users and unconfigured backend URL`() = runBlocking {
        val callCount = AtomicInteger(0)
        val client = mockHttpClient { request ->
            callCount.incrementAndGet()
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("""{"status":"sent"}""".toResponseBody("application/json".toMediaType()))
                .build()
        }

        val unconfiguredService = WelcomeEmailService(
            appContext = context,
            db = null,
            httpClient = client,
            endpointUrlProvider = { "" },
            idTokenProvider = { "firebase_id_token_abc" }
        )

        val unconfiguredResult = unconfiguredService.sendWelcomeEmailIfNeeded(
            uid = "uid_new_2",
            email = "bob@example.com",
            displayName = "Bob",
            isNewUser = true
        )
        assertEquals(WelcomeEmailDispatchResult.NotConfigured, unconfiguredResult)
        assertEquals(0, callCount.get())

        val configuredService = WelcomeEmailService(
            appContext = context,
            db = null,
            httpClient = client,
            endpointUrlProvider = { "https://sendwelcomeemail-example.a.run.app" },
            idTokenProvider = { "firebase_id_token_abc" }
        )

        val returningResult = configuredService.sendWelcomeEmailIfNeeded(
            uid = "uid_returning",
            email = "returning@example.com",
            displayName = "Returning Fan",
            isNewUser = false,
            accountCreationTimestampMs = 1_000_000L,
            lastSignInTimestampMs = 2_000_000L
        )
        assertEquals(WelcomeEmailDispatchResult.NotFirstSignIn, returningResult)
        assertEquals(0, callCount.get())
    }

    @Test
    fun `sendWelcomeEmailIfNeeded retries after transient 503 failure`() = runBlocking {
        val callCount = AtomicInteger(0)
        val client = mockHttpClient { request ->
            val attempt = callCount.incrementAndGet()
            if (attempt == 1) {
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(503)
                    .message("Service Unavailable")
                    .body("Retry later".toResponseBody("text/plain".toMediaType()))
                    .build()
            } else {
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("""{"status":"sent"}""".toResponseBody("application/json".toMediaType()))
                    .build()
            }
        }

        val service = WelcomeEmailService(
            appContext = context,
            db = null,
            httpClient = client,
            endpointUrlProvider = { "https://sendwelcomeemail-example.a.run.app" },
            idTokenProvider = { "firebase_id_token_abc" }
        )

        val failed = service.sendWelcomeEmailIfNeeded(
            uid = "uid_retry_1",
            email = "retry@example.com",
            displayName = "Retry User",
            isNewUser = true
        )
        assertTrue(failed is WelcomeEmailDispatchResult.Failed)

        val retried = service.sendWelcomeEmailIfNeeded(
            uid = "uid_retry_1",
            email = "retry@example.com",
            displayName = "Retry User",
            isNewUser = false
        )
        assertEquals(WelcomeEmailDispatchResult.Sent, retried)
        assertEquals(2, callCount.get())
    }

    @Test
    fun `sendWelcomeEmailIfNeeded rejects non-JSON 200 response such as Hello World starter worker`() = runBlocking {
        val callCount = AtomicInteger(0)
        val client = mockHttpClient { request ->
            val attempt = callCount.incrementAndGet()
            if (attempt == 1) {
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("Hello World!".toResponseBody("text/plain".toMediaType()))
                    .build()
            } else {
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("""{"status":"sent"}""".toResponseBody("application/json".toMediaType()))
                    .build()
            }
        }

        val service = WelcomeEmailService(
            appContext = context,
            db = null,
            httpClient = client,
            endpointUrlProvider = { "https://dry-lake-3e0d.sakalundinternational.workers.dev/" },
            idTokenProvider = { "firebase_id_token_abc" }
        )

        val starterResult = service.sendWelcomeEmailIfNeeded(
            uid = "uid_starter_check",
            email = "starter@example.com",
            displayName = "Starter",
            isNewUser = true
        )
        assertTrue(starterResult is WelcomeEmailDispatchResult.Failed)

        val retriedResult = service.sendWelcomeEmailIfNeeded(
            uid = "uid_starter_check",
            email = "starter@example.com",
            displayName = "Starter",
            isNewUser = false
        )
        assertEquals(WelcomeEmailDispatchResult.Sent, retriedResult)
        assertEquals(2, callCount.get())
    }

    @Test
    fun `WelcomeEmailRecord payload matches Firestore security rules schema`() {
        assertNotNull(WelcomeEmailRecord())
        val payload = WelcomeEmailRecord.createPayload("user_123", "fan@example.com")
        assertEquals(
            setOf("userId", "recipientEmail", "status", "provider", "sentAt", "updatedAt"),
            payload.keys
        )
        assertEquals("user_123", payload["userId"])
        assertEquals("fan@example.com", payload["recipientEmail"])
        assertEquals("sent", payload["status"])
        assertEquals("backend_proxy", payload["provider"])
    }

    private fun assertFalseKeys(json: JSONObject) {
        assertTrue(!json.has("service_id"))
        assertTrue(!json.has("template_id"))
        assertTrue(!json.has("user_id"))
        assertTrue(!json.has("accessToken"))
    }

    private fun mockHttpClient(handler: (okhttp3.Request) -> Response): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain -> handler(chain.request()) })
            .build()
    }
}
