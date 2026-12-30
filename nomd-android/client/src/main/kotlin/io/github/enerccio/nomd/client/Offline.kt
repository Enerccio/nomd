package io.github.enerccio.nomd.client

import io.github.enerccio.nomd.protocol.Bytes
import io.github.enerccio.nomd.protocol.DayChange
import io.github.enerccio.nomd.protocol.DiaryDay
import io.github.enerccio.nomd.protocol.DiaryEntry
import io.github.enerccio.nomd.protocol.EntryChange
import io.github.enerccio.nomd.protocol.EntryInput
import io.github.enerccio.nomd.protocol.EntryStockInput
import io.github.enerccio.nomd.protocol.Exercise
import io.github.enerccio.nomd.protocol.ExerciseInput
import io.github.enerccio.nomd.protocol.FoodSummary
import io.github.enerccio.nomd.protocol.NomdJson
import io.github.enerccio.nomd.protocol.NutrientValue
import io.github.enerccio.nomd.protocol.StackTake
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/**
 * A change of the diary made while the server could not be reached: kept on the device and sent, in the order made, when it can be. An
 * entry it adds has the change's id (`pending-…`) until the server gives it its own.
 */
@Serializable
data class PendingChange(
    val id: String = "pending-" + UUID.randomUUID(),
    val kind: Kind,
    val method: String,
    /** The path of the API, after `/api/v1`. */
    val path: String,
    val body: Bytes? = null,
    /** The day it changes. */
    val day: String,
    /** When it was made (milliseconds of the epoch). */
    val made: Long,
    /** The food an entry adds, to show it before the server knows the entry. */
    val food: FoodSummary? = null,
    /** The entry it changes, eats or removes; the stack it ticks. */
    val target: String? = null,
) {
    @Serializable
    enum class Kind { ADD_ENTRY, CHANGE_ENTRY, EAT_ENTRY, REMOVE_ENTRY, CHANGE_DAY, TAKE_STACK, ADD_EXERCISE, ADD_BIOMETRIC, FROM_STOCK }

    companion object {
        /** Whether an id is one of an entry the server does not know yet. */
        fun isPending(id: String): Boolean = id.startsWith("pending-")
    }
}

/**
 * A change made offline that the server refused when it was sent (the day was finished meanwhile, the entry removed on another device):
 * it is dropped, and the user is told once.
 */
data class RefusedChange(val change: PendingChange, val message: String)

/** What the app shows of the connection: whether the server could not be reached at the last call, and the changes waiting. */
data class OfflineStatus(val offline: Boolean = false, val pending: List<PendingChange> = emptyList())

/** Thrown instead of the answer of a change that was kept to be sent later: the change is done, as far as the user is concerned. */
class OfflineQueued(val change: String) : Exception("kept to be sent later")

/**
 * The device's copy for working offline, in a folder of its own per server and login: the answers of the reads (the days, the user's
 * foods, the catalog...) and the changes waiting to be sent. Cleared when the user logs out.
 */
internal class OfflineStore(private val folder: File) {
    private val cache = File(folder, "cache")
    private val outbox = File(folder, "outbox.json")
    private var writes = 0

    var pending: List<PendingChange> = emptyList()
        private set

    init {
        cache.mkdirs()
        pending = read(outbox)?.let { data ->
            try {
                NomdJson.decodeFromString(ListSerializer(PendingChange.serializer()), data.decodeToString())
            } catch (_: SerializationException) {
                null
            }
        } ?: emptyList()
    }

    // ---- the answers of reads

    fun keep(data: ByteArray, path: String) {
        write(file(path), data)
        writes++
        if (writes % 50 == 0) trim()
    }

    fun answer(path: String): ByteArray? = read(file(path))

    /** The day read last (any), as the frame of a day never read: its meals, water goal and budget. */
    fun keepLastDay(data: ByteArray) = write(File(cache, "last-day.json"), data)

    fun lastDay(): ByteArray? = read(File(cache, "last-day.json"))

    private fun file(path: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(path.encodeToByteArray()).joinToString("") { "%02x".format(it) }
        return File(cache, "$hash.json")
    }

    private fun trim() {
        val files = cache.listFiles() ?: return
        if (files.size <= CACHE_LIMIT) return
        files.map { it to it.lastModified() }.sortedBy { it.second }.take(files.size - CACHE_LIMIT).forEach { it.first.delete() }
    }

    // ---- the changes waiting

    fun setPending(list: List<PendingChange>) {
        pending = list
        write(outbox, NomdJson.encodeToString(ListSerializer(PendingChange.serializer()), list).encodeToByteArray())
    }

    fun clear() {
        pending = emptyList()
        folder.deleteRecursively()
        cache.mkdirs()
    }

    private fun read(file: File): ByteArray? = try {
        if (file.isFile) file.readBytes() else null
    } catch (_: IOException) {
        null
    }

    /** Whole or not at all: a file being written when the app dies must not lose what it had. */
    private fun write(file: File, data: ByteArray) {
        try {
            val temp = File(file.parentFile, file.name + ".tmp")
            temp.writeBytes(data)
            temp.renameTo(file)
        } catch (_: IOException) {
            // no room: the app goes on with the server
        }
    }

    internal companion object {
        /** How many answers are kept; the oldest go first. */
        const val CACHE_LIMIT = 400
    }
}

/**
 * The changes waiting, put onto a day read before, so the diary shows what the user did offline: entries added, changed, eaten or removed
 * with their calories and macronutrients (the day's other nutrients follow once the server has them), the water, the note, the meals
 * skipped, finishing the day, the supplements ticked, exercise with its energy.
 */
object OfflineOverlay {
    private val OF_ENTRIES = setOf(PendingChange.Kind.CHANGE_ENTRY, PendingChange.Kind.EAT_ENTRY, PendingChange.Kind.REMOVE_ENTRY,
        PendingChange.Kind.FROM_STOCK)
    private val CLOCK = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

    // a change of an entry finds it by its id, on whichever day it is
    fun apply(day: DiaryDay, changes: List<PendingChange>, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): DiaryDay =
        changes.filter { it.day == day.day || it.kind in OF_ENTRIES }.fold(day) { shown, change -> apply(shown, change, now, zone) }

    private fun apply(day: DiaryDay, change: PendingChange, now: Instant, zone: ZoneId): DiaryDay {
        val target = change.target?.let { id -> day.entries.firstOrNull { it.id == id } }
        when (change.kind) {
            PendingChange.Kind.ADD_ENTRY -> {
                val food = change.food ?: return day
                val input = decode(EntryInput.serializer(), change.body) ?: return day
                val entry = entry(change.id, day.day, food, input.amount, input.portion, input.mealGroup, input.time, input.planned)
                return day.copy(entries = day.entries + entry).counting(entry, 1)
            }
            PendingChange.Kind.CHANGE_ENTRY -> {
                val old = target ?: return day
                val edit = decode(EntryChange.serializer(), change.body) ?: return day
                val changed = changed(old, edit)
                return day.counting(old, -1).counting(changed, 1).with(changed)
            }
            PendingChange.Kind.EAT_ENTRY -> {
                val old = target ?: return day
                return day.with(old.copy(planned = null, time = if (day.day == day.today) clock(now, zone) else old.time))
            }
            PendingChange.Kind.REMOVE_ENTRY -> {
                val old = target ?: return day
                return day.counting(old, -1).copy(entries = day.entries.filterNot { it.id == old.id })
            }
            PendingChange.Kind.CHANGE_DAY -> return apply(day, decode(DayChange.serializer(), change.body) ?: return day)
            PendingChange.Kind.TAKE_STACK -> {
                val take = decode(StackTake.serializer(), change.body) ?: return day
                return day.copy(stacks = day.stacks.map { if (it.stack == change.target) it.copy(taken = take.taken) else it })
            }
            PendingChange.Kind.ADD_EXERCISE -> {
                val input = decode(ExerciseInput.serializer(), change.body) ?: return day
                val energy = input.energy ?: return day
                val budget = day.budget.copy(burned = day.budget.burned + energy)
                return day.copy(
                    exercises = day.exercises + Exercise(change.id, day.day, input.activity, input.activity, input.minutes, energy, input.time),
                    budget = if (!budget.exerciseAdds) budget else budget.copy(budget = budget.budget?.plus(energy), left = budget.left?.plus(energy)),
                )
            }
            PendingChange.Kind.FROM_STOCK -> {
                val old = target ?: return day
                val input = decode(EntryStockInput.serializer(), change.body) ?: return day
                return day.with(old.copy(notFromStock = true.takeIf { !input.fromStock }, stock = old.stock.takeIf { input.fromStock }))
            }
            PendingChange.Kind.ADD_BIOMETRIC -> return day
        }
    }

    private fun apply(before: DiaryDay, edit: DayChange): DiaryDay {
        val day = edit.holiday?.let(before::markHoliday) ?: before
        var water = day.water
        edit.water?.let { water = water.copy(amount = maxOf(0.0, it)) }
        edit.waterAdd?.let { water = water.copy(amount = maxOf(0.0, water.amount + it)) }
        val skip = edit.skipMeal
        return day.copy(
            completed = edit.completed ?: day.completed,
            saving = day.saving?.let { saving ->
                edit.saveEnergy?.let { saving.copy(moved = it.coerceIn(0.0, saving.available ?: 0.0)) } ?: saving
            },
            note = edit.note.orKeep(day.note),
            opinion = edit.opinion.orKeep(day.opinion),
            country = edit.country.orKeep(day.country),
            water = water,
            skippedMeals = if (skip == null) day.skippedMeals else
                day.skippedMeals.orEmpty().filterNot { it.mealGroup == skip.mealGroup } + listOf(skip).filter { it.state != "none" },
        )
    }

    /** A text of a change: none keeps what is there, an empty one clears it. */
    private fun String?.orKeep(kept: String?): String? = if (this == null) kept else ifEmpty { null }

    /** A food logged: its grams and, from its values per 100 g (per unit), its calories and macronutrients. */
    internal fun entry(id: String, day: String, food: FoodSummary, amount: Double, portion: String?, group: String?, time: String?, planned: Boolean?): DiaryEntry {
        val found = portion?.let { key -> food.portions.firstOrNull { it.key == key || it.name == key } }
        val grams = if (found != null) found.grams?.times(amount) else if (food.perUnit) null else amount
        val factor = if (food.perUnit) amount.takeIf { found == null || found.grams == null && found.servings == null } else grams?.div(100)
        return DiaryEntry(
            id = id, day = day, food = food, amount = amount, portion = portion, unitLabel = found?.let { "${number(amount)} × ${it.name}" },
            grams = grams, mealGroup = group, time = time, planned = true.takeIf { planned == true },
            energy = scaled(food.energy, factor), protein = scaled(food.protein, factor), carbs = scaled(food.carbs, factor), fat = scaled(food.fat, factor),
        )
    }

    private fun changed(old: DiaryEntry, edit: EntryChange): DiaryEntry {
        var entry = old
        if (edit.amount != null || edit.portion != null) {
            val amount = edit.amount ?: old.amount ?: 0.0
            val portion = edit.portion ?: old.portion
            val fresh = entry(old.id, old.day, old.food, amount, portion, old.mealGroup, old.time, old.planned)
            val before = old.amount ?: 0.0
            // the entry's own values (a database food's) scale with the amount; else from the food
            val source = if (before > 0 && portion == old.portion) {
                val ratio = amount / before
                old.copy(grams = scaled(old.grams, ratio), energy = scaled(old.energy, ratio), protein = scaled(old.protein, ratio),
                    carbs = scaled(old.carbs, ratio), fat = scaled(old.fat, ratio))
            } else {
                fresh
            }
            entry = old.copy(
                amount = amount, portion = portion, unitLabel = fresh.unitLabel ?: old.unitLabel.takeIf { portion == old.portion },
                grams = source.grams, energy = source.energy, protein = source.protein, carbs = source.carbs, fat = source.fat,
            )
        }
        return entry.copy(
            time = edit.time.orKeep(entry.time),
            mealGroup = edit.mealGroup ?: entry.mealGroup,
            planned = if (edit.planned == null) entry.planned else true.takeIf { edit.planned == true },
        )
    }

    private fun DiaryDay.with(entry: DiaryEntry): DiaryDay = copy(entries = entries.map { if (it.id == entry.id) entry else it })

    /** The day with an entry's calories and macronutrients added (or with -1 taken off) to its totals and budget. */
    private fun DiaryDay.counting(entry: DiaryEntry, sign: Int): DiaryDay {
        val totals = totals.toMutableList()
        for ((code, value) in listOf("energy" to entry.energy, "protein" to entry.protein, "carbs" to entry.carbs, "fat" to entry.fat)) {
            if (value == null) continue
            val index = totals.indexOfFirst { it.code == code }
            if (index >= 0) totals[index] = NutrientValue(code, maxOf(0.0, totals[index].value + sign * value))
            else if (sign > 0) totals += NutrientValue(code, value)
        }
        val energy = entry.energy ?: return copy(totals = totals)
        return copy(totals = totals, budget = budget.copy(eaten = maxOf(0.0, budget.eaten + sign * energy), left = budget.left?.minus(sign * energy)))
    }

    private fun scaled(value: Double?, factor: Double?): Double? = if (value == null || factor == null) null else value * factor

    private fun number(value: Double): String =
        if (value == Math.rint(value)) value.toLong().toString() else String.format(Locale.ROOT, "%.1f", value)

    internal fun clock(now: Instant, zone: ZoneId = ZoneId.systemDefault()): String = CLOCK.format(now.atZone(zone))

    private fun <T> decode(type: DeserializationStrategy<T>, data: Bytes?): T? = try {
        data?.let { NomdJson.decodeFromString(type, it.data.decodeToString()) }
    } catch (_: SerializationException) {
        null
    }
}

/** Marks the day as a holiday or not, and raises or lowers its budget by what the holiday adds. */
internal fun DiaryDay.markHoliday(on: Boolean): DiaryDay {
    val marked = holiday?.takeIf { it.on != on } ?: return this
    val change = (if (on) 1 else -1) * (marked.raise ?: 0.0)
    return copy(
        holiday = marked.copy(on = on),
        budget = budget.copy(limit = budget.limit?.plus(change), budget = budget.budget?.plus(change), left = budget.left?.plus(change)),
    )
}
