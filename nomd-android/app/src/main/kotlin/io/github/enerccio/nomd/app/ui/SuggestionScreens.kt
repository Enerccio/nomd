package io.github.enerccio.nomd.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.Days
import io.github.enerccio.nomd.app.core.Format
import io.github.enerccio.nomd.app.core.PhotoSource
import io.github.enerccio.nomd.app.core.StockText
import io.github.enerccio.nomd.app.core.Texts
import io.github.enerccio.nomd.protocol.AcceptRequest
import io.github.enerccio.nomd.protocol.CookAnswer
import io.github.enerccio.nomd.protocol.EatAnswer
import io.github.enerccio.nomd.protocol.EatRequest
import io.github.enerccio.nomd.protocol.MealFood
import io.github.enerccio.nomd.protocol.MealGroup
import io.github.enerccio.nomd.protocol.MealIdea
import io.github.enerccio.nomd.protocol.ProposedInput
import io.github.enerccio.nomd.protocol.RecipeCover
import io.github.enerccio.nomd.protocol.RecipeMatch
import io.github.enerccio.nomd.protocol.RecipeMatches
import io.github.enerccio.nomd.protocol.StockChange
import io.github.enerccio.nomd.protocol.StockProposal
import io.github.enerccio.nomd.protocol.StockState

// ---- proposed changes of the inventory

/**
 * The changes of the inventory the model proposed in a conversation: nothing is done until the user confirms them, each can be left out.
 */
fun LazyListScope.proposedChanges(conversation: Conversation, clear: () -> Unit) {
    if (conversation.changes.isNotEmpty()) item("proposed-changes") { ProposedChanges(conversation.changes, clear) }
}

@Composable
private fun ProposedChanges(changes: List<StockProposal>, clear: () -> Unit) {
    val model = LocalModel.current
    var left by remember { mutableStateOf(emptySet<StockProposal>()) }
    val changed = stringResource(R.string.inventory_changed)
    Section(stringResource(R.string.proposed_changes)) {
        changes.forEach { change -> ToggleRow(change.text, change !in left) { on -> left = if (on) left - change else left + change } }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
            AsyncButton(stringResource(R.string.confirm), enabled = changes.any { it !in left }) {
                if (model.attempt { model.api.confirm(changes.filter { it !in left }) }) {
                    model.notice = changed
                    model.inventoryChanged()
                    clear()
                }
            }
            TextButton(clear) { Text(stringResource(R.string.discard)) }
        }
    }
}

/** Why there is nothing to suggest from; null when there is food. */
private val StockState.text: Int?
    get() = when (this) {
        StockState.EMPTY -> R.string.nothing_to_eat
        StockState.UNUSED -> R.string.inventory_unused
        StockState.SPOILED -> R.string.only_spoiled
        else -> null
    }

/** What the user would like, in a word or two, and the button that asks the model. */
@Composable
private fun Wish(wish: String, onWish: (String) -> Unit, button: String, busy: Boolean, ask: () -> Unit) {
    val focus = LocalFocusManager.current
    val send = {   // the keyboard would cover the answer
        focus.clearFocus()
        ask()
    }
    Tiles {
        TextRow(stringResource(R.string.wish_placeholder), wish, capitalize = true, onDone = { if (!busy) send() }) { onWish(it.take(500)) }
        ActionRow(button, Icons.Outlined.AutoAwesome, !busy, busy = busy, onClick = send)
    }
}

// ---- what to eat

/** "What should I eat?": the model suggests meals of the food at home; one tap puts one into the diary. */
@Composable
fun EatScreen(day: String, today: String?, groups: List<MealGroup>?, close: () -> Unit) {
    val model = LocalModel.current
    var meals by remember { mutableStateOf(groups) }
    var wish by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf<EatAnswer?>(null) }
    var seen by remember { mutableStateOf(emptyList<String>()) }
    var logged by remember { mutableStateOf(emptySet<String>()) }
    val (busy, run) = rememberBusy()
    val ahead = { one: String -> if (today != null) one > today else Days.isAhead(one) }

    fun ask(again: Boolean) = run {
        if (!again) seen = emptyList()
        model.load { model.api.eat(EatRequest(day, wish.trim().ifEmpty { null }, seen.ifEmpty { null })) }?.let { new ->
            answer = new
            logged = emptySet()
            seen = seen + new.ideas.map { it.title }
        }
    }
    LaunchedEffect(Unit) { if (meals == null) meals = model.quiet { model.api.day(day) }?.mealGroups }
    Screen(stringResource(R.string.what_to_eat), onClose = close) {
        Page {
            item { Wish(wish, { wish = it }, stringResource(R.string.suggest), busy) { ask(false) } }
            if (ahead(day)) item { Footnote(Days.long(day)) }
            gap()
            answer?.let { shown ->
                val said = shown.state.text?.let { Texts.get(it) } ?: shown.text?.ifEmpty { null } ?: if (shown.ideas.isEmpty()) Texts.get(R.string.no_suggestion) else null
                if (said != null) {
                    item { Tiles { Column(Modifier.padding(16.dp)) { Markdown(said, style = MaterialTheme.typography.bodyLarge) } } }
                    gap()
                }
                shown.ideas.forEach { idea ->
                    item {
                        Idea(idea, shown.left, meals.orEmpty(), ahead(shown.day), idea.title in logged) { group, planned ->
                            val entries = idea.foods.map { it.entry }.map { ProposedInput(it.food.id, it.amount, it.portion, it.amountText, it.note) }
                            if (model.attempt { model.logged(model.api.acceptProposal(AcceptRequest(shown.day, group.ifEmpty { null }, entries, planned))) }) {
                                logged = logged + idea.title
                                if (model.notice == null) model.notice = Texts.get(R.string.meal_logged, idea.title)
                                model.diaryChanged()
                            }
                        }
                    }
                    gap()
                }
                if (shown.ideas.isNotEmpty()) item {
                    Tiles { ActionRow(stringResource(R.string.something_else), Icons.Outlined.Refresh, !busy) { ask(true) } }
                }
            }
        }
    }
}

/** A suggestion: its foods with their amounts, where they are and when they end, what it gives, and the buttons. */
@Composable
private fun Idea(idea: MealIdea, left: Double?, groups: List<MealGroup>, planOnly: Boolean, logged: Boolean, put: suspend (String, Boolean) -> Unit) {
    var group by remember(idea) { mutableStateOf(idea.mealGroup.orEmpty()) }
    val warning = MaterialTheme.colorScheme.tertiary
    Section(idea.title) {
        idea.why?.let { TextLine(it, style = MaterialTheme.typography.bodyMedium) }
        idea.foods.forEach { food ->
            TileRow {
                if (food.entry.food.hasPhoto) ServerPhoto(PhotoSource.FoodSmall(food.entry.food.id), 36.dp)
                TitleAndNote(food.entry.food.name, about(food), noteColor = if (food.past) warning else secondary)
                Text(food.entry.amountText ?: Format.grams(food.entry.grams), textAlign = TextAlign.End)
            }
        }
        val values = listOf(
            Format.kcal(idea.energy), stringResource(R.string.protein) + " " + Format.grams(idea.protein),
            stringResource(R.string.carbs) + " " + Format.grams(idea.carbs), stringResource(R.string.fat) + " " + Format.grams(idea.fat),
        ).joinToString(" · ")
        val after = left?.let { it - idea.energy }
        val rest = if (after == null) null else if (after >= 0) stringResource(R.string.left_after, Format.kcal(after)) else stringResource(R.string.over_after, Format.kcal(-after))
        TextLine(listOfNotNull(values, rest).joinToString("\n"), secondary, MaterialTheme.typography.bodySmall)
        if (logged) ActionRow(stringResource(R.string.meal_logged, idea.title), Icons.Outlined.CheckCircle, enabled = false) {} else {
            GroupRow(groups, group) { group = it }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                AsyncButton(stringResource(R.string.plan_meal)) { put(group, true) }
                if (!planOnly) AsyncTextButton(stringResource(R.string.eaten_2)) { put(group, false) }
            }
        }
    }
}

@Composable
private fun about(food: MealFood): String {
    val place = if (food.leftover) stringResource(R.string.leftover) else food.place ?: stringResource(R.string.to_put_away)
    return listOfNotNull(place, food.until?.let { StockText.kind(food.dateKind) + " " + Days.medium(it) }).joinToString(" · ")
}

// ---- what to cook

/** "What can I cook?": the user's recipes against the food at home, and those the model picks of them. */
@Composable
fun CookScreen(close: () -> Unit) {
    val model = LocalModel.current
    var matches by remember { mutableStateOf<RecipeMatches?>(null) }
    var wish by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf<CookAnswer?>(null) }
    val (busy, run) = rememberBusy()
    LaunchedEffect(Unit) { if (matches == null) matches = model.load { model.api.cookable() } ?: return@LaunchedEffect close() }
    Screen(stringResource(R.string.what_to_cook), onClose = close) {
        val all = matches ?: return@Screen Loading()
        Page {
            if (all.recipes.isEmpty()) item { Tiles { TextLine(stringResource(all.state.text ?: R.string.no_recipe_fits), secondary) } } else {
                item {
                    Wish(wish, { wish = it }, stringResource(R.string.pick_recipes), busy) {
                        run { model.load { model.api.cook(wish.trim().ifEmpty { null }) }?.let { answer = it } }
                    }
                }
                gap()
                answer?.let { shown ->
                    item {
                        Tiles {
                            val said = shown.text?.ifEmpty { null } ?: if (shown.ideas.isEmpty()) stringResource(R.string.no_suggestion) else null
                            if (said != null) Column(Modifier.padding(16.dp)) { Markdown(said, style = MaterialTheme.typography.bodyLarge) }
                            shown.ideas.forEach { MatchRow(it.recipe, it.why, it.covers) }
                        }
                    }
                    gap()
                }
                val picked = answer?.ideas?.map { it.recipe.recipe.id }.orEmpty()
                val others = all.recipes.filter { it.recipe.id !in picked }
                if (others.isNotEmpty()) {
                    item { SectionHeader(stringResource(R.string.your_recipes)) }
                    tiles(others, { it.recipe.id }) { MatchRow(it) }
                }
            }
        }
    }
}

/** A recipe: how much of it is at home, what is missing, and what the model says covers it. It opens the recipe. */
@Composable
private fun MatchRow(match: RecipeMatch, why: String? = null, covers: List<RecipeCover> = emptyList()) {
    val navigator = LocalNavigator.current
    TileRow({ navigator.open { FoodDetailScreen(match.recipe.id) } }) {
        if (match.recipe.hasPhoto) ServerPhoto(PhotoSource.FoodSmall(match.recipe.id), 40.dp)
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text(match.recipe.name)
            why?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            val lines = listOfNotNull(
                stringResource(R.string.ingredients_at_home, match.have.toString(), match.total.toString()),
                if (match.stored) stringResource(R.string.leftover) else null,
                if (match.partly.isEmpty()) null else stringResource(R.string.partly_there, match.partly.joinToString(", ") { it.name }),
                if (match.missing.isEmpty()) null else stringResource(R.string.missing, match.missing.joinToString(", ") { it.name }),
                match.until?.let { stringResource(R.string.uses_ending, Days.medium(it)) },
                match.reserved?.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.planned_for, it.joinToString(", ")) },
            )
            lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = secondary) }
            covers.forEach { cover ->
                Text(line(cover), style = MaterialTheme.typography.bodySmall, color = secondary)
                val item = cover.item
                if (cover.guess && item != null) Remember(stringResource(R.string.remember), cover.food, item, cover.itemFood)
            }
            (match.missing + match.partly).forEach { need ->
                need.maybe.orEmpty().forEach { Remember(stringResource(R.string.need_is_it_this, need.name, StockText.name(it)), need.food, it.id, null) }
            }
        }
    }
}

/** A button by which the food at home is the ingredient from now on: a lot that is only a name becomes the food. */
@Composable
private fun Remember(title: String, food: String, item: String, atHome: String?) {
    val model = LocalModel.current
    val remembered = stringResource(R.string.stand_in_remembered)
    var said by remember(food, item) { mutableStateOf(false) }
    AsyncTextButton(title, !said) {
        said = model.attempt { if (atHome != null) model.api.standFor(food, atHome) else model.api.changeStock(item, StockChange(food = food)) }
        if (said) {
            model.notice = remembered
            model.inventoryChanged()
        }
    }
}

@Composable
private fun line(cover: RecipeCover): String {
    val name = cover.name
    val said = when {
        name == null -> stringResource(R.string.cover_without, cover.ingredient)
        cover.guess -> stringResource(R.string.cover_guess, cover.ingredient, name)
        else -> stringResource(R.string.cover_replacement, cover.ingredient, name)
    }
    return said + (cover.note?.ifEmpty { null }?.let { " – $it" } ?: "")
}
