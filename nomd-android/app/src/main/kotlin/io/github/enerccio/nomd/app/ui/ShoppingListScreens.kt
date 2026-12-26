package io.github.enerccio.nomd.app.ui

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ShoppingBasket
import androidx.compose.material.icons.outlined.SoupKitchen
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.AppModel
import io.github.enerccio.nomd.app.core.Days
import io.github.enerccio.nomd.app.core.StockText
import io.github.enerccio.nomd.app.core.Texts
import io.github.enerccio.nomd.app.core.baseUnit
import io.github.enerccio.nomd.client.BasketLine
import io.github.enerccio.nomd.protocol.CookingPortion
import io.github.enerccio.nomd.protocol.FoodKind
import io.github.enerccio.nomd.protocol.FoodSummary
import io.github.enerccio.nomd.protocol.PlannedRecipe
import io.github.enerccio.nomd.protocol.PlannedRecipeChange
import io.github.enerccio.nomd.protocol.PlannedRecipeInput
import io.github.enerccio.nomd.protocol.ShoppingItem
import io.github.enerccio.nomd.protocol.ShoppingItemChange
import io.github.enerccio.nomd.protocol.ShoppingItemInput
import io.github.enerccio.nomd.protocol.ShoppingList
import io.github.enerccio.nomd.protocol.ShoppingOffer
import io.github.enerccio.nomd.protocol.StockUnit
import java.util.UUID
import kotlinx.coroutines.launch

/** A change of the list on the server; its answer is the list, shown at once. */
private suspend fun AppModel.list(change: suspend () -> ShoppingList): Boolean {
    val changed = load(change) ?: return false
    basket?.listed(changed)
    return true
}

// ---- the list

/**
 * The shopping list: what is to be bought and what is in the basket, what ran out as offers, and the recipes planned to cook, whose missing food
 * is on it. Ticks are kept on the device and sent later; the rest needs the server.
 */
@Composable
fun ShoppingListScreen(close: () -> Unit) {
    val model = LocalModel.current
    val context = LocalContext.current
    val status = model.basketStatus
    var editing by remember { mutableStateOf<ShoppingItem?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var planning by remember { mutableStateOf<FoodSummary?>(null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var talking by rememberSaveable { mutableStateOf(false) }
    var finishing by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.shopping_list)
    LaunchedEffect(model.inventoryVersion) { model.basket?.refresh() }
    Screen(title, {
        IconAction(Icons.Outlined.Share, stringResource(R.string.share), status.toBuy.isNotEmpty()) {
            val text = status.toBuy.joinToString("\n") { "- " + StockText.row(it) }
            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, title).putExtra(Intent.EXTRA_TEXT, text), null))
        }
        IconAction(Icons.Filled.Add, stringResource(R.string.add)) { adding = true }
    }, close) {
        val list = status.list ?: return@Screen if (model.offline || status.offline) Hint(stringResource(R.string.no_connection_to_the_server)) else Loading()
        Page({ model.basket?.refresh() }) {
            if (status.waiting > 0) {
                item { if (status.offline) Notice(stringResource(R.string.no_connection_kept_on_this_phone_sent_later, status.waiting)) else Footnote(stringResource(R.string.sending, status.waiting)) }
                gap()
            }
            if (list.items.isEmpty()) item { Tiles { TextLine(stringResource(R.string.shopping_list_empty), secondary) } }
            else item { SectionHeader(stringResource(R.string.to_buy)) }
            rows(status.toBuy, { editing = it }, null)
            if (status.ticked.isNotEmpty()) {
                gap()
                item { SectionHeader(stringResource(R.string.in_basket)) }
                rows(status.ticked, null, null)
                gap()
                item { Tiles { ActionRow(stringResource(R.string.shopping_done), Icons.Outlined.ShoppingBasket) { finishing = true } } }
            }
            gap()
            item { Tiles { ActionRow(stringResource(R.string.add), Icons.Filled.Add) { adding = true } } }
            if (list.offers.isNotEmpty()) {
                gap()
                item { SectionHeader(stringResource(R.string.ran_out_or_low)) }
                tiles(list.offers, { "offer-" + (it.food?.id ?: it.name) }) { Offer(it) }
            }
            gap()
            item {
                Section(stringResource(R.string.to_cook)) {
                    list.plans.forEach { PlanRow(it, named = true) { model.basket?.refresh() } }
                    ActionRow(stringResource(R.string.plan_to_cook), Icons.Filled.Add) { picking = true }
                    ActionRow(stringResource(R.string.cooking_planner), Icons.Outlined.AutoAwesome) { talking = true }
                }
            }
        }
    }
    if (finishing) Confirm(stringResource(R.string.the_in_the_basket_then_wait_to_be, status.count), stringResource(R.string.shopping_done), destructive = false, onClose = { finishing = false }) {
        val basket = model.basket ?: return@Confirm
        model.scope.launch {
            basket.done()
            model.sendBasket()
        }
    }
    if (adding) Sheet({ adding = false }) { AddToListScreen { adding = false } }
    editing?.let { row -> Sheet({ editing = null }) { ChangeRowScreen(row) { editing = null } } }
    if (talking) Sheet({ talking = false }) { PlannerScreen { talking = false } }
    if (picking) Sheet({ picking = false }) {
        RecipePicker({ picking = false }) {
            picking = false
            planning = it
        }
    }
    planning?.let { recipe -> Sheet({ planning = null }) { PlanScreen(recipe.id, recipe.name, 1.0, null, null, { model.basket?.refresh() }) { planning = null } } }
}

/** Rows of the list with their ticks; [another] says which thing in the basket a row is, where there is one. */
internal fun LazyListScope.rows(rows: List<ShoppingItem>, edit: ((ShoppingItem) -> Unit)?, another: ((ShoppingItem) -> Unit)?) =
    tiles(rows, { "row-" + it.id }) { row -> ListRow(row, edit, another) }

@Composable
private fun ListRow(row: ShoppingItem, edit: ((ShoppingItem) -> Unit)?, another: ((ShoppingItem) -> Unit)?) {
    val model = LocalModel.current
    val tick = { on: Boolean ->
        val basket = model.basket
        if (basket != null) model.scope.launch {
            if (on) basket.tick(row) else basket.untick(row)
            model.sendBasket()
        }
        Unit
    }
    TileRow({ tick(!row.ticked) }) {
        Checkbox(row.ticked, tick, Modifier.size(32.dp).semantics { contentDescription = row.name })
        TitleAndNote(listOfNotNull(row.name, row.amountText).joinToString(", "), listOfNotNull(
            stringResource(R.string.not_food).takeIf { row.notFood }, row.why?.ifEmpty { null }, row.bought?.takeIf { !it.startsWith(row.name) },
        ).joinToString(" · ").ifEmpty { null })
        val change = stringResource(R.string.change)
        val which = stringResource(R.string.which_in_basket)
        val remove = stringResource(R.string.remove)
        MenuButton({
            buildList {
                if (another != null) add(MenuItem(which, Icons.Outlined.ShoppingBasket) { another(row) })
                if (edit != null) add(MenuItem(change, Icons.Outlined.Edit) { edit(row) })
                add(MenuItem(remove, Icons.Outlined.Delete, destructive = true) { model.scope.launch { model.list { model.api.removeFromList(row.id) } } })
            }
        }, stringResource(R.string.more) + ": " + row.name)
    }
}

@Composable
private fun Offer(offer: ShoppingOffer) {
    val model = LocalModel.current
    TileRow {
        TitleAndNote(offer.name, if (offer.low) stringResource(R.string.running_low) else null)
        AsyncTextButton(stringResource(R.string.add)) {
            model.list { model.api.addToList(ShoppingItemInput(offer.food?.id, offer.name.takeIf { offer.food == null }, ranOut = true)) }
        }
    }
}

/** Which thing in the basket a row is: another brand of it, remembered for the next time when it is wished. */
@Composable
internal fun WhichInBasketScreen(row: ShoppingItem, lines: List<BasketLine>, close: () -> Unit) {
    val model = LocalModel.current
    var remember by remember { mutableStateOf(true) }
    Screen(row.name, onClose = close) {
        Page {
            item { SectionHeader(stringResource(R.string.which_in_basket)) }
            tiles(lines, { it.id }) { line ->
                TileRow({
                    val basket = model.basket
                    if (basket != null) model.scope.launch {
                        basket.tick(row, line, remember && row.food != null && line.food != null)
                        model.sendBasket()
                    }
                    close()
                }) { TitleAndNote(StockText.name(line), StockText.state(line)) }
            }
            if (row.food != null) {
                gap()
                item { Tiles { ToggleRow(stringResource(R.string.remember_for_next_time, row.name), remember) { remember = it } } }
            }
        }
    }
}

// ---- a row

private class Fields(row: ShoppingItem?) {
    var food by mutableStateOf(row?.food)
    var name by mutableStateOf(row?.name.orEmpty())
    var amount by mutableStateOf(row?.amount)
    var unit by mutableStateOf(row?.unit ?: StockUnit.PACKAGE)
    var size by mutableStateOf(row?.size)
    var notFood by mutableStateOf(row?.notFood ?: false)
    val ready: Boolean get() = food != null || name.isNotBlank()
}

@Composable
private fun RowFields(fields: Fields) {
    val navigator = LocalNavigator.current
    val pickText = stringResource(R.string.pick_the_food)
    Section {
        val search = { navigator.open { FoodSearchScreen(SearchMode.Choose(pickText) { fields.food = it }, navigator::close) } }
        if (fields.food == null) TextRow(stringResource(R.string.food_or_words), fields.name, capitalize = true) { fields.name = it }
        fields.food?.let { FoodRow(it, onClick = search) } ?: ActionRow(pickText, Icons.Filled.Search, onClick = search)
    }
    Section {
        NumberRow(stringResource(R.string.how_many), fields.amount, "g".takeIf { fields.unit == StockUnit.GRAMS }) { fields.amount = it }
        PickerRow(stringResource(R.string.amount), listOf(StockUnit.PACKAGE, StockUnit.PIECE, StockUnit.GRAMS).map { it to StockText.unit(it) }, fields.unit) { fields.unit = it }
        if (fields.unit != StockUnit.GRAMS) NumberRow(stringResource(R.string.size_of_one), fields.size, fields.food?.baseUnit ?: "g") { fields.size = it }
    }
    if (fields.food == null) Section(footer = stringResource(R.string.not_food_hint)) { ToggleRow(stringResource(R.string.not_food), fields.notFood) { fields.notFood = it } }
}

@Composable
private fun AddToListScreen(close: () -> Unit) {
    val model = LocalModel.current
    val fields = remember { Fields(null) }
    // the same key when it is sent again: it is added once
    val key = remember { UUID.randomUUID().toString() }
    Screen(stringResource(R.string.shopping_list), {
        BarButton(stringResource(R.string.add), fields.ready) {
            val amount = fields.amount?.takeIf { it > 0 }
            val input = ShoppingItemInput(
                fields.food?.id, fields.name.trim().takeIf { fields.food == null }, fields.unit.takeIf { amount != null }, amount,
                fields.size.takeIf { amount != null && fields.unit != StockUnit.GRAMS }, true.takeIf { fields.notFood && fields.food == null }, key = key,
            )
            if (model.list { model.api.addToList(input) }) close()
        }
    }, close) { Form { RowFields(fields) } }
}

@Composable
private fun ChangeRowScreen(row: ShoppingItem, close: () -> Unit) {
    val model = LocalModel.current
    val fields = remember { Fields(row) }
    Screen(row.name, {
        BarButton(stringResource(R.string.save), fields.ready) {
            val amount = fields.amount?.takeIf { it > 0 }
            val change = ShoppingItemChange(
                fields.food?.id?.takeIf { it != row.food?.id }, fields.name.trim().takeIf { fields.food == null && it != row.name }, fields.unit.takeIf { amount != null }, amount,
                fields.size.takeIf { amount != null && fields.unit != StockUnit.GRAMS }, true.takeIf { amount == null }, fields.notFood.takeIf { fields.food == null },
            )
            if (model.list { model.api.changeOnList(row.id, change) }) close()
        }
    }, close) { Form { RowFields(fields) } }
}

// ---- recipes planned to cook

/** A recipe planned to cook: how much, for when and what is missing; cooked at one tap, moved or changed, and cancelled. */
@Composable
fun PlanRow(plan: PlannedRecipe, named: Boolean, changed: suspend () -> Unit) {
    val model = LocalModel.current
    var changing by remember { mutableStateOf(false) }
    var cancelling by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf(false) }
    val key = remember(plan.id) { UUID.randomUUID().toString() }
    val change = stringResource(R.string.change)
    val cancel = stringResource(R.string.cancel_plan)
    val open = stringResource(R.string.open_recipe)
    TileRow({ changing = true }) {
        val day = plan.day?.let { Days.long(it) } ?: stringResource(R.string.some_day)
        val about = when {
            plan.past -> stringResource(R.string.not_cooked_then)
            plan.missing.isEmpty() -> null
            else -> stringResource(R.string.missing, plan.missing.joinToString(", ") { it.name })
        }
        TitleAndNote(if (named) plan.recipe.name else plan.text, listOfNotNull(day, plan.text.takeIf { named }, about).joinToString(" · "), noteLines = 4)
        AsyncTextButton(stringResource(R.string.cooked)) {
            if (model.attempt {
                val cooked = model.api.cookPlan(plan.id, key)
                model.notice = (listOf(Texts.get(R.string.cooking_done)) + cooked.last.map { Texts.get(R.string.that_was_the_last_one, it) }).joinToString("\n")
            }) {
                model.inventoryChanged()
                changed()
            }
        }
        MenuButton({
            listOfNotNull(
                MenuItem(open, Icons.Outlined.SoupKitchen) { reading = true }.takeIf { named },
                MenuItem(change, Icons.Outlined.Edit) { changing = true },
                MenuItem(cancel, Icons.Outlined.EventBusy, destructive = true) { cancelling = true },
            )
        }, stringResource(R.string.more) + ": " + plan.recipe.name)
    }
    if (reading) Sheet({ reading = false }) { FoodDetailScreen(plan.recipe.id) }
    if (changing) Sheet({ changing = false }) { PlanScreen(plan.recipe.id, plan.recipe.name, plan.amount, plan.portion, plan, changed) { changing = false } }
    if (cancelling) Confirm(stringResource(R.string.cancel_plan_question), cancel, onClose = { cancelling = false }) {
        model.scope.launch {
            if (model.attempt { model.api.cancelPlan(plan.id) }) {
                model.inventoryChanged()
                changed()
            }
        }
    }
}

/** Plans a recipe to be cooked, or changes such a plan: how much of it, on which day or some day, and whether what is missing is bought. */
@Composable
fun PlanScreen(recipe: String, name: String, much: Double, of: String?, plan: PlannedRecipe?, changed: suspend () -> Unit, close: () -> Unit) {
    val model = LocalModel.current
    val key = remember { UUID.randomUUID().toString() }
    var portions by remember { mutableStateOf(emptyList<CookingPortion>()) }
    var amount by remember { mutableStateOf<Double?>(much) }
    var portion by remember { mutableStateOf(of) }
    var day by remember { mutableStateOf(if (plan == null) Days.today() else plan.day.takeIf { !plan.past }) }
    var shopping by remember { mutableStateOf(plan?.shopping ?: true) }
    LaunchedEffect(Unit) {
        portions = model.load { model.api.cookingPlan(recipe, 1.0, null) }?.portions.orEmpty()
        // a portion the recipe has no more is that much of the whole
        if (plan?.portion != null && portions.isNotEmpty() && portions.none { it.key == plan.portion }) {
            portion = null
            amount = plan.share
        }
    }
    Screen(name, {
        BarButton(stringResource(R.string.save), (amount ?: 0.0) > 0) {
            val saved = model.attempt {
                if (plan == null) model.api.plan(PlannedRecipeInput(recipe, amount, portion, day, shopping, key))
                else model.api.changePlan(plan.id, PlannedRecipeChange(amount, portion, day, true.takeIf { day == null }, shopping))
            }
            if (saved) {
                if (plan == null) model.notice = Texts.get(R.string.cooking_planned)
                model.inventoryChanged()
                close()
                changed()
            }
        }
    }, close) {
        Form {
            Section(stringResource(R.string.plan_to_cook), footer = stringResource(R.string.plan_hint)) {
                ShareRows(amount, portion, portions) { value, key ->
                    amount = value
                    portion = key
                }
                ToggleRow(stringResource(R.string.some_day).replaceFirstChar { it.uppercase() }, day == null) { day = if (it) null else Days.today() }
                day?.let { on -> DayRow(stringResource(R.string.day), on) { day = maxOf(it, Days.today()) } }
                ToggleRow(stringResource(R.string.missing_to_list), shopping) { shopping = it }
            }
        }
    }
}

/** Picks one of the user's own recipes. */
@Composable
private fun RecipePicker(close: () -> Unit, picked: (FoodSummary) -> Unit) {
    val model = LocalModel.current
    var recipes by remember { mutableStateOf<List<FoodSummary>?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { recipes = model.load { model.api.ownFoods(FoodKind.RECIPE) } ?: return@LaunchedEffect close() }
    Screen(stringResource(R.string.plan_to_cook), onClose = close) {
        val all = recipes ?: return@Screen Loading()
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            SearchField(query, stringResource(R.string.search)) { query = it }
            Box(Modifier.weight(1f)) {
                Page { tiles(all.filter { it.name.contains(query.trim(), ignoreCase = true) }, { it.id }) { recipe -> TileRow({ picked(recipe) }) { Text(recipe.name) } } }
            }
        }
    }
}
