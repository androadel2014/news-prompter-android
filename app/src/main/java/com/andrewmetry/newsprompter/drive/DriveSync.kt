package com.andrewmetry.newsprompter.drive

import android.content.Context
import android.util.Log
import com.andrewmetry.newsprompter.AppGraph
import com.andrewmetry.newsprompter.cloud.TokenSyncWorker
import com.andrewmetry.newsprompter.data.Assignment
import com.andrewmetry.newsprompter.upload.UploadScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.net.UnknownHostException
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId

sealed interface DriveStatus {
    data object NotSignedIn : DriveStatus
    data object Connecting : DriveStatus
    data class Ready(val email: String) : DriveStatus
    /** Signed in before, but Google wants the owner to confirm access again (in the app). */
    data object NeedsApproval : DriveStatus
    data class Problem(val message: String) : DriveStatus
}

/** Assignments inbox ⇄ Drive "Assignments" folder, DONE_ marking and the FCM-token handoff. */
object DriveSync {
    private const val TAG = "DriveSync"

    private val _status = MutableStateFlow<DriveStatus>(DriveStatus.NotSignedIn)
    val status: StateFlow<DriveStatus> = _status.asStateFlow()

    private val refreshMutex = Mutex()

    val isSignedIn: Boolean get() = AppGraph.settings.driveEmail.value != null

    /** App start: if the owner signed in before, reconnect silently and sync. */
    fun start(context: Context) {
        val email = AppGraph.settings.driveEmail.value
        if (email == null) {
            _status.value = DriveStatus.NotSignedIn
            return
        }
        _status.value = DriveStatus.Connecting
        AppGraph.appScope.launch {
            when (val outcome = DriveAuth.authorize(context.applicationContext)) {
                is DriveAuth.Outcome.Token -> {
                    _status.value = DriveStatus.Ready(email)
                    TokenSyncWorker.enqueue(context)
                    refreshAssignments()
                }
                is DriveAuth.Outcome.NeedsUser -> _status.value = DriveStatus.NeedsApproval
                is DriveAuth.Outcome.Failed -> _status.value = DriveStatus.Problem(outcome.message)
            }
        }
    }

    /** Called after the owner completes Google sign-in in the app. */
    suspend fun onAuthorized(context: Context, accessToken: String): Result<String> = runCatching {
        val email = DriveApi.aboutEmail(accessToken) ?: "Google account"
        AppGraph.settings.setDriveEmail(email)
        _status.value = DriveStatus.Ready(email)
        TokenSyncWorker.enqueue(context)
        UploadScheduler.reconcile(context)
        refreshAssignments()
        email
    }.onFailure { e ->
        Log.w(TAG, "post sign-in setup failed", e)
        _status.value = DriveStatus.Problem(friendlyMessage(e))
    }

    fun signOut() {
        AppGraph.settings.setDriveEmail(null)
        _status.value = DriveStatus.NotSignedIn
    }

    /** Lists the Assignments folder (newest first) and downloads new/changed JSON files. */
    suspend fun refreshAssignments(): Result<Int> = refreshMutex.withLock {
        runCatching {
            val files = DriveApi.withToken { token ->
                DriveApi.listFolder(
                    token,
                    DriveConfig.ASSIGNMENTS_FOLDER_ID,
                    "mimeType = 'application/json' or name contains '.json'",
                )
            }
            val known = AppGraph.assignments.items.value
            val remote = mutableListOf<Assignment>()
            for (file in files) {
                val done = file.name.startsWith(DriveConfig.DONE_PREFIX)
                val local = known.firstOrNull { it.driveFileId == file.id }
                if (local != null && local.script != null && local.driveModified == file.modifiedTime) {
                    remote += local.copy(driveFileName = file.name, done = done || local.done)
                    continue
                }
                val text = runCatching {
                    DriveApi.withToken { token -> DriveApi.downloadText(token, file.id) }
                }.onFailure { Log.w(TAG, "download ${file.name} failed", it) }.getOrNull() ?: continue
                parseAssignment(text, file, done)?.let { remote += it }
            }
            val email = AppGraph.settings.driveEmail.value
            if (email != null) _status.value = DriveStatus.Ready(email)
            AppGraph.assignments.mergeFromCloud(remote)
        }.onFailure { e ->
            Log.w(TAG, "refresh failed", e)
            _status.value = when (e) {
                is DriveNotSignedInException ->
                    if (isSignedIn) DriveStatus.NeedsApproval else DriveStatus.NotSignedIn
                else -> DriveStatus.Problem(friendlyMessage(e))
            }
        }
    }

    /** Renames the assignment's Drive file to DONE_<name>. True when there's nothing left to do. */
    suspend fun markDone(assignmentId: String): Boolean {
        var assignment = AppGraph.assignments.get(assignmentId)
        if (assignment?.driveFileId == null) {
            refreshAssignments()
            assignment = AppGraph.assignments.get(assignmentId)
        }
        val found = assignment ?: return true // unknown assignment: nothing to rename
        val fileId = found.driveFileId ?: return true // not a Drive assignment (e.g. from 1.0.6)
        val currentName = found.driveFileName ?: "$assignmentId.json"
        if (currentName.startsWith(DriveConfig.DONE_PREFIX)) {
            AppGraph.assignments.markDone(assignmentId, currentName)
            return true
        }
        val newName = DriveConfig.DONE_PREFIX + currentName
        DriveApi.withToken { token -> DriveApi.rename(token, fileId, newName) }
        AppGraph.assignments.markDone(assignmentId, newName)
        return true
    }

    /** Creates or overwrites fcm-token.txt in the News Prompter root folder. */
    suspend fun writeFcmToken(fcmToken: String) {
        DriveApi.withToken { token ->
            val existing = DriveApi.listFolder(
                token, DriveConfig.ROOT_FOLDER_ID, "name = '${DriveConfig.FCM_TOKEN_FILE}'", max = 5,
            ).firstOrNull()
            if (existing == null) {
                DriveApi.createText(token, DriveConfig.ROOT_FOLDER_ID, DriveConfig.FCM_TOKEN_FILE, fcmToken)
            } else {
                try {
                    DriveApi.updateText(token, existing.id, fcmToken)
                } catch (e: DriveHttpException) {
                    if (e.code == 401) throw e
                    // Fallback: write a fresh file and retire the old one.
                    DriveApi.createText(token, DriveConfig.ROOT_FOLDER_ID, DriveConfig.FCM_TOKEN_FILE, fcmToken)
                    runCatching { DriveApi.rename(token, existing.id, "old-${DriveConfig.FCM_TOKEN_FILE}") }
                }
            }
        }
    }

    // ── Parsing ──

    /** {"id": "...", "headline": "...", "script": "...", "created_at": "..."} */
    private fun parseAssignment(text: String, file: DriveFile, done: Boolean): Assignment? = try {
        val o = JSONObject(text.trim().removePrefix("﻿"))
        val id = o.optString("id").trim().ifBlank {
            file.name.removePrefix(DriveConfig.DONE_PREFIX).removeSuffix(".json")
        }
        val headline = o.optString("headline").trim().ifBlank { id }
        val script = if (o.has("script") && !o.isNull("script")) o.optString("script") else ""
        Assignment(
            id = id,
            headline = headline,
            script = script,
            receivedAt = System.currentTimeMillis(),
            createdAt = parseTime(o.opt("created_at")) ?: parseTime(file.createdTime),
            driveFileId = file.id,
            driveFileName = file.name,
            driveModified = file.modifiedTime,
            done = done,
        )
    } catch (e: Exception) {
        Log.w(TAG, "Skipping ${file.name}: not valid assignment JSON", e)
        null
    }

    /** Accepts epoch seconds/milliseconds, ISO-8601 with or without zone, or "yyyy-MM-dd HH:mm:ss". */
    fun parseTime(value: Any?): Long? {
        if (value == null || value == JSONObject.NULL) return null
        if (value is Number) return value.toLong().let { if (it < 100_000_000_000L) it * 1000 else it }
        val s = value.toString().trim()
        if (s.isEmpty()) return null
        s.toLongOrNull()?.let { return if (it < 100_000_000_000L) it * 1000 else it }
        s.toDoubleOrNull()?.let { return (it * 1000).toLong() }
        runCatching { return Instant.parse(s).toEpochMilli() }
        runCatching { return OffsetDateTime.parse(s).toInstant().toEpochMilli() }
        runCatching {
            return LocalDateTime.parse(s.replace(' ', 'T')).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }
        return null
    }

    fun friendlyMessage(e: Throwable): String = when (e) {
        is DriveNotSignedInException -> e.message ?: "Sign in to Google Drive first."
        is UnknownHostException -> "No internet connection. It will try again automatically."
        is DriveHttpException -> e.message ?: "Google Drive error ${e.code}."
        is java.net.SocketTimeoutException -> "The connection to Google Drive timed out. It will try again."
        is java.io.IOException -> "Network problem talking to Google Drive. It will try again."
        else -> e.message?.take(160) ?: "Something went wrong talking to Google Drive."
    }
}
