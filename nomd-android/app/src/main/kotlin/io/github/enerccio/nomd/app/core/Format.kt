package io.github.enerccio.nomd.app.core

import io.github.enerccio.nomd.client.Formula
import java.text.DecimalFormat
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

object Format {
    /** A value as a person reads it: no decimals from 100, one below, two below 1 (and none when it is whole). */
    fun number(value: Double?, decimals: Int? = null): String {
        if (value == null || !value.isFinite()) return "–"
        val digits = decimals ?: if (abs(value) >= 100) 0 else if (abs(value) >= 1) 1 else 2
        return format(value, digits, true)
    }

    fun kcal(value: Double?): String = number(value, 0) + " kcal"

    fun grams(value: Double?): String = number(value) + " g"

    /** A number typed by the user, with a comma or a point, or a calculation of numbers (`144/30`, `3*60`). */
    fun parse(text: String): Double? = Formula.evaluate(text)

    /** The text of a number for a field: empty for none. */
    fun field(value: Double?): String = if (value == null) "" else format(value, 3, false)

    private fun format(value: Double, digits: Int, grouping: Boolean): String {
        val format = NumberFormat.getNumberInstance(Locale.getDefault()) as? DecimalFormat ?: return value.toString()
        format.maximumFractionDigits = digits
        format.minimumFractionDigits = 0
        format.isGroupingUsed = grouping
        // "-0" is 0
        return format.format(value).let { if (it.none { c -> c in '1'..'9' }) format.format(0) else it }
    }
}

/** Days are ISO strings (`2026-12-04`), as the API has them. */
object Days {
    /** The weekdays as the API names them, Monday first. */
    val weekdays = DayOfWeek.entries.map { it.name.lowercase(Locale.ROOT) }

    fun date(day: String?): LocalDate? = try {
        day?.let { LocalDate.parse(it.take(10)) }
    } catch (_: DateTimeParseException) {
        null
    }

    /** Today on this device. */
    fun today(): String = LocalDate.now().toString()

    fun adding(days: Int, day: String): String = date(day)?.plusDays(days.toLong())?.toString() ?: day

    /** The next moment after [after] when the clock shows the time of day ("04:00"), null for a time that is not one. */
    fun nextStart(time: String, after: ZonedDateTime): Instant? {
        val start = time(time) ?: return null
        val same = after.with(start)
        return (if (same.isAfter(after)) same else after.plusDays(1).with(start)).toInstant()
    }

    fun time(text: String?): LocalTime? = try {
        text?.let { LocalTime.parse(it.take(5)) }
    } catch (_: DateTimeParseException) {
        null
    }

    fun timeText(time: LocalTime): String = "%02d:%02d".format(Locale.ROOT, time.hour, time.minute)

    /** The time now, `08:15`. */
    fun timeNow(): String = timeText(LocalTime.now())

    /** The date as the device writes dates. */
    fun medium(day: String?): String = date(day)?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) ?: day ?: "–"

    fun moment(at: Instant): String =
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).format(at.atZone(ZoneId.systemDefault()))

    /** The date with its weekday. */
    fun long(day: String): String = date(day)?.let { it.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()) + " " + medium(day) } ?: day

    /** Whether the day is after today on this device: what is logged on it is planned. */
    fun isAhead(day: String): Boolean = day > today()

    /** The short name of a weekday of the API in the device's language ("Mon", "po"). */
    fun weekdayShort(name: String): String =
        weekdays.indexOf(name).takeIf { it >= 0 }?.let { DayOfWeek.of(it + 1).getDisplayName(TextStyle.SHORT_STANDALONE, Locale.getDefault()) } ?: name
}
