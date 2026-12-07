package com.andrewmetry.newsprompter.drive

import com.andrewmetry.newsprompter.AppGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class DriveHttpException(val code: Int, message: String) : IOException(message)

/** The resumable session no longer exists on Google's side (expired or cancelled). */
class DriveSessionExpiredException : IOException("Upload session expired")

data class DriveFile(
    val id: String,
    val name: String,
    val mimeType: String,
    val createdTime: String?,
    val modifiedTime: String?,
    val size: Long,
)

sealed interface ChunkResult {
    data class Partial(val nextOffset: Long) : ChunkResult
    data class Done(val fileId: String) : ChunkResult
}

/**
 * Minimal Google Drive v3 REST client (plain HttpURLConnection + org.json, no extra libraries).
 * Every call runs on the IO dispatcher. Use [withToken] to get a token with one automatic
 * retry when Drive answers 401 (expired token).
 */
object DriveApi {
    private const val API = "https://www.googleapis.com/drive/v3"
    private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3"
    private const val FILE_FIELDS = "id,name,mimeType,createdTime,modifiedTime,size"

    /** 8 MiB — Drive requires resumable chunks to be multiples of 256 KiB. */
    const val CHUNK_SIZE = 8L * 1024 * 1024

    suspend fun <T> withToken(block: suspend (String) -> T): T {
        val context = AppGraph.app
        if (AppGraph.settings.driveEmail.value == null) throw DriveNotSignedInException()
        val token = DriveAuth.silentToken(context) ?: throw DriveNotSignedInException(
            "Google Drive needs you to approve access again. Open the app and tap Sign in with Google."
        )
        return try {
            block(token)
        } catch (e: DriveHttpException) {
            if (e.code != 401) throw e
            DriveAuth.invalidate(context, token)
            val fresh = DriveAuth.silentToken(context) ?: throw DriveNotSignedInException()
            block(fresh)
        }
    }

    // ── Metadata ──

    suspend fun aboutEmail(token: String): String? = io {
        val c = httpRequest("$API/about?fields=user(emailAddress)", "GET", token)
        JSONObject(c.checked()).optJSONObject("user")?.optString("emailAddress")?.takeIf { it.isNotBlank() }
    }

    suspend fun listFolder(token: String, folderId: String, extraQuery: String? = null, max: Int = 100): List<DriveFile> = io {
        val q = buildString {
            append("'").append(folderId).append("' in parents and trashed = false")
            if (extraQuery != null) append(" and (").append(extraQuery).append(")")
        }
        val url = "$API/files?q=${enc(q)}&orderBy=${enc("createdTime desc")}&pageSize=$max" +
            "&fields=${enc("files($FILE_FIELDS)")}&supportsAllDrives=true&includeItemsFromAllDrives=true"
        val files = JSONObject(httpRequest(url, "GET", token).checked()).optJSONArray("files") ?: JSONArray()
        (0 until files.length()).map { i ->
            val f = files.getJSONObject(i)
            DriveFile(
                id = f.getString("id"),
                name = f.optString("name"),
                mimeType = f.optString("mimeType"),
                createdTime = f.optString("createdTime").ifBlank { null },
                modifiedTime = f.optString("modifiedTime").ifBlank { null },
                size = f.optString("size").toLongOrNull() ?: 0L,
            )
        }
    }

    suspend fun downloadText(token: String, fileId: String): String = io {
        httpRequest("$API/files/$fileId?alt=media&supportsAllDrives=true", "GET", token).checked()
    }

    suspend fun rename(token: String, fileId: String, newName: String): Unit = io {
        val c = httpRequest("$API/files/$fileId?supportsAllDrives=true&fields=id,name", "PATCH", token)
        c.sendJson(JSONObject().put("name", newName))
        c.checked()
        Unit
    }

    suspend fun createText(token: String, folderId: String, name: String, text: String, mime: String = "text/plain"): String = io {
        val boundary = "np-${System.nanoTime()}"
        val meta = JSONObject().put("name", name).put("parents", JSONArray().put(folderId)).put("mimeType", mime)
        val body = buildString {
            append("--").append(boundary).append("\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(meta.toString()).append("\r\n")
            append("--").append(boundary).append("\r\n")
            append("Content-Type: ").append(mime).append("; charset=UTF-8\r\n\r\n")
            append(text).append("\r\n")
            append("--").append(boundary).append("--")
        }.toByteArray(Charsets.UTF_8)
        val c = httpRequest("$UPLOAD/files?uploadType=multipart&supportsAllDrives=true&fields=id", "POST", token)
        c.doOutput = true
        c.setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
        c.setFixedLengthStreamingMode(body.size)
        c.outputStream.use { it.write(body) }
        JSONObject(c.checked()).getString("id")
    }

    suspend fun updateText(token: String, fileId: String, text: String, mime: String = "text/plain"): Unit = io {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val c = httpRequest("$UPLOAD/files/$fileId?uploadType=media&supportsAllDrives=true&fields=id", "PATCH", token)
        c.doOutput = true
        c.setRequestProperty("Content-Type", "$mime; charset=UTF-8")
        c.setFixedLengthStreamingMode(bytes.size)
        c.outputStream.use { it.write(bytes) }
        c.checked()
        Unit
    }

    // ── Resumable upload (https://developers.google.com/drive/api/guides/manage-uploads#resumable) ──

    suspend fun startResumable(token: String, folderId: String, name: String, mime: String, totalBytes: Long): String = io {
        val c = httpRequest("$UPLOAD/files?uploadType=resumable&supportsAllDrives=true&fields=id", "POST", token)
        c.setRequestProperty("X-Upload-Content-Type", mime)
        c.setRequestProperty("X-Upload-Content-Length", totalBytes.toString())
        c.sendJson(JSONObject().put("name", name).put("parents", JSONArray().put(folderId)).put("mimeType", mime))
        c.checked()
        c.getHeaderField("Location") ?: throw IOException("Drive didn't return an upload session.")
    }

    /** Asks Drive how much of an interrupted upload it already has. */
    suspend fun queryResumable(token: String, sessionUri: String, totalBytes: Long): ChunkResult = io {
        val c = httpRequest(sessionUri, "PUT", token)
        c.doOutput = true
        c.setRequestProperty("Content-Range", "bytes */$totalBytes")
        c.setFixedLengthStreamingMode(0)
        c.outputStream.close()
        chunkResult(c)
    }

    suspend fun putChunk(token: String, sessionUri: String, file: File, offset: Long, length: Long, totalBytes: Long): ChunkResult = io {
        val c = httpRequest(sessionUri, "PUT", token)
        c.doOutput = true
        c.readTimeout = 180_000
        c.setRequestProperty("Content-Type", "video/mp4")
        c.setRequestProperty("Content-Range", "bytes $offset-${offset + length - 1}/$totalBytes")
        c.setFixedLengthStreamingMode(length)
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(offset)
            val buffer = ByteArray(256 * 1024)
            var remaining = length
            c.outputStream.use { out ->
                while (remaining > 0) {
                    val read = raf.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                    if (read < 0) throw IOException("The video file ended early.")
                    out.write(buffer, 0, read)
                    remaining -= read
                }
            }
        }
        chunkResult(c)
    }

    private fun chunkResult(c: HttpURLConnection): ChunkResult {
        return when (val code = c.responseCode) {
            200, 201 -> ChunkResult.Done(JSONObject(c.bodyText()).optString("id"))
            308 -> {
                // "Range: bytes=0-12345" → next byte is 12346. No Range header → nothing stored yet.
                val range = c.getHeaderField("Range")
                val last = range?.substringAfter('-')?.toLongOrNull()
                c.bodyText()
                ChunkResult.Partial(if (last == null) 0L else last + 1)
            }
            404, 410 -> {
                c.bodyText()
                throw DriveSessionExpiredException()
            }
            else -> throw DriveHttpException(code, errorMessage(code, c.bodyText()))
        }
    }

    // ── Plumbing ──

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun httpRequest(url: String, method: String, token: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 20_000
        c.readTimeout = 60_000
        c.instanceFollowRedirects = false
        if (method == "PATCH") {
            // HttpURLConnection has no PATCH; Google APIs accept the method-override header.
            c.requestMethod = "POST"
            c.setRequestProperty("X-HTTP-Method-Override", "PATCH")
        } else {
            c.requestMethod = method
        }
        c.setRequestProperty("Authorization", "Bearer $token")
        return c
    }

    private fun HttpURLConnection.sendJson(json: JSONObject) {
        val bytes = json.toString().toByteArray(Charsets.UTF_8)
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        setFixedLengthStreamingMode(bytes.size)
        outputStream.use { it.write(bytes) }
    }

    private fun HttpURLConnection.bodyText(): String {
        val stream = try {
            if (responseCode in 200..299) inputStream else errorStream
        } catch (e: IOException) {
            errorStream
        }
        return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
    }

    private fun HttpURLConnection.checked(): String {
        val code = responseCode
        val text = bodyText()
        if (code !in 200..299) throw DriveHttpException(code, errorMessage(code, text))
        return text
    }

    private fun errorMessage(code: Int, body: String): String {
        val reason = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message")
        }.getOrNull()?.takeIf { it.isNotBlank() }
        return when (code) {
            401 -> "Google Drive sign-in expired."
            403 -> "Google Drive refused access${reason?.let { ": $it" } ?: ""}. Check the Drive API is enabled and the folders are shared with this account (README)."
            404 -> "Drive folder or file not found${reason?.let { ": $it" } ?: ""}. Check the folder IDs and sharing (README)."
            else -> "Google Drive error $code${reason?.let { ": $it" } ?: ""}"
        }
    }
}
