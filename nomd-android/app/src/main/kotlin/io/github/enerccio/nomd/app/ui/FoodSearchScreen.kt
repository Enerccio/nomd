package io.github.enerccio.nomd.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.Days
import io.github.enerccio.nomd.app.core.Format
import io.github.enerccio.nomd.app.core.grams
import io.github.enerccio.nomd.app.core.startAmount
import io.github.enerccio.nomd.app.core.summary
import io.github.enerccio.nomd.protocol.EntryInput
import io.github.enerccio.nomd.protocol.FoodKind
import io.github.enerccio.nomd.protocol.FoodSummary
import io.github.enerccio.nomd.protocol.MealGroup
import io.github.enerccio.nomd.protocol.StockItem
import io.github.enerccio.nomd.protocol.Storage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What a food is searched for. */
sealed interface SearchMode {
    /** To log it on a day. */
    data class Log(val day: String, val group: String?, val groups: List<MealGroup>) : SearchMode

    /** Picks a food with an amount; with [creates], a new food (by hand or from label photos) can be made and picked. */
    data class Pick(val title: String, val creates: Boolean = false, val picked: (FoodSummary, Double, String?) -> Unit) : SearchMode

    /** Picks the food that replaces the food of [count] diary entries (each keeps its weight): no amount is asked. */
    data class Replace(val count: Int, val picked: (FoodSummary) -> Unit) : SearchMode

    /** Picks a food only, no amount (a recipe's frying oil). */
    data class Choose(val title: String, val picked: (FoodSummary) -> Unit) : SearchMode
}

/** A field words are searched in. */
@Composable
fun SearchField(text: String, hint: String, focus: FocusRequester? = null, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        text, onChange, modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).then(if (focus != null) Modifier.focusRequester(focus) else Modifier),
        placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) }, leadingIcon = { Icon(Icons.Filled.Search, null) },
        trailingIcon = { if (text.isNotEmpty()) IconAction(Icons.Filled.Close, stringResource(R.string.clear)) { onChange("") } }, singleLine = true, shape = CircleShape,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions { keyboard?.hide() },
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = LocalMeaning.current.tile, unfocusedContainerColor = LocalMeaning.current.tile, unfocusedBorderColor = Color.Transparent,
        ),
    )
}

/** Finds a food by its words or its barcode: to log it on a day, or to pick it (an ingredient, an item of a stack). */
@Composable
fun FoodSearchScreen(mode: SearchMode, close: () -> Unit) {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    val focus = remember { FocusRequester() }
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<FoodSummary>()) }
    var recent by remember { mutableStateOf(emptyList<FoodSummary>()) }
    var searching by remember { mutableStateOf(false) }
    // the search could not reach the server: the foods logged before are searched instead
    var offline by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    var barcode by remember { mutableStateOf<String?>(null) }
    // logging finds recipes past their use-by day (or thrown away) only when asked to
    var showExpired by rememberSaveable { mutableStateOf(false) }
    val logs = mode is SearchMode.Log

    /** A food tapped: replacing takes it at once, the others ask for its amount. */
    fun choose(food: FoodSummary) {
        when (mode) {
            is SearchMode.Log -> navigator.open { AddEntryScreen(food, mode.day, mode.group.orEmpty(), mode.groups, close) }
            is SearchMode.Pick -> navigator.open {
                PickAmountScreen(food) { amount, portion ->
                    navigator.close()
                    close()
                    mode.picked(food, amount, portion)
                }
            }
            is SearchMode.Replace -> {
                close()
                mode.picked(food)
            }
            is SearchMode.Choose -> {
                close()
                mode.picked(food)
            }
        }
    }

    fun scanned(code: String) = model.scope.launch {
        query = ""
        barcode = code
        searching = true
        try {
            results = model.load { model.api.barcode(code) } ?: return@launch
            // in none of the databases here: Open Food Facts is asked by the server
            if (results.isEmpty()) results = listOfNotNull(model.quiet { model.api.findBarcode(code) }?.food)
            results.singleOrNull()?.let { choose(it) }
        } finally {
            searching = false
        }
    }
    LaunchedEffect(Unit) {
        // the user's own foods they logged before (the databases' come by searching)
        recent = model.quiet { model.api.ownFoods() }.orEmpty().filter { it.lastAmount != null }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(query, showExpired) {
        val words = query.trim().ifEmpty {
            if (barcode == null) results = emptyList()
            return@LaunchedEffect
        }
        barcode = null
        delay(350)
        searching = true
        try {
            results = model.api.search(words, hideExpired = logs && !showExpired)
            offline = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (model.offline) {
                // no connection: the foods logged before with those words
                offline = true
                results = recent.filter { food -> words.split(' ').all { it.isEmpty() || food.name.contains(it, ignoreCase = true) } }
            } else {
                model.report(e)
            }
        } finally {
            searching = false
        }
    }
    val title = when (mode) {
        is SearchMode.Log -> stringResource(R.string.add_food)
        is SearchMode.Pick -> mode.title
        is SearchMode.Replace -> stringResource(R.string.replace_food)
        is SearchMode.Choose -> mode.title
    }
    Screen(title, { IconAction(Icons.Outlined.QrCodeScanner, stringResource(R.string.scan_a_barcode)) { scanning = true } }) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            SearchField(query, stringResource(R.string.search_foods), focus) { query = it }
            Box(Modifier.weight(1f)) {
                val before = query.isEmpty() && barcode == null
                // a stored recipe past its use-by day only when asked for; the server leaves out the eaten-up and thrown-away ones
                val shown = (if (before) recent else results).filter { !logs || showExpired || it.storage?.expired != true }
                Page {
                    val hints = buildList<@Composable () -> String> {
                        if (offline || model.offline && query.isEmpty()) add { stringResource(R.string.no_connection_to_the_server_only_the_foods) }
                        if (mode is SearchMode.Replace) add {
                            if (mode.count == 1) stringResource(R.string.the_entry_gets_the_food_you_pick_instead_of)
                            else stringResource(R.string.entries_get_the_food_you_pick_instead_of, mode.count)
                        }
                        barcode?.let { code ->
                            if (results.isEmpty() && !searching) add { stringResource(R.string.no_food_has_the_barcode_make_it_from_photos, code) }
                        }
                    }
                    hints.forEach { hint ->
                        item { Tiles { TextLine(hint(), secondary) } }
                        gap()
                    }
                    if (before && shown.isNotEmpty()) item { SectionHeader(stringResource(R.string.logged_before)) }
                    tiles(shown, { it.id }) { food -> FoodRow(food) { choose(food) } }
                    if (shown.isNotEmpty()) gap()
                    if (logs) item { Tiles { ToggleRow(stringResource(R.string.show_expired_and_eaten_up_recipes), showExpired) { showExpired = it } } }
                    if (mode is SearchMode.Pick && mode.creates) item {
                        Section(footer = stringResource(R.string.the_new_food_is_saved_among_your_foods_and)) {
                            ActionRow(stringResource(R.string.new_food), Icons.Filled.Add) {
                                val name = query.trim()
                                val code = barcode.orEmpty()
                                navigator.open {
                                    FoodEditorScreen(null, FoodKind.FOOD, name, code, navigator::close) {
                                        navigator.close()
                                        choose(it.summary)
                                    }
                                }
                            }
                            ActionRow(stringResource(R.string.new_food_from_label_photos), Icons.Outlined.PhotoCamera) {
                                navigator.open {
                                    FoodsFromPhotosScreen(navigator::close) {
                                        navigator.close()
                                        choose(it)
                                    }
                                }
                            }
                        }
                    }
                }
                Searching(searching)
            }
        }
    }
    if (scanning) CodeScanner(false, { scanning = false }) { scanned(it) }
}

/** Logs a food: the amount, the meal and the time. */
@Composable
fun AddEntryScreen(food: FoodSummary, day: String, startGroup: String, groups: List<MealGroup>, done: () -> Unit) {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    val start = remember { food.startAmount }
    var amount by remember { mutableStateOf<Double?>(start.first) }
    var portion by remember { mutableStateOf(start.second) }
    var group by remember { mutableStateOf(startGroup) }
    var time by remember { mutableStateOf("") }
    var planned by remember { mutableStateOf(false) }
    // a stored recipe logged by weighing what is left: the amount is what the scale shows
    var byRemaining by remember { mutableStateOf(false) }
    var scale by remember { mutableStateOf<Double?>(null) }
    var withLid by remember { mutableStateOf(false) }
    // what is at home of the food
    var stock by remember { mutableStateOf(emptyList<StockItem>()) }
    var fromStock by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { if (food.kind != FoodKind.RECIPE) stock = model.quiet { model.api.foodStock(food.id) }?.items.orEmpty() }
    val storage = food.storage
    val left = if (storage == null) null else scale?.let { leftOf(storage, it, withLid) }
    val eaten = storage?.remaining?.let { before -> left?.let { before - it } }
    Screen(stringResource(R.string.log), {
        BarButton(stringResource(R.string.log), if (byRemaining) (eaten ?: 0.0) > 0 else (amount ?: 0.0) > 0) {
            val meal = group.ifEmpty { null }
            val at = time.ifEmpty { null }
            val logged = model.attempt {
                if (byRemaining) model.api.logRemaining(day, EntryInput(food.id, scale!!, mealGroup = meal, time = at, withLid = withLid))
                else model.logged(model.api.addEntry(day, EntryInput(food.id, amount!!, portion, meal, at, true.takeIf { planned || Days.isAhead(day) }, fromStock = false.takeIf { !fromStock }), food))
            }
            if (logged) {
                model.diaryChanged()
                model.inventoryChanged()
                done()
            }
        }
    }) {
        Form {
            Section {
                LinkRowOfFood(food) { navigator.open { FoodDetailScreen(food.id) } }
                if (storage != null) {
                    TileRow { TitleAndNote(storageWhere(storage), storageStatus(storage), noteColor = if (storage.expired) MaterialTheme.colorScheme.error else secondary) }
                    if (storage.remaining != null) ToggleRow(stringResource(R.string.weigh_what_is_left), byRemaining) { byRemaining = it }
                }
            }
            if (byRemaining && storage != null) {
                Section(footer = if (left != null && eaten != null) stringResource(R.string.left_so_eaten, Format.grams(left), Format.grams(maxOf(0.0, eaten)))
                    else stringResource(R.string.weigh_what_is_left_in_its_container_instead)) {
                    NumberRow(if (storage.cookware == null) stringResource(R.string.what_is_left) else stringResource(R.string.the_scale_shows), scale, "g") { scale = it }
                    if (storage.cookware?.lidWeight != null) ToggleRow(stringResource(R.string.with_the_lid), withLid) { withLid = it }
                }
            } else {
                AmountSection(food, amount, portion, { amount = it }) { portion = it }
                if (stock.isNotEmpty()) StockPortions(food, stock, fromStock, { fromStock = it }) {
                    portion = null
                    amount = it
                }
            }
            Section {
                // the day, as it may not be today (a food's Log goes to the day the diary is on)
                ValueRow(stringResource(R.string.day), dayTitle(day, LocalModel.current.today))
                GroupRow(groups, group) { group = it }
                TimeRow(stringResource(R.string.time), time) { time = it }
                if (!byRemaining) PlannedRow(planned, Days.isAhead(day)) { planned = it }
            }
        }
    }
}

/** A food whose page the row opens. */
@Composable
private fun LinkRowOfFood(food: FoodSummary, onClick: () -> Unit) {
    TileRow(onClick) {
        FoodParts(food, picked = true)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.values_and_details), tint = secondary)
    }
}

/** What is left by the scale: less the container (and its lid), the whole of it without one. */
internal fun leftOf(storage: Storage, scale: Double, withLid: Boolean): Double {
    val piece = storage.cookware ?: return maxOf(0.0, scale)
    return maxOf(0.0, scale - (piece.emptyWeight ?: 0.0) - if (withLid) piece.lidWeight ?: 0.0 else 0.0)
}

/** An amount of a food to pick (an ingredient, a supplement of a stack). */
@Composable
fun PickAmountScreen(food: FoodSummary, startAmount: Double? = null, startPortion: String? = null, picked: (Double, String?) -> Unit) {
    val start = remember { if (startAmount == null) food.startAmount else startAmount to startPortion }
    var amount by remember { mutableStateOf<Double?>(start.first) }
    var portion by remember { mutableStateOf(start.second) }
    Screen(stringResource(R.string.amount), { BarButton(stringResource(R.string.done), (amount ?: 0.0) > 0) { amount?.let { picked(it, portion) } } }) {
        Form {
            Tiles { TileRow { FoodParts(food) } }
            AmountSection(food, amount, portion, { amount = it }) { portion = it }
        }
    }
}
