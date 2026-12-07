package com.andrewmetry.newsprompter.ui.components

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.andrewmetry.newsprompter.drive.DriveAuth
import com.andrewmetry.newsprompter.drive.DriveConfig
import com.andrewmetry.newsprompter.drive.DriveSync
import com.andrewmetry.newsprompter.util.findActivity
import kotlinx.coroutines.launch

/**
 * Returns a function that runs Google sign-in with Drive access (account picker + consent
 * when needed). [onResult] gets a plain-language message to show.
 */
@Composable
fun rememberDriveSignIn(onResult: (success: Boolean, message: String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(onResult)

    suspend fun finish(token: String) {
        DriveSync.onAuthorized(context, token).fold(
            onSuccess = { email ->
                val note = if (!email.equals(DriveConfig.EXPECTED_ACCOUNT, ignoreCase = true) && email.contains("@"))
                    " Note: this isn't ${DriveConfig.EXPECTED_ACCOUNT} — make sure the News Prompter folders are shared with it."
                else ""
                latest(true, "Connected to Google Drive as $email.$note")
            },
            onFailure = { latest(false, DriveSync.friendlyMessage(it)) },
        )
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val token = if (result.resultCode == Activity.RESULT_OK) DriveAuth.tokenFromIntent(context, result.data) else null
        if (token == null) {
            latest(false, "Google sign-in was cancelled. Drive features stay off until you sign in.")
        } else {
            scope.launch { finish(token) }
        }
    }

    return remember(launcher) {
        {
            scope.launch {
                when (val outcome = DriveAuth.authorize(context.findActivity() ?: context)) {
                    is DriveAuth.Outcome.Token -> finish(outcome.accessToken)
                    is DriveAuth.Outcome.NeedsUser -> {
                        val pending = outcome.pendingIntent
                        if (pending == null) latest(false, "Google sign-in couldn't start. Please try again.")
                        else launcher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                    }
                    is DriveAuth.Outcome.Failed -> latest(false, outcome.message)
                }
            }
            Unit
        }
    }
}
