package io.github.enerccio.nomd.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.Drafts
import io.github.enerccio.nomd.app.core.PhotoSource
import io.github.enerccio.nomd.app.core.grams
import io.github.enerccio.nomd.protocol.Bytes
import io.github.enerccio.nomd.protocol.Food
import io.github.enerccio.nomd.protocol.FoodInput
import io.github.enerccio.nomd.protocol.FoodKind
import io.github.enerccio.nomd.protocol.NutrientValue
import io.github.enerccio.nomd.protocol.Portion
import java.util.Locale
import java.util.UUID
import kotlinx.serialization.Serializable

/** The fields kept while they are not saved. */
@Serializable
internal data class FoodDraft(
    val name: String, val brand: String, val category: String, val notes: String, val barcodes: String, val unitName: String, val unitGrams: Double?,
    val portions: List<Portion>, val defaultPortion: String?, val values: Map<String, Double>, val kept: List<String>,
)

private fun draftOf(food: Food?, kind: FoodKind, name: String, barcode: String) = FoodDraft(
    food?.name ?: name, food?.brand.orEmpty(), food?.category.orEmpty(), food?.notes.orEmpty(), food?.barcodes?.joinToString(", ") ?: barcode,
    food?.unitName ?: if (kind == FoodKind.SUPPLEMENT) "tablet" else "", food?.unitGrams,
    // the units of a supplement were once kept as servings
    food?.portions.orEmpty().map { if (kind == FoodKind.SUPPLEMENT && it.units == null && it.servings != null) it.copy(units = it.servings, servings = null, grams = null) else it },
    food?.defaultPortion, food?.nutrients.orEmpty().associate { it.code to it.value }, food?.photos.orEmpty(),
)

/**
 * The values of a food as a label prints them. They hold nomd's total carbohydrates; a European label's are without fiber: its field shows
 * them so, and the fiber keeps it as typed (the total follows).
 */
internal object Label {
    /** The available carbohydrates (without fiber) of the values, which hold the total. */
    fun availableCarbs(values: Map<String, Double>): Double? {
        val carbs = values["carbs"] ?: return null
        return values["fiber"]?.let { maxOf(0.0, carbs - it) } ?: carbs
    }

    fun shown(values: Map<String, Double>, code: String, european: Boolean): Double? = if (european && code == "carbs") availableCarbs(values) else values[code]

    fun typed(values: Map<String, Double>, code: String, value: Double?, european: Boolean): Map<String, Double> {
        fun Map<String, Double>.with(key: String, now: Double?) = if (now == null) this - key else this + (key to now)
        return when {
            european && code == "carbs" -> values.with("carbs", value?.let { it + (values["fiber"] ?: 0.0) })
            european && code == "fiber" -> values.with("fiber", value).with("carbs", availableCarbs(values)?.let { it + (value ?: 0.0) })
            else -> values.with(code, value)
        }
    }
}

/** The portions to save: a row added and left empty (no name, no amount) is dropped; one with a number keeps it. */
internal val List<Portion>.filled: List<Portion> get() = filter { it.name.isNotBlank() || it.grams != null || it.servings != null || it.units != null }

/** The default portion to save: none when it is not among the portions saved. */
internal fun List<Portion>.defaultKey(key: String?): String = if (key != null && (key == "@grams" || any { it.key == key })) key else ""

/** A food or a supplement of the user's: names, portions, the values (per 100 g, per unit for a supplement) and the photos. A new one may start with a name and a barcode (what was searched or scanned). */
@Composable
fun FoodEditorScreen(food: Food?, kind: FoodKind, name: String = "", barcode: String = "", close: () -> Unit, saved: (Food) -> Unit = { close() }) {
    val model = LocalModel.current
    val supplement = kind == FoodKind.SUPPLEMENT
    val key = "food." + (food?.id ?: ("new-" + kind.value))
    var draft by remember { mutableStateOf(draftOf(food, kind, name, barcode)) }
    var photos by remember { mutableStateOf(emptyList<Bytes>()) }
    var all by rememberSaveable { mutableStateOf(false) }
    // values typed from a European label, whose carbohydrates are without fiber (nomd keeps the total)
    var europeanLabel by remember { mutableStateOf(model.settings["europeanLabel"]?.toBoolean() ?: (Locale.getDefault().country != "US")) }
    val european = europeanLabel && !supplement
    val title = if (food != null) stringResource(R.string.change) else if (supplement) stringResource(R.string.new_supplement) else stringResource(R.string.new_food)

    suspend fun save() {
        // a European label's carbohydrates go as typed: the server adds the fiber, or marks them when it is unknown
        val values = draft.values.toMutableMap()
        if (european) Label.availableCarbs(values)?.let { values["carbs"] = it }
        val portions = draft.portions.filled
        val input = FoodInput(
            name = draft.name.trim(), kind = kind.value, brand = draft.brand, category = draft.category, notes = draft.notes,
            barcodes = draft.barcodes.split(',', ' ').filter { it.isNotEmpty() }, unitName = draft.unitName.takeIf { supplement },
            unitGrams = (draft.unitGrams ?: 0.0).takeIf { supplement }, portions = portions, defaultPortion = portions.defaultKey(draft.defaultPortion),
            nutrients = values.toSortedMap().map { NutrientValue(it.key, it.value) }, carbsWithoutFiber = true.takeIf { european },
        )
        var result: Food? = null
        val done = model.attempt {
            var now = if (food != null) model.api.changeFood(food.id, input) else model.api.createFood(input)
            val removed = food?.photos.orEmpty().filter { it !in draft.kept }
            for (photo in removed) now = model.api.removeFoodPhoto(now.id, photo)
            for (photo in photos) now = model.api.addFoodPhoto(now.id, photo)
            if (removed.isNotEmpty() || photos.isNotEmpty()) listOf(PhotoSource.Food(now.id), PhotoSource.FoodSmall(now.id)).forEach(model::forgetPhoto)
            result = now
        }
        if (!done) return
        Drafts.remove(key)
        model.foodsChanged()
        result?.let(saved)
    }
    Screen(title, { BarButton(stringResource(R.string.save), draft.name.isNotBlank()) { save() } }, onClose = {
        Drafts.remove(key)
        close()
    }) {
        Form {
            KeepsDraft(key, draft.name.ifEmpty { title }, draft) { draft = it }
            Section {
                TextRow(stringResource(R.string.name), draft.name, capitalize = true) { draft = draft.copy(name = it) }
                TextRow(stringResource(R.string.brand), draft.brand, capitalize = true) { draft = draft.copy(brand = it) }
                TextRow(stringResource(R.string.category), draft.category, capitalize = true) { draft = draft.copy(category = it) }
                if (supplement) {
                    TextRow(stringResource(R.string.unit_tablet_capsule_drop), draft.unitName) { draft = draft.copy(unitName = it) }
                    NumberRow(stringResource(R.string.weight_of_one_unit), draft.unitGrams, "g") { draft = draft.copy(unitGrams = it) }
                }
                TextRow(stringResource(R.string.barcodes), draft.barcodes) { draft = draft.copy(barcodes = it) }
            }
            Section(footer = stringResource(R.string.the_package_its_label_the_ingredients_the)) {
                PhotoStrip(photos, if (food == null) emptyList() else draft.kept.map { PhotoSource.FoodPhoto(food.id, it) }, { source ->
                    draft = draft.copy(kept = draft.kept.filterNot { it == (source as PhotoSource.FoodPhoto).photo })
                }) { index -> photos = photos.filterIndexed { i, _ -> i != index } }
                PhotoRow(stringResource(R.string.add_photos)) { photos = photos + it }
            }
            val unit = draft.unitName.ifEmpty { stringResource(R.string.unit) }
            PortionsSection(draft.portions, draft.defaultPortion, if (supplement) unit else null) { portions, default -> draft = draft.copy(portions = portions, defaultPortion = default) }
            val footer = if (european) stringResource(R.string.write_the_values_of_the_label_an_empty_field)
                else stringResource(R.string.write_the_values_of_the_label_an_empty_field_2)
            Section(if (supplement) stringResource(R.string.values_per, unit) else stringResource(R.string.values_per_100_g), footer) {
                if (!supplement) PickerRow(stringResource(R.string.label), listOf(true to stringResource(R.string.europe), false to stringResource(R.string.usa)), europeanLabel) {
                    europeanLabel = it
                    model.settings["europeanLabel"] = it.toString()
                }
                model.catalog?.nutrients.orEmpty().filter { all || it.code in mainNutrients || it.code in draft.values }.forEach { nutrient ->
                    // the values keep the stored unit, the field is in the unit picked for the nutrient
                    val picked = model.inputUnit(nutrient.code)
                    val scale = picked?.toStored ?: 1.0
                    NumberRow(nutrient.name, Label.shown(draft.values, nutrient.code, european)?.div(scale), picked?.symbol ?: nutrient.unit, model.inputUnits(nutrient.code), { model.setInputUnit(nutrient.code, it) }) {
                        draft = draft.copy(values = Label.typed(draft.values, nutrient.code, it?.times(scale), european))
                    }
                }
                ActionRow(if (all) stringResource(R.string.fewer_nutrients) else stringResource(R.string.all_nutrients)) { all = !all }
            }
            Tiles { TextRow(stringResource(R.string.notes), draft.notes, 2..8) { draft = draft.copy(notes = it) } }
        }
    }
}

/** The portions of a food: a name and its grams (or units of a supplement, with its [unit]; or, [byCount], how many a recipe makes), and the default one. */
@Composable
internal fun PortionsSection(portions: List<Portion>, default: String?, unit: String? = null, byCount: Boolean = false, onChange: (List<Portion>, String?) -> Unit) {
    Section(stringResource(R.string.portions)) {
        portions.forEachIndexed { index, portion ->
            fun change(now: Portion) = onChange(portions.mapIndexed { i, old -> if (i == index) now else old }, default)
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextRow(stringResource(R.string.name_1_slice_1_cup), portion.name, modifier = Modifier.weight(1f)) { change(portion.copy(name = it)) }
                    IconAction(Icons.Outlined.Delete, stringResource(R.string.remove), tint = secondary) { onChange(portions.filterIndexed { i, _ -> i != index }, default.takeIf { it != portion.key }) }
                }
                if (byCount) Segments(listOf(false to stringResource(R.string.grams), true to stringResource(R.string.count)), portion.servings != null, Modifier.padding(horizontal = 16.dp)) { count ->
                    change(if (count) portion.copy(servings = portion.servings ?: 4.0, grams = null) else portion.copy(servings = null))
                }
                when {
                    // a supplement's portion is so many units, weighing what they do
                    unit != null -> NumberRow(stringResource(R.string.units), portion.units, unit) { change(portion.copy(units = it, grams = null)) }
                    portion.servings != null -> NumberRow(stringResource(R.string.portions_in_all), portion.servings) { change(portion.copy(servings = it ?: 0.0)) }
                    else -> NumberRow(stringResource(R.string.grams), portion.grams, "g") { change(portion.copy(grams = it)) }
                }
            }
        }
        ActionRow(stringResource(R.string.add_a_portion), Icons.Filled.Add) { onChange(portions + Portion(key = "p-" + UUID.randomUUID().toString().take(8), name = ""), default) }
        if (portions.isNotEmpty()) PickerRow(stringResource(R.string.text_default), listOf<Pair<String?, String>>(null to (unit ?: stringResource(R.string.grams_2))) + portions.filter { it.key != null }.map { it.key to it.name }, default) { onChange(portions, it) }
    }
}
