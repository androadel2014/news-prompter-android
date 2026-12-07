package com.andrewmetry.newsprompter.drive

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/** Thrown when Drive is needed but the owner hasn't signed in (or must approve access again). */
class DriveNotSignedInException(message: String = "Not signed in to Google Drive.") : Exception(message)

/**
 * Google sign-in + Drive authorization via Google Identity Services' AuthorizationClient.
 * The first call (from a screen) shows the account picker and consent; after that, calls
 * from anywhere — including background upload workers — return a fresh access token silently.
 */
object DriveAuth {
    private const val TAG = "DriveAuth"

    sealed interface Outcome {
        data class Token(val accessToken: String) : Outcome
        data class NeedsUser(val pendingIntent: PendingIntent?) : Outcome
        data class Failed(val message: String) : Outcome
    }

    private fun request(): AuthorizationRequest = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(DriveConfig.SCOPE_DRIVE), Scope("email")))
        .build()

    suspend fun authorize(context: Context): Outcome = try {
        val result = Identity.getAuthorizationClient(context).authorize(request()).await()
        when {
            result.hasResolution() -> Outcome.NeedsUser(result.pendingIntent)
            result.accessToken != null -> Outcome.Token(result.accessToken!!)
            else -> Outcome.Failed("Google didn't return Drive access. Please try again.")
        }
    } catch (e: ApiException) {
        Log.w(TAG, "authorize failed: ${e.statusCode}", e)
        Outcome.Failed(apiMessage(e))
    } catch (e: Exception) {
        Log.w(TAG, "authorize failed", e)
        Outcome.Failed(e.message ?: "Google sign-in failed.")
    }

    /** Silent token for background work; null if the owner must act in the app first. */
    suspend fun silentToken(context: Context): String? =
        (authorize(context.applicationContext) as? Outcome.Token)?.accessToken

    /** Reads the result after the account picker / consent screen. */
    fun tokenFromIntent(context: Context, data: Intent?): String? = try {
        Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data).accessToken
    } catch (e: ApiException) {
        Log.w(TAG, "consent result failed: ${e.statusCode}", e)
        null
    }

    /** Drops a cached token that Drive rejected (401) so the next call fetches a new one. */
    suspend fun invalidate(context: Context, token: String) = withContext(Dispatchers.IO) {
        runCatching { GoogleAuthUtil.clearToken(context.applicationContext, token) }
    }

    private fun apiMessage(e: ApiException): String = when (e.statusCode) {
        7 -> "No internet connection."
        10 -> "Google sign-in isn't set up for this app build yet (Android OAuth client / SHA-1 — see README, Google Cloud step 4)."
        16 -> "Sign-in was cancelled."
        else -> "Google sign-in failed (code ${e.statusCode})."
    }
}
