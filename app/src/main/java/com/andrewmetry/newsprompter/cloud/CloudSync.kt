package com.andrewmetry.newsprompter.cloud

import android.content.Context
import android.util.Log
import com.andrewmetry.newsprompter.AppGraph
import com.andrewmetry.newsprompter.data.Assignment
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

/** Everything that must match between the app and kiko-sender lives here. */
object CloudConfig {
    /** FCM topic the app subscribes to; kiko-sender publishes to it. */
    const val TOPIC = "newsprompter"

    /** Firestore collection holding the full assignment documents. */
    const val ASSIGNMENTS_COLLECTION = "assignments"

    /** project_id of the placeholder google-services.json shipped in the repo. */
    const val PLACEHOLDER_PROJECT_ID = "newsprompter-placeholder"

    fun isConfigured(context: Context): Boolean = runCatching {
        FirebaseApp.getApps(context).isNotEmpty() &&
            FirebaseApp.getInstance().options.projectId != PLACEHOLDER_PROJECT_ID
    }.getOrDefault(false)
}

sealed interface CloudStatus {
    data object NotConfigured : CloudStatus
    data object Connecting : CloudStatus
    data object Ready : CloudStatus
    data class Problem(val message: String) : CloudStatus
}

object CloudSync {
    private const val TAG = "CloudSync"

    private val _status = MutableStateFlow<CloudStatus>(CloudStatus.Connecting)
    val status: StateFlow<CloudStatus> = _status.asStateFlow()

    private val connectMutex = Mutex()

    fun start(context: Context) {
        if (!CloudConfig.isConfigured(context)) {
            _status.value = CloudStatus.NotConfigured
            return
        }
        runCatching { FirebaseMessaging.getInstance().isAutoInitEnabled = true }
        AppGraph.appScope.launch { connect() }
    }

    /** Signs in (anonymously), subscribes to the assignment topic and pulls new assignments. */
    suspend fun connect(): Boolean {
        val ok = connectMutex.withLock {
            if (!CloudConfig.isConfigured(AppGraph.app)) {
                _status.value = CloudStatus.NotConfigured
                false
            } else {
                _status.value = CloudStatus.Connecting
                try {
                    ensureSignedIn()
                    FirebaseMessaging.getInstance().subscribeToTopic(CloudConfig.TOPIC).await()
                    _status.value = CloudStatus.Ready
                    true
                } catch (e: Exception) {
                    Log.w(TAG, "connect failed", e)
                    _status.value = CloudStatus.Problem(friendlyMessage(e))
                    false
                }
            }
        }
        if (ok) runCatching { refreshAssignments() }
        return ok
    }

    suspend fun ensureSignedIn(): FirebaseUser {
        val auth = FirebaseAuth.getInstance()
        auth.currentUser?.let { return it }
        return auth.signInAnonymously().await().user
            ?: error("Anonymous sign-in returned no user")
    }

    /** Pulls the latest 50 assignments, so nothing is missed if a push was lost. */
    suspend fun refreshAssignments(): Result<Int> = runCatching {
        check(CloudConfig.isConfigured(AppGraph.app)) { "Cloud is not connected yet." }
        ensureSignedIn()
        val snapshot = FirebaseFirestore.getInstance()
            .collection(CloudConfig.ASSIGNMENTS_COLLECTION)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(50)
            .get()
            .await()
        val now = System.currentTimeMillis()
        val remote = snapshot.documents.map { doc ->
            Assignment(
                id = doc.id,
                headline = doc.getString("headline").orEmpty(),
                script = doc.getString("script"),
                receivedAt = now,
                createdAt = doc.getTimestamp("createdAt")?.toDate()?.time,
            )
        }
        if (_status.value !is CloudStatus.Ready) _status.value = CloudStatus.Ready
        AppGraph.assignments.mergeFromCloud(remote)
    }.onFailure { e ->
        Log.w(TAG, "refresh failed", e)
        if (CloudConfig.isConfigured(AppGraph.app)) _status.value = CloudStatus.Problem(friendlyMessage(e))
    }

    /** Fetches a single assignment's full script (used when the push was too big to carry it). */
    suspend fun fetchAssignment(id: String): Assignment? {
        if (!CloudConfig.isConfigured(AppGraph.app)) return null
        ensureSignedIn()
        val doc = FirebaseFirestore.getInstance()
            .collection(CloudConfig.ASSIGNMENTS_COLLECTION)
            .document(id)
            .get()
            .await()
        if (!doc.exists()) return null
        return Assignment(
            id = doc.id,
            headline = doc.getString("headline").orEmpty(),
            script = doc.getString("script"),
            receivedAt = System.currentTimeMillis(),
            createdAt = doc.getTimestamp("createdAt")?.toDate()?.time,
        )
    }

    suspend fun deviceToken(): String? = runCatching {
        if (!CloudConfig.isConfigured(AppGraph.app)) return null
        FirebaseMessaging.getInstance().token.await()
    }.getOrNull()

    fun onNewToken() {
        if (!CloudConfig.isConfigured(AppGraph.app)) return
        AppGraph.appScope.launch {
            runCatching { FirebaseMessaging.getInstance().subscribeToTopic(CloudConfig.TOPIC).await() }
        }
    }

    fun friendlyMessage(e: Throwable): String {
        val text = (e.message ?: "").lowercase()
        return when {
            e is FirebaseNetworkException || "network" in text || "unable to resolve host" in text ->
                "No internet connection. It will try again automatically."
            "operation_not_allowed" in text || "operation is not allowed" in text ||
                "admin_only_operation" in text ->
                "Anonymous sign-in is turned off in Firebase. Turn it on in Authentication > Sign-in method (README, Firebase step 5)."
            e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Firestore rules are blocking the app. Paste firebase/firestore.rules into the console (README, Firebase step 6)."
            "permission" in text || "unauthorized" in text || "403" in text ->
                "Firebase refused access. Check the security rules (README, Firebase steps 6 and 7)."
            "not found" in text && "database" in text ->
                "Firestore hasn't been created yet (README, Firebase step 6)."
            else -> e.message?.take(160) ?: "Something went wrong talking to Firebase."
        }
    }
}
