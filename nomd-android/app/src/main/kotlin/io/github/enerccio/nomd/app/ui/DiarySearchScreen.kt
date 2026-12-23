package io.github.enerccio.nomd.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.Days
import io.github.enerccio.nomd.client.NomdClient
import io.github.enerccio.nomd.protocol.DiaryEntry
import io.github.enerccio.nomd.protocol.MealGroup

/** The nutrients searched by their amount: the macronutrients, with their units. */
@Composable
internal fun searchedNutrients(): List<Triple<String, String, String>> = listOf(
    Triple("energy", stringResource(R.string.energy), "kcal"), Triple("protein", stringResource(R.string.protein), "g"), Triple("carbs", stringResource(R.string.carbs), "g"), Triple("fat", stringResource(R.string.fat), "g"),
    Triple("fiber", stringResource(R.string.fiber), "g"), Triple("sugars", stringResource(R.string.sugars), "g"),
)

/** The amount of a nutrient searched for: which, at least and at most. */
@Composable
internal fun NutrientSection(nutrient: String?, min: Double?, max: Double?, footer: String?, onNutrient: (String?) -> Unit, onMin: (Double?) -> Unit, onMax: (Double?) -> Unit) {
    val nutrients = searchedNutrients()
    Section(footer = footer.takeIf { nutrient != null }) {
        PickerRow(stringResource(R.string.amount_of), listOf<Pair<String?, String>>(null to stringResource(R.string.any)) + nutrients.map { it.first to it.second }, nutrient, onPick = onNutrient)
        nutrients.firstOrNull { it.first == nutrient }?.third?.let { unit ->
            NumberRow(stringResource(R.string.at_least), min, unit, onChange = onMin)
            NumberRow(stringResource(R.string.at_most), max, unit, onChange = onMax)
        }
    }
}

/**
 * Searches the diary's food: words of the food's name, a range of days, a meal, a macronutrient's amount, back or forward from a day; the
 * entries found with their days, by the day closest to today or by name. Tapping one shows its day.
 */
@Composable
fun DiarySearchScreen(groups: List<MealGroup>, open: (String) -> Unit) {
    val model = LocalModel.current
    var search by remember { mutableStateOf(NomdClient.DiarySearch(limit = 200)) }
    var results by remember { mutableStateOf<List<DiaryEntry>?>(null) }
    val (busy, run) = rememberBusy()

    fun find() = run {
        val asked = if (search.nutrient == null) search.copy(min = null, max = null) else search
        model.attempt { results = model.api.searchDiary(asked) }
    }
    Screen(stringResource(R.string.search_the_diary)) {
        Page {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Section {
                        TextRow(stringResource(R.string.words_of_the_foods_name_or_brand), search.text, imeAction = ImeAction.Search, onDone = ::find) { search = search.copy(text = it) }
                        OptionalDayRows(stringResource(R.string.from), search.from, stringResource(R.string.first_day)) { search = search.copy(from = it) }
                        OptionalDayRows(stringResource(R.string.to), search.to, stringResource(R.string.last_day)) { search = search.copy(to = it) }
                        val meals = listOf<Pair<String?, String>>(null to stringResource(R.string.any)) + groups.map { it.key.ifEmpty { "Other" } to it.name }
                        PickerRow(stringResource(R.string.meal), meals, search.mealGroup) { search = search.copy(mealGroup = it) }
                    }
                    NutrientSection(search.nutrient, search.min, search.max, null, { search = search.copy(nutrient = it) }, { search = search.copy(min = it) }) { search = search.copy(max = it) }
                    Section(footer = stringResource(R.string.searches_back_from_the_last_day_else_today)) {
                        ToggleRow(stringResource(R.string.search_forward), search.forward) { search = search.copy(forward = it) }
                        PickerRow(stringResource(R.string.sort_by), listOf("date" to stringResource(R.string.closest_day), "name" to stringResource(R.string.name)), search.sort) {
                            search = search.copy(sort = it)
                            if (results != null) find()
                        }
                        ActionRow(stringResource(R.string.search), Icons.Filled.Search, busy = busy) { find() }
                    }
                }
            }
            val found = results ?: return@Page
            gap()
            item { SectionHeader(stringResource(R.string.entries_found, found.size)) }
            tiles(found, { it.id }) { entry ->
                Column(Modifier.clickable { open(entry.day) }) {
                    Text(
                        Days.medium(entry.day) + " · " + (groups.firstOrNull { it.key == entry.mealGroup.orEmpty() }?.name ?: entry.mealGroup.orEmpty()),
                        Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                    )
                    TileRow { EntryParts(entry) }
                }
            }
        }
    }
}
