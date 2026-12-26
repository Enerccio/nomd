package io.github.enerccio.nomd.client

import io.github.enerccio.nomd.protocol.Bytes
import io.github.enerccio.nomd.protocol.NomdJson
import io.github.enerccio.nomd.protocol.ReceiptFileInput
import io.github.enerccio.nomd.protocol.ReceiptInput
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * A receipt on the phone that the server does not have yet.
 *
 * @param id the key the server knows it by: sent again, it is added once
 * @param added when it was photographed, in milliseconds
 * @param refused why the server did not take it; it stays here until the user removes or sends it again
 */
@Serializable
data class WaitingReceipt(val id: String, val parts: List<Part>, val added: Long, val refused: String? = null) {
    /** A photo or a PDF: its file in the folder. */
    @Serializable
    data class Part(val name: String? = null, val file: String)
}

/** @param offline the server could not be reached at the last try */
data class ReceiptQueueStatus(val receipts: List<WaitingReceipt> = emptyList(), val offline: Boolean = false) {
    /** Whether something is still to be sent. */
    val waiting: Boolean get() = receipts.any { it.refused == null }
}

/**
 * The receipts photographed on this phone: each is kept on the device first and sent in the background, so nothing is lost without a
 * connection or when the app is closed. The server reads them. Its state is only touched on [confined], one thread at a time.
 */
class ReceiptQueue(
    private val client: NomdClient,
    private val folder: File,
    private val newKey: () -> String = { UUID.randomUUID().toString() },
    private val confined: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1),
) {
    private val file = File(folder, "receipts.json")
    private var receipts: List<WaitingReceipt> = try {
        if (file.isFile) NomdJson.decodeFromString(LIST, file.readText()) else emptyList()
    } catch (_: IOException) {
        emptyList()
    } catch (_: SerializationException) {
        emptyList()
    }
    private var offline = false
    private var sending = false
    private val statusFlow = MutableStateFlow(ReceiptQueueStatus(receipts))
    val status: StateFlow<ReceiptQueueStatus> = statusFlow.asStateFlow()

    /** Keeps a receipt's photos or PDF. Throws when they cannot be written: then nothing is kept. */
    suspend fun add(files: List<ReceiptFileInput>): WaitingReceipt = withContext(confined) {
        val key = newKey()
        val parts = files.mapIndexed { index, one -> WaitingReceipt.Part(one.name, "$key-$index") }
        try {
            folder.mkdirs()
            parts.zip(files).forEach { (part, one) -> File(folder, part.file).writeBytes(one.data.data) }
            val receipt = WaitingReceipt(key, parts, System.currentTimeMillis())
            write(receipts + receipt)
            receipts = receipts + receipt
            tell()
            receipt
        } catch (e: IOException) {
            parts.forEach { File(folder, it.file).delete() }
            throw e
        }
    }

    /** Tries a refused receipt again. */
    suspend fun retry(id: String) = withContext(confined) {
        save(receipts.map { if (it.id == id) it.copy(refused = null) else it })
        sendNow()
    }

    suspend fun remove(id: String) = withContext(confined) { drop(id) }

    /** Forgets everything (the user logged out). */
    suspend fun clear() = withContext(confined) {
        folder.deleteRecursively()
        receipts = emptyList()
        tell()
    }

    /** Sends what waits, the oldest first; stops when the server cannot be reached. */
    suspend fun send() = withContext(confined) { sendNow() }

    private suspend fun sendNow() {
        if (sending) return
        sending = true
        try {
            while (true) {
                val receipt = receipts.firstOrNull { it.refused == null } ?: return
                try {
                    val files = receipt.parts.mapNotNull { part ->
                        File(folder, part.file).takeIf { it.isFile }?.let { ReceiptFileInput(part.name, Bytes(it.readBytes())) }
                    }
                    val body = NomdJson.encodeToString(ReceiptInput.serializer(), ReceiptInput(receipt.id, files)).encodeToByteArray()
                    client.deliver("POST", "/receipts", body, NomdClient.UPLOAD_TIMEOUT)
                    offline = false
                    drop(receipt.id)
                } catch (e: ServerError) {
                    if (e.status !in 400..499 || e.status in AGAIN) return failed(false)
                    offline = false
                    save(receipts.map { if (it.id == receipt.id) it.copy(refused = e.message) else it })
                } catch (e: ConnectionError) {
                    return failed(e.unreachable)
                } catch (_: IOException) {
                    return failed(false)
                }
            }
        } finally {
            sending = false
        }
    }

    private fun failed(unreachable: Boolean) {
        offline = unreachable
        tell()
    }

    private fun drop(id: String) {
        receipts.filter { it.id == id }.forEach { receipt -> receipt.parts.forEach { File(folder, it.file).delete() } }
        save(receipts.filterNot { it.id == id })
    }

    private fun save(changed: List<WaitingReceipt>) {
        receipts = changed
        try {
            write(changed)
        } catch (_: IOException) {
            // sent again after the app was closed at worst, which its key makes harmless
        }
        tell()
    }

    /** Whole or not at all: a file being written when the app dies must not lose what it had. */
    private fun write(changed: List<WaitingReceipt>) {
        val temp = File(folder, file.name + ".tmp")
        temp.writeText(NomdJson.encodeToString(LIST, changed))
        if (!temp.renameTo(file)) throw IOException("Cannot write " + file.name)
    }

    private fun tell() {
        statusFlow.value = ReceiptQueueStatus(receipts, offline)
    }

    companion object {
        /** The most that goes in one request, before base64: the server takes 16 MB. */
        const val MAX_BYTES = 11 * 1024 * 1024

        /** The most photos or PDFs of one receipt. */
        const val MAX_FILES = 12

        private val LIST = ListSerializer(WaitingReceipt.serializer())
        private val AGAIN = setOf(401, 408, 429)
    }
}
