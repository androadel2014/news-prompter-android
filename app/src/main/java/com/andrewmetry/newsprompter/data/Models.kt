package com.andrewmetry.newsprompter.data

import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

private fun JSONObject.optNullableString(key: String): String? =
    if (!has(key) || isNull(key)) null else optString(key)

private fun JSONObject.optNullableLong(key: String): Long? =
    if (!has(key) || isNull(key)) null else optLong(key)

/** A teleprompter script saved on the phone. Each line of [body] is one paragraph. */
data class Script(
    val id: String,
    val title: String,
    val body: String,
    val createdAt: Long,
    val updatedAt: Long,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("title", title)
        .put("body", body)
        .put("createdAt", createdAt)
        .put("updatedAt", updatedAt)

    companion object {
        fun fromJson(o: JSONObject) = Script(
            id = o.getString("id"),
            title = o.optString("title"),
            body = o.optString("body"),
            createdAt = o.optLong("createdAt"),
            updatedAt = o.optLong("updatedAt"),
        )
    }
}

/** A filming assignment: one JSON file the assistant writes into the Drive "Assignments" folder. */
data class Assignment(
    val id: String,
    val headline: String,
    /** Null until the JSON file has been downloaded from Drive (e.g. right after a push). */
    val script: String?,
    val receivedAt: Long,
    val createdAt: Long?,
    val opened: Boolean = false,
    val hidden: Boolean = false,
    /** Drive file id + name of the assignment JSON (null for a push that hasn't synced yet). */
    val driveFileId: String? = null,
    val driveFileName: String? = null,
    val driveModified: String? = null,
    /** True once the file has been renamed with the DONE_ prefix. */
    val done: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("headline", headline)
        .put("script", script ?: JSONObject.NULL)
        .put("receivedAt", receivedAt)
        .put("createdAt", createdAt ?: JSONObject.NULL)
        .put("opened", opened)
        .put("hidden", hidden)
        .put("driveFileId", driveFileId ?: JSONObject.NULL)
        .put("driveFileName", driveFileName ?: JSONObject.NULL)
        .put("driveModified", driveModified ?: JSONObject.NULL)
        .put("done", done)

    companion object {
        fun fromJson(o: JSONObject) = Assignment(
            id = o.getString("id"),
            headline = o.optString("headline"),
            script = o.optNullableString("script"),
            receivedAt = o.optLong("receivedAt"),
            createdAt = o.optNullableLong("createdAt"),
            opened = o.optBoolean("opened"),
            hidden = o.optBoolean("hidden"),
            driveFileId = o.optNullableString("driveFileId"),
            driveFileName = o.optNullableString("driveFileName"),
            driveModified = o.optNullableString("driveModified"),
            done = o.optBoolean("done"),
        )
    }
}

enum class UploadState { WAITING, UPLOADING, UPLOADED }

/** A video filmed in the app, plus its upload-back state. */
data class Recording(
    val id: String,
    val filePath: String,
    val createdAt: Long,
    val durationMs: Long,
    val sizeBytes: Long,
    val scriptTitle: String,
    val assignmentId: String?,
    val lensFacing: String,
    /** File name in the Drive "Recordings" folder: <assignmentId or free>__<yyyyMMdd-HHmmss>.mp4 */
    val remoteName: String,
    val uploadState: UploadState = UploadState.WAITING,
    val progress: Int = 0,
    /** Drive resumable-upload session URI, so an interrupted upload continues where it stopped. */
    val sessionUri: String? = null,
    val lastError: String? = null,
    val uploadedAt: Long? = null,
    val driveFileId: String? = null,
    /** For assignment recordings: the assignment file has been renamed DONE_ on Drive. */
    val assignmentMarkedDone: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("filePath", filePath)
        .put("createdAt", createdAt)
        .put("durationMs", durationMs)
        .put("sizeBytes", sizeBytes)
        .put("scriptTitle", scriptTitle)
        .put("assignmentId", assignmentId ?: JSONObject.NULL)
        .put("lensFacing", lensFacing)
        .put("remoteName", remoteName)
        .put("uploadState", uploadState.name)
        .put("progress", progress)
        .put("sessionUri", sessionUri ?: JSONObject.NULL)
        .put("lastError", lastError ?: JSONObject.NULL)
        .put("uploadedAt", uploadedAt ?: JSONObject.NULL)
        .put("driveFileId", driveFileId ?: JSONObject.NULL)
        .put("assignmentMarkedDone", assignmentMarkedDone)

    companion object {
        fun fromJson(o: JSONObject): Recording {
            // Records from 1.0.6 (Firebase Storage) have no "remoteName": their upload session
            // belonged to Firebase, so it is dropped and the Drive name is derived again.
            val legacy = !o.has("remoteName")
            val createdAt = o.optLong("createdAt")
            val assignmentId = o.optNullableString("assignmentId")
            return Recording(
            id = o.getString("id"),
            filePath = o.getString("filePath"),
            createdAt = createdAt,
            durationMs = o.optLong("durationMs"),
            sizeBytes = o.optLong("sizeBytes"),
            scriptTitle = o.optString("scriptTitle"),
            assignmentId = assignmentId,
            lensFacing = o.optString("lensFacing", "front"),
            remoteName = o.optNullableString("remoteName") ?: remoteNameFor(assignmentId, createdAt),
            uploadState = runCatching { UploadState.valueOf(o.optString("uploadState")) }
                .getOrDefault(UploadState.WAITING),
            progress = o.optInt("progress"),
            sessionUri = if (legacy) null else o.optNullableString("sessionUri"),
            lastError = o.optNullableString("lastError"),
            uploadedAt = o.optNullableLong("uploadedAt"),
            driveFileId = o.optNullableString("driveFileId"),
            // Legacy uploads never touched Drive assignments; don't try to mark them.
            assignmentMarkedDone = if (legacy) true else o.optBoolean("assignmentMarkedDone"),
            )
        }

        /** <assignmentId or free>__<yyyyMMdd-HHmmss>.mp4 */
        fun remoteNameFor(assignmentId: String?, createdAt: Long): String {
            val prefix = assignmentId
                ?.replace(Regex("[^A-Za-z0-9_\\-]"), "_")
                ?.takeIf { it.isNotBlank() }
                ?: "free"
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(createdAt))
            return "${prefix}__$stamp.mp4"
        }
    }
}
