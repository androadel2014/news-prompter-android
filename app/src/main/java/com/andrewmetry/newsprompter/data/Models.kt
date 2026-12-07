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

/** A filming assignment pushed by the assistant (via FCM + Firestore). */
data class Assignment(
    val id: String,
    val headline: String,
    /** Null until the full script has been received or fetched from Firestore. */
    val script: String?,
    val receivedAt: Long,
    val createdAt: Long?,
    val opened: Boolean = false,
    val hidden: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("headline", headline)
        .put("script", script ?: JSONObject.NULL)
        .put("receivedAt", receivedAt)
        .put("createdAt", createdAt ?: JSONObject.NULL)
        .put("opened", opened)
        .put("hidden", hidden)

    companion object {
        fun fromJson(o: JSONObject) = Assignment(
            id = o.getString("id"),
            headline = o.optString("headline"),
            script = o.optNullableString("script"),
            receivedAt = o.optLong("receivedAt"),
            createdAt = o.optNullableLong("createdAt"),
            opened = o.optBoolean("opened"),
            hidden = o.optBoolean("hidden"),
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
    /** Destination in Firebase Storage: recordings/<assignment_id or free>/<timestamp>.mp4 */
    val storagePath: String,
    val uploadState: UploadState = UploadState.WAITING,
    val progress: Int = 0,
    /** Resumable-upload session, so an interrupted upload continues where it stopped. */
    val sessionUri: String? = null,
    val lastError: String? = null,
    val uploadedAt: Long? = null,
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
        .put("storagePath", storagePath)
        .put("uploadState", uploadState.name)
        .put("progress", progress)
        .put("sessionUri", sessionUri ?: JSONObject.NULL)
        .put("lastError", lastError ?: JSONObject.NULL)
        .put("uploadedAt", uploadedAt ?: JSONObject.NULL)

    companion object {
        fun fromJson(o: JSONObject) = Recording(
            id = o.getString("id"),
            filePath = o.getString("filePath"),
            createdAt = o.optLong("createdAt"),
            durationMs = o.optLong("durationMs"),
            sizeBytes = o.optLong("sizeBytes"),
            scriptTitle = o.optString("scriptTitle"),
            assignmentId = o.optNullableString("assignmentId"),
            lensFacing = o.optString("lensFacing", "front"),
            storagePath = o.getString("storagePath"),
            uploadState = runCatching { UploadState.valueOf(o.optString("uploadState")) }
                .getOrDefault(UploadState.WAITING),
            progress = o.optInt("progress"),
            sessionUri = o.optNullableString("sessionUri"),
            lastError = o.optNullableString("lastError"),
            uploadedAt = o.optNullableLong("uploadedAt"),
        )

        /** recordings/<assignment_id or 'free'>/<yyyy-MM-dd_HH-mm-ss>.mp4 */
        fun storagePathFor(assignmentId: String?, createdAt: Long): String {
            val folder = assignmentId
                ?.replace(Regex("[^A-Za-z0-9_\\-]"), "_")
                ?.takeIf { it.isNotBlank() }
                ?: "free"
            val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date(createdAt))
            return "recordings/$folder/$stamp.mp4"
        }
    }
}
