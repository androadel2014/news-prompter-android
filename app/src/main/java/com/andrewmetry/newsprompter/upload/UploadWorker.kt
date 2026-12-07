package com.andrewmetry.newsprompter.upload

import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.andrewmetry.newsprompter.AppGraph
import com.andrewmetry.newsprompter.cloud.CloudConfig
import com.andrewmetry.newsprompter.cloud.CloudSync
import com.andrewmetry.newsprompter.data.UploadState
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.UploadTask
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Uploads one recording to Firebase Storage with a resumable session.
 * The session URI is saved as the upload goes, so if the app is closed, the phone
 * reboots or the network drops, the next attempt continues instead of starting over.
 */
class UploadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val id = inputData.getString(KEY_RECORDING_ID) ?: return Result.failure()
        val repo = AppGraph.recordings
        val recording = repo.get(id) ?: return Result.success() // deleted meanwhile
        if (recording.uploadState == UploadState.UPLOADED) return Result.success()

        val file = File(recording.filePath)
        if (!file.exists() || file.length() == 0L) {
            repo.modify(id) {
                it.copy(uploadState = UploadState.WAITING, lastError = "The video file is missing from this phone.")
            }
            return Result.failure()
        }
        if (!CloudConfig.isConfigured(applicationContext)) {
            repo.modify(id) {
                it.copy(
                    uploadState = UploadState.WAITING,
                    lastError = "Cloud isn't connected yet — the app needs its Firebase file (README). The video is safe on this phone.",
                )
            }
            return Result.failure()
        }

        repo.modify(id) { it.copy(uploadState = UploadState.UPLOADING, lastError = null) }

        var task: UploadTask? = null
        val resumedFrom = recording.sessionUri
        return try {
            CloudSync.ensureSignedIn()
            val ref = FirebaseStorage.getInstance().reference.child(recording.storagePath)
            val metadata = StorageMetadata.Builder()
                .setContentType("video/mp4")
                .setCustomMetadata("scriptTitle", recording.scriptTitle.take(500))
                .setCustomMetadata("assignmentId", recording.assignmentId ?: "free")
                .setCustomMetadata("durationMs", recording.durationMs.toString())
                .setCustomMetadata("recordedAt", recording.createdAt.toString())
                .setCustomMetadata("camera", recording.lensFacing)
                .setCustomMetadata("device", "${Build.MANUFACTURER} ${Build.MODEL}")
                .build()
            val source = Uri.fromFile(file)
            val upload = if (resumedFrom != null) {
                ref.putFile(source, metadata, Uri.parse(resumedFrom))
            } else {
                ref.putFile(source, metadata)
            }
            task = upload

            val latestPercent = AtomicInteger(recording.progress)
            val latestSession = AtomicReference<String?>(recording.sessionUri)
            upload.addOnProgressListener { snap ->
                snap.uploadSessionUri?.let { latestSession.set(it.toString()) }
                if (snap.totalByteCount > 0) {
                    latestPercent.set(((snap.bytesTransferred * 100) / snap.totalByteCount).toInt())
                }
            }

            coroutineScope {
                val saver = launch {
                    var savedPercent = -1
                    var savedSession: String? = recording.sessionUri
                    while (isActive) {
                        delay(700)
                        val p = latestPercent.get()
                        val s = latestSession.get()
                        if (p != savedPercent || s != savedSession) {
                            repo.modify(id) {
                                it.copy(
                                    uploadState = UploadState.UPLOADING,
                                    progress = p,
                                    sessionUri = s ?: it.sessionUri,
                                )
                            }
                            savedPercent = p
                            savedSession = s
                        }
                    }
                }
                try {
                    upload.await()
                } finally {
                    saver.cancel()
                }
            }

            repo.modify(id) {
                it.copy(
                    uploadState = UploadState.UPLOADED,
                    progress = 100,
                    sessionUri = null,
                    lastError = null,
                    uploadedAt = System.currentTimeMillis(),
                )
            }
            Result.success()
        } catch (e: CancellationException) {
            // WorkManager stopped us (network lost, time limit, app update). Pause keeps the
            // resumable session alive; the next run continues from the saved session URI.
            runCatching { task?.pause() }
            AppGraph.appScope.launch {
                repo.modify(id) { if (it.uploadState == UploadState.UPLOADING) it.copy(uploadState = UploadState.WAITING) else it }
            }
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Upload failed for $id (attempt $runAttemptCount)", e)
            val giveUp = runAttemptCount >= MAX_ATTEMPTS
            repo.modify(id) {
                it.copy(
                    uploadState = UploadState.WAITING,
                    // A broken resume session is discarded so the next try starts cleanly.
                    sessionUri = if (resumedFrom != null) null else it.sessionUri,
                    progress = if (resumedFrom != null) 0 else it.progress,
                    lastError = CloudSync.friendlyMessage(e) +
                        if (giveUp) " Tap Upload to try again." else " Trying again automatically.",
                )
            }
            if (giveUp) Result.failure() else Result.retry()
        }
    }

    companion object {
        private const val TAG = "UploadWorker"
        const val KEY_RECORDING_ID = "recording_id"
        private const val MAX_ATTEMPTS = 10
    }
}

object UploadScheduler {
    private fun workName(id: String) = "upload-$id"

    fun enqueue(context: Context, recordingId: String, restart: Boolean = false) {
        val request = OneTimeWorkRequestBuilder<UploadWorker>()
            .setInputData(workDataOf(UploadWorker.KEY_RECORDING_ID to recordingId))
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag("uploads")
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            workName(recordingId),
            if (restart) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            request,
        )
    }

    fun cancel(context: Context, recordingId: String) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(recordingId))
    }

    /** Called at app start: re-queues every recording that isn't uploaded yet. */
    suspend fun reconcile(context: Context) {
        val repo = AppGraph.recordings
        repo.current.filter { it.uploadState != UploadState.UPLOADED }.forEach { rec ->
            if (rec.uploadState == UploadState.UPLOADING) {
                repo.modify(rec.id) { it.copy(uploadState = UploadState.WAITING) }
            }
            if (File(rec.filePath).exists()) enqueue(context, rec.id)
        }
    }
}
