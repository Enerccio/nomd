package io.github.enerccio.nomd.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Kitchen
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.AppModel
import io.github.enerccio.nomd.app.core.Days
import io.github.enerccio.nomd.app.core.Format
import io.github.enerccio.nomd.app.core.StockText
import io.github.enerccio.nomd.app.core.Texts
import io.github.enerccio.nomd.client.CookingDraft
import io.github.enerccio.nomd.protocol.Cooking
import io.github.enerccio.nomd.protocol.CookingLine
import io.github.enerccio.nomd.protocol.CookingPlan
import io.github.enerccio.nomd.protocol.CookingPortion
import io.github.enerccio.nomd.protocol.Food
import io.github.enerccio.nomd.protocol.IngredientHave
import io.github.enerccio.nomd.protocol.Inventory
import io.github.enerccio.nomd.protocol.StandIn
import io.github.enerccio.nomd.protocol.StockChange
import io.github.enerccio.nomd.protocol.StockItem
import io.github.enerccio.nomd.protocol.StockState
import io.github.enerccio.nomd.protocol.StockUnit
import java.util.UUID
import kotlinx.coroutines.launch

// ---- how it is written

/** An ingredient with what so much of the recipe takes, and how much of it is at home. */
@Composable
private fun IngredientRow(line: CookingLine) {
    TileRow {
        Text(listOfNotNull(line.name, line.needed?.let { StockText.measure(it, line.unit) }).joinToString(" "), Modifier.weight(1f))
        val available = line.available
        val needed = line.needed
        val (text, color) = when (line.have) {
            IngredientHave.HAVE -> stringResource(R.string.at_home_2) to secondary
            IngredientHave.PARTLY -> (if (available != null && needed != null) stringResource(R.string.so_much_at_home, StockText.measure(available, line.unit), StockText.measure(needed, line.unit)) else stringResource(R.string.not_enough)) to MaterialTheme.colorScheme.tertiary
            else -> stringResource(R.string.missing_2) to MaterialTheme.colorScheme.error
        }
        Text(text, Modifier.widthIn(max = 160.dp), style = MaterialTheme.typography.bodySmall, color = color, textAlign = TextAlign.End)
    }
}

/** How much of a recipe: a number of the whole of it, or of one of its portions; half, one and two at a tap. */
@Composable
internal fun ShareRows(amount: Double?, portion: String?, portions: List<CookingPortion>, onChange: (Double?, String?) -> Unit) {
    val whole = stringResource(R.string.whole_recipe)
    NumberRow(stringResource(R.string.how_much_cooked), amount) { onChange(it, portion) }
    PickerRow(stringResource(R.string.portion), listOf<Pair<String?, String>>(null to whole) + portions.map { it.key to it.name }, portion) { onChange(amount, it) }
    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
        listOf(0.5, 1.0, 2.0).forEach { value ->
            val said = StockText.share(value, null)
            FilledTonalButton({ onChange(value, null) }, Modifier.semantics { contentDescription = said }) { Text(if (value == 0.5) "½" else Format.number(value)) }
        }
    }
}

/** The lot at home is the food a recipe names: a lot that is only a name becomes it, another food stands for it. */
suspend fun AppModel.identify(lot: StockItem, food: String): Boolean = attempt {
    val atHome = lot.food
    if (atHome != null) api.standFor(food, atHome.id) else api.changeStock(lot.id, StockChange(food = food))
    inventoryChanged()
}

// ---- a recipe's page

/**
 * What of the user's recipe is at home, for so much of it: what is missing, which food at home an ingredient is, cooking it, and taking a
 * cooking back. Not shown to a user who keeps no inventory.
 */
@Composable
fun RecipeAtHomeSection(recipe: Food, changed: suspend () -> Unit) {
    val model = LocalModel.current
    var plan by remember { mutableStateOf<CookingPlan?>(null) }
    var amount by remember { mutableStateOf<Double?>(1.0) }
    var portion by remember { mutableStateOf<String?>(null) }
    var cooking by remember { mutableStateOf(false) }
    var planning by remember { mutableStateOf(false) }
    var asked by remember { mutableStateOf<CookingLine?>(null) }
    var undoing by remember { mutableStateOf<Cooking?>(null) }
    val remembered = stringResource(R.string.stand_in_remembered)
    val undone = stringResource(R.string.cooking_undone)
    LaunchedEffect(recipe, amount, portion, model.inventoryVersion) {
        val much = amount?.takeIf { it > 0 } ?: return@LaunchedEffect
        // a device without a connection shows the recipe without it
        (if (plan == null) model.quiet { model.api.cookingPlan(recipe.id, much, portion) } else model.load { model.api.cookingPlan(recipe.id, much, portion) })?.let { plan = it }
    }
    val shown = plan?.takeIf { it.state != StockState.UNUSED } ?: return

    suspend fun itIs(line: CookingLine, lot: StockItem) {
        if (model.identify(lot, line.food)) model.notice = remembered
    }
    Section(stringResource(R.string.at_home_2)) {
        ShareRows(amount, portion, shown.portions) { much, of ->
            amount = much
            portion = of
        }
        shown.lines.forEach { line ->
            IngredientRow(line)
            val taken = line.takes.filter { it.standIn }.map { it.item }
            line.lots.firstOrNull { it.id in taken }?.let { TextLine(stringResource(R.string.stands_for, StockText.name(it), line.name), secondary, MaterialTheme.typography.bodySmall) }
            if (line.spoiled.isNotEmpty()) TextLine(stringResource(R.string.spoiled_not_taken, line.spoiled.joinToString(", ") { StockText.amount(it) }), secondary, MaterialTheme.typography.bodySmall)
            line.maybe.forEach { lot -> AsyncRow(stringResource(R.string.is_it_this, StockText.name(lot))) { itIs(line, lot) } }
            if (line.have != IngredientHave.HAVE && line.leftover == null) ActionRow(stringResource(R.string.it_is_at_home), Icons.Outlined.Kitchen) { asked = line }
        }
        ActionRow(stringResource(R.string.cooked), Icons.Outlined.CheckCircle, (amount ?: 0.0) > 0) { cooking = true }
        ActionRow(stringResource(R.string.plan_to_cook), Icons.Outlined.Event, (amount ?: 0.0) > 0) { planning = true }
        shown.plans.orEmpty().forEach { PlanRow(it, named = false, changed) }
        shown.cookings.forEach { one ->
            TileRow {
                Text(StockText.cooking(one), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = secondary)
                TextButton({ undoing = one }) { Text(stringResource(R.string.undo)) }
            }
        }
    }
    if (cooking) Sheet({ cooking = false }) { CookedScreen(recipe, amount ?: 1.0, portion, changed) { cooking = false } }
    if (planning) Sheet({ planning = false }) { PlanScreen(recipe.id, recipe.name, amount ?: 1.0, portion, null, {}) { planning = false } }
    asked?.let { line -> Sheet({ asked = null }) { AtHomeScreen(line.name, { asked = null }) { itIs(line, it) } } }
    undoing?.let { one ->
        Confirm(stringResource(R.string.undo_cooking), stringResource(R.string.undo), onClose = { undoing = null }) {
            model.scope.launch {
                if (model.attempt { model.api.undoCooking(one.id) }) {
                    model.notice = undone
                    model.inventoryChanged()
                    changed()
                }
            }
        }
    }
}

// ---- which food at home

/** Picks what is at home for a food a recipe names: any lot, also one that is only a name, or past its day. */
@Composable
private fun AtHomeScreen(name: String, close: () -> Unit, picked: suspend (StockItem) -> Unit) {
    val model = LocalModel.current
    var inventory by remember { mutableStateOf<Inventory?>(null) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { if (inventory == null) inventory = model.load { model.api.inventory() } ?: return@LaunchedEffect close() }
    Screen(stringResource(R.string.pick_at_home, name), onClose = close) {
        val all = inventory ?: return@Screen Loading()
        val shown = all.items.filter { query.isBlank() || StockText.name(it).contains(query.trim(), ignoreCase = true) }
        val (busy, run) = rememberBusy()
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            SearchField(query, stringResource(R.string.search)) { query = it }
            Box(Modifier.weight(1f)) {
                Page {
                    if (all.items.isEmpty()) item { Tiles { TextLine(stringResource(R.string.nothing_to_eat), secondary) } }
                    tiles(shown, { it.id }) { lot ->
                        TileRow({
                            run {
                                picked(lot)
                                close()
                            }
                        }, !busy) {
                            TitleAndNote(
                                StockText.name(lot),
                                listOfNotNull(
                                    StockText.amount(lot), StockText.place(all.places.firstOrNull { it.id == lot.place }), StockText.until(lot),
                                    if (lot.food == null) stringResource(R.string.name_becomes_food) else null,
                                ).joinToString(" · "),
                                noteColor = if (lot.spoiled == true) MaterialTheme.colorScheme.error else secondary,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---- cooked

/**
 * A recipe was cooked: how much of it, and what that takes off the inventory, ingredient by ingredient and lot by lot, each amount to be
 * changed, with another food at home for what is missing. Nothing is taken until it is confirmed.
 */
@Composable
private fun CookedScreen(recipe: Food, much: Double, of: String?, changed: suspend () -> Unit, close: () -> Unit) {
    val model = LocalModel.current
    // the same key when it is sent again: it is cooked once
    val key = remember { UUID.randomUUID().toString() }
    var amount by remember { mutableStateOf<Double?>(much) }
    var portion by remember { mutableStateOf(of) }
    var draft by remember { mutableStateOf<CookingDraft?>(null) }
    var store by remember { mutableStateOf<Boolean?>(null) }
    var asked by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(amount, portion, model.inventoryVersion) {
        val asking = amount?.takeIf { it > 0 } ?: return@LaunchedEffect
        val plan = model.load { model.api.cookingPlan(recipe.id, asking, portion) } ?: return@LaunchedEffect run { if (draft == null) close() }
        draft = draft?.updated(plan) ?: CookingDraft(plan)
        // as it was the last time
        if (store == null) store = plan.cookings.firstOrNull()?.stored ?: false
    }

    suspend fun cook(ready: CookingDraft) {
        model.attempt {
            val cooked = model.api.cooked(recipe.id, ready.input(key, amount ?: return@attempt, portion, store ?: false))
            model.notice = (listOf(Texts.get(R.string.cooking_done)) + cooked.last.map { Texts.get(R.string.that_was_the_last_one, it) }).joinToString("\n")
            model.inventoryChanged()
            close()
            changed()
        }
    }
    val ready = draft
    Screen(recipe.name, { BarButton(stringResource(R.string.cooked), ready != null && (amount ?: 0.0) > 0) { ready?.let { cook(it) } } }, close) {
        if (ready == null) return@Screen Loading()
        Form {
            Section(footer = stringResource(R.string.cooked_hint)) {
                ShareRows(amount, portion, ready.plan.portions) { value, key ->
                    amount = value
                    portion = key
                }
            }
            if (ready.plan.lines.isEmpty()) Tiles { TextLine(stringResource(R.string.cooking_takes_nothing), secondary) }
            ready.plan.lines.forEachIndexed { index, line ->
                Section {
                    IngredientRow(line)
                    ready.rows(index).forEach { row -> CookedLot(ready, row, line) { draft = it } }
                    ready.note(index)?.let { note ->
                        TextLine(stringResource(when (note) {
                            CookingDraft.Note.STAPLE -> R.string.staple_takes_nothing
                            CookingDraft.Note.NOTHING -> R.string.nothing_taken
                            CookingDraft.Note.LAST -> R.string.takes_the_last
                        }), secondary, MaterialTheme.typography.bodySmall)
                    }
                    line.maybe.forEach { lot -> AsyncRow(stringResource(R.string.is_it_this, StockText.name(lot))) { model.identify(lot, line.food) } }
                    if (line.leftover == null) ActionRow(stringResource(R.string.else_at_home), Icons.Outlined.Kitchen) { asked = index }
                }
            }
            Section(footer = storing(ready.plan)) { ToggleRow(stringResource(R.string.store_cooked), store ?: false) { store = it } }
        }
    }
    asked?.let { index ->
        val line = ready?.plan?.lines?.getOrNull(index) ?: return@let
        Sheet({ asked = null }) {
            AtHomeScreen(line.name, { asked = null }) { lot -> if (lot.food == null) model.identify(lot, line.food) else draft = draft?.picking(lot, index) }
        }
    }
}

/** A lot with the amount taken of it. */
@Composable
private fun CookedLot(draft: CookingDraft, row: CookingDraft.Row, line: CookingLine, onChange: (CookingDraft) -> Unit) {
    val lot = row.lot
    Column {
        NumberRow(lot?.let { StockText.name(it) } ?: stringResource(R.string.leftover), row.value, if (row.one == null && lot != null) StockText.unit(lot.unit) else line.unit) { onChange(draft.with(row, it)) }
        val about = if (lot == null) row.most?.let { Format.grams(it) }.orEmpty() else listOfNotNull(
            StockText.amount(lot), lot.openedOn?.let { stringResource(R.string.opened) }, StockText.until(lot),
        ).joinToString(" · ")
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
            Text(about, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = if (lot?.spoiled == true) MaterialTheme.colorScheme.error else secondary)
            if (lot != null && row.one != null && row.taken > 0 && lot.unit != StockUnit.GRAMS) Text("−" + StockText.count(row.amount, lot.unit), style = MaterialTheme.typography.bodySmall, color = secondary)
        }
        if (row.picked && lot != null) ToggleRow(stringResource(R.string.remember_stands_for, StockText.name(lot), line.name), draft.remembers(row)) { onChange(draft.remembering(row, it)) }
    }
}

/** What storing the cooked food comes to. */
@Composable
private fun storing(plan: CookingPlan): String? {
    val storage = plan.storage
    val left = storage?.remaining ?: 0.0
    return listOfNotNull(
        plan.weight?.let { Format.grams(it) },
        when {
            storage == null -> null
            storage.expired -> stringResource(R.string.stored_is_past)
            left > 0 -> stringResource(R.string.added_to_stored, Format.grams(left))
            else -> null
        },
    ).joinToString(" · ").ifEmpty { null }
}

// ---- what is remembered

/** The foods at home that stand for a food recipes name, as the user said it; each can be forgotten. */
@Composable
fun StandInsSection() {
    val model = LocalModel.current
    var links by remember { mutableStateOf<List<StandIn>>(emptyList()) }
    LaunchedEffect(Unit) { model.load { model.api.standIns() }?.let { links = it } }
    val forget = stringResource(R.string.forget)
    Section(stringResource(R.string.stand_ins), stringResource(R.string.stand_ins_hint)) {
        if (links.isEmpty()) TextLine(stringResource(R.string.nothing_is_remembered_yet), secondary)
        links.forEach { link ->
            TileRow {
                Text(stringResource(R.string.stands_for, link.food.name, link.name), Modifier.weight(1f))
                MenuButton({
                    listOf(MenuItem(forget, Icons.Outlined.Delete, destructive = true) {
                        model.scope.launch {
                            if (model.attempt { model.api.forgetStandIn(link.id) }) {
                                links = links.filterNot { it.id == link.id }
                                model.inventoryChanged()
                            }
                        }
                    })
                }, stringResource(R.string.more))
            }
        }
    }
}
