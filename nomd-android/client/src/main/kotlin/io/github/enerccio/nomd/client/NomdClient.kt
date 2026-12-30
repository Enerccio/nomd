package io.github.enerccio.nomd.client

import io.github.enerccio.nomd.protocol.*
import io.github.enerccio.nomd.protocol.ChatAnswer
import io.github.enerccio.nomd.protocol.CookAnswer
import io.github.enerccio.nomd.protocol.CookRequest
import io.github.enerccio.nomd.protocol.EatAnswer
import io.github.enerccio.nomd.protocol.EatRequest
import io.github.enerccio.nomd.protocol.RecipeMatches
import io.github.enerccio.nomd.protocol.StockProposal
import io.github.enerccio.nomd.protocol.StockProposals
import io.github.enerccio.nomd.protocol.Target // over Kotlin's own Target
import java.io.File
import java.net.URI
import java.net.URISyntaxException
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.serializer

/**
 * The HTTP API of a nomd server (`/api/v1`, `openapi.yaml` of nomd-protocol) and the login of this device (the platform's OAuth: login and
 * password, the pairing QR, the refresh of the tokens).
 *
 * An access token that ends is made again from the refresh token before a call, and after a 401; there is **one refresh at a time** (a second
 * one would use up the refresh token the first one already replaced, which ends the login). Its state is only touched on [confined], one
 * thread at a time, as an actor's.
 *
 * @param server its address (`https://nomd.example.com`), without the path of the API
 * @param clientId what the server lists the device under (the OAuth `client_id`)
 * @param clientName what the user sees in their list of devices (`nomd on Pixel 9`)
 * @param offlineFolder where the device keeps what it read and the changes made without a connection; none: no offline work
 */
class NomdClient(
    val server: String,
    private val store: CredentialStore,
    private val transport: HttpTransport = OkHttpTransport(),
    private val clientId: String = "nomd-android",
    private val clientName: String = "nomd Android",
    offlineFolder: File? = null,
    private val now: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val confined: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1),
) {
    /** The copy for working offline (the reads' answers, the changes waiting); none: every call needs the server. */
    private val offline = offlineFolder?.let { OfflineStore(it) }
    private var refreshing: CompletableDeferred<Unit>? = null
    private var unreachable = false
    private var flushing = false
    private val refused = mutableListOf<RefusedChange>()
    private val statusFlow = MutableStateFlow(OfflineStatus(false, offline?.pending.orEmpty()))

    /** The connection and the changes waiting. */
    val status: StateFlow<OfflineStatus> = statusFlow.asStateFlow()

    /** The wait before the first repeat of a turn (the next ones wait twice, three times as long...). */
    internal var turnRetryDelay: Duration = 1.seconds

    // ---------------------------------------------------------------- the diary

    /**
     * A day: entries, exercise, measurements, supplements (stacks that log themselves are logged when it is read), totals, budget.
     *
     * Without a connection, the day as it was read last (a day never read: empty, in the frame of the last day read), with the changes
     * waiting put onto it ([OfflineOverlay]).
     */
    suspend fun day(day: String): DiaryDay = withContext(confined) {
        val path = "/days/" + escaped(day)
        try {
            val data = read(path)
            offline?.keepLastDay(data)
            decode(DiaryDay.serializer(), data)
        } catch (e: ConnectionError) {
            if (offline == null || !e.unreachable) throw e
            noConnection()
            val shown = kept(DiaryDay.serializer(), offline.answer(path))
                ?: kept(DiaryDay.serializer(), offline.lastDay())?.let { empty(it, day) }
                ?: throw e
            OfflineOverlay.apply(shown, offline.pending, now(), zone())
        }
    }

    /** A day nothing is known of, in the frame of another: its meals, water goal and budget. */
    private fun empty(other: DiaryDay, day: String): DiaryDay = other.markHoliday(false).let { frame -> frame.copy(
        day = day, completed = false, note = null, country = null, aiNote = null, opinion = null, entries = emptyList(),
        // left out by a server that does not know of skipping
        skippedMeals = frame.skippedMeals?.let { emptyList() },
        exercises = emptyList(), biometrics = emptyList(), stacks = emptyList(), totals = emptyList(),
        budget = frame.budget.copy(eaten = 0.0, burned = 0.0, left = frame.budget.limit, budget = frame.budget.limit),
        water = frame.water.copy(amount = 0.0, food = null, estimated = null),
    ) }

    /** Finishes or reopens a day, sets its note or its water. Kept to be sent later without a connection. */
    suspend fun changeDay(day: String, change: DayChange): DiaryDay =
        mutate(PendingChange.Kind.CHANGE_DAY, "PUT", "/days/" + escaped(day), change, day = day)

    /** The days logged and finished between [from] and [to] (days, ISO). */
    suspend fun calendar(from: String, to: String): DiaryCalendar = get("/calendar" + query("from" to from, "to" to to))

    /**
     * A search of the diary's entries; every part may be left out. [mealGroup] "Other" is food of no group; [forward] searches from [from]
     * (else today) onwards, else back from [to] (else today); [sort] is "date" or "name".
     */
    data class DiarySearch(
        val text: String = "",
        val from: String? = null,
        val to: String? = null,
        val mealGroup: String? = null,
        val nutrient: String? = null,
        val min: Double? = null,
        val max: Double? = null,
        val forward: Boolean = false,
        val sort: String = "date",
        val limit: Int = 100,
    )

    /** The entries the search finds, each with its day. */
    suspend fun searchDiary(search: DiarySearch): List<DiaryEntry> = get(
        "/diary/search" + query(
            "q" to search.text.trim(), "from" to search.from, "to" to search.to, "mealGroup" to search.mealGroup, "nutrient" to search.nutrient,
            "min" to search.min?.toString(), "max" to search.max?.toString(), "forward" to flag(search.forward), "sort" to search.sort,
            "limit" to search.limit.toString(),
        ),
    )

    /**
     * A search of the user's own foods; every part may be left out. [kinds] empty for every kind; [forward] searches from [from] (else the
     * first food) onwards, the oldest first, else back from [to] (else today); [sort] is "date" (the newest first) or "name".
     */
    data class FoodFind(
        val text: String = "",
        val kinds: List<FoodKind> = emptyList(),
        val category: String? = null,
        val from: String? = null,
        val to: String? = null,
        val nutrient: String? = null,
        val min: Double? = null,
        val max: Double? = null,
        val hasNote: Boolean = false,
        val forward: Boolean = false,
        val sort: String = "date",
        val limit: Int = 200,
    )

    /** The user's own foods the search finds (words of the name, brand, category, aliases or notes). */
    suspend fun findFoods(search: FoodFind): List<FoodSummary> = get(
        "/foods/find" + query(
            "q" to search.text.trim(), "kind" to search.kinds.joinToString(",") { it.value }, "category" to search.category,
            "from" to search.from, "to" to search.to, "nutrient" to search.nutrient, "min" to search.min?.toString(), "max" to search.max?.toString(),
            "hasNote" to flag(search.hasNote), "forward" to flag(search.forward), "sort" to search.sort, "limit" to search.limit.toString(),
        ),
    )

    /** Logs a food; without a connection kept to be sent later ([food] shows it on the day meanwhile). */
    suspend fun addEntry(day: String, entry: EntryInput, food: FoodSummary? = null): DiaryEntry =
        mutate(PendingChange.Kind.ADD_ENTRY, "POST", "/days/" + escaped(day) + "/entries", entry, day = day, food = food)

    /**
     * Logs a stored recipe by what is left (`remaining` of the input: the amount is the scale with the container); the server counts the
     * difference, so it is never kept offline.
     */
    suspend fun logRemaining(day: String, entry: EntryInput): DiaryEntry =
        call("POST", "/days/" + escaped(day) + "/entries", entry.copy(remaining = true))

    /** Changes an entry; without a connection kept to be sent later (an entry still waiting itself takes the change). */
    suspend fun changeEntry(id: String, change: EntryChange): DiaryEntry {
        if (PendingChange.isPending(id)) {
            changePending(id) { input, _ ->
                input.copy(
                    amount = change.amount ?: input.amount,
                    portion = if (change.portion == null) input.portion else change.portion!!.ifEmpty { null },
                    time = if (change.time == null) input.time else change.time!!.ifEmpty { null },
                    mealGroup = change.mealGroup ?: input.mealGroup,
                    planned = if (change.planned == null) input.planned else true.takeIf { change.planned == true },
                )
            }
        }
        return mutate(PendingChange.Kind.CHANGE_ENTRY, "PUT", "/entries/" + escaped(id), change, target = id)
    }

    /** Marks a planned entry eaten, at the time now when its day is today; without a connection kept to be sent later. */
    suspend fun eatEntry(id: String): DiaryEntry {
        if (PendingChange.isPending(id)) {
            val today = now().atZone(zone()).toLocalDate().toString()
            changePending(id) { input, day ->
                input.copy(planned = null, time = input.time ?: OfflineOverlay.clock(now(), zone()).takeIf { day == today })
            }
        }
        return mutate(PendingChange.Kind.EAT_ENTRY, "POST", "/entries/" + escaped(id) + "/eaten", NONE, target = id)
    }

    /** Removes an entry; without a connection kept to be sent later (an entry still waiting is just dropped). */
    suspend fun removeEntry(id: String) {
        if (PendingChange.isPending(id) && offline != null) {
            withContext(confined) {
                if (offline.pending.none { it.id == id }) throw sentMeanwhile()
                offline.setPending(offline.pending.filterNot { it.id == id })
                statusChanged()
            }
            return
        }
        mutate<Done, Unit>(PendingChange.Kind.REMOVE_ENTRY, "DELETE", "/entries/" + escaped(id), NONE, target = id)
    }

    /** Copies entries to a day (and a group; none keeps each one's). */
    suspend fun copyEntries(copy: EntryCopy): List<DiaryEntry> = call("POST", "/entries/copy", copy)

    /** Replaces the food of entries with another, each keeping its weight. */
    suspend fun replaceFood(replace: EntryReplace): List<DiaryEntry> = call("POST", "/entries/replace", replace)

    /** Puts entries of the day into a group in this order (they may come from other groups); the answer is the day. */
    suspend fun arrangeEntries(day: String, arrange: EntryArrange): DiaryDay = call("POST", "/days/" + escaped(day) + "/arrange", arrange)

    /** Groups entries of a meal as one dish (entries in a group bring it whole); the answer is the day. */
    suspend fun bundleEntries(day: String, bundle: EntryBundle): DiaryDay = call("POST", "/days/" + escaped(day) + "/bundles", bundle)

    /** Names a group of entries (none or empty: no name); the answer is the day. */
    suspend fun renameBundle(day: String, bundle: String, change: BundleChange): DiaryDay =
        call("PUT", "/days/" + escaped(day) + "/bundles/" + escaped(bundle), change)

    /** Disbands a group of entries (they stay in the meal); the answer is the day. */
    suspend fun disbandBundle(day: String, bundle: String): DiaryDay = call("DELETE", "/days/" + escaped(day) + "/bundles/" + escaped(bundle), NONE)

    /** Takes entries out of their groups; the answer is the day. */
    suspend fun unbundleEntries(day: String, unbundle: EntryUnbundle): DiaryDay = call("POST", "/days/" + escaped(day) + "/unbundle", unbundle)

    /** Logs exercise; without a connection kept to be sent later. */
    suspend fun addExercise(day: String, exercise: ExerciseInput): Exercise =
        mutate(PendingChange.Kind.ADD_EXERCISE, "POST", "/days/" + escaped(day) + "/exercises", exercise, day = day)

    suspend fun changeExercise(id: String, exercise: ExerciseInput): Exercise = call("PUT", "/exercises/" + escaped(id), exercise)

    suspend fun removeExercise(id: String) = done("DELETE", "/exercises/" + escaped(id))

    /** Records a measurement; without a connection kept to be sent later. */
    suspend fun addBiometric(day: String, biometric: BiometricInput): Biometric =
        mutate(PendingChange.Kind.ADD_BIOMETRIC, "POST", "/days/" + escaped(day) + "/biometrics", biometric, day = day)

    suspend fun changeBiometric(id: String, biometric: BiometricInput): Biometric = call("PUT", "/biometrics/" + escaped(id), biometric)

    /** The photo of a body photo's measurement (an image file), null when it has none. */
    suspend fun biometricPhoto(id: String): ByteArray? = image("/biometrics/" + escaped(id) + "/photo")

    suspend fun removeBiometric(id: String) = done("DELETE", "/biometrics/" + escaped(id))

    /** Ticks (taken) or unticks a supplement stack on a day; the day as it is then. Without a connection kept to be sent later. */
    suspend fun takeStack(day: String, stack: String, taken: Boolean): DiaryDay =
        mutate(PendingChange.Kind.TAKE_STACK, "PUT", "/days/" + escaped(day) + "/stacks/" + escaped(stack), StackTake(taken), day = day, target = stack)

    // ---------------------------------------------------------------- foods

    /**
     * The user's foods and the databases' with the words of [text]; [hideExpired] leaves out the user's recipes past their use-by day or
     * thrown away (as the diary searches).
     */
    suspend fun search(text: String, limit: Int = 50, hideExpired: Boolean = false): List<FoodSummary> =
        get("/foods/search" + query("q" to text, "limit" to limit.toString(), "hideExpired" to flag(hideExpired)))

    suspend fun barcode(code: String): List<FoodSummary> = get("/foods/barcode/" + escaped(code))

    /** The user's own foods, of one kind or all. */
    suspend fun ownFoods(kind: FoodKind? = null): List<FoodSummary> = get("/foods" + query("kind" to kind?.value))

    suspend fun foodNames(): FoodNames = get("/foods/names")

    suspend fun food(id: String): Food = get("/foods/" + escaped(id))

    suspend fun createFood(food: FoodInput): Food = call("POST", "/foods", food)

    suspend fun changeFood(id: String, food: FoodInput): Food = call("PUT", "/foods/" + escaped(id), food)

    suspend fun removeFood(id: String) = done("DELETE", "/foods/" + escaped(id))

    /** A copy of a food (a shared one too) as the user's own. */
    suspend fun duplicateFood(id: String, name: String? = null): Food = call("POST", "/foods/" + escaped(id) + "/duplicate", DuplicateInput(name))

    /** The user's own version of a database's food to edit, made when they have none; their entries and recipes move to it. */
    suspend fun foodVersion(id: String): Food = call("POST", "/foods/" + escaped(id) + "/version", NONE)

    /** Back from the user's version to the original (returned): entries and recipes move back, the version goes to the trash. */
    suspend fun revertFoodVersion(id: String): Food = call("DELETE", "/foods/" + escaped(id) + "/version", NONE)

    /** The food's photo (an image file), null when it has none; [small] for a list (a thumbnail of a product's). */
    suspend fun foodPhoto(id: String, small: Boolean = false): ByteArray? = image("/foods/" + escaped(id) + "/photo" + if (small) "?size=small" else "")

    /** Open Food Facts' photo of the product's nutrition table, null when there is none. */
    suspend fun foodLabelPhoto(id: String): ByteArray? = image("/foods/" + escaped(id) + "/label-photo")

    /** One of the food's photos (an id of `Food.photos`). */
    suspend fun foodPhoto(id: String, photo: String): ByteArray? = image("/foods/" + escaped(id) + "/photos/" + escaped(photo))

    /** Adds a photo to the food's photos (its label, the ingredients); the server scales it. */
    suspend fun addFoodPhoto(id: String, photo: Bytes): Food = call("POST", "/foods/" + escaped(id) + "/photos", PhotoInput(photo), UPLOAD_TIMEOUT)

    /** Takes one of the food's photos away. */
    suspend fun removeFoodPhoto(id: String, photo: String): Food = call("DELETE", "/foods/" + escaped(id) + "/photos/" + escaped(photo), NONE)

    /** Creates a recipe; [adoptChat] gives it the conversation with the assistant held while it was not saved. */
    suspend fun createRecipe(recipe: RecipeInput, adoptChat: Boolean = false): Food = call("POST", "/recipes" + if (adoptChat) "?chat=adopt" else "", recipe)

    suspend fun changeRecipe(id: String, recipe: RecipeInput): Food = call("PUT", "/recipes/" + escaped(id), recipe)

    /** The values a recipe would have, not saved. */
    suspend fun previewRecipe(recipe: RecipeInput): RecipePreview = call("POST", "/recipes/preview", recipe)

    // ---------------------------------------------------------------- supplements and kitchenware

    suspend fun stacks(): List<Stack> = get("/stacks")

    suspend fun createStack(stack: StackInput): Stack = call("POST", "/stacks", stack)

    suspend fun changeStack(id: String, stack: StackInput): Stack = call("PUT", "/stacks/" + escaped(id), stack)

    suspend fun removeStack(id: String) = done("DELETE", "/stacks/" + escaped(id))

    suspend fun cookware(): List<Cookware> = get("/cookware")

    suspend fun createCookware(piece: CookwareInput): Cookware = call("POST", "/cookware", piece, UPLOAD_TIMEOUT)

    suspend fun changeCookware(id: String, piece: CookwareInput): Cookware = call("PUT", "/cookware/" + escaped(id), piece, UPLOAD_TIMEOUT)

    suspend fun removeCookware(id: String) = done("DELETE", "/cookware/" + escaped(id))

    suspend fun cookwarePhoto(id: String): ByteArray? = image("/cookware/" + escaped(id) + "/photo")

    /** One of the piece's photos (an id of `Cookware.photos`). */
    suspend fun cookwarePhoto(id: String, photo: String): ByteArray? = image("/cookware/" + escaped(id) + "/photos/" + escaped(photo))

    // ---------------------------------------------------------------- the inventory

    /** What is at home: the places, the food with what is left and its dates, the stored recipes, the trip that goes on. */
    suspend fun inventory(): Inventory = get("/inventory")

    /** Changes the settings of the inventory (a field left out keeps its value). */
    suspend fun saveStockSettings(settings: StockSettings): StockSettings = call("PUT", "/inventory/settings", settings)

    /** Adds a place, or renames one. */
    suspend fun savePlace(id: String?, place: StockPlaceInput): StockPlace =
        if (id != null) call("PUT", "/inventory/places/" + escaped(id), place) else call("POST", "/inventory/places", place)

    /** Removes a place; what is there waits to be put away. */
    suspend fun removePlace(id: String) = done("DELETE", "/inventory/places/" + escaped(id))

    suspend fun arrangePlaces(ids: List<String>): List<StockPlace> = call("POST", "/inventory/places/arrange", StockPlaceOrder(ids))

    /** Foods without a barcode the user has had, the most often bought first. */
    suspend fun looseFoods(): List<FoodSummary> = get("/inventory/loose")

    /** The food of a barcode: the user's, the databases', or one Open Food Facts has (asked online by the server). */
    suspend fun findBarcode(code: String): FoundBarcode = get("/inventory/barcode/" + escaped(code))

    /** A food in the inventory: its lots, the one taken first in front, and how it was kept the last time. */
    suspend fun foodStock(food: String): FoodStock = get("/foods/" + escaped(food) + "/stock")

    /** The foods the user had and has no more, the latest lot of each. */
    suspend fun usedUpStock(): List<StockItem> = get("/inventory/used-up")

    suspend fun addStock(input: StockInput): StockItem = call("POST", "/inventory/items", input)

    suspend fun stockItem(id: String): StockItem = get("/inventory/items/" + escaped(id))

    /** Changes a lot (a field left out keeps its value). */
    suspend fun changeStock(id: String, change: StockChange): StockItem = call("PUT", "/inventory/items/" + escaped(id), change)

    /** Removes a lot added by mistake. */
    suspend fun removeStock(id: String) = done("DELETE", "/inventory/items/" + escaped(id))

    suspend fun stockMoves(id: String): List<StockMove> = get("/inventory/items/" + escaped(id) + "/moves")

    /** What can be done to a lot with an amount (none: all of it, or no amount is needed). */
    enum class StockAction { CLOSE, TAKE, DISCARD, RANOUT, RESTORE, LOOKUP, READ, DROP }

    suspend fun stock(id: String, action: StockAction, amount: Double? = null): StockItem =
        call("POST", "/inventory/items/" + escaped(id) + "/" + action.name.lowercase(), StockAmount(amount))

    /** Opens a package: one of several becomes a lot of its own, the answer. */
    suspend fun openStock(id: String): StockItem = call("POST", "/inventory/items/" + escaped(id) + "/open", StockOpen())

    /** Moves a lot, or a part of it, to another place. */
    suspend fun moveStock(id: String, put: StockPut): StockItem = call("POST", "/inventory/items/" + escaped(id) + "/move", put)

    /** Puts a waiting lot, or a part of it, away with its date. */
    suspend fun putAway(id: String, put: StockPut): StockItem = call("POST", "/inventory/items/" + escaped(id) + "/put", put)

    /** A turn of estimating how long the food keeps where it is. */
    suspend fun estimateStock(id: String, messages: List<ChatMessage>): KeepingAnswer = turn("/inventory/items/" + escaped(id) + "/estimate", KeepingRequest(messages))

    suspend fun stockPhoto(id: String, photo: ProductPhoto): ByteArray? = image("/inventory/items/" + escaped(id) + "/photos/" + photo.value)

    suspend fun setStockPhoto(id: String, kind: ProductPhoto, photo: Bytes): StockItem =
        call("PUT", "/inventory/items/" + escaped(id) + "/photos/" + kind.value, PhotoInput(photo), UPLOAD_TIMEOUT)

    /** Confirms what was read from the photos of an unknown product, as the user corrected it. */
    suspend fun confirmStock(id: String, confirm: ProductConfirm): StockItem = call("POST", "/inventory/items/" + escaped(id) + "/confirm", confirm)

    /** Reads the dates of packages from photos and says which lots they are; nothing is set. */
    suspend fun readDates(request: DatesRequest): DatesAnswer = turn("/inventory/dates", request)

    /** Whether an entry is taken off the inventory; off puts back what it took. Without a connection kept to be sent later. */
    suspend fun setFromStock(entry: String, fromStock: Boolean): DiaryEntry {
        if (PendingChange.isPending(entry)) changePending(entry) { input, _ -> input.copy(fromStock = if (fromStock) null else false) }
        return mutate(PendingChange.Kind.FROM_STOCK, "PUT", "/entries/" + escaped(entry) + "/stock", EntryStockInput(fromStock), target = entry)
    }

    /** The food thrown away between two days. */
    suspend fun wasted(from: String, to: String): Wasted = get("/statistics/wasted" + query("from" to from, "to" to to))

    /** A call of the basket's queue: its body as it was kept, the answer as it came. */
    internal suspend fun deliver(method: String, path: String, body: ByteArray?, timeout: Long): ByteArray =
        withContext(confined) { authorized(method, path, body, timeout) }

    // ---------------------------------------------------------------- receipts

    /** The receipts, the latest first (without their lines). */
    suspend fun receipts(): List<Receipt> = get("/receipts")

    /** A receipt with its lines and what confirming it does. */
    suspend fun receipt(id: String): Receipt = get("/receipts/" + escaped(id))

    /** Corrects what a draft says of the shop and the purchase. */
    suspend fun changeReceipt(id: String, change: ReceiptChange): Receipt = call("PUT", "/receipts/" + escaped(id), change)

    /** Corrects a line of a draft. */
    suspend fun changeReceipt(id: String, line: Int, change: ReceiptLineChange): Receipt = call("PUT", "/receipts/" + escaped(id) + "/lines/" + line, change)

    /** Has a receipt read again; its corrections are lost. */
    suspend fun readReceipt(id: String): Receipt = call("POST", "/receipts/" + escaped(id) + "/read", ReceiptConfirm())

    /** Confirms a draft; [again]: also when it was confirmed before. */
    suspend fun confirmReceipt(id: String, again: Boolean): Receipt = call("POST", "/receipts/" + escaped(id) + "/confirm", ReceiptConfirm(again))

    /** Removes a receipt with its files; the food it brought stays. */
    suspend fun removeReceipt(id: String) = done("DELETE", "/receipts/" + escaped(id))

    /** A photo of a receipt or its PDF, null when it is gone. */
    suspend fun receiptFile(id: String, file: String): ByteArray? = image("/receipts/" + escaped(id) + "/files/" + escaped(file))

    /** Removes the photos or the PDF of a receipt; what was read stays. */
    suspend fun removeReceiptFiles(id: String): Receipt = call("DELETE", "/receipts/" + escaped(id) + "/files", NONE)

    /** The foods remembered for the texts of the shops' receipts. */
    suspend fun receiptTexts(): List<ReceiptText> = get("/receipts/links")

    /** Forgets the food of a shop's text. */
    suspend fun forgetReceiptText(id: String) = done("DELETE", "/receipts/links/" + escaped(id))

    // ---------------------------------------------------------------- storage

    /** The stored recipes: what is in the fridge and the freezer. */
    suspend fun stored(): List<Storage> = get("/storage")

    /** Stores a recipe (made today when [madeOn] is none); its storage when it is stored already. */
    suspend fun store(recipe: String, madeOn: String? = null): Storage = call("POST", "/foods/" + escaped(recipe) + "/storage", StoreInput(madeOn))

    /** Sets the storage: the container and the days it keeps as given (none: none, not known). */
    suspend fun changeStorage(recipe: String, input: StorageInput): Storage = call("PUT", "/foods/" + escaped(recipe) + "/storage", input)

    /** Weighs what is left in its container (or in `moveTo`, the piece it went into); nothing is logged. */
    suspend fun weighStorage(recipe: String, weigh: StorageWeigh): Storage = call("POST", "/foods/" + escaped(recipe) + "/storage/weigh", weigh)

    /** Eaten up (`finished`) or thrown away (`discarded`). */
    suspend fun closeStorage(recipe: String, status: String): Storage = call("POST", "/foods/" + escaped(recipe) + "/storage/close", StorageClose(status))

    /** Marks the user's recipe eaten up or not, stored or never stored; answers with the recipe. */
    suspend fun setEatenUp(recipe: String, eaten: Boolean): Food = call("PUT", "/foods/" + escaped(recipe) + "/eaten", EatenInput(eaten))

    // ---------------------------------------------------------------- profile, targets, statistics

    suspend fun profile(): Profile = get("/profile")

    suspend fun saveProfile(profile: ProfileInput): Profile = call("PUT", "/profile", profile)

    /** What changed settings would compute (BMR, TDEE, the limit), not saved. */
    suspend fun previewProfile(profile: ProfileInput): Profile = call("POST", "/profile/preview", profile)

    /** Records the weight (kg) and body fat (%) measured now. */
    suspend fun recordWeight(weight: WeightInput): Profile = call("POST", "/profile/weight", weight)

    suspend fun targets(): List<Target> = get("/targets")

    /** Nutrients by day (codes: `energy`, `protein`...). */
    suspend fun nutrientStatistics(from: String, to: String, nutrients: List<String>): NutrientSeries =
        get("/statistics/nutrients" + query("from" to from, "to" to to, "nutrients" to nutrients.joinToString(",")))

    /** A measurement by day (`weight`, `body_fat`...). */
    suspend fun metricStatistics(from: String, to: String, metric: String): Series =
        get("/statistics/metric" + query("from" to from, "to" to to, "metric" to metric))

    suspend fun burnedStatistics(from: String, to: String): Series = get("/statistics/burned" + query("from" to from, "to" to to))

    suspend fun streaks(): Streaks = get("/statistics/streaks")

    /** The weight trend and the energy spent; the points and weeks of the days from and to. */
    suspend fun weightTrend(from: String, to: String): WeightTrend = get("/statistics/trend" + query("from" to from, "to" to to))

    /** The nutrients below their target minimum on the finished days of the last days, with the foods that close them. */
    suspend fun nutrientGaps(days: Int): NutrientGaps = get("/statistics/gaps" + query("days" to days.toString()))

    /** The foods that gave a nutrient from and to, the most first. */
    suspend fun nutrientSources(nutrient: String, from: String, to: String): List<NutrientSource> =
        get("/statistics/sources" + query("nutrient" to nutrient, "from" to from, "to" to to))

    // ---------------------------------------------------------------- reviews

    /** The reviews written, the latest period first. */
    suspend fun reviews(): List<Review> = get("/reviews")

    /** Asks the model for a review of a week, a month or days; waits for it (the server keeps it even when this gives up). */
    suspend fun review(request: ReviewRequest): Review = call("POST", "/reviews", request, REVIEW_TIMEOUT)

    /** Moves a review to the trash. */
    suspend fun removeReview(id: String) = done("DELETE", "/reviews/" + escaped(id))

    // ---------------------------------------------------------------- sharing

    /** The offers waiting for the user's answer, what they offered, and the people they shared with before. */
    suspend fun shares(): Shares = get("/shares")

    /** Offers a food, a recipe or a meal to another user; a food offered to them before is offered again as it is now. */
    suspend fun share(input: ShareInput): Share = call("POST", "/shares", input)

    /** What accepting an offer would do. */
    suspend fun lookAtShare(id: String): ShareLook = get("/shares/" + escaped(id))

    suspend fun acceptShare(id: String, accept: ShareAccept): ShareAccepted = call("POST", "/shares/" + escaped(id) + "/accept", accept)

    suspend fun declineShare(id: String) = done("POST", "/shares/" + escaped(id) + "/decline")

    /** Takes back an offer of the user's, or an answered one off the list. */
    suspend fun withdrawShare(id: String) = done("DELETE", "/shares/" + escaped(id))

    // ---------------------------------------------------------------- bloodwork

    /** The markers a result can have: the catalog's and the user's own, by category. */
    suspend fun labMarkers(): List<LabMarker> = get("/lab/markers")

    /** The blood test reports, the latest day first (without their results). */
    suspend fun labReports(): List<LabReport> = get("/lab/reports")

    /** A report with its results and files. */
    suspend fun labReport(id: String): LabReport = get("/lab/reports/" + escaped(id))

    /** Saves a new report, or changes one ([id]): results given replace them, files given are added. */
    suspend fun saveLabReport(id: String?, input: LabReportInput): LabReport =
        if (id != null) call("PUT", "/lab/reports/" + escaped(id), input, UPLOAD_TIMEOUT) else call("POST", "/lab/reports", input, UPLOAD_TIMEOUT)

    /** Moves a report to the trash. */
    suspend fun removeLabReport(id: String) = done("DELETE", "/lab/reports/" + escaped(id))

    /** A file of a report (the PDF or the image), null when it is gone. */
    suspend fun labFile(report: String, file: String): ByteArray? = image("/lab/reports/" + escaped(report) + "/files/" + escaped(file))

    /** Takes a file off a report: the report as it is now. */
    suspend fun removeLabFile(report: String, file: String): LabReport = call("DELETE", "/lab/reports/" + escaped(report) + "/files/" + escaped(file), NONE)

    /** A marker's results in the reports, the earliest day first. */
    suspend fun labHistory(marker: String): List<LabHistoryPoint> = get("/lab/history/" + escaped(marker))

    /** Names and units: nutrients, measurements, meal groups, the choices of the profile. */
    suspend fun catalog(): Catalog = get("/catalog")

    /** Sends what the phone's health store has for a window: the server makes its rows of that source the same. */
    suspend fun syncHealth(sync: HealthSync): HealthSyncResult = call("POST", "/health/sync", sync, UPLOAD_TIMEOUT)

    /** Activities of exercise whose name has the words of [text]. */
    suspend fun activities(text: String): List<Activity> = get("/activities" + query("q" to text))

    // ---------------------------------------------------------------- the assistant (409 when no model is set up or it can't see photos)

    /** Logging from words and photos: the model's answer and its proposal (nothing is logged yet). */
    suspend fun assistantLog(request: LogRequest): LogAnswer = turn("/assistant/log", request)

    /** Logs a proposal (as the user changed it) on a day. */
    suspend fun acceptProposal(request: AcceptRequest): List<DiaryEntry> = call("POST", "/assistant/log/accept", request)

    /** Foods from label photos: the model finds or creates them. */
    suspend fun assistantFoods(request: FoodsRequest): FoodsAnswer = turn("/assistant/foods", request)

    /** A turn of finding the user's own foods from a description: the model's answer or question, and the foods it shows. */
    suspend fun assistantFind(request: FindRequest): FindAnswer = turn("/assistant/find", request)

    /** The model's estimate of a deep frying's crumbs left in the oil and the oil lost otherwise (nothing is saved). */
    suspend fun assistantFrying(request: FryingRequest): FryingEstimate = turn("/assistant/frying", request)

    /** A turn of the recipe assistant: the recipe as the model changed it (not saved). */
    suspend fun assistantRecipe(request: RecipeRequest): RecipeAnswer = turn("/assistant/recipe", request)

    /** The conversation with the recipe assistant the server kept about a recipe (null: a recipe not saved yet). */
    suspend fun recipeChat(recipe: String?): RecipeChat = call("GET", "/assistant/recipe/chat/" + escaped(recipe ?: "new"), NONE)

    /** Forgets that conversation. */
    suspend fun clearRecipeChat(recipe: String?) = done("DELETE", "/assistant/recipe/chat/" + escaped(recipe ?: "new"))

    /** A piece of kitchenware from a photo and its weights in words (saved by the model). */
    suspend fun assistantCookware(request: CookwareRequest): CookwareAnswer = turn("/assistant/cookware", request)

    /** A turn of gauging how long a stored recipe keeps (the model sets the days). */
    suspend fun assistantStorage(request: StorageRequest): StorageAnswer = turn("/assistant/storage", request)

    /** Reads a report from photos or PDFs: the model's answer and the report it filled (not saved). */
    suspend fun assistantBloodwork(request: BloodworkRequest): BloodworkAnswer = turn("/assistant/bloodwork", request)

    /** A question about the diary of a day. */
    suspend fun assistantChat(request: ChatRequest): ChatAnswer = turn("/assistant/chat", request)

    /** What should I eat? The model's suggestions of the food at home (nothing is logged). */
    suspend fun eat(request: EatRequest): EatAnswer = turn("/assistant/eat", request)

    /** What can I cook? The user's recipes the model picks for the food at home. */
    suspend fun cook(wish: String?): CookAnswer = turn("/assistant/cook", CookRequest(wish))

    /** The user's recipes that use food at home, the best match first; no model is asked. */
    suspend fun cookable(): RecipeMatches = get("/inventory/cookable")

    // ---- the cooking planner: the model answers in the background, the conversation is read again while it is working

    /** The conversations kept, and what the planner can use. */
    suspend fun planner(): PlannerHome = get("/assistant/planner")

    suspend fun plannerChat(chat: String): PlannerChat = get("/assistant/planner/" + escaped(chat))

    /** Begins the conversation [chat] (the app's own new id). */
    suspend fun beginPlanner(chat: String, text: String): PlannerChat = call("POST", "/assistant/planner", PlannerMessage(chat, text))

    /** Says something in a conversation; without words the last message is asked again. */
    suspend fun sayToPlanner(chat: String, text: String?): PlannerChat = call("POST", "/assistant/planner/" + escaped(chat), PlannerMessage(text = text))

    suspend fun stopPlanner(chat: String): PlannerChat = call("POST", "/assistant/planner/" + escaped(chat) + "/stop", NONE)

    /** Forgets a conversation; what was confirmed in it stays. */
    suspend fun forgetPlannerChat(chat: String) = done("DELETE", "/assistant/planner/" + escaped(chat))

    suspend fun changeDish(chat: String, dish: Int, change: PlannerDishChange): PlannerChat =
        call("PUT", "/assistant/planner/" + escaped(chat) + "/dishes/" + dish, change)

    suspend fun dropDish(chat: String, dish: Int): PlannerChat = call("DELETE", "/assistant/planner/" + escaped(chat) + "/dishes/" + dish, NONE)

    /** Saves the dish's recipe, plans it and lets the shopping list follow, all of it or nothing; sent again it does nothing more. */
    suspend fun confirmDish(chat: String, dish: Int, confirm: PlannerConfirm): PlannerChat =
        call("POST", "/assistant/planner/" + escaped(chat) + "/dishes/" + dish + "/confirm", confirm)

    /** Does the changes of the inventory the user confirmed, all of them or none. */
    suspend fun confirm(proposals: List<StockProposal>): List<StockItem> = turn("/inventory/proposals", StockProposals(proposals.map { it.input }))

    // ---- cooking

    /** What cooking so much of the user's recipe takes off the inventory, and what is missing; nothing is changed. */
    suspend fun cookingPlan(recipe: String, amount: Double, portion: String?): CookingPlan =
        get("/foods/" + escaped(recipe) + "/cooking?amount=" + escaped(amount.toString()) + (portion?.let { "&portion=" + escaped(it) } ?: ""))

    /** The recipe was cooked; the same key again cooks nothing. */
    suspend fun cooked(recipe: String, input: CookingInput): Cooking = call("POST", "/foods/" + escaped(recipe) + "/cooking", input)

    /** Takes a cooking back: what it took is in the inventory again. */
    suspend fun undoCooking(id: String) = done("DELETE", "/cookings/" + escaped(id))

    // ---- recipes planned to cook, and the shopping list (its ticks go through [ShoppingBasket])

    /** The recipes to be cooked, by day, those without a day last. */
    suspend fun plans(): List<PlannedRecipe> = get("/plans")

    /** Plans one of the user's recipes; the same key again plans nothing. */
    suspend fun plan(input: PlannedRecipeInput): PlannedRecipe = call("POST", "/plans", input)

    suspend fun changePlan(id: String, change: PlannedRecipeChange): PlannedRecipe = call("PUT", "/plans/" + escaped(id), change)

    suspend fun cancelPlan(id: String) = done("DELETE", "/plans/" + escaped(id))

    /** The planned recipe was cooked today, as much as was planned; sent again it cooks nothing more. */
    suspend fun cookPlan(id: String, key: String): Cooking = call("POST", "/plans/" + escaped(id) + "/cooked", PlannedRecipeCooked(key))

    suspend fun shoppingList(): ShoppingList = get("/shopping/list")

    /** Puts a food, or words, on the shopping list; the same key again adds nothing. */
    suspend fun addToList(input: ShoppingItemInput): ShoppingList = call("POST", "/shopping/list", input)

    /** Changes a row: it is the user's from now on. */
    suspend fun changeOnList(id: String, change: ShoppingItemChange): ShoppingList = call("PUT", "/shopping/list/" + escaped(id), change)

    suspend fun removeFromList(id: String): ShoppingList = call("DELETE", "/shopping/list/" + escaped(id), NONE)

    /** The foods at home that stand for a food recipes name. */
    suspend fun standIns(): List<StandIn> = get("/inventory/stand-ins")

    /** Remembers that a food at home stands for a food recipes name. */
    suspend fun standFor(food: String, atHome: String): StandIn = call("POST", "/inventory/stand-ins", StandInInput(food, atHome))

    suspend fun forgetStandIn(id: String) = done("DELETE", "/inventory/stand-ins/" + escaped(id))

    /** The model's evaluation of a day (kept as the day's note). */
    suspend fun evaluate(day: String): TextAnswer = turn("/days/" + escaped(day) + "/evaluate", NONE)

    // ---------------------------------------------------------------- credentials

    /** The `Authorization` header now, after making an access token that ends again; null for none. */
    suspend fun authorization(): String? = withContext(confined) { authorizationNow() }

    private suspend fun authorizationNow(): String? {
        val credentials = store.load()
        val ends = Instant.ofEpochMilli(credentials.accessExpires ?: 0).minusSeconds(60)
        if (credentials.token == null && credentials.refreshToken != null && (credentials.accessToken == null || now().isAfter(ends))) refresh()
        return store.load().authorization
    }

    /** Whether the app has credentials. */
    val signedIn: Boolean get() = store.load().authorization != null

    /**
     * Forgets the credentials (the server keeps the device listed until the user removes it in the web), and the device's copy for working
     * offline with the changes still waiting.
     */
    suspend fun signOut() = withContext(confined) {
        store.save(Credentials())
        offline?.clear()
        unreachable = false
        statusChanged()
    }

    /** Uses an API key the user made in the server's settings. */
    fun useKey(key: String) = store.save(Credentials(token = key))

    // ---------------------------------------------------------------- logging in

    /** Logs in with the user's login and password (the platform's `password` grant): the server gives this device its tokens. */
    suspend fun logIn(username: String, password: String) = withContext(confined) {
        val response = post(
            AuthProtocolInfo.TOKEN, "grant_type" to AuthProtocolInfo.PASSWORD_GRANT, "username" to username, "password" to password,
            "client_id" to clientId, "client_name" to clientName,
        )
        if (response.status != 200) throw oauthError(response)
        keep(decode(TokenResponse.serializer(), response.body))
    }

    /**
     * Logs in with the pairing QR of the server's settings (API keys → Pair a device): the offer approves the device by itself, so it only
     * waits for the server to see it.
     */
    suspend fun pair(offer: String) = withContext(confined) { waitForApproval(startDeviceGrant(offer), askAtOnce = true) }

    private suspend fun startDeviceGrant(offer: String): DeviceAuthorization {
        val response = post(AuthProtocolInfo.DEVICE_AUTHORIZATION, "client_id" to clientId, "client_name" to clientName, AuthProtocolInfo.PAIRING_OFFER to offer)
        if (response.status != 200) throw oauthError(response)
        return decode(DeviceAuthorization.serializer(), response.body)
    }

    /** Asks once whether the code is approved: true when the tokens are kept, false while it waits. */
    private suspend fun pollDeviceGrant(deviceCode: String): Boolean {
        val response = post(AuthProtocolInfo.TOKEN, "grant_type" to AuthProtocolInfo.DEVICE_CODE_GRANT, "device_code" to deviceCode, "client_id" to clientId)
        if (response.status == 200) {
            keep(decode(TokenResponse.serializer(), response.body))
            return true
        }
        val error = oauthError(response)
        if (error.code == "authorization_pending") return false
        throw error
    }

    /** Polls as often as the server wants until the code is approved or ends. */
    private suspend fun waitForApproval(grant: DeviceAuthorization, askAtOnce: Boolean) {
        var interval = maxOf(1, grant.interval)
        val end = now().plusSeconds(grant.expiresIn.toLong())
        var first = askAtOnce
        while (now().isBefore(end)) {
            if (first) first = false else delay(interval.seconds)
            try {
                if (pollDeviceGrant(grant.deviceCode)) return
            } catch (e: ServerError) {
                if (e.code != "slow_down") throw e
                interval += 5
            }
        }
        throw ServerError(400, "expired_token", "The code was not approved in time")
    }

    // ---------------------------------------------------------------- working offline

    /** The changes made offline that the server refused when they were sent, each told once. */
    suspend fun takeRefused(): List<RefusedChange> = withContext(confined) { refused.toList().also { refused.clear() } }

    /**
     * Sends the changes waiting, in the order they were made, until one can't be sent: without a connection it stays first; one the server
     * refuses (the day was finished meanwhile) is dropped and told ([takeRefused]); after a server's error or an ended login they wait for
     * the next try.
     */
    suspend fun sendWaiting() = withContext(confined) { sendWaitingNow() }

    private suspend fun sendWaitingNow() {
        if (offline == null || offline.pending.isEmpty() || flushing) return
        flushing = true
        try {
            while (true) {
                val next = offline.pending.firstOrNull() ?: return
                val used = authorizationNow()
                var response = exchange(next.method, NomdProtocolInfo.API + next.path, next.body?.data, used, CALL_TIMEOUT)
                if (response.status == 401 && refreshAfter(used)) {
                    response = exchange(next.method, NomdProtocolInfo.API + next.path, next.body?.data, store.load().authorization, CALL_TIMEOUT)
                }
                if (response.status !in 200..299) {
                    if (response.status !in 400..499 || response.status == 401) return
                    refused += RefusedChange(next, apiError(response).message)
                }
                offline.setPending(offline.pending.drop(1))
                connected()
                statusChanged()
            }
        } catch (e: ConnectionError) {
            if (e.unreachable) noConnection()
        } catch (_: ServerError) {
            // the login ended: they wait for the next one
        } finally {
            flushing = false
        }
    }

    /**
     * A change of the diary: sent at once, or, when the server can't be reached (or changes made before still wait), kept to be sent later;
     * then [OfflineQueued] is thrown instead of the answer.
     */
    private suspend inline fun <reified T, reified B> mutate(
        kind: PendingChange.Kind, method: String, path: String, body: B?, day: String = "", food: FoodSummary? = null, target: String? = null,
    ): T = mutate(serializer<T>(), kind, method, path, encoded(serializer<B>(), body), day, food, target)

    private suspend fun <T> mutate(
        answer: KSerializer<T>, kind: PendingChange.Kind, method: String, path: String, body: ByteArray?, day: String, food: FoodSummary?, target: String?,
    ): T = withContext(confined) {
        if (offline == null) return@withContext decode(answer, authorized(method, path, body, CALL_TIMEOUT))
        sendWaitingNow()
        if (offline.pending.isEmpty()) {
            try {
                val data = authorized(method, path, body, CALL_TIMEOUT)
                connected()
                return@withContext decode(answer, data)
            } catch (e: ConnectionError) {
                if (e.kind != ConnectionError.Kind.UNDELIVERED) throw e
                noConnection()
            }
        }
        val change = PendingChange(kind = kind, method = method, path = path, body = body?.let { Bytes(it) }, day = day, made = now().toEpochMilli(),
            food = food, target = target)
        offline.setPending(offline.pending + change)
        statusChanged()
        throw OfflineQueued(change.id)
    }

    /** Changes the entry a change waiting adds (the server does not know it yet), then throws [OfflineQueued]. */
    private suspend fun changePending(id: String, edit: (EntryInput, String) -> EntryInput): Nothing = withContext(confined) {
        val change = offline?.pending?.firstOrNull { it.id == id } ?: throw sentMeanwhile()
        val input = kept(EntryInput.serializer(), change.body?.data) ?: throw sentMeanwhile()
        val body = encoded(EntryInput.serializer(), edit(input, change.day))
        offline.setPending(offline.pending.map { if (it.id == id) it.copy(body = body?.let(::Bytes)) else it })
        statusChanged()
        throw OfflineQueued(id)
    }

    /** A change of an entry made offline that was sent meanwhile: the diary shows it again with the server's id. */
    private fun sentMeanwhile() = ServerError(409, SENT_MEANWHILE, "The entry was just sent to the server. Try again.")

    private fun noConnection() {
        if (unreachable) return
        unreachable = true
        statusChanged()
    }

    private fun connected() {
        if (!unreachable) return
        unreachable = false
        statusChanged()
    }

    private fun statusChanged() {
        statusFlow.value = OfflineStatus(unreachable, offline?.pending.orEmpty())
    }

    // ---------------------------------------------------------------- the machinery

    /** A read: without a connection, its answer as read last (when there is one). */
    private suspend inline fun <reified T> get(path: String): T = get(serializer<T>(), path)

    private suspend fun <T> get(answer: KSerializer<T>, path: String): T = withContext(confined) {
        try {
            decode(answer, read(path))
        } catch (e: ConnectionError) {
            if (offline == null || !e.unreachable) throw e
            noConnection()
            kept(answer, offline.answer(path)) ?: throw e
        }
    }

    /** A read from the server (the changes waiting are sent first), whose answer is kept for working offline. */
    private suspend fun read(path: String): ByteArray {
        sendWaitingNow()
        val data = authorized("GET", path, null, CALL_TIMEOUT)
        offline?.keep(data, path)
        connected()
        return data
    }

    /**
     * A turn of the language model: a POST sent with a key of its own (`?turn=`). The system may cut the connection of an app in the
     * background while the server still works on the turn; the same request with the same key, sent again when the connection was lost, gets
     * the turn's answer (the server keeps it, or waits for it), not a second turn.
     */
    private suspend inline fun <reified T, reified B> turn(path: String, body: B?): T = turn(serializer<T>(), path, encoded(serializer<B>(), body))

    private suspend fun <T> turn(answer: KSerializer<T>, path: String, body: ByteArray?): T = withContext(confined) {
        val keyed = path + (if ('?' in path) "&" else "?") + "turn=" + UUID.randomUUID()
        var attempt = 0
        while (true) {
            try {
                return@withContext decode(answer, authorized("POST", keyed, body, ASSISTANT_TIMEOUT))
            } catch (e: ConnectionError) {
                if (!e.repeatable || attempt >= TURN_RETRIES) throw e
                attempt++
                delay(turnRetryDelay * attempt)
            }
        }
        @Suppress("UNREACHABLE_CODE")
        throw IllegalStateException()
    }

    private suspend inline fun <reified T, reified B> call(method: String, path: String, body: B?, timeout: Long = CALL_TIMEOUT): T {
        val data = encoded(serializer<B>(), body)
        return withContext(confined) { decode(serializer<T>(), authorized(method, path, data, timeout)) }
    }

    private suspend fun done(method: String, path: String) {
        call<Done, Unit>(method, path, NONE)
    }

    /** An image, null for a 404 (the food has no photo). */
    private suspend fun image(path: String): ByteArray? = withContext(confined) {
        try {
            authorized("GET", path, null, 60)
        } catch (e: ServerError) {
            if (e.status == 404) null else throw e
        }
    }

    /** A call with the credentials: its answer's bytes, else the server's error. */
    private suspend fun authorized(method: String, path: String, body: ByteArray?, timeout: Long): ByteArray {
        // an access token that ended is made again before the call, not after its 401
        val used = authorizationNow()
        var response = exchange(method, NomdProtocolInfo.API + path, body, used, timeout)
        if (response.status == 401 && refreshAfter(used)) {
            response = exchange(method, NomdProtocolInfo.API + path, body, store.load().authorization, timeout)
        }
        if (response.status !in 200..299) throw apiError(response)
        return response.body
    }

    // the server's own path (a reverse proxy under /nomd) comes first
    private fun url(path: String): String = server.trimEnd('/') + path

    private suspend fun exchange(method: String, path: String, body: ByteArray?, authorization: String?, timeout: Long): HttpResponse {
        val headers = buildMap {
            put("Accept", "application/json")
            if (authorization != null) put("Authorization", authorization)
            if (body != null) put("Content-Type", "application/json")
        }
        return transport.send(HttpRequest(method, url(path), headers, body, timeout))
    }

    private suspend fun post(path: String, vararg form: Pair<String, String>): HttpResponse {
        val body = form.sortedBy { it.first }.joinToString("&") { escaped(it.first) + "=" + escaped(it.second) }
        val headers = mapOf("Content-Type" to "application/x-www-form-urlencoded", "Accept" to "application/json")
        return transport.send(HttpRequest("POST", url(path), headers, body.encodeToByteArray(), CALL_TIMEOUT))
    }

    /** After a 401 to a call made with [used]: refreshes, unless another call did meanwhile. Returns whether to call again. */
    private suspend fun refreshAfter(used: String?): Boolean {
        if (store.load().refreshToken == null) return false
        if (store.load().authorization == used) refresh()
        return true
    }

    /**
     * One refresh at a time: whoever comes while one runs waits for that one. It runs to its end also when the call that began it is
     * cancelled (a screen closed): the server has used up the old refresh token by then, and the new one must be kept.
     */
    private suspend fun refresh() {
        refreshing?.let { return it.await() }
        val running = CompletableDeferred<Unit>()
        refreshing = running
        withContext(NonCancellable) {
            try {
                refreshNow()
                refreshing = null
                running.complete(Unit)
            } catch (e: Exception) {
                refreshing = null
                running.completeExceptionally(e)
            }
        }
        running.await()
    }

    private suspend fun refreshNow() {
        val credentials = store.load()
        val refreshToken = credentials.refreshToken ?: return
        val response = post(AuthProtocolInfo.TOKEN, "grant_type" to AuthProtocolInfo.REFRESH_TOKEN_GRANT, "refresh_token" to refreshToken, "client_id" to clientId)
        if (response.status != 200) {
            // a refused refresh token ends the login (a network error does not: it is thrown before this)
            if (response.status == 400 || response.status == 401) store.save(Credentials(token = credentials.token))
            throw oauthError(response)
        }
        keep(decode(TokenResponse.serializer(), response.body))
    }

    private fun keep(tokens: TokenResponse) {
        store.save(Credentials(accessToken = tokens.accessToken, refreshToken = tokens.refreshToken,
            accessExpires = now().plusSeconds(tokens.expiresIn.toLong()).toEpochMilli()))
        store.saveFailure?.let { throw ServerError(0, "credentials_not_kept", "The login worked, but $it.") }
    }

    private fun apiError(response: HttpResponse): ServerError =
        ServerError(response.status, "http_${response.status}", kept(ApiError.serializer(), response.body)?.error ?: "HTTP ${response.status}")

    private fun oauthError(response: HttpResponse): ServerError {
        val error = kept(OAuthError.serializer(), response.body) ?: return ServerError(response.status, "http_${response.status}", "HTTP ${response.status}")
        return ServerError(response.status, error.error, error.errorDescription ?: "HTTP ${response.status}")
    }

    companion object {
        /** Seconds a call of the diary may take. */
        const val CALL_TIMEOUT = 30L

        /** Seconds a call that sends photos may take. */
        const val UPLOAD_TIMEOUT = 120L

        /** Seconds a call of the language model may take (a photo, a recipe turn): far more than a call of the diary. */
        const val ASSISTANT_TIMEOUT = 300L

        /** How long a review may take: the model looks into many days. */
        const val REVIEW_TIMEOUT = 600L

        /** How often a turn of the language model is sent again after its connection was lost. */
        internal const val TURN_RETRIES = 5

        /** The code of the error of a change to an entry that was sent to the server meanwhile. */
        const val SENT_MEANWHILE = "sent_meanwhile"

        /** No body. */
        private val NONE: Unit? = null

        private fun flag(on: Boolean): String? = if (on) "true" else null

        private fun <T> decode(type: DeserializationStrategy<T>, data: ByteArray): T = NomdJson.decodeFromString(type, data.decodeToString())

        /** What was kept or may not be JSON, null when it can't be read. */
        private fun <T> kept(type: DeserializationStrategy<T>, data: ByteArray?): T? = try {
            data?.let { decode(type, it) }
        } catch (_: SerializationException) {
            null
        }

        private fun <B> encoded(type: KSerializer<B>, body: B?): ByteArray? = body?.let { NomdJson.encodeToString(type, it).encodeToByteArray() }

        /** Percent-encoded but for the unreserved characters. */
        internal fun escaped(part: String): String = buildString {
            for (byte in part.encodeToByteArray()) {
                val c = byte.toInt().toChar()
                if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in "-._~") append(c) else append("%%%02X".format(byte))
            }
        }

        private fun query(vararg parameters: Pair<String, String?>): String {
            val parts = parameters.filter { !it.second.isNullOrEmpty() }.map { it.first + "=" + escaped(it.second!!).replace("%2C", ",") }.sorted()
            return if (parts.isEmpty()) "" else "?" + parts.joinToString("&")
        }
    }
}

/** The pairing link of the server's QR code: `nomd://pair?server=<address>&offer=<secret>`; no [server] when it did not know an address a phone can reach. */
data class PairingLink(val server: String?, val offer: String) {
    companion object {
        /** The link of a text (a scanned QR code, a link the system opened), null when it is not one. */
        fun of(text: String): PairingLink? {
            val uri = try {
                URI(text.trim())
            } catch (_: URISyntaxException) {
                return null
            }
            if (!uri.scheme.equals(NomdProtocolInfo.PAIR_SCHEME, ignoreCase = true) || uri.host != "pair") return null
            val query = uri.rawQuery.orEmpty().split('&').associate { it.substringBefore('=') to decoded(it.substringAfter('=', "")) }
            val offer = query["offer"].orEmpty().ifEmpty { return null }
            // "-": the server did not know an address a phone can reach; the app asks for one
            val server = query["server"].orEmpty().ifEmpty { "-" }
            return PairingLink(if (server == "-") null else if ("://" in server) server else "http://$server", offer)
        }

        private fun decoded(text: String): String = try {
            // a plus is a plus here, not a space
            java.net.URLDecoder.decode(text.replace("+", "%2B"), "UTF-8")
        } catch (_: IllegalArgumentException) {
            text
        }
    }
}
