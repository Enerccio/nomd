package io.github.enerccio.nomd.app.core

import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.protocol.DiaryEntry
import io.github.enerccio.nomd.protocol.Food
import io.github.enerccio.nomd.protocol.FoodSummary
import io.github.enerccio.nomd.protocol.NutrientValue
import io.github.enerccio.nomd.protocol.Portion

/** The portion of a key, null for grams (or units). */
fun FoodSummary.portion(key: String?): Portion? = key?.let { portions.firstOrNull { it.key == key } }

/** What the amount is counted in without a portion: grams, or the unit of a supplement. */
val FoodSummary.baseUnit: String get() = if (perUnit) unitName ?: Texts.get(R.string.unit) else "g"

/** The factor of the food's values (per 100 g, or per unit) for an amount of a portion (null: grams or units). */
fun FoodSummary.factor(amount: Double, portion: String?): Double? {
    val found = portion(portion) ?: return if (perUnit) amount else amount / 100
    // a supplement's portion is so many units, one when it has no count
    if (perUnit) return amount * (found.units ?: 1.0)
    return found.grams?.let { amount * it / 100 }
}

/** Grams of an amount, null when unknown (a supplement whose unit's weight is not set). */
fun FoodSummary.grams(amount: Double, portion: String?): Double? {
    val found = portion(portion)
    if (perUnit) {
        if (found != null && found.units == null) return found.grams?.let { it * amount }
        return unitGrams?.let { it * amount * (found?.units ?: 1.0) }
    }
    return if (found != null) found.grams?.let { it * amount } else amount
}

/** "Brand · 52 kcal / 100 g". */
val FoodSummary.subtitle: String
    get() = listOfNotNull(
        brand?.takeIf { it.isNotEmpty() },
        energy?.let { Format.kcal(it) + " / " + if (perUnit) unitName ?: Texts.get(R.string.unit) else "100 g" },
        source?.takeIf { !own },
    ).joinToString(" · ")

/** The amount to start an entry with: the last one logged, else the default portion, else 100 g (or 1 unit). */
val FoodSummary.startAmount: Pair<Double, String?>
    get() {
        val last = lastAmount
        if (last != null && last > 0) return last to lastPortion
        if (portion(defaultPortion) != null) return 1.0 to defaultPortion
        return (if (perUnit) 1.0 else 100.0) to null
    }

/** The summary of the whole food (for the screens that take one). */
val Food.summary: FoodSummary
    get() = FoodSummary(
        id = id, name = name, brand = brand, kind = kind, own = own, perUnit = perUnit, unitName = unitName, unitGrams = unitGrams, source = source,
        energy = energy, protein = protein, carbs = carbs, fat = fat, portions = portions, defaultPortion = defaultPortion,
        lastAmount = lastAmount, lastPortion = lastPortion, hasPhoto = hasPhoto, photoSource = photoSource, storage = storage,
    )

/** "2 × 1 piece (100 g)", "150 g", "1 tablet". */
val DiaryEntry.amountText: String
    get() {
        val number = Format.number(amount)
        if (unitLabel != null && portion != null) return number + " × " + unitLabel + (grams?.let { " (" + Format.grams(it) + ")" } ?: "")
        return number + " " + food.baseUnit
    }

/** The weight of foods eaten together (a meal, a group of foods): the sum of their grams, null when none has grams. */
fun mealGrams(entries: List<DiaryEntry>): Double? = entries.sumOf { it.grams ?: 0.0 }.takeIf { it > 0 }

fun List<NutrientValue>.value(code: String): Double? = firstOrNull { it.code == code }?.value
