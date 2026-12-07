package com.andrewmetry.newsprompter.upload

import android.content.Context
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
import com.andrewmetry.newsprompter.data.Recording
import com.andrewmetry.newsprompter.data.UploadState
import com.andrewmetry.newsprompter.drive.ChunkResult
import com.andrewmetry.newsprompter.drive.DriveApi
import com.andrewmetry.newsprompter.drive.DriveConfig
import com.andrewmetry.newsprompter.drive.DriveNotSignedInException
import com.andrewmetry.newsprompter.drive.DriveSessionExpiredException
import com.andrewmetry.newsprompter.drive.DriveSync
import com.andrewmetry.newsprompter.upload.UploadWorker.Companion.KEY_RECORDING_ID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Uploads one recording into the Drive "Recordings" folder with a resumable session,
 * in 8 MiB chunks. The session URI and progress are saved after every chunk, so if the
 * app is closed, the phone restarts or the network drops, the next run continues from the
 * last confirmed byte. When the recording belongs to an assignment, the assignment's Drive
 * file is then renamed DONE_<name>.
 */
class UploadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val id = inputData.getString(KEY_RECORDING_ID) ?: return Result.failure()
        val repo = AppGraph.recordings
        val recording = repo.get(id) ?: return Result.success() // deleted meanwhile
        if (recording.uploadState == UploadState.UPLOADED) return markAssignmentDone(recording)

        val file = File(recording.filePath)
        if (!file.exists() || file.length() == 0L) {
            repo.modify(id) {
                it.copy(uploadState = UploadState.WAITING, lastError = "The video file is missing from this phone.")
            }
            return Result.failure()
        }
        if (!DriveSync.isSignedIn) {
            repo.modify(id) {
                it.copy(
                    uploadState = UploadState.WAITING,
                    lastError = "Waiting for Google Drive — tap Sign in with Google. The video is safe on this phone.",
                )
            }
            return Result.failure() // re-queued automatically after sign-in
        }

        repo.modify(id) { it.copy(uploadState = UploadState.UPLOADING, lastError = null) }
        val total = file.length()

        return try {
            var session = recording.sessionUri
            var offset = 0L
            var driveFileId: String? = null

            if (session != null) {
                try {
                    when (val r = DriveApi.withToken { DriveApi.queryResumable(it, session!!, total) }) {
                        is ChunkResult.Partial -> offset = r.nextOffset
                        is ChunkResult.Done -> driveFileId = r.fileId
                    }
                } catch (e: DriveSessionExpiredException) {
                    session = null
                }
            }
            if (driveFileId == null && session == null) {
                session = DriveApi.withToken {
                    DriveApi.startResumable(it, DriveConfig.RECORDINGS_FOLDER_ID, recording.remoteName, "video/mp4", total)
                }
                offset = 0L
                val newSession = session
                repo.modify(id) { it.copy(sessionUri = newSession, progress = 0) }
            }

            while (driveFileId == null) {
                val length = minOf(DriveApi.CHUNK_SIZE, total - offset)
                val result = if (length <= 0) {
                    DriveApi.withToken { DriveApi.queryResumable(it, session!!, total) }
                } else {
                    DriveApi.withToken { DriveApi.putChunk(it, session!!, file, offset, length, total) }
                }
                when (result) {
                    is ChunkResult.Done -> driveFileId = result.fileId
                    is ChunkResult.Partial -> {
                        if (length <= 0 && result.nextOffset >= total) {
                            throw java.io.IOException("Drive has all the bytes but didn't confirm the file.")
                        }
                        offset = result.nextOffset
                        val percent = ((offset * 100) / total).toInt().coerceIn(0, 99)
                        val currentSession = session
                        repo.modify(id) {
                            it.copy(uploadState = UploadState.UPLOADING, progress = percent, sessionUri = currentSession)
                        }
                    }
                }
            }

            val fileId = driveFileId
            val uploaded = repo.modify(id) {
                it.copy(
                    uploadState = UploadState.UPLOADED,
                    progress = 100,
                    sessionUri = null,
                    lastError = null,
                    uploadedAt = System.currentTimeMillis(),
                    driveFileId = fileId,
                )
            } ?: return Result.success()
            markAssignmentDone(uploaded)
        } catch (e: CancellationException) {
            // WorkManager stopped us (network lost, time limit). The session URI is saved,
            // so the next run resumes from the last confirmed chunk.
            withContext(NonCancellable) {
                repo.modify(id) {
                    if (it.uploadState == UploadState.UPLOADING) it.copy(uploadState = UploadState.WAITING) else it
                }
            }
            throw e
        } catch (e: DriveNotSignedInException) {
            repo.modify(id) {
                it.copy(uploadState = UploadState.WAITING, lastError = (e.message ?: "Sign in to Google Drive.") + " The video is safe on this phone.")
            }
            Result.failure()
        } catch (e: Exception) {
            Log.w(TAG, "Upload failed for $id (attempt $runAttemptCount)", e)
            val giveUp = runAttemptCount >= MAX_ATTEMPTS
            repo.modify(id) {
                it.copy(
                    uploadState = UploadState.WAITING,
                    lastError = DriveSync.friendlyMessage(e) +
                        if (giveUp) " Tap Upload to try again." else " Trying again automatically.",
                )
            }
            if (giveUp) Result.failure() else Result.retry()
        }
    }

    private suspend fun markAssignmentDone(recording: Recording): Result {
        val assignmentId = recording.assignmentId
        if (assignmentId == null || recording.assignmentMarkedDone) return Result.success()
        return try {
            DriveSync.markDone(assignmentId)
            AppGraph.recordings.modify(recording.id) { it.copy(assignmentMarkedDone = true) }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't mark assignment $assignmentId as DONE", e)
            if (runAttemptCount >= MAX_ATTEMPTS) Result.failure() else Result.retry()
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
            .setInputData(workDataOf(KEY_RECORDING_ID to recordingId))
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

    /** App start / sign-in: re-queue every recording not uploaded yet (or not yet marked DONE). */
    suspend fun reconcile(context: Context) {
        val repo = AppGraph.recordings
        repo.current.forEach { rec ->
            val needsUpload = rec.uploadState != UploadState.UPLOADED
            val needsDoneMark = rec.uploadState == UploadState.UPLOADED &&
                rec.assignmentId != null && !rec.assignmentMarkedDone
            if (!needsUpload && !needsDoneMark) return@forEach
            if (rec.uploadState == UploadState.UPLOADING) {
                repo.modify(rec.id) { it.copy(uploadState = UploadState.WAITING) }
            }
            if (needsDoneMark || File(rec.filePath).exists()) enqueue(context, rec.id)
        }
    }
}
