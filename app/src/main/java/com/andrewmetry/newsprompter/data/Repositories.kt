package com.andrewmetry.newsprompter.data

import kotlinx.coroutines.flow.StateFlow
import java.io.File

class ScriptRepository(dir: File) {
    private val store = JsonListStore<Script>(
        file = File(dir, "scripts.json"),
        encode = { s: Script -> s.toJson() },
        decode = { o -> Script.fromJson(o) },
        idOf = { it.id },
    )

    val items: StateFlow<List<Script>> = store.items

    fun get(id: String): Script? = store.get(id)

    suspend fun save(id: String?, title: String, body: String): Script {
        val now = System.currentTimeMillis()
        val cleanTitle = title.trim().ifBlank { "Untitled script" }
        val existing = id?.let { store.get(it) }
        val script = existing?.copy(title = cleanTitle, body = body, updatedAt = now)
            ?: Script(newId(), cleanTitle, body, now, now)
        store.upsert(script)
        return script
    }

    suspend fun delete(id: String) = store.remove(id)

    suspend fun addSamples(samples: List<Pair<String, String>>) {
        val now = System.currentTimeMillis()
        store.update { list ->
            list + samples.mapIndexed { i, (title, body) ->
                Script(newId(), title, body, now - i, now - i)
            }
        }
    }
}

class AssignmentRepository(dir: File) {
    private val store = JsonListStore<Assignment>(
        file = File(dir, "assignments.json"),
        encode = { a: Assignment -> a.toJson() },
        decode = { o -> Assignment.fromJson(o) },
        idOf = { it.id },
    )

    val items: StateFlow<List<Assignment>> = store.items

    fun get(id: String): Assignment? = store.get(id)

    /** Stores (or completes) an assignment received by push or fetched from Firestore. */
    suspend fun receive(id: String, headline: String, script: String?, createdAt: Long?) {
        store.update { list ->
            val index = list.indexOfFirst { it.id == id }
            if (index >= 0) {
                val old = list[index]
                list.toMutableList().also { copy ->
                    copy[index] = old.copy(
                        headline = headline.ifBlank { old.headline },
                        script = script ?: old.script,
                        createdAt = createdAt ?: old.createdAt,
                    )
                }
            } else {
                list + Assignment(
                    id = id,
                    headline = headline.ifBlank { "New assignment" },
                    script = script,
                    receivedAt = System.currentTimeMillis(),
                    createdAt = createdAt,
                )
            }
        }
    }

    /** Merges the assignments listed in the Drive "Assignments" folder. Returns how many were new. */
    suspend fun mergeFromCloud(remote: List<Assignment>): Int {
        var added = 0
        store.update { list ->
            val byId = list.associateBy { it.id }.toMutableMap()
            remote.forEach { r ->
                val old = byId[r.id]
                if (old == null) {
                    added++
                    byId[r.id] = r
                } else {
                    byId[r.id] = old.copy(
                        headline = r.headline.ifBlank { old.headline },
                        script = r.script ?: old.script,
                        createdAt = r.createdAt ?: old.createdAt,
                        driveFileId = r.driveFileId ?: old.driveFileId,
                        driveFileName = r.driveFileName ?: old.driveFileName,
                        driveModified = r.driveModified ?: old.driveModified,
                        done = r.done || old.done,
                    )
                }
            }
            byId.values.toList()
        }
        return added
    }

    suspend fun markDone(id: String, newFileName: String?) {
        store.modify(id) { it.copy(done = true, driveFileName = newFileName ?: it.driveFileName) }
    }

    suspend fun markOpened(id: String) {
        store.modify(id) { it.copy(opened = true) }
    }

    /** Hides from the inbox (kept as a tombstone so a cloud refresh doesn't bring it back). */
    suspend fun hide(id: String) {
        store.modify(id) { it.copy(hidden = true, opened = true) }
    }
}

class RecordingRepository(dir: File) {
    private val store = JsonListStore<Recording>(
        file = File(dir, "recordings.json"),
        encode = { r: Recording -> r.toJson() },
        decode = { o -> Recording.fromJson(o) },
        idOf = { it.id },
    )

    val items: StateFlow<List<Recording>> = store.items

    fun get(id: String): Recording? = store.get(id)

    val current: List<Recording> get() = store.current

    suspend fun addNew(
        file: File,
        createdAt: Long,
        durationMs: Long,
        scriptTitle: String,
        assignmentId: String?,
        frontCamera: Boolean,
    ): Recording {
        val recording = Recording(
            id = newId(),
            filePath = file.absolutePath,
            createdAt = createdAt,
            durationMs = durationMs,
            sizeBytes = file.length(),
            scriptTitle = scriptTitle,
            assignmentId = assignmentId,
            lensFacing = if (frontCamera) "front" else "back",
            remoteName = Recording.remoteNameFor(assignmentId, createdAt),
        )
        store.upsert(recording)
        return recording
    }

    suspend fun modify(id: String, transform: (Recording) -> Recording): Recording? =
        store.modify(id, transform)

    suspend fun delete(id: String) {
        store.get(id)?.let { runCatching { File(it.filePath).delete() } }
        store.remove(id)
    }
}
