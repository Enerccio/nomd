package io.github.enerccio.nomd.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.Days
import io.github.enerccio.nomd.app.core.Drafts
import io.github.enerccio.nomd.client.NomdClient
import io.github.enerccio.nomd.protocol.FindRequest
import io.github.enerccio.nomd.protocol.FoodKind
import io.github.enerccio.nomd.protocol.FoodSummary
import kotlinx.serialization.Serializable

/**
 * Searches the user's own foods of a kind: words of the name, brand, category, aliases or notes, the category, the days made, a
 * macronutrient's amount per 100 g, with a note only, back or forward; the foods found by the day made (the newest first) or by name.
 * Tapping one opens it.
 */
@Composable
fun FoodAdvancedSearchScreen(kind: FoodKind) {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    var search by remember { mutableStateOf(NomdClient.FoodFind(kinds = listOf(kind))) }
    var categories by remember { mutableStateOf(emptyList<String>()) }
    var results by remember { mutableStateOf<List<FoodSummary>?>(null) }
    val (busy, run) = rememberBusy()
    LaunchedEffect(Unit) { categories = model.quiet { model.api.foodNames().categories }.orEmpty() }

    fun find() = run {
        val asked = if (search.nutrient == null) search.copy(min = null, max = null) else search
        model.attempt { results = model.api.findFoods(asked) }
    }
    Screen(stringResource(R.string.advanced_search)) {
        Page {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Section {
                        TextRow(stringResource(R.string.name_brand_category_or_note), search.text, imeAction = ImeAction.Search, onDone = ::find) { search = search.copy(text = it) }
                        if (categories.isNotEmpty()) PickerRow(stringResource(R.string.category), listOf<Pair<String?, String>>(null to stringResource(R.string.any)) + categories.map { it to it }, search.category) { search = search.copy(category = it) }
                        OptionalDayRows(stringResource(R.string.made_from), search.from, stringResource(R.string.first_day)) { search = search.copy(from = it) }
                        OptionalDayRows(stringResource(R.string.made_until), search.to, stringResource(R.string.last_day)) { search = search.copy(to = it) }
                        ToggleRow(stringResource(R.string.has_a_note), search.hasNote) { search = search.copy(hasNote = it) }
                    }
                    NutrientSection(search.nutrient, search.min, search.max, stringResource(R.string.per_100_g_per_unit_of_a_supplement), { search = search.copy(nutrient = it) }, { search = search.copy(min = it) }) { search = search.copy(max = it) }
                    Section(footer = stringResource(R.string.searches_back_from_the_last_day_made_else)) {
                        ToggleRow(stringResource(R.string.search_forward), search.forward) { search = search.copy(forward = it) }
                        PickerRow(stringResource(R.string.sort_by), listOf("date" to stringResource(R.string.newest_first), "name" to stringResource(R.string.name)), search.sort) {
                            search = search.copy(sort = it)
                            if (results != null) find()
                        }
                        ActionRow(stringResource(R.string.search), Icons.Filled.Search, busy = busy) { find() }
                    }
                }
            }
            val found = results ?: return@Page
            gap()
            item { SectionHeader(stringResource(R.string.foods_found, found.size)) }
            tiles(found, { it.id }) { food -> FoodRow(food, madeAndNote(food)) { navigator.open { FoodDetailScreen(food.id) } } }
        }
    }
}

/** The day a food was made (the date of its time) and the start of its note. */
private fun madeAndNote(food: FoodSummary): String = listOfNotNull(food.created?.let { Days.medium(it) }, food.notes).joinToString(" · ")

/** The conversation and the foods found, kept until the window is closed. */
@Serializable
private data class FindDraft(val conversation: Conversation = Conversation(), val found: List<FoodSummary> = emptyList())

/**
 * Finds the user's own foods of a kind from a description: the model searches them, asks when it is unclear, and shows the foods that answer
 * it under the conversation. Tapping one opens it.
 */
@Composable
fun FoodFinderScreen(kind: FoodKind, close: () -> Unit) {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    val key = "chat.find." + kind.value
    var draft by remember { mutableStateOf(FindDraft()) }
    Screen(stringResource(R.string.find_with_ai), onClose = {
        Drafts.remove(key)
        close()
    }) {
        ChatPanel(draft.conversation, stringResource(R.string.describe_what_you_are_looking_for), photos = false, draftKey = key, top = { KeepsDraft(key, "", draft) { draft = it } }, send = { said ->
            model.turn(said, { draft.conversation }, { draft = draft.copy(conversation = it) }) { messages ->
                val answer = model.api.assistantFind(FindRequest(listOf(kind), messages))
                // a turn that shows nothing keeps the list (the model asked a question)
                if (answer.foods.isNotEmpty()) draft = draft.copy(found = answer.foods)
                answer.text
            }
        }) {
            if (draft.conversation.messages.isEmpty()) chatHint { stringResource(R.string.describe_what_you_are_looking_for_e_g_the) }
            if (draft.found.isNotEmpty()) item {
                Section(stringResource(R.string.found)) { draft.found.forEach { food -> FoodRow(food, madeAndNote(food)) { navigator.open { FoodDetailScreen(food.id) } } } }
            }
        }
    }
}
