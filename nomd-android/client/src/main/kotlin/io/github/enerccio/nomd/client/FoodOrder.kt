package io.github.enerccio.nomd.client

import io.github.enerccio.nomd.protocol.FoodSummary
import java.text.CollationKey
import java.text.Collator
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * How a list of foods is sorted: by which value and which way, as the web's food tables sort. It is kept as text (`energy:desc`), the
 * same form the web keeps its sort in.
 */
data class FoodOrder(val key: Key, val descending: Boolean = false) {
    enum class Key(val code: String) {
        /** The order the server gave (the best match of a search). */
        MATCH("match"), NAME("name"), BRAND("brand"), CATEGORY("category"), ENERGY("energy"), CREATED("created"), MODIFIED("modified")
    }

    /** The order as it is kept. */
    val stored: String get() = key.code + if (descending) ":desc" else ":asc"

    /**
     * The foods in this order; a food without the value comes last either way, equal ones by name. Each food's value is read once (a date
     * parsed, a text made a sort key), not again in every comparison, so a list of hundreds sorts at once.
     */
    fun sorted(foods: List<FoodSummary>): List<FoodSummary> {
        if (key == Key.MATCH) return if (descending) foods.reversed() else foods
        val collator = Collator.getInstance().apply { strength = Collator.SECONDARY }
        class Row(val food: FoodSummary, val value: Comparable<Any>?, val name: TextKey)

        val rows = foods.map { food ->
            val name = TextKey.of(food.name, collator)
            @Suppress("UNCHECKED_CAST")
            val value = when (key) {
                Key.MATCH -> null
                Key.NAME -> name
                Key.BRAND -> food.brand?.takeIf { it.isNotBlank() }?.let { TextKey.of(it, collator) }
                Key.CATEGORY -> food.category?.takeIf { it.isNotBlank() }?.let { TextKey.of(it, collator) }
                Key.ENERGY -> food.energy
                Key.CREATED -> date(food.created)
                Key.MODIFIED -> date(food.modified)
            } as Comparable<Any>?
            Row(food, value, name)
        }
        return rows.sortedWith { a, b ->
            val byValue = when {
                a.value != null && b.value != null -> a.value.compareTo(b.value).let { if (descending) -it else it }
                a.value == null && b.value == null -> 0
                else -> if (a.value == null) 1 else -1
            }
            if (byValue != 0) byValue else a.name.compareTo(b.name)
        }.map { it.food }
    }

    companion object {
        /** A kept order; [fallback] when there is none or it can't be read. */
        fun of(stored: String?, fallback: FoodOrder): FoodOrder {
            val key = Key.entries.firstOrNull { it.code == stored?.substringBefore(':') } ?: return fallback
            return FoodOrder(key, stored!!.endsWith(":desc"))
        }

        private fun date(text: String?): Instant? = try {
            text?.let { DateTimeFormatter.ISO_OFFSET_DATE_TIME.parse(it, Instant::from) }
        } catch (_: DateTimeParseException) {
            null
        }
    }
}

/** A text to sort by as people read it: without case, by the rules of the language, its numbers by their value ("9" before "10"). */
private class TextKey(private val parts: List<Any>) : Comparable<TextKey> {
    override fun compareTo(other: TextKey): Int {
        for (i in 0 until minOf(parts.size, other.parts.size)) {
            val a = parts[i]
            val b = other.parts[i]
            val order = when {
                a is CollationKey && b is CollationKey -> a.compareTo(b)
                a is java.math.BigInteger && b is java.math.BigInteger -> a.compareTo(b)
                else -> if (a is java.math.BigInteger) -1 else 1
            }
            if (order != 0) return order
        }
        return parts.size - other.parts.size
    }

    companion object {
        private val PARTS = Regex("[0-9]+|[^0-9]+")

        fun of(text: String, collator: Collator): TextKey = TextKey(PARTS.findAll(text.trim()).map { part ->
            if (part.value[0] in '0'..'9') part.value.toBigInteger() else collator.getCollationKey(part.value)
        }.toList())
    }
}
