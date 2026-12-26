package io.github.enerccio.nomd.client

import io.github.enerccio.nomd.protocol.BarcodeLookup
import io.github.enerccio.nomd.protocol.Bytes
import io.github.enerccio.nomd.protocol.FoodSummary
import io.github.enerccio.nomd.protocol.NomdJson
import io.github.enerccio.nomd.protocol.PhotoInput
import io.github.enerccio.nomd.protocol.ProductPhoto
import io.github.enerccio.nomd.protocol.ScanAnswer
import io.github.enerccio.nomd.protocol.ScanCount
import io.github.enerccio.nomd.protocol.ScanInput
import io.github.enerccio.nomd.protocol.ShoppingItem
import io.github.enerccio.nomd.protocol.ShoppingList
import io.github.enerccio.nomd.protocol.ShoppingTick
import io.github.enerccio.nomd.protocol.ShoppingTrip
import io.github.enerccio.nomd.protocol.StockItem
import io.github.enerccio.nomd.protocol.StockUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import java.io.File
import java.io.IOException
import java.util.UUID

/** Something in the basket of the shopping trip, as the phone shows it: the server's lot once it answered, else what was scanned here. */
@Serializable
data class BasketLine(
    /** The key of its first scan, or the lot's id for one that came from the server. */
    val id: String,
    /** The lot on the server, once it is known. */
    val item: String? = null,
    val barcode: String? = null,
    val name: String? = null,
    val food: FoodSummary? = null,
    val amount: Double = 1.0,
    /** Goods the shop weighed: the amount is grams. */
    val byWeight: Boolean = false,
    /** Of one package, in grams. */
    val size: Double? = null,
    val state: State,
    val photos: List<ProductPhoto> = emptyList(),
) {
    @Serializable
    enum class State {
        /** The server has not answered yet. */
        SENDING,
        KNOWN,
        /** Nobody knows the barcode: photos of the package say what it is. */
        UNKNOWN,
        /** Not known here, and Open Food Facts could not be asked. */
        UNREACHABLE,
    }

    /** Whether photos of the package are wanted: nobody knows what it is. */
    val wantsPhotos: Boolean get() = state == State.UNKNOWN || state == State.UNREACHABLE

    /** Whether a code scanned is of these goods: a shop's own code says so with its first seven digits, all that the server keeps of it. */
    fun isOf(code: String): Boolean = barcode != null && goods(barcode) == goods(code)

    private fun goods(code: String) = if (code.length == 13 && code.startsWith("2")) code.take(7) else code
}

/**
 * What the app shows of the basket.
 *
 * @param waiting calls not on the server yet (scans, counts, photos)
 * @param offline the server could not be reached at the last call
 * @param open a trip goes on (here or on the server)
 * @param list the shopping list as the server had it last, with what was ticked here since; null before it was read
 */
data class BasketStatus(
    val lines: List<BasketLine> = emptyList(), val waiting: Int = 0, val offline: Boolean = false, val open: Boolean = false, val list: ShoppingList? = null,
) {
    /** How many things are in it: packages, a weighed thing counts one. */
    val count: Int get() = lines.sumOf { if (it.byWeight) 1 else Math.round(it.amount).toInt() }

    /** The rows of the shopping list still to be bought. */
    val toBuy: List<ShoppingItem> get() = list?.items.orEmpty().filter { !it.ticked }

    /** The rows of the shopping list that are ticked. */
    val ticked: List<ShoppingItem> get() = list?.items.orEmpty().filter { it.ticked }
}

/**
 * The shopping trip on the phone: every scan, count and photo is kept in a queue on the device first and sent in its order in the background,
 * so the shopping goes on without a connection and after the app was closed. The rows ticked on the shopping list go the same way. Everything has a key of its own: a call sent again (its answer
 * was lost) changes nothing on the server. Its state is only touched on [confined], one thread at a time, as an actor's.
 */
class ShoppingBasket(
    private val client: NomdClient,
    private val folder: File,
    private val newKey: () -> String = { UUID.randomUUID().toString() },
    private val confined: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1),
) {
    @Serializable
    private data class Call(
        val kind: Kind,
        val line: String,
        /** The key the server knows the call by. */
        val key: String,
        val barcode: String? = null,
        val food: String? = null,
        val name: String? = null,
        val amount: Double? = null,
        val photo: ProductPhoto? = null,
        /** The photo's file in the folder. */
        val file: String? = null,
        /** The tick of the shopping list's row [line], or its taking back. */
        val tick: ShoppingTick? = null,
    ) {
        @Serializable
        enum class Kind { SCAN, COUNT, PHOTO, TICK, DONE, DROP }
    }

    @Serializable
    private data class Kept(
        val lines: List<BasketLine> = emptyList(),
        val calls: List<Call> = emptyList(),
        val open: Boolean = false,
        /** The names of the barcodes scanned before, to show one without a connection. */
        val names: Map<String, String> = emptyMap(),
        /** The shopping list as the server had it last. */
        val list: ShoppingList? = null,
    )

    private val file = File(folder, "basket.json")
    private var kept = Kept()
    private var offline = false
    private var flushing = false
    private val statusFlow: MutableStateFlow<BasketStatus>

    /** The basket as it is now. */
    val status: StateFlow<BasketStatus>

    init {
        kept = try {
            if (file.isFile) NomdJson.decodeFromString(Kept.serializer(), file.readText()) else Kept()
        } catch (_: IOException) {
            Kept()
        } catch (_: SerializationException) {
            Kept()
        }
        statusFlow = MutableStateFlow(now())
        status = statusFlow.asStateFlow()
    }

    private fun now() = BasketStatus(kept.lines, kept.calls.size, offline, kept.open, kept.list?.let { list -> list.copy(items = ticked(list.items)) })

    /** The rows with what waits here done to them, as the server will do it. */
    private fun ticked(rows: List<ShoppingItem>): List<ShoppingItem> = kept.calls.fold(rows) { items, call ->
        when (call.kind) {
            Call.Kind.TICK -> items.map { if (it.id == call.line) it.copy(ticked = call.tick?.ticked != false) else it }
            Call.Kind.SCAN -> {
                val row = call.barcode?.let { code -> items.firstOrNull { !it.ticked && code in it.barcodes } }
                if (row == null) items else items.map { if (it.id == row.id) it.copy(ticked = true) else it }
            }
            Call.Kind.DONE -> items.filterNot { it.ticked }
            Call.Kind.DROP -> items.map { it.copy(ticked = false) }
            else -> items
        }
    }

    // ---- what the user does

    /** A barcode scanned: one more of what is in the basket, else a new line at its top. */
    suspend fun scan(barcode: String): BasketLine = withContext(confined) {
        val key = newKey()
        val known = kept.lines.firstOrNull { it.barcode == barcode && !it.byWeight && !weighed(barcode) }
        val line = known?.copy(amount = known.amount + 1)
            ?: BasketLine(key, barcode = barcode, name = kept.names[barcode], state = BasketLine.State.SENDING)
        val call = Call(Call.Kind.SCAN, line.id, key, barcode = barcode)
        save(kept.copy(lines = listOf(line) + kept.lines.filterNot { it.id == line.id }, calls = kept.calls + call, open = true))
        line
    }

    /** Loose goods: a food, or only a name. Weighed at home. */
    suspend fun loose(food: FoodSummary? = null, name: String? = null): BasketLine = withContext(confined) {
        val key = newKey()
        val line = BasketLine(key, name = food?.name ?: name, food = food, state = BasketLine.State.SENDING)
        val call = Call(Call.Kind.SCAN, key, key, food = food?.id, name = name.takeIf { food == null })
        save(kept.copy(lines = listOf(line) + kept.lines, calls = kept.calls + call, open = true))
        line
    }

    /** One more or fewer of a line; the last one taken out removes it. */
    suspend fun count(id: String, by: Double) = withContext(confined) {
        val line = kept.lines.firstOrNull { it.id == id } ?: return@withContext
        // a weighed thing goes as a whole
        val change = if (line.byWeight && by < 0) -line.amount else by
        val changed = line.copy(amount = line.amount + change)
        val lines = if (changed.amount <= 0) kept.lines.filterNot { it.id == id } else kept.lines.map { if (it.id == id) changed else it }
        save(kept.copy(lines = lines, calls = kept.calls + Call(Call.Kind.COUNT, id, newKey(), amount = change)))
    }

    /** A photo of a product nobody knows; one of the same kind is replaced. */
    suspend fun photo(id: String, kind: ProductPhoto, data: Bytes) = withContext(confined) {
        val line = kept.lines.firstOrNull { it.id == id } ?: return@withContext
        val name = newKey() + ".jpg"
        if (!write(File(folder, name), data.data)) return@withContext
        val changed = if (kind in line.photos) line else line.copy(photos = line.photos + kind)
        save(kept.copy(lines = kept.lines.map { if (it.id == id) changed else it }, calls = kept.calls + Call(Call.Kind.PHOTO, id, name, photo = kind, file = name)))
    }

    /**
     * Ticks a row of the shopping list: loose goods come into the basket by it. With [scanned] it is that line of the basket (another brand of
     * it), which [remember] keeps for the next time.
     */
    suspend fun tick(row: ShoppingItem, scanned: BasketLine? = null, remember: Boolean = false) = withContext(confined) {
        val key = newKey()
        // with what the row says: it may be gone from the server when this arrives
        val tick = ShoppingTick(
            key, true, scan = scanned?.id, remember = true.takeIf { remember }, food = row.food?.id, name = row.name, unit = row.unit, amount = row.amount, size = row.size,
            notFood = true.takeIf { row.notFood },
        )
        save(kept.copy(calls = kept.calls + Call(Call.Kind.TICK, row.id, key, tick = tick), open = kept.open || !row.notFood))
    }

    /** Takes the tick of a row back. */
    suspend fun untick(row: ShoppingItem) = withContext(confined) {
        val key = newKey()
        val of = kept.calls.lastOrNull { it.kind == Call.Kind.TICK && it.line == row.id && it.tick?.ticked != false }?.key
        save(kept.copy(calls = kept.calls + Call(Call.Kind.TICK, row.id, key, tick = ShoppingTick(key, false, of))))
    }

    /** The shopping list as the server answered a change of it. */
    suspend fun listed(list: ShoppingList) = withContext(confined) { save(kept.copy(list = list)) }

    /** The shopping is done: what is in the basket waits to be put away once the server has it. */
    suspend fun done() = withContext(confined) {
        save(kept.copy(lines = emptyList(), calls = kept.calls + Call(Call.Kind.DONE, "", newKey()), open = false))
    }

    /** Drops the trip with its basket. */
    suspend fun drop() = withContext(confined) {
        kept.calls.forEach { remove(it.file) }
        save(kept.copy(lines = emptyList(), calls = listOf(Call(Call.Kind.DROP, "", newKey())), open = false))
    }

    /** Forgets everything (the user logged out). */
    suspend fun clear() = withContext(confined) {
        folder.deleteRecursively()
        kept = Kept()
        statusFlow.value = now()
    }

    // ---- sending

    /** Sends what waits, in its order; stops at the first call the server cannot be reached for. */
    suspend fun send() = withContext(confined) { sendNow() }

    private suspend fun sendNow() {
        if (flushing) return
        flushing = true
        // what was sent changed the list, a tick also the basket
        var listChanged = false
        var basketChanged = false
        try {
            while (true) {
                val call = kept.calls.firstOrNull() ?: break
                try {
                    val answer = deliver(call)
                    offline = false
                    listChanged = listChanged || call.kind != Call.Kind.TICK && call.kind != Call.Kind.PHOTO
                    basketChanged = basketChanged || call.kind == Call.Kind.TICK
                    save(answered(sent(call), call, answer))
                } catch (e: ServerError) {
                    if (e.status !in 400..499 || e.status == 401 || e.status == 429) return failed(e)
                    // refused (removed elsewhere, the trip ended): nothing to try again
                    offline = false
                    listChanged = true
                    val left = sent(call)
                    save(if (call.kind != Call.Kind.SCAN) left else left.copy(lines = left.lines.map {
                        if (it.id == call.line && it.item == null) it.copy(state = BasketLine.State.UNREACHABLE) else it
                    }))
                } catch (e: ConnectionError) {
                    return failed(e)
                }
            }
            if (basketChanged) readTrip()
            if (listChanged && kept.list != null) readList()
        } finally {
            flushing = false
        }
    }

    private fun failed(error: Exception) {
        offline = error is ConnectionError && error.unreachable
        statusFlow.value = now()
    }

    /** Shows the trip as the server has it, once nothing waits here (another device may have added to it). */
    suspend fun refresh() = withContext(confined) {
        sendNow()
        readTrip()
        readList()
    }

    private suspend fun readList() {
        if (kept.calls.isNotEmpty()) return
        try {
            val list = decode(ShoppingList.serializer(), client.deliver("GET", LIST, null, 30)) ?: return
            // ticked meanwhile: what waits is shown over it, and it is read again after it
            save(kept.copy(list = list))
        } catch (e: ServerError) {
            if (e.status != 404) failed(e)
        } catch (e: ConnectionError) {
            failed(e)
        }
    }

    private suspend fun readTrip() {
        if (kept.calls.isNotEmpty()) return
        try {
            val trip = decode(ShoppingTrip.serializer(), client.deliver("GET", OPEN, null, 30)) ?: return
            if (kept.calls.isNotEmpty()) return
            offline = false
            val lines = trip.items.filter { it.left > 0 }.map { item ->
                val line = shown(item, kept.lines.firstOrNull { it.item == item.id } ?: BasketLine(item.id, item.id, state = BasketLine.State.KNOWN), true)
                line.copy(state = when {
                    item.food != null || item.barcode == null -> BasketLine.State.KNOWN
                    line.state == BasketLine.State.UNREACHABLE -> BasketLine.State.UNREACHABLE
                    else -> BasketLine.State.UNKNOWN
                })
            }
            // the order of the scans here, what came from elsewhere after it
            val order = kept.lines.withIndex().associate { it.value.id to it.index }
            save(kept.copy(lines = lines.sortedBy { order[it.id] ?: Int.MAX_VALUE }, open = trip.open))
        } catch (e: ServerError) {
            if (e.status != 404) return failed(e)
            if (kept.calls.isNotEmpty()) return
            offline = false
            save(kept.copy(lines = emptyList(), open = false))
        } catch (e: ConnectionError) {
            failed(e)
        }
    }

    private suspend fun deliver(call: Call): ByteArray = when (call.kind) {
        Call.Kind.SCAN -> client.deliver("POST", "$OPEN/scan", encoded(ScanInput.serializer(), ScanInput(call.key, call.barcode, call.food, call.name)), 60)
        Call.Kind.COUNT -> client.deliver("POST", "/shopping/scans/${call.line}/count", encoded(ScanCount.serializer(), ScanCount(call.key, call.amount ?: 0.0)), 30)
        Call.Kind.PHOTO -> {
            val data = try {
                File(folder, call.file.orEmpty()).readBytes()
            } catch (_: IOException) {
                throw ServerError(404, "no_photo", "The photo is gone")
            }
            val path = "/shopping/scans/${call.line}/photos/${(call.photo ?: ProductPhoto.FRONT).value}"
            client.deliver("PUT", path, encoded(PhotoInput.serializer(), PhotoInput(Bytes(data))), NomdClient.UPLOAD_TIMEOUT)
        }
        Call.Kind.TICK -> client.deliver("POST", "$LIST/${call.line}/tick", encoded(ShoppingTick.serializer(), call.tick ?: ShoppingTick(call.key)), 60)
        Call.Kind.DONE -> client.deliver("POST", "$OPEN/done", "{}".encodeToByteArray(), 60)
        Call.Kind.DROP -> client.deliver("DELETE", OPEN, null, 30)
    }

    /** What is kept without a call that is through. */
    private fun sent(call: Call): Kept {
        remove(call.file)
        val index = kept.calls.indexOfFirst { it.key == call.key && it.kind == call.kind }
        return if (index < 0) kept else kept.copy(calls = kept.calls.toMutableList().apply { removeAt(index) })
    }

    private fun remove(name: String?) {
        if (name != null) File(folder, name).delete()
    }

    private fun answered(before: Kept, call: Call, data: ByteArray): Kept {
        if (call.kind == Call.Kind.TICK) return decode(ShoppingList.serializer(), data)?.let { before.copy(list = it) } ?: before
        var line = before.lines.firstOrNull { it.id == call.line } ?: return before
        val item = when (call.kind) {
            Call.Kind.SCAN -> decode(ScanAnswer.serializer(), data)?.let { answer ->
                line = line.copy(state = when (answer.lookup) {
                    BarcodeLookup.FOUND -> BasketLine.State.KNOWN
                    BarcodeLookup.UNREACHABLE -> BasketLine.State.UNREACHABLE
                    else -> BasketLine.State.UNKNOWN
                })
                answer.item
            }
            Call.Kind.COUNT, Call.Kind.PHOTO -> decode(StockItem.serializer(), data)
            else -> null
        } ?: return before.copy(lines = before.lines.map { if (it.id == line.id) line else it })
        // the same goods under another code (a weighed thing, a UPC and its EAN): one lot on the server, one line here
        val other = before.lines.firstOrNull { it.item == item.id && it.id != line.id }
        if (other != null) line = line.copy(photos = (line.photos + other.photos).distinct())
        val calls = if (other == null) before.calls else before.calls.map { if (it.line == other.id) it.copy(line = line.id) else it }
        val counted = calls.any { it.line == line.id && (it.kind == Call.Kind.SCAN || it.kind == Call.Kind.COUNT) }
        line = shown(item, line, !counted)
        val code = line.barcode
        val name = item.food?.name
        val names = when {
            code == null || name == null || before.names[code] == name -> before.names
            before.names.size >= NAMES_KEPT -> mapOf(code to name)
            else -> before.names + (code to name)
        }
        return before.copy(lines = before.lines.filterNot { it.id == other?.id }.map { if (it.id == line.id) line else it }, calls = calls, names = names)
    }

    private fun shown(item: StockItem, line: BasketLine, amount: Boolean): BasketLine = line.copy(
        item = item.id, food = item.food, name = item.food?.name ?: item.name ?: line.name, barcode = line.barcode ?: item.barcode,
        byWeight = item.unit == StockUnit.GRAMS, size = item.size, amount = if (amount) item.left else line.amount,
        photos = (line.photos + item.photos.orEmpty()).distinct(),
    )

    private fun save(changed: Kept) {
        kept = changed
        write(file, NomdJson.encodeToString(Kept.serializer(), changed).encodeToByteArray())
        statusFlow.value = now()
    }

    /** Whole or not at all: a file being written when the app dies must not lose what it had. */
    private fun write(to: File, data: ByteArray): Boolean = try {
        folder.mkdirs()
        val temp = File(folder, to.name + ".tmp")
        temp.writeBytes(data)
        temp.renameTo(to)
    } catch (_: IOException) {
        false
    }

    private fun <T> encoded(type: KSerializer<T>, value: T): ByteArray = NomdJson.encodeToString(type, value).encodeToByteArray()

    private fun <T> decode(type: KSerializer<T>, data: ByteArray): T? = try {
        NomdJson.decodeFromString(type, data.decodeToString())
    } catch (_: SerializationException) {
        null
    }

    private companion object {
        const val OPEN = "/shopping/trips/open"
        const val LIST = "/shopping/list"
        const val NAMES_KEPT = 500

        /** The shop's own codes (weighed goods): each has its own weight, so the server says whether they are the same. */
        fun weighed(barcode: String): Boolean = barcode.length == 13 && barcode.startsWith("2")
    }
}
