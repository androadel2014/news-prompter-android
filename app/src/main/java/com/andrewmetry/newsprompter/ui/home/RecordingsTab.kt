package com.andrewmetry.newsprompter.ui.home

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.andrewmetry.newsprompter.AppGraph
import com.andrewmetry.newsprompter.drive.DriveSync
import com.andrewmetry.newsprompter.ui.components.rememberDriveSignIn
import com.andrewmetry.newsprompter.data.Recording
import com.andrewmetry.newsprompter.data.UploadState
import com.andrewmetry.newsprompter.ui.components.AppCard
import com.andrewmetry.newsprompter.ui.components.ConfirmDialog
import com.andrewmetry.newsprompter.ui.components.EmptyState
import com.andrewmetry.newsprompter.ui.components.NoticeBanner
import com.andrewmetry.newsprompter.ui.components.PrimaryButton
import com.andrewmetry.newsprompter.ui.components.ScreenHeader
import com.andrewmetry.newsprompter.ui.components.SecondaryButton
import com.andrewmetry.newsprompter.ui.components.StatusPill
import com.andrewmetry.newsprompter.ui.components.forContent
import com.andrewmetry.newsprompter.ui.theme.NP
import com.andrewmetry.newsprompter.upload.UploadScheduler
import com.andrewmetry.newsprompter.util.Format
import kotlinx.coroutines.launch
import java.io.File

/** The three plain-language upload states shown everywhere in the app. */
fun Recording.statusText(): String = when (uploadState) {
    UploadState.WAITING -> "Waiting to upload"
    UploadState.UPLOADING -> if (progress in 1..99) "Uploading… $progress%" else "Uploading…"
    UploadState.UPLOADED -> "Uploaded"
}

fun Recording.statusColor() = when (uploadState) {
    UploadState.WAITING -> NP.Gold
    UploadState.UPLOADING -> NP.Blue
    UploadState.UPLOADED -> NP.Green
}

@Composable
fun RecordingsTab(
    snackbar: SnackbarHostState,
    onGoToScripts: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val recordings by AppGraph.recordings.items.collectAsState()
    val sorted = remember(recordings) { recordings.sortedByDescending { it.createdAt } }
    val driveEmail by AppGraph.settings.driveEmail.collectAsState()
    val signIn = rememberDriveSignIn { _, message -> scope.launch { snackbar.showSnackbar(message) } }
    var toDelete by remember { mutableStateOf<Recording?>(null) }

    val waiting = sorted.count { it.uploadState == UploadState.WAITING }
    val uploading = sorted.count { it.uploadState == UploadState.UPLOADING }
    val uploaded = sorted.count { it.uploadState == UploadState.UPLOADED }
    val subtitle = if (sorted.isEmpty()) "Videos you film in the app"
    else listOfNotNull(
        if (uploading > 0) "$uploading uploading" else null,
        if (waiting > 0) "$waiting waiting" else null,
        if (uploaded > 0) "$uploaded uploaded" else null,
    ).joinToString(" · ")

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ScreenHeader("My recordings", subtitle) }

        if (driveEmail == null && sorted.any { it.uploadState != UploadState.UPLOADED }) {
            item {
                NoticeBanner(
                    title = "Uploads are waiting for Google Drive",
                    message = "Your videos are safe on this phone. Sign in with Google and they upload to News Prompter › Recordings automatically.",
                    tone = NP.Blue,
                    actionLabel = "Sign in with Google",
                    onAction = signIn,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }

        if (sorted.isEmpty()) {
            item {
                EmptyState(
                    title = "No recordings yet",
                    message = "Open a script, turn the camera on and tap Start recording. Your videos appear here and upload to your assistant automatically.",
                    glyph = "●",
                    actionLabel = "Go to Scripts",
                    onAction = onGoToScripts,
                )
            }
        }

        items(sorted, key = { it.id }) { rec ->
            RecordingCard(
                recording = rec,
                onUpload = {
                    scope.launch {
                        AppGraph.recordings.modify(rec.id) { it.copy(lastError = null) }
                        UploadScheduler.enqueue(context, rec.id, restart = true)
                        snackbar.showSnackbar(
                            if (DriveSync.isSignedIn) "Upload started. It keeps going even if you close the app."
                            else "Sign in with Google first — the upload starts right after."
                        )
                    }
                },
                onPlay = {
                    if (!openVideo(context, rec.filePath, share = false)) {
                        scope.launch { snackbar.showSnackbar("No video player app was found on this phone.") }
                    }
                },
                onShare = {
                    if (!openVideo(context, rec.filePath, share = true)) {
                        scope.launch { snackbar.showSnackbar("The video file couldn't be shared.") }
                    }
                },
                onDelete = { toDelete = rec },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }

    toDelete?.let { rec ->
        val notUploaded = rec.uploadState != UploadState.UPLOADED
        ConfirmDialog(
            title = "Delete this recording?",
            message = if (notUploaded)
                "This video hasn't uploaded yet. Deleting removes it from this phone for good, and your assistant won't get it."
            else
                "The video is removed from this phone. The uploaded copy stays in Google Drive for your assistant.",
            confirmLabel = "Delete recording",
            onConfirm = {
                UploadScheduler.cancel(context, rec.id)
                scope.launch { AppGraph.recordings.delete(rec.id) }
                toDelete = null
            },
            onDismiss = { toDelete = null },
        )
    }
}

@Composable
private fun RecordingCard(
    recording: Recording,
    onUpload: () -> Unit,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AppCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusPill(recording.statusText(), recording.statusColor())
            Spacer(Modifier.weight(1f))
            Text(Format.duration(recording.durationMs), style = MaterialTheme.typography.titleMedium, color = NP.Text)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            recording.scriptTitle.ifBlank { "Untitled" },
            style = MaterialTheme.typography.titleLarge.forContent(recording.scriptTitle),
            color = NP.Text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            listOf(
                Format.dateTime(recording.createdAt),
                Format.size(recording.sizeBytes),
                if (recording.lensFacing == "front") "Front camera" else "Back camera",
                if (recording.assignmentId != null) "Assignment" else "Free recording",
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = NP.Faint,
        )

        if (recording.uploadState == UploadState.UPLOADING) {
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { (recording.progress / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50)),
                color = NP.Blue,
                trackColor = NP.SurfaceHigh,
            )
        }
        if (recording.uploadState == UploadState.UPLOADED) {
            Spacer(Modifier.height(8.dp))
            Text(
                "In Google Drive › News Prompter › Recordings › ${recording.remoteName}" +
                    if (recording.assignmentId != null && !recording.assignmentMarkedDone) "\nMarking the assignment DONE…" else "",
                style = MaterialTheme.typography.bodySmall,
                color = NP.Green.copy(alpha = 0.85f),
            )
        }
        recording.lastError?.takeIf { recording.uploadState != UploadState.UPLOADED }?.let { err ->
            Spacer(Modifier.height(8.dp))
            Text(err, style = MaterialTheme.typography.bodyMedium, color = NP.Gold)
        }

        Spacer(Modifier.height(14.dp))
        if (recording.uploadState == UploadState.WAITING) {
            PrimaryButton(
                if (recording.lastError != null) "Upload — try again" else "Upload now",
                onClick = onUpload,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            SecondaryButton("Play", onClick = onPlay, modifier = Modifier.weight(1f), minHeight = 48.dp, horizontalPadding = 8.dp)
            SecondaryButton("Share", onClick = onShare, modifier = Modifier.weight(1f), minHeight = 48.dp, horizontalPadding = 8.dp)
            SecondaryButton("Delete", onClick = onDelete, modifier = Modifier.weight(1f), tint = NP.Red, minHeight = 48.dp, horizontalPadding = 8.dp)
        }
    }
}

private fun openVideo(context: Context, path: String, share: Boolean): Boolean {
    val file = File(path)
    if (!file.exists()) return false
    return runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val intent = if (share) {
            Intent.createChooser(
                Intent(Intent.ACTION_SEND)
                    .setType("video/mp4")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                "Share video",
            )
        } else {
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "video/mp4")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }.isSuccess
}
