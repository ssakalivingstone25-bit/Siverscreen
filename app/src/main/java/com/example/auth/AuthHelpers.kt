package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Brands
import compose.icons.fontawesomeicons.brands.Google
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.MessageDigest

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Suppress("DEPRECATION")
private fun getAppSigningSha1(context: Context): String? = runCatching {
    val pm = context.packageManager
    val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        pm.getPackageInfo(
            context.packageName,
            PackageManager.GET_SIGNING_CERTIFICATES
        ).signingInfo?.apkContentsSigners
    } else {
        pm.getPackageInfo(
            context.packageName,
            PackageManager.GET_SIGNATURES
        ).signatures
    }
    val certBytes = signatures?.firstOrNull()?.toByteArray() ?: return null
    val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
    digest.joinToString(":") { "%02X".format(it) }
}.getOrNull()

private fun isReauthFailure(detail: String): Boolean {
    return detail.contains("reauth", ignoreCase = true) ||
        detail.contains("[16]") ||
        detail.contains("16:")
}

private fun isDiagnosticCancellation(detail: String): Boolean {
    if (detail.isBlank()) return false
    return listOf(
        "28436", "blocked", "developer", "config", "network",
        "16:", "[16]", "10:", "[10]", "failed", "error",
        "sha", "oauth", "reauth", "matching credential", "timeout", "unavailable"
    ).any { keyword -> detail.contains(keyword, ignoreCase = true) }
}

private suspend fun exchangeGoogleCredentialForFirebase(
    context: Context,
    cred: Credential,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit
) {
    if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        val result = Firebase.auth.signInWithCredential(
            GoogleAuthProvider.getCredential(token, null)
        ).await()
        if (result.user != null || Firebase.auth.currentUser != null) {
            WelcomeEmailService.dispatchForSignInResult(context, result)
            onAuthSuccess()
        } else {
            onAuthError("Google sign-in completed, but Firebase session was not created. Please try again.")
        }
    } else {
        onAuthError("Unexpected credential type received.")
    }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val clientId = resolveDefaultWebClientId(context)
    if (clientId == null) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    scope.launch {
        try {
            val activityContext = context.findActivity() ?: context
            val cred = credentialManager.getCredential(activityContext, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val result = Firebase.auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()
                if (result.user != null || Firebase.auth.currentUser != null) {
                    WelcomeEmailService.dispatchForSignInResult(context, result)
                    onAuthSuccess()
                } else {
                    onUnauthenticated()
                }
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val clientId = resolveDefaultWebClientId(context)
    if (clientId == null) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found.")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()
    scope.launch {
        val activityContext = context.findActivity() ?: context
        try {
            val cred = credentialManager.getCredential(activityContext, request).credential
            exchangeGoogleCredentialForFirebase(context, cred, onAuthSuccess, onAuthError)
        } catch (e: GetCredentialCancellationException) {
            val detail = e.errorMessage?.toString()?.trim().orEmpty()
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: $detail (${e.message})", e)
            if (isReauthFailure(detail)) {
                try {
                    val fallbackOption = GetGoogleIdOption.Builder()
                        .setFilterByAuthorizedAccounts(false)
                        .setServerClientId(clientId)
                        .setAutoSelectEnabled(false)
                        .build()
                    val fallbackRequest = GetCredentialRequest.Builder()
                        .addCredentialOption(fallbackOption)
                        .build()
                    val fallbackCred = credentialManager.getCredential(activityContext, fallbackRequest).credential
                    exchangeGoogleCredentialForFirebase(context, fallbackCred, onAuthSuccess, onAuthError)
                    return@launch
                } catch (fallbackEx: GetCredentialCancellationException) {
                    val fbDetail = fallbackEx.errorMessage?.toString()?.trim().orEmpty()
                    Log.w("Auth", "Fallback GoogleIdOption cancelled: $fbDetail", fallbackEx)
                    if (!isDiagnosticCancellation(fbDetail)) {
                        onAuthCancelled()
                        return@launch
                    }
                    val sha1 = getAppSigningSha1(context)
                    val shaNote = sha1?.let { "\nApp SHA-1: $it" }.orEmpty()
                    onAuthError("Google Sign-In did not complete: ${fbDetail.ifBlank { detail }}$shaNote")
                } catch (fallbackEx: Exception) {
                    val fbDetail = (fallbackEx as? GetCredentialException)?.errorMessage?.toString()?.trim()
                        ?: fallbackEx.localizedMessage.orEmpty()
                    Log.e("Auth", "Fallback GoogleIdOption failed: $fbDetail", fallbackEx)
                    val sha1 = getAppSigningSha1(context)
                    val shaNote = sha1?.let { "\nApp SHA-1: $it" }.orEmpty()
                    onAuthError("Google Sign-In did not complete: ${fbDetail.ifBlank { detail }}$shaNote")
                }
            } else if (isDiagnosticCancellation(detail)) {
                val sha1 = getAppSigningSha1(context)
                val shaNote = sha1?.let { "\nApp SHA-1: $it" }.orEmpty()
                onAuthError("Google Sign-In did not complete: $detail$shaNote")
            } else {
                onAuthCancelled()
            }
        } catch (e: NoCredentialException) {
            val detail = e.errorMessage?.toString()?.trim().orEmpty()
            Log.w("Auth", "No Google credential available: $detail", e)
            onAuthError(
                if (detail.isNotBlank()) "No Google account credential available: $detail"
                else "No Google account found on this device. Add a Google account in device settings and try again."
            )
        } catch (e: GetCredentialException) {
            val detail = e.errorMessage?.toString()?.trim().orEmpty()
            Log.e("Auth", "Credential Manager error (${e.type}): $detail", e)
            val sha1 = if (isReauthFailure(detail)) getAppSigningSha1(context) else null
            val shaNote = sha1?.let { "\nApp SHA-1: $it" }.orEmpty()
            onAuthError((detail.ifBlank { e.localizedMessage ?: "Google Sign-In could not be completed." }) + shaNote)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Sign in failed. Please try again.")
        }
    }
}

fun signOut(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

private fun resolveDefaultWebClientId(context: Context): String? {
    return runCatching { context.getString(R.string.default_web_client_id) }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
}

@Composable
fun GoogleSignInButton(
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }

    Button(
        onClick = {
            isLoading = true
            onGoogleSignInClicked(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    isLoading = false
                    onAuthSuccess()
                },
                onAuthError = { msg ->
                    isLoading = false
                    onAuthError(msg)
                },
                scope = scope,
                onAuthCancelled = { isLoading = false }
            )
        },
        enabled = !isLoading,
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .testTag("google_sign_in_button"),
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        )
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.5.dp
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = FontAwesomeIcons.Brands.Google,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.auth_sign_in_cta),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
