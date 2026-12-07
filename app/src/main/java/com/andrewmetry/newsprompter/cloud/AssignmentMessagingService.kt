package com.andrewmetry.newsprompter.cloud

import android.util.Log
import com.andrewmetry.newsprompter.AppGraph
import com.andrewmetry.newsprompter.drive.DriveSync
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Receives assignment pushes from kiko-sender.
 *
 * Data message: {"assignment_id": "...", "headline": "..."}
 * The full script lives in Google Drive (Assignments/<file>.json). The app records the
 * assignment, tries a quick Drive refresh so the script is ready, then shows a heads-up
 * notification. Tapping it opens the prompter on that assignment.
 */
class AssignmentMessagingService : FirebaseMessagingService() {

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        val id = data["assignment_id"]?.trim()?.takeIf { it.isNotEmpty() } ?: run {
            Log.w(TAG, "Push without assignment_id ignored")
            return
        }
        val pushedHeadline = data["headline"]?.takeIf { it.isNotBlank() }
            ?: message.notification?.title
            ?: "New assignment"

        runBlocking {
            AppGraph.assignments.receive(id, pushedHeadline, data["script"]?.takeIf { it.isNotBlank() }, null)
            if (DriveSync.isSignedIn) {
                withTimeoutOrNull(8_000) { DriveSync.refreshAssignments() }
            }
        }
        val headline = AppGraph.assignments.get(id)?.headline?.takeIf { it.isNotBlank() } ?: pushedHeadline
        Notifications.showAssignment(applicationContext, id, headline)
    }

    override fun onNewToken(token: String) {
        Push.onNewToken(applicationContext)
    }

    private companion object {
        const val TAG = "AssignmentPush"
    }
}
