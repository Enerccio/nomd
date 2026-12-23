package io.github.enerccio.nomd.client

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * What the Health Connect sync decides without Health Connect (so it is tested on the JVM): the window, the nights of sleep, the time
 * stamps and which nutrients go there in which unit.
 */
object HealthSyncLogic {
    /** How far back each sync looks again: late data (a watch synced days later) and deletions in Health Connect. */
    const val LOOK_BACK_DAYS = 7L

    /** The most days whose nutrition one sync writes (a day is a request to the server). */
    const val NUTRITION_DAYS = 14

    /** The days of a sync, from the start of [from] to the end of [last]. */
    data class Window(val from: LocalDate, val last: LocalDate) {
        val days: List<LocalDate> get() = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(last) }.toList()

        fun start(zone: ZoneId): Instant = from.atStartOfDay(zone).toInstant()

        /** The start of the day after the last. */
        fun end(zone: ZoneId): Instant = last.plusDays(1).atStartOfDay(zone).toInstant()
    }

    /**
     * The window of a sync, up to today. The first sync (no last one) starts at [since]; later ones a week before the last, but never before
     * [since].
     */
    fun window(since: LocalDate, lastSync: Instant?, now: Instant, zone: ZoneId): Window {
        val today = now.atZone(zone).toLocalDate()
        val back = lastSync?.atZone(zone)?.toLocalDate()?.minusDays(LOOK_BACK_DAYS)
        val from = if (back != null && back.isAfter(since)) back else since
        return Window(minOf(from, today), today)
    }

    /** A moment with the zone's offset (`2026-12-04T07:30:00+01:00`), as the server reads it. */
    fun instantText(moment: Instant, zone: ZoneId): String =
        DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(ZonedDateTime.ofInstant(moment.truncatedTo(ChronoUnit.SECONDS), zone)).let {
            // seconds of zero are written too, Z as an offset
            it.replace("Z", "+00:00").replace(Regex("T(\\d{2}:\\d{2})(?=[+-])"), "T$1:00")
        }

    /** A day as the API has it (`2026-12-04`). */
    fun dayText(moment: Instant, zone: ZoneId): String = moment.atZone(zone).toLocalDate().toString()

    /** A time of day, `07:30`. */
    fun timeText(moment: Instant, zone: ZoneId): String = OfflineOverlay.clock(moment, zone)

    /** Energy burned over a time, kcal. */
    data class EnergySpan(val start: Instant, val end: Instant, val kcal: Double)

    /** The energy of the spans that falls between two times; a span partly outside counts by its share. */
    fun energyWithin(spans: List<EnergySpan>, start: Instant, end: Instant): Double = spans.sumOf { span ->
        val whole = Duration.between(span.start, span.end).toMillis()
        val inside = Duration.between(maxOf(span.start, start), minOf(span.end, end)).toMillis()
        if (whole <= 0) (if (span.start in start..end) span.kcal else 0.0) else span.kcal * (inside.coerceAtLeast(0).toDouble() / whole)
    }

    /** A stretch asleep that a source (a watch, the phone, Garmin Connect) wrote. */
    data class SleepSpan(val start: Instant, val end: Instant, val source: String)

    /**
     * Hours asleep per day (the day the sleep ends: the night before belongs to the morning). Each source's stretches are merged where they
     * overlap; when several sources tracked the same day, the one that saw the most sleep counts, so a watch and a phone are not added up.
     */
    fun sleepHours(spans: List<SleepSpan>, zone: ZoneId): Map<LocalDate, Double> =
        spans.filter { it.end.isAfter(it.start) }
            .groupBy { it.source to it.end.atZone(zone).toLocalDate() }
            .map { (key, list) -> key.second to hours(list) }
            .groupBy({ it.first }, { it.second })
            .mapValues { it.value.max() }

    private fun hours(spans: List<SleepSpan>): Double {
        var total = Duration.ZERO
        var until = Instant.MIN
        for (span in spans.sortedBy { it.start }) {
            val from = maxOf(span.start, until)
            if (span.end.isAfter(from)) {
                total += Duration.between(from, span.end)
                until = span.end
            }
        }
        return total.toMillis() / 3_600_000.0
    }

    /** A nutrient of nomd as Health Connect has it: the field of its nutrition record, the unit there and the factor from nomd's unit. */
    data class NutrientTarget(val field: String, val unit: Unit, val factor: Double = 1.0) {
        enum class Unit { KCAL, GRAM, MILLIGRAM, MICROGRAM }
    }

    /** nomd's nutrients that a nutrition record of Health Connect has, by nomd's code. */
    val nutrients: Map<String, NutrientTarget> = buildMap {
        fun add(code: String, field: String, unit: NutrientTarget.Unit, factor: Double = 1.0) = put(code, NutrientTarget(field, unit, factor))
        val g = NutrientTarget.Unit.GRAM
        val mg = NutrientTarget.Unit.MILLIGRAM
        val ug = NutrientTarget.Unit.MICROGRAM
        add("energy", "energy", NutrientTarget.Unit.KCAL)
        add("protein", "protein", g)
        add("carbs", "totalCarbohydrate", g)
        add("fat", "totalFat", g)
        add("fiber", "dietaryFiber", g)
        add("sugars", "sugar", g)
        add("saturated", "saturatedFat", g)
        add("monounsaturated", "monounsaturatedFat", g)
        add("polyunsaturated", "polyunsaturatedFat", g)
        add("trans", "transFat", g)
        add("cholesterol", "cholesterol", mg)
        add("sodium", "sodium", mg)
        add("potassium", "potassium", mg)
        add("calcium", "calcium", mg)
        add("iron", "iron", mg)
        add("magnesium", "magnesium", mg)
        add("phosphorus", "phosphorus", mg)
        add("zinc", "zinc", mg)
        add("copper", "copper", mg)
        add("manganese", "manganese", mg)
        add("selenium", "selenium", ug)
        add("iodine", "iodine", ug)
        add("chromium", "chromium", ug)
        add("molybdenum", "molybdenum", ug)
        add("vitamin_a", "vitaminA", ug)
        add("vitamin_b1", "thiamin", mg)
        add("vitamin_b2", "riboflavin", mg)
        add("vitamin_b3", "niacin", mg)
        add("vitamin_b5", "pantothenicAcid", mg)
        add("vitamin_b6", "vitaminB6", mg)
        add("vitamin_b12", "vitaminB12", ug)
        add("folate", "folate", ug)
        add("biotin", "biotin", ug)
        add("vitamin_c", "vitaminC", mg)
        // nomd counts vitamin D in IU, Health Connect in mass: 40 IU = 1 µg
        add("vitamin_d", "vitaminD", ug, 1.0 / 40)
        add("vitamin_e", "vitaminE", mg)
        add("vitamin_k", "vitaminK", ug)
        add("caffeine", "caffeine", mg)
    }

    /** The id of a day's nutrition record: writing one with the same id replaces it. */
    fun recordId(day: String): String = "nomd.$day.nutrition"
}
