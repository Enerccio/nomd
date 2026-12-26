package io.github.enerccio.nomd.app.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.client.BasketStatus
import io.github.enerccio.nomd.client.ConnectionError
import io.github.enerccio.nomd.client.CredentialStore
import io.github.enerccio.nomd.client.HttpTransport
import io.github.enerccio.nomd.client.NomdClient
import io.github.enerccio.nomd.client.OfflineQueued
import io.github.enerccio.nomd.client.OkHttpTransport
import io.github.enerccio.nomd.client.PairingLink
import io.github.enerccio.nomd.client.PendingChange
import io.github.enerccio.nomd.client.ServerError
import io.github.enerccio.nomd.client.ReceiptQueue
import io.github.enerccio.nomd.client.ReceiptQueueStatus
import io.github.enerccio.nomd.client.ShoppingBasket
import io.github.enerccio.nomd.protocol.Biometric
import io.github.enerccio.nomd.protocol.Catalog
import io.github.enerccio.nomd.protocol.Cookware
import io.github.enerccio.nomd.protocol.DiaryEntry
import io.github.enerccio.nomd.protocol.Food
import io.github.enerccio.nomd.protocol.InputUnit
import io.github.enerccio.nomd.protocol.Inventory
import io.github.enerccio.nomd.protocol.Metric
import io.github.enerccio.nomd.protocol.ProductPhoto
import java.io.File
import java.net.URI
import java.net.URISyntaxException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException

/** The session of the app: the server, the login, the catalog (names and units) and the errors to show. Used on the main thread. */
class AppModel(
    private val store: CredentialStore,
    val settings: Settings,
    /** The app's files: the offline copies and the drafts, a folder per server. */
    private val files: File,
    /** Lives as long as the app: a save goes on when its screen is closed. */
    val scope: CoroutineScope,
    private val deviceName: String = "Android",
    private val transport: HttpTransport = OkHttpTransport(),
) {
    /** The server's address, kept between launches. */
    var server by mutableStateOf(settings["server"])
        private set
    var client by mutableStateOf<NomdClient?>(null)
        private set
    var signedIn by mutableStateOf(false)
        private set

    /** Names and units of nutrients, measurements, meal groups and the profile's choices; loaded after the login. */
    var catalog by mutableStateOf<Catalog?>(null)
        private set

    /** An error for the user (a dialog over everything). */
    var error by mutableStateOf<String?>(null)

    /** Something said in passing, shown for a moment. */
    var notice by mutableStateOf<String?>(null)

    /** A pairing link that arrived whose server is not known: the login asks for one. */
    var pendingPairing by mutableStateOf<PairingLink?>(null)

    /** While a login runs. */
    var loggingIn by mutableStateOf(false)
        private set

    /** Bumped when the diary should load again (an entry was logged elsewhere). */
    var diaryVersion by mutableIntStateOf(0)
        private set

    /** Bumped when the user's foods or recipes changed: their list loads again. */
    var foodsVersion by mutableIntStateOf(0)
        private set

    /** How many foods, recipes and meals other users offer, waiting for an answer (the badge of More). */
    var offersWaiting by mutableIntStateOf(0)

    /** The server could not be reached at the last call: the diary shows what was read last, with the changes kept here. */
    var offline by mutableStateOf(false)
        private set

    /** Changes of the diary made without a connection, sent in their order when the server can be reached. */
    var pending by mutableStateOf<List<PendingChange>>(emptyList())
        private set

    /** The basket of the shopping trip on this device ([ShoppingBasket]), and what it holds. */
    var basket by mutableStateOf<ShoppingBasket?>(null)
        private set
    var basketStatus by mutableStateOf(BasketStatus())
        private set

    /** The receipts photographed on this device that the server does not have yet. */
    var receipts by mutableStateOf<ReceiptQueue?>(null)
        private set
    var receiptStatus by mutableStateOf(ReceiptQueueStatus())
        private set

    /** Bumped when the inventory should load again. */
    var inventoryVersion by mutableIntStateOf(0)
        private set

    /** How many foods wait to be put away (the badge of Inventory). */
    var waitingFoods by mutableIntStateOf(0)
        private set

    private var diaryShown: String? = null
    private var diaryShownToday: String? = null
    private val photos = PhotoCache()
    private var watching: Job? = null
    private var watchingBasket: Job? = null
    private var watchingReceipts: Job? = null

    /** Called when the user logs out (the health sync starts again). */
    var onSignOut: () -> Unit = {}

    /** Called when the inventory was read (its reminders follow it). */
    var onInventory: (Inventory) -> Unit = {}

    /** Called when scans, photos or receipts wait here: they are to be sent also after the app was closed. */
    var onBasketWaits: () -> Unit = {}

    init {
        server?.let {
            val made = makeClient(it)
            client = made
            signedIn = made.signedIn
        }
    }

    /** The client of a signed-in session: of the screens after the login only. */
    val api: NomdClient get() = checkNotNull(client) { "no server" }

    private fun makeClient(url: String): NomdClient {
        val name = folderName(url)
        Drafts.folder = File(File(files, "drafts"), name)
        val made = NomdClient(url, store, transport, clientId = "nomd-android", clientName = "nomd on $deviceName",
            offlineFolder = File(File(files, "offline"), name))
        watching?.cancel()
        watching = scope.launch {
            made.status.collect {
                offline = it.offline
                pending = it.pending
            }
        }
        val shopping = ShoppingBasket(made, File(File(files, "basket"), name))
        basket = shopping
        watchingBasket?.cancel()
        watchingBasket = scope.launch { shopping.status.collect { basketStatus = it } }
        val queue = ReceiptQueue(made, File(File(files, "receipts"), name))
        receipts = queue
        watchingReceipts?.cancel()
        watchingReceipts = scope.launch { queue.status.collect { receiptStatus = it } }
        return made
    }

    /** Sends the scans, counts and photos of the shopping that wait on this device. */
    fun sendBasket() {
        val basket = basket ?: return
        if (!signedIn || basket.status.value.waiting == 0) return
        onBasketWaits()
        scope.launch { sendBasketNow() }
    }

    /** Sends what waits; returns whether nothing waits any more. */
    suspend fun sendBasketNow(): Boolean {
        val basket = basket ?: return true
        if (!signedIn || basket.status.value.waiting == 0) return true
        basket.send()
        val done = basket.status.value.waiting == 0
        if (done) inventoryChanged()
        return done
    }

    /** Sends the receipts that wait on this device. */
    fun sendReceipts() {
        if (!signedIn || receipts?.status?.value?.waiting != true) return
        onBasketWaits()
        scope.launch { sendReceiptsNow() }
    }

    /** Sends the receipts; returns whether none waits any more. */
    suspend fun sendReceiptsNow(): Boolean {
        val queue = receipts ?: return true
        if (!signedIn || !queue.status.value.waiting) return true
        queue.send()
        inventoryChanged()
        return !queue.status.value.waiting
    }

    /** Entries just logged: one that took the last of its food is told in passing. */
    fun logged(entries: List<DiaryEntry>) {
        inventoryChanged()
        entries.filter { it.lastOne == true }.takeIf { it.isNotEmpty() }?.let { last ->
            notice = last.joinToString("\n") { Texts.get(R.string.that_was_the_last_one, it.food.name) }
        }
    }

    fun logged(entry: DiaryEntry) = logged(listOf(entry))

    /** The inventory should load again. */
    fun inventoryChanged() {
        inventoryVersion++
    }

    /** The inventory was read: its badge and its reminders follow it. */
    fun inventoryRead(inventory: Inventory) {
        waitingFoods = inventory.waiting.size
        onInventory(inventory)
        // a trip that goes on, begun on another device or before the login
        if (inventory.trip != null && !basketStatus.open || basketStatus.list == null) basket?.let { scope.launch { it.refresh() } }
    }

    /** Reads the inventory for its badge and its reminders. */
    suspend fun lookAtInventory() {
        val client = client ?: return
        if (signedIn) quiet { client.inventory() }?.let(::inventoryRead)
    }

    /** Sends the changes made without a connection; the diary loads again once they are on the server, and those it refused are told. */
    suspend fun sendWaiting() {
        val client = client ?: return
        if (!signedIn || client.status.value.pending.isEmpty()) return
        client.sendWaiting()
        val refused = client.takeRefused()
        if (refused.isNotEmpty()) error = Texts.get(R.string.the_server_refused_changes_made_without_a, refused.joinToString("\n") { it.message })
        if (client.status.value.pending.isEmpty() || refused.isNotEmpty()) diaryChanged()
    }

    /** Whether an entry is not on the server yet, or has changes waiting. */
    fun waiting(entry: DiaryEntry): Boolean = pending.any { it.id == entry.id || it.target == entry.id }

    // ---- login

    private fun use(url: String): NomdClient {
        client?.let { if (server == url) return it }
        server = url
        settings["server"] = url
        return makeClient(url).also { client = it }
    }

    /** Logs in with the login and password of the user's account on the server. */
    suspend fun logIn(url: String, username: String, password: String) = login(url) { it.logIn(username, password) }

    /** Logs in with the QR code of the server's settings (Settings → API keys → Pair a device): no password to type. */
    suspend fun pair(link: PairingLink, fallback: String? = null) {
        val url = link.server?.let { serverUrl(it) } ?: fallback
        if (url == null) {
            pendingPairing = link
            return
        }
        pendingPairing = null
        login(url) { it.pair(link.offer) }
    }

    /** Logs in with an API key the user made in the server's settings. */
    suspend fun useKey(url: String, key: String) = login(url) {
        it.useKey(key)
        it.catalog()
    }

    private suspend fun login(url: String, work: suspend (NomdClient) -> Unit) {
        loggingIn = true
        val client = use(url)
        try {
            client.signOut()
            work(client)
            signedIn = true
            loadCatalog()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            client.signOut()
            error = message(e)
        } finally {
            loggingIn = false
        }
    }

    /** A link the system opened in the app (the camera read the server's QR code). */
    fun handle(link: String) {
        PairingLink.of(link)?.let { scope.launch { pair(it, server) } }
    }

    fun signOut() {
        client?.let { scope.launch { it.signOut() } }
        basket?.let { scope.launch { it.clear() } }
        receipts?.let { scope.launch { it.clear() } }
        waitingFoods = 0
        signedIn = false
        Drafts.clear()
        catalog = null
        photos.clear()
        offersWaiting = 0
        diaryShown = null
        diaryShownToday = null
        onSignOut()
    }

    // ---- data of the session

    suspend fun loadCatalog() {
        val client = client ?: return
        try {
            catalog = client.catalog()
        } catch (e: Exception) {
            report(e)
        }
    }

    /** The diary shows the day now (its today then). */
    fun showDiary(day: String, today: String) {
        diaryShown = day
        diaryShownToday = today
    }

    /**
     * The day the diary is on: the day it was left on, or today when it was left on today (or not opened yet); a food's Log goes there, to
     * log tomorrow's meals ahead, say.
     */
    /** The user's today as the server last said it (their day may start later than midnight). */
    val today: String get() = diaryShownToday ?: Days.today()

    fun diaryDay(today: String): String = diaryShown?.takeIf { it != diaryShownToday } ?: today

    /** The diary should load its day again. */
    fun diaryChanged() {
        diaryVersion++
    }

    fun foodsChanged() {
        foodsVersion++
    }

    /** A photo of the server, kept while the app runs; null when it has none. */
    suspend fun photo(source: PhotoSource): ByteArray? {
        photos[source]?.let { return it }
        val client = client ?: return null
        return try {
            source.load(client)?.also { photos[source] = it }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /** Forgets a photo that changed. */
    fun forgetPhoto(source: PhotoSource) = photos.remove(source)

    // ---- names

    fun nutrientName(code: String): String = catalog?.nutrients?.firstOrNull { it.code == code }?.name ?: code

    fun nutrientUnit(code: String): String = catalog?.nutrients?.firstOrNull { it.code == code }?.unit.orEmpty()

    /** The units a nutrient may be typed in, the stored one first; empty when it has only that one. */
    fun inputUnits(code: String): List<InputUnit> = catalog?.nutrients?.firstOrNull { it.code == code }?.units.orEmpty()

    /**
     * The unit a nutrient's values are shown and typed in: the one the user picked for it (kept on this device), else the stored one; null
     * when the nutrient has no other unit.
     */
    fun inputUnit(code: String): InputUnit? {
        unitsChanged
        val units = inputUnits(code).ifEmpty { return null }
        val key = settings["inputUnit.$code"]
        return units.firstOrNull { it.key == key } ?: units[0]
    }

    /**
     * The units a value only shown may be in: those it is typed in but vitamin A's IU, whose retinol factor turns the carotenes of plants
     * into far too few (retinol alone keeps its IU).
     */
    fun shownUnits(code: String): List<InputUnit> = inputUnits(code).filterNot { code == "vitamin_a" && it.key == "iu" }

    /** Picks the unit a nutrient's values are shown and typed in. */
    fun setInputUnit(code: String, unit: InputUnit) {
        settings["inputUnit.$code"] = unit.key.takeIf { inputUnits(code).firstOrNull()?.key != it }
        unitsChanged++
    }

    /** Changes when a unit is picked, so the screens showing values redraw. */
    var unitsChanged by mutableIntStateOf(0)
        private set

    /** A stored value of a nutrient as shown: in its picked unit, with the unit's symbol. */
    fun nutrientValue(code: String, stored: Double?): String {
        val unit = inputUnit(code)
        if (unit != null && shownUnits(code).any { it.key == unit.key }) return Format.number(stored?.let { it / unit.toStored }) + " " + unit.symbol
        return Format.number(stored) + " " + nutrientUnit(code)
    }

    fun metric(code: String): Metric? = catalog?.metrics?.firstOrNull { it.code == code }

    /** Asks how many offers wait; a server that can't say (no connection, an older one) changes nothing. */
    suspend fun countOffers() {
        val client = client ?: return
        if (!signedIn) return
        quiet { client.shares() }?.let { offersWaiting = it.received.size }
    }

    // ---- errors

    /** Runs [work], showing its error; returns whether it worked. */
    suspend fun attempt(work: suspend () -> Unit): Boolean = try {
        work()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: OfflineQueued) {
        // kept to be sent later: done for the user, and the diary shows it
        diaryChanged()
        true
    } catch (e: Exception) {
        report(e)
        false
    }

    /** What [work] gives, null when it fails: for what a screen can do without. */
    suspend fun <T> quiet(work: suspend () -> T): T? = try {
        work()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /** What [work] gives; null when it fails, with its error shown. */
    suspend fun <T> load(work: suspend () -> T): T? = try {
        work()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        report(e)
        null
    }

    fun report(error: Exception) {
        // a call given up (the screen closed, the words of a search changed) is no error
        if (error is CancellationException || error is OfflineQueued) return
        if (error is ServerError && (error.status == 401 || error.code == "invalid_grant" && signedIn)) {
            // the login ended (removed in the web, or the refresh token was refused): log in again
            signOut()
            this.error = Texts.get(R.string.the_server_ended_this_login_log_in_again)
            return
        }
        this.error = message(error)
    }

    companion object {
        /** The address a user typed: `nomd.example.com`, `192.168.1.5:8080`, `https://...`; null when it is none. */
        fun serverUrl(text: String): String? {
            var url = text.trim().ifEmpty { return null }
            if ("://" !in url) url = "http://$url"
            url = url.trimEnd('/')
            val uri = try {
                URI(url)
            } catch (_: URISyntaxException) {
                return null
            }
            return url.takeIf { uri.scheme?.lowercase() in setOf("http", "https") && !uri.host.isNullOrEmpty() }
        }

        /** The host of a server's address, to show it. */
        fun host(url: String): String = try {
            URI(url).host ?: url
        } catch (_: URISyntaxException) {
            url
        }

        /** The name of a server's folder: its host, port and path. */
        internal fun folderName(url: String): String = url.substringAfter("://").map { if (it.isLetterOrDigit() || it == '.' || it == '-') it else '_' }.joinToString("")

        fun message(error: Exception): String = when (error) {
            is ServerError -> if (error.code == NomdClient.SENT_MEANWHILE) Texts.get(R.string.the_entry_was_just_sent_to_the_server_try) else error.message
            is ConnectionError -> when (error.kind) {
                ConnectionError.Kind.TIMED_OUT -> Texts.get(R.string.the_server_did_not_answer_in_time)
                else -> Texts.get(R.string.the_server_cant_be_reached, error.message.orEmpty())
            }
            is SerializationException -> Texts.get(R.string.the_servers_answer_was_not_understood_is_the)
            else -> error.localizedMessage ?: error.toString()
        }
    }
}

/** A photo the server has. */
sealed interface PhotoSource {
    suspend fun load(client: NomdClient): ByteArray?

    data class Food(val id: String) : PhotoSource {
        override suspend fun load(client: NomdClient) = client.foodPhoto(id)
    }

    /** A food's photo for a list: the thumbnail of a product's. */
    data class FoodSmall(val id: String) : PhotoSource {
        override suspend fun load(client: NomdClient) = client.foodPhoto(id, small = true)
    }

    /** The photo of a product's nutrition table. */
    data class FoodLabel(val id: String) : PhotoSource {
        override suspend fun load(client: NomdClient) = client.foodLabelPhoto(id)
    }

    /** One of a food's photos. */
    data class FoodPhoto(val id: String, val photo: String) : PhotoSource {
        override suspend fun load(client: NomdClient) = client.foodPhoto(id, photo)
    }

    data class Cookware(val id: String) : PhotoSource {
        override suspend fun load(client: NomdClient) = client.cookwarePhoto(id)
    }

    /** One of a piece's photos. */
    data class CookwarePhoto(val id: String, val photo: String) : PhotoSource {
        override suspend fun load(client: NomdClient) = client.cookwarePhoto(id, photo)
    }

    /** A photo of an unknown product in the inventory. */
    data class Stock(val id: String, val photo: ProductPhoto) : PhotoSource {
        override suspend fun load(client: NomdClient) = client.stockPhoto(id, photo)
    }

    data class Biometric(val id: String) : PhotoSource {
        override suspend fun load(client: NomdClient) = client.biometricPhoto(id)
    }
}

/** The photos read last, up to some megabytes. */
private class PhotoCache(private val limit: Long = 24L * 1024 * 1024) {
    private val photos = LinkedHashMap<PhotoSource, ByteArray>(16, 0.75f, true)
    private var size = 0L

    operator fun get(source: PhotoSource): ByteArray? = photos[source]

    operator fun set(source: PhotoSource, data: ByteArray) {
        remove(source)
        photos[source] = data
        size += data.size
        while (size > limit && photos.size > 1) remove(photos.keys.first())
    }

    fun remove(source: PhotoSource) {
        photos.remove(source)?.let { size -= it.size }
    }

    fun clear() {
        photos.clear()
        size = 0
    }
}
