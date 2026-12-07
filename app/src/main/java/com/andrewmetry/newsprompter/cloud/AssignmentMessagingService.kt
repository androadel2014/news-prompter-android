package com.andrewmetry.newsprompter.cloud

import android.util.Log
import com.andrewmetry.newsprompter.AppGraph
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Receives assignment pushes from kiko-sender.
 *
 * Data message fields:
 *   assignment_id  (required)  Firestore document id in "assignments"
 *   headline       (required)  shown in the notification
 *   script         (optional)  full script when it fits in the push; otherwise fetched from Firestore
 *   created_at     (optional)  epoch milliseconds
 */
class AssignmentMessagingService : FirebaseMessagingService() {

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        val id = data["assignment_id"]?.trim()?.takeIf { it.isNotEmpty() } ?: run {
            Log.w(TAG, "Push without assignment_id ignored")
            return
        }
        val headline = data["headline"]?.takeIf { it.isNotBlank() }
            ?: message.notification?.title
            ?: "New assignment"
        val createdAt = data["created_at"]?.toLongOrNull()
        var script = data["script"]?.takeIf { it.isNotBlank() }

        runBlocking {
            if (script == null) {
                // Large scripts don't fit in a push (4 KB limit): fetch the full text now,
                // so it's already on the phone when the notification is tapped.
                script = withTimeoutOrNull(8_000) {
                    runCatching { CloudSync.fetchAssignment(id)?.script }.getOrNull()
                }
            }
            AppGraph.assignments.receive(id, headline, script, createdAt)
        }
        Notifications.showAssignment(applicationContext, id, headline)
    }

    override fun onNewToken(token: String) {
        CloudSync.onNewToken()
    }

    private companion object {
        const val TAG = "AssignmentPush"
    }
}
