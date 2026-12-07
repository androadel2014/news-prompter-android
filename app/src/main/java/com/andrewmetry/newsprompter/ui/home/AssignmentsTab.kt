package com.andrewmetry.newsprompter.ui.home

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.andrewmetry.newsprompter.AppGraph
import com.andrewmetry.newsprompter.drive.DriveStatus
import com.andrewmetry.newsprompter.drive.DriveSync
import com.andrewmetry.newsprompter.ui.components.rememberDriveSignIn
import com.andrewmetry.newsprompter.cloud.Notifications
import com.andrewmetry.newsprompter.data.Assignment
import com.andrewmetry.newsprompter.data.TextTools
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
import com.andrewmetry.newsprompter.util.Format
import com.andrewmetry.newsprompter.util.OnResume
import com.andrewmetry.newsprompter.util.openNotificationSettings
import kotlinx.coroutines.launch

@Composable
fun AssignmentsTab(
    onFilm: (String) -> Unit,
    snackbar: SnackbarHostState,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val all by AppGraph.assignments.items.collectAsState()
    val drive by DriveSync.status.collectAsState()
    val visible = remember(all) {
        all.filter { !it.hidden }.sortedByDescending { it.createdAt ?: it.receivedAt }
    }
    var refreshing by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Assignment?>(null) }
    var notificationsOn by remember { mutableStateOf(Notifications.canPost(context)) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        AppGraph.settings.notificationPermissionAsked = true
        notificationsOn = Notifications.canPost(context)
    }
    OnResume { notificationsOn = Notifications.canPost(context) }

    val signIn = rememberDriveSignIn { _, message -> scope.launch { snackbar.showSnackbar(message) } }

    fun checkForNew() {
        if (refreshing) return
        if (!DriveSync.isSignedIn) {
            signIn()
            return
        }
        refreshing = true
        scope.launch {
            val message = DriveSync.refreshAssignments().fold(
                onSuccess = { n ->
                    when (n) {
                        0 -> "You're up to date."
                        1 -> "1 new assignment."
                        else -> "$n new assignments."
                    }
                },
                onFailure = { DriveSync.friendlyMessage(it) },
            )
            refreshing = false
            snackbar.showSnackbar(message)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ScreenHeader(
                title = "Assignments",
                subtitle = "From Google Drive › News Prompter › Assignments",
            ) {
                if (refreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(12.dp)
                            .size(24.dp),
                        color = NP.Gold,
                        strokeWidth = 2.5.dp,
                    )
                } else {
                    SecondaryButton(
                        "Check for new",
                        onClick = { checkForNew() },
                        minHeight = 44.dp,
                        horizontalPadding = 12.dp,
                    )
                }
            }
        }

        when (val status = drive) {
            DriveStatus.NotSignedIn -> item {
                NoticeBanner(
                    title = "Connect Google Drive",
                    message = "Assignments come from your Google Drive “Assignments” folder. Sign in with Google (${com.andrewmetry.newsprompter.drive.DriveConfig.EXPECTED_ACCOUNT}) to receive them.",
                    tone = NP.Blue,
                    actionLabel = "Sign in with Google",
                    onAction = signIn,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            DriveStatus.NeedsApproval -> item {
                NoticeBanner(
                    title = "Google Drive needs your OK again",
                    message = "Google asked to confirm Drive access. Tap below — it takes a few seconds.",
                    tone = NP.Gold,
                    actionLabel = "Sign in with Google",
                    onAction = signIn,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            is DriveStatus.Problem -> item {
                NoticeBanner(
                    title = "Can't reach your assignments right now",
                    message = status.message,
                    tone = NP.Red,
                    actionLabel = "Try again",
                    onAction = { checkForNew() },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            else -> Unit
        }

        if (!notificationsOn) {
            item {
                NoticeBanner(
                    title = "Notifications are off",
                    message = "New stories won't pop up on your screen. Turn notifications on so you see an assignment the moment it's sent.",
                    tone = NP.Gold,
                    actionLabel = "Turn on notifications",
                    onAction = {
                        if (Build.VERSION.SDK_INT >= 33 && !AppGraph.settings.notificationPermissionAsked) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            context.openNotificationSettings()
                        }
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }

        if (visible.isEmpty()) {
            item {
                EmptyState(
                    title = "No assignments yet",
                    message = "When your assistant sends you a story, it appears here — and pops up as a notification so you can film it right away.",
                    glyph = "✦",
                )
            }
        }

        items(visible, key = { it.id }) { assignment ->
            AssignmentCard(
                assignment = assignment,
                onFilm = { onFilm(assignment.id) },
                onSaveToScripts = {
                    scope.launch {
                        val script = assignment.script
                        if (script == null) {
                            snackbar.showSnackbar("The script is still in Google Drive. Tap Film now to load it first.")
                        } else {
                            AppGraph.scripts.save(null, assignment.headline, script)
                            snackbar.showSnackbar("Saved to Scripts. You can edit it there.")
                        }
                    }
                },
                onDelete = { toDelete = assignment },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }

    toDelete?.let { a ->
        ConfirmDialog(
            title = "Remove this assignment?",
            message = "“${a.headline}” will be hidden from your inbox on this phone. The file in Google Drive and any videos you recorded are kept.",
            confirmLabel = "Remove",
            onConfirm = {
                scope.launch { AppGraph.assignments.hide(a.id) }
                toDelete = null
            },
            onDismiss = { toDelete = null },
        )
    }
}

@Composable
private fun AssignmentCard(
    assignment: Assignment,
    onFilm: () -> Unit,
    onSaveToScripts: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isNew = !assignment.opened
    AppCard(modifier, highlight = if (isNew && !assignment.done) NP.Gold else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (assignment.done) {
                StatusPill("FILMED · DONE", NP.Green)
                Spacer(Modifier.width(10.dp))
            } else if (isNew) {
                StatusPill("NEW", NP.Red)
                Spacer(Modifier.width(10.dp))
            }
            Text(
                "Received ${Format.dateTime(assignment.receivedAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = NP.Faint,
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            assignment.headline,
            style = MaterialTheme.typography.headlineSmall.forContent(assignment.headline),
            color = NP.Text,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        val script = assignment.script
        if (script != null) {
            val preview = remember(script) { TextTools.preview(script, 220) }
            Text(
                preview,
                style = MaterialTheme.typography.bodyLarge.forContent(preview),
                color = NP.Muted,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Text(
                "The full script is still in Google Drive. Tap Film now to load it.",
                style = MaterialTheme.typography.bodyMedium,
                color = NP.Gold,
            )
        }
        Spacer(Modifier.height(14.dp))
        PrimaryButton("Film now", onClick = onFilm, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            SecondaryButton("Save to Scripts", onClick = onSaveToScripts, modifier = Modifier.weight(1.3f), minHeight = 48.dp, horizontalPadding = 8.dp)
            SecondaryButton("Remove", onClick = onDelete, modifier = Modifier.weight(1f), tint = NP.Red, minHeight = 48.dp, horizontalPadding = 8.dp)
        }
    }
}
