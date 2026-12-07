package com.andrewmetry.newsprompter.cloud

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.andrewmetry.newsprompter.AppGraph
import com.andrewmetry.newsprompter.drive.DriveNotSignedInException
import com.andrewmetry.newsprompter.drive.DriveSync
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

/** Firebase is used ONLY for push (FCM). Everything else lives in Google Drive. */
object CloudConfig {
    /** Optional fallback topic; kiko-sender normally addresses the token from fcm-token.txt. */
    const val TOPIC = "newsprompter"

    /** project_id of the placeholder google-services.json committed to the repo. */
    const val PLACEHOLDER_PROJECT_ID = "newsprompter-placeholder"

    fun isConfigured(context: Context): Boolean = runCatching {
        FirebaseApp.getApps(context).isNotEmpty() &&
            FirebaseApp.getInstance().options.projectId != PLACEHOLDER_PROJECT_ID
    }.getOrDefault(false)
}

object Push {
    fun start(context: Context) {
        if (!CloudConfig.isConfigured(context)) return
        runCatching { FirebaseMessaging.getInstance().isAutoInitEnabled = true }
        AppGraph.appScope.launch {
            runCatching { FirebaseMessaging.getInstance().subscribeToTopic(CloudConfig.TOPIC).await() }
        }
        TokenSyncWorker.enqueue(context)
    }

    suspend fun deviceToken(context: Context): String? {
        if (!CloudConfig.isConfigured(context)) return null
        return runCatching { FirebaseMessaging.getInstance().token.await() }.getOrNull()
    }

    fun onNewToken(context: Context) {
        AppGraph.appScope.launch {
            runCatching { FirebaseMessaging.getInstance().subscribeToTopic(CloudConfig.TOPIC).await() }
        }
        TokenSyncWorker.enqueue(context)
    }
}

/** Writes this phone's FCM token to Drive (News Prompter/fcm-token.txt) so the assistant can push to it. */
class TokenSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!CloudConfig.isConfigured(applicationContext)) return Result.success()
        if (!DriveSync.isSignedIn) return Result.success() // runs again right after sign-in
        val token = Push.deviceToken(applicationContext) ?: return Result.retry()
        return try {
            DriveSync.writeFcmToken(token)
            AppGraph.settings.lastTokenWritten = token
            Result.success()
        } catch (e: DriveNotSignedInException) {
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount >= 8) Result.failure() else Result.retry()
        }
    }

    companion object {
        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<TokenSyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("fcm-token-to-drive", ExistingWorkPolicy.REPLACE, request)
        }
    }
}
