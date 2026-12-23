package io.github.enerccio.nomd.app.core

import io.github.enerccio.nomd.protocol.NomdJson
import java.io.File
import java.io.IOException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

/**
 * What is being edited and not saved yet, kept in files as it is typed, so nothing is lost when the system stops the app in the background.
 * A draft is kept with the value its editor started from (its base): it comes back only into an editor that starts from the same value, so
 * a food changed meanwhile elsewhere is not overwritten by an old draft. Saving or cancelling forgets it.
 */
object Drafts {
    /** The folder of the server signed in to, set by [AppModel]. */
    @Volatile var folder: File? = null

    @Serializable
    private data class Envelope<V>(val key: String, val title: String, val base: V, val value: V, val saved: Long)

    /** What a list of drafts shows of one. */
    @Serializable
    data class Info(val key: String, val title: String, val saved: Long)

    private fun file(key: String): File? =
        folder?.let { File(it, key.map { c -> if (c.isLetterOrDigit() || c == '-') c else '_' }.joinToString("") + ".json") }

    /** The draft of an editor that starts from [base], if one was kept from that same start. */
    fun <V> load(type: KSerializer<V>, key: String, base: V): V? =
        read(file(key), Envelope.serializer(type))?.takeIf { it.key == key && it.base == base }?.value

    @Synchronized fun <V> save(type: KSerializer<V>, key: String, title: String, base: V, value: V) {
        val file = file(key) ?: return
        try {
            file.parentFile?.mkdirs()
            val temp = File(file.parentFile, file.name + ".tmp")
            temp.writeText(NomdJson.encodeToString(Envelope.serializer(type), Envelope(key, title, base, value, System.currentTimeMillis())))
            temp.renameTo(file)
        } catch (_: IOException) {
            // no room: the editor still has it
        }
    }

    @Synchronized fun remove(key: String) {
        file(key)?.delete()
    }

    /** The drafts whose keys start with [prefix], the latest first. */
    fun list(prefix: String): List<Info> = folder?.listFiles().orEmpty().filter { it.name.endsWith(".json") }
        .mapNotNull { read(it, Info.serializer()) }.filter { it.key.startsWith(prefix) }.sortedByDescending { it.saved }

    /** Forgets every draft of the server (signing out). */
    fun clear() {
        folder?.deleteRecursively()
    }

    private fun <T> read(file: File?, type: KSerializer<T>): T? = try {
        if (file?.isFile == true) NomdJson.decodeFromString(type, file.readText()) else null
    } catch (_: IOException) {
        null
    } catch (_: SerializationException) {
        null
    }
}
