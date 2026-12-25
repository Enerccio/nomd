package io.github.enerccio.nomd.client

import io.github.enerccio.nomd.protocol.Inventory
import io.github.enerccio.nomd.protocol.StockItem
import io.github.enerccio.nomd.protocol.StockUnit
import java.time.DateTimeException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId

/**
 * A reminder of the inventory: food whose date comes, or chilled food that still waits to be put away.
 *
 * @param id the same reminder has the same id, so planning again replaces it
 */
data class StockReminder(val id: String, val kind: Kind, val at: Instant, val names: List<String>) {
    enum class Kind { EXPIRING, COLD }
}

/** Which reminders the inventory asks for; the app hands them to the system. */
object StockReminders {
    /** Chilled food may wait this long to be put away. */
    private val COLD_AFTER = Duration.ofHours(2)

    /** The nearest are enough, they are planned again with every look. */
    private const val MOST = 30

    /** When a day's reminder comes. */
    private val TIME = LocalTime.of(9, 0)

    fun plan(inventory: Inventory, now: Instant, zone: ZoneId = ZoneId.systemDefault()): List<StockReminder> {
        val cold = inventory.items.filter { it.waiting && it.coldPlace != null }
        val since = cold.mapNotNull { moment(it.addedAt) }.minOrNull()?.plus(COLD_AFTER)
        val warn = (inventory.settings.warnDays ?: 3).toLong()
        val days = sortedMapOf<LocalDate, MutableList<StockItem>>()
        for (item in inventory.items) {
            if (item.left <= 0 || item.unit == StockUnit.STAPLE) continue
            val until = day(item.until) ?: continue
            // once when the warning begins, once on the last day
            for (day in setOf(until.minusDays(warn), until)) {
                if (day.atTime(TIME).atZone(zone).toInstant().isAfter(now)) days.getOrPut(day) { mutableListOf() } += item
            }
        }
        return listOfNotNull(since?.takeIf { it.isAfter(now) }?.let { StockReminder("stock-cold", StockReminder.Kind.COLD, it, names(cold)) }) +
            days.entries.take(MOST).map { (day, items) ->
                StockReminder("stock-$day", StockReminder.Kind.EXPIRING, day.atTime(TIME).atZone(zone).toInstant(), names(items))
            }
    }

    private fun names(items: List<StockItem>): List<String> = items.mapNotNull { it.food?.name ?: it.name }.distinct()

    private fun day(text: String?): LocalDate? = try {
        text?.let { LocalDate.parse(it) }
    } catch (_: DateTimeException) {
        null
    }

    private fun moment(text: String?): Instant? = try {
        text?.let { OffsetDateTime.parse(it).toInstant() }
    } catch (_: DateTimeException) {
        null
    }
}
