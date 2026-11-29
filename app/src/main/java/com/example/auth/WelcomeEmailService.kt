package com.example.auth

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.example.BuildConfig
import com.example.R
import com.example.data.repository.OperationType
import com.example.data.repository.handleFirestoreError
import com.example.model.TrialEntitlementCalculator
import com.example.model.WelcomeEmailDispatchResult
import com.example.model.WelcomeEmailRecord
import com.google.firebase.Firebase
import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.abs

class WelcomeEmailService(
    private val appContext: Context,
    private val db: FirebaseFirestore?,
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val endpointUrlProvider: suspend () -> String? = { resolveEndpointUrl(db) },
    private val idTokenProvider: suspend () -> String? = { fetchCurrentFirebaseIdToken() }
) {
    private val prefs: SharedPreferences = appContext.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    suspend fun sendWelcomeEmailIfNeeded(
        uid: String,
        email: String?,
        displayName: String?,
        isNewUser: Boolean,
        accountCreationTimestampMs: Long = 0L,
        lastSignInTimestampMs: Long = 0L
    ): WelcomeEmailDispatchResult {
        if (uid.isBlank()) return WelcomeEmailDispatchResult.NotFirstSignIn

        return dispatchMutex.withLock {
            if (prefs.getBoolean(sentKey(uid), false)) {
                return@withLock WelcomeEmailDispatchResult.AlreadySent
            }

            val hasPendingRetry = prefs.getBoolean(pendingKey(uid), false)
            val isFreshAccountWindow = accountCreationTimestampMs > 0L &&
                lastSignInTimestampMs >= accountCreationTimestampMs &&
                abs(lastSignInTimestampMs - accountCreationTimestampMs) <= NEW_ACCOUNT_WINDOW_MS

            if (!isNewUser && !hasPendingRetry && !isFreshAccountWindow) {
                return@withLock WelcomeEmailDispatchResult.NotFirstSignIn
            }

            val resolvedEmail = email?.trim().orEmpty()
            if (!EMAIL_REGEX.matches(resolvedEmail)) {
                Log.w(TAG, "Skipping welcome email for uid=$uid because account email is missing or invalid.")
                return@withLock WelcomeEmailDispatchResult.MissingEmail
            }

            val endpointUrl = normalizeHttpsUrl(endpointUrlProvider())
            if (endpointUrl == null) {
                Log.w(
                    TAG,
                    "Welcome email backend HTTPS endpoint is not configured yet " +
                        "(set BuildConfig.WELCOME_EMAIL_BACKEND_URL or Firestore appConfig/welcomeEmail.endpointUrl)."
                )
                return@withLock WelcomeEmailDispatchResult.NotConfigured
            }

            // Check durable Firestore onboarding marker so reinstalling or switching devices never re-sends.
            val onboardingDocRef = db?.collection("users")
                ?.document(uid)
                ?.collection(WelcomeEmailRecord.COLLECTION_ONBOARDING)
                ?.document(WelcomeEmailRecord.DOC_ID_WELCOME_EMAIL)

            if (onboardingDocRef != null) {
                try {
                    val serverSnap = onboardingDocRef.get(Source.SERVER).await()
                    if (serverSnap.exists()) {
                        prefs.edit()
                            .putBoolean(sentKey(uid), true)
                            .remove(pendingKey(uid))
                            .apply()
                        return@withLock WelcomeEmailDispatchResult.AlreadySent
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val fsError = generateSequence(e as Throwable) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    handleFirestoreError(fsError ?: e, OperationType.GET, onboardingDocRef.path)
                    if (fsError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        return@withLock WelcomeEmailDispatchResult.Failed(
                            reason = fsError.localizedMessage ?: "Firestore permission denied checking onboarding status."
                        )
                    }
                }
            }

            val idToken = try {
                idTokenProvider()?.trim()?.takeIf { it.isNotEmpty() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Unable to obtain Firebase ID token for welcome email backend call.", e)
                null
            }

            if (idToken == null) {
                prefs.edit().putBoolean(pendingKey(uid), true).apply()
                return@withLock WelcomeEmailDispatchResult.MissingAuthToken
            }

            prefs.edit().putBoolean(pendingKey(uid), true).apply()

            val payloadJson = buildBackendPayloadJson(displayName = displayName)

            val dispatchOutcome = withContext(Dispatchers.IO) {
                executeBackendRequest(
                    endpointUrl = endpointUrl,
                    firebaseIdToken = idToken,
                    payloadJson = payloadJson
                )
            }

            when (dispatchOutcome) {
                is BackendHttpResult.Success -> {
                    prefs.edit()
                        .putBoolean(sentKey(uid), true)
                        .remove(pendingKey(uid))
                        .apply()

                    // Firebase Functions writes this record server-side via Admin SDK;
                    // stateless proxies (e.g. Cloudflare Worker) rely on the client recording it once if absent.
                    if (onboardingDocRef != null) {
                        withContext(NonCancellable) {
                            runCatching {
                                val existing = onboardingDocRef.get(Source.SERVER).await()
                                if (!existing.exists()) {
                                    onboardingDocRef.set(
                                        WelcomeEmailRecord.createPayload(
                                            userId = uid,
                                            recipientEmail = resolvedEmail
                                        )
                                    ).await()
                                }
                            }.onFailure { err ->
                                if (err is CancellationException) throw err
                                handleFirestoreError(err, OperationType.CREATE, onboardingDocRef.path)
                            }
                        }
                    }

                    if (dispatchOutcome.alreadySent) {
                        WelcomeEmailDispatchResult.AlreadySent
                    } else {
                        Log.i(TAG, "Welcome email dispatched via backend proxy for new user uid=$uid")
                        WelcomeEmailDispatchResult.Sent
                    }
                }

                is BackendHttpResult.HttpFailure -> {
                    val isTransient = dispatchOutcome.statusCode in 500..599 ||
                        dispatchOutcome.statusCode == 429 ||
                        dispatchOutcome.statusCode in 200..299
                    if (!isTransient) {
                        prefs.edit().remove(pendingKey(uid)).apply()
                    }
                    Log.w(
                        TAG,
                        "Welcome email backend returned HTTP ${dispatchOutcome.statusCode}: ${dispatchOutcome.detail}"
                    )
                    WelcomeEmailDispatchResult.Failed(
                        statusCode = dispatchOutcome.statusCode,
                        reason = dispatchOutcome.detail
                    )
                }

                is BackendHttpResult.NetworkFailure -> {
                    Log.w(TAG, "Network failure calling welcome email backend; queued for retry.", dispatchOutcome.error)
                    WelcomeEmailDispatchResult.Failed(
                        reason = dispatchOutcome.error.localizedMessage ?: "Network error calling welcome email backend"
                    )
                }
            }
        }
    }

    private fun executeBackendRequest(
        endpointUrl: String,
        firebaseIdToken: String,
        payloadJson: String
    ): BackendHttpResult {
        val request = Request.Builder()
            .url(endpointUrl)
            .post(payloadJson.toRequestBody(JSON_MEDIA_TYPE))
            .header("Authorization", "Bearer $firebaseIdToken")
            .header("Accept", "application/json")
            .build()

        return try {
            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string()?.trim().orEmpty()
                if (response.isSuccessful) {
                    val status = runCatching { JSONObject(rawBody).optString("status") }.getOrNull().orEmpty()
                    when {
                        status.equals("sent", ignoreCase = true) ->
                            BackendHttpResult.Success(alreadySent = false)
                        status.equals("already_sent", ignoreCase = true) ->
                            BackendHttpResult.Success(alreadySent = true)
                        else -> BackendHttpResult.HttpFailure(
                            statusCode = response.code,
                            detail = "Unexpected backend response (expected JSON status='sent'): ${rawBody.take(120)}"
                        )
                    }
                } else {
                    BackendHttpResult.HttpFailure(
                        statusCode = response.code,
                        detail = rawBody.take(200).ifBlank { "HTTP ${response.code}" }
                    )
                }
            }
        } catch (e: IOException) {
            BackendHttpResult.NetworkFailure(e)
        }
    }

    private sealed interface BackendHttpResult {
        data class Success(val alreadySent: Boolean) : BackendHttpResult
        data class HttpFailure(val statusCode: Int, val detail: String) : BackendHttpResult
        data class NetworkFailure(val error: IOException) : BackendHttpResult
    }

    companion object {
        private const val TAG = "WelcomeEmailService"
        private const val PREFS_NAME = "silverscreen_welcome_email_prefs"
        private const val APP_NAME_DISPLAY = "SilverScreen"
        private const val DEFAULT_RECIPIENT_NAME = "SilverScreen Fan"
        private const val NEW_ACCOUNT_WINDOW_MS = 20_000L

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val EMAIL_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
        private val dispatchMutex = Mutex()
        private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        @Volatile
        private var cachedInstance: WelcomeEmailService? = null

        fun getInstance(context: Context): WelcomeEmailService {
            return cachedInstance ?: synchronized(this) {
                cachedInstance ?: run {
                    val appCtx = context.applicationContext
                    val db = runCatching {
                        val dbId = appCtx.getString(R.string.firestore_database_id)
                        if (dbId.isNotBlank()) {
                            FirebaseFirestore.getInstance(dbId)
                        } else {
                            FirebaseFirestore.getInstance()
                        }
                    }.getOrElse {
                        runCatching { FirebaseFirestore.getInstance() }.getOrNull()
                    }
                    WelcomeEmailService(appContext = appCtx, db = db).also {
                        cachedInstance = it
                    }
                }
            }
        }

        fun dispatchForSignInResult(
            context: Context,
            result: AuthResult
        ) {
            val user = result.user ?: return
            val isNewUser = result.additionalUserInfo?.isNewUser == true
            dispatchForUser(
                context = context,
                user = user,
                isNewUser = isNewUser
            )
        }

        fun retryPendingIfNeeded(
            context: Context,
            user: FirebaseUser?
        ) {
            if (user == null) return
            val service = getInstance(context)
            if (!service.prefs.getBoolean(pendingKey(user.uid), false)) return
            dispatchForUser(
                context = context,
                user = user,
                isNewUser = false
            )
        }

        fun dispatchForUser(
            context: Context,
            user: FirebaseUser,
            isNewUser: Boolean
        ) {
            val email = resolveUserEmail(user)
            val displayName = user.displayName
            val uid = user.uid
            val creationMs = user.metadata?.creationTimestamp ?: 0L
            val lastSignInMs = user.metadata?.lastSignInTimestamp ?: 0L
            val service = getInstance(context)
            appScope.launch {
                runCatching {
                    service.sendWelcomeEmailIfNeeded(
                        uid = uid,
                        email = email,
                        displayName = displayName,
                        isNewUser = isNewUser,
                        accountCreationTimestampMs = creationMs,
                        lastSignInTimestampMs = lastSignInMs
                    )
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    Log.w(TAG, "Unexpected error dispatching welcome email", err)
                }
            }
        }

        fun resolveUserEmail(user: FirebaseUser?): String? {
            if (user == null) return null
            return user.email?.trim()?.takeIf { it.isNotEmpty() }
                ?: user.providerData.firstNotNullOfOrNull { info ->
                    info.email?.trim()?.takeIf { it.isNotEmpty() }
                }
        }

        fun normalizeHttpsUrl(rawUrl: String?): String? {
            val trimmed = rawUrl?.trim().orEmpty()
            if (!trimmed.startsWith("https://", ignoreCase = true)) return null
            return trimmed
        }

        fun buildBackendPayloadJson(displayName: String?): String {
            val cleanName = displayName?.trim()?.takeIf { it.isNotEmpty() } ?: DEFAULT_RECIPIENT_NAME
            return JSONObject().apply {
                put("displayName", cleanName)
                put("appName", APP_NAME_DISPLAY)
                put("trialDays", TrialEntitlementCalculator.TRIAL_DURATION_DAYS)
            }.toString()
        }

        suspend fun resolveEndpointUrl(db: FirebaseFirestore?): String? {
            normalizeHttpsUrl(BuildConfig.WELCOME_EMAIL_BACKEND_URL)?.let { return it }
            if (db == null) return null
            val configDoc = db.collection(WelcomeEmailRecord.COLLECTION_APP_CONFIG)
                .document(WelcomeEmailRecord.DOC_ID_WELCOME_EMAIL_CONFIG)
            return try {
                val snap = configDoc.get().await()
                if (!snap.exists()) return null
                val enabled = snap.getBoolean("enabled") ?: true
                if (!enabled) return null
                normalizeHttpsUrl(snap.getString("endpointUrl"))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.GET, configDoc.path)
                null
            }
        }

        private suspend fun fetchCurrentFirebaseIdToken(): String? {
            val currentUser = Firebase.auth.currentUser ?: return null
            return currentUser.getIdToken(false).await().token
        }

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .build()

        private fun sentKey(uid: String): String = "welcome_email_sent_$uid"
        private fun pendingKey(uid: String): String = "welcome_email_pending_$uid"
    }
}
