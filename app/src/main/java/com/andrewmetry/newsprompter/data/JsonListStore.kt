package com.andrewmetry.newsprompter.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * A small, crash-safe list store backed by one JSON file in app-private storage.
 * Writes go to a temp file first and are then renamed over the original, so an app
 * kill mid-write never leaves a half-written file.
 */
class JsonListStore<T>(
    private val file: File,
    private val encode: (T) -> JSONObject,
    private val decode: (JSONObject) -> T,
    private val idOf: (T) -> String,
) {
    private val mutex = Mutex()
    private val _items = MutableStateFlow(load())
    val items: StateFlow<List<T>> = _items.asStateFlow()

    val current: List<T> get() = _items.value

    fun get(id: String): T? = _items.value.firstOrNull { idOf(it) == id }

    suspend fun upsert(item: T) = update { list ->
        val index = list.indexOfFirst { idOf(it) == idOf(item) }
        if (index >= 0) list.toMutableList().also { copy -> copy[index] = item } else list + item
    }

    suspend fun remove(id: String) = update { list -> list.filterNot { idOf(it) == id } }

    /** Applies [transform] to the item with [id] (if present) and returns the new value. */
    suspend fun modify(id: String, transform: (T) -> T): T? {
        var result: T? = null
        update { list ->
            list.map { item ->
                if (idOf(item) == id) transform(item).also { result = it } else item
            }
        }
        return result
    }

    suspend fun update(transform: (List<T>) -> List<T>) {
        mutex.withLock {
            val next = transform(_items.value)
            withContext(Dispatchers.IO) { persist(next) }
            _items.value = next
        }
    }

    private fun load(): List<T> {
        if (!file.exists()) return emptyList()
        return try {
            val array = JSONArray(file.readText())
            (0 until array.length()).mapNotNull { i ->
                runCatching { decode(array.getJSONObject(i)) }.getOrNull()
            }
        } catch (e: Exception) {
            Log.e("JsonListStore", "Could not read ${file.name}; keeping a backup", e)
            runCatching { file.copyTo(File(file.parentFile, file.name + ".corrupt"), overwrite = true) }
            emptyList()
        }
    }

    private fun persist(list: List<T>) {
        file.parentFile?.mkdirs()
        val array = JSONArray()
        list.forEach { array.put(encode(it)) }
        val text = array.toString()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(file)) {
            file.writeText(text)
            tmp.delete()
        }
    }
}
