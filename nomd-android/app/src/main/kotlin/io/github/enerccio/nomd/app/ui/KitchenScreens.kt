package io.github.enerccio.nomd.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Scale
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.Days
import io.github.enerccio.nomd.app.core.Drafts
import io.github.enerccio.nomd.app.core.Format
import io.github.enerccio.nomd.app.core.PhotoSource
import io.github.enerccio.nomd.app.core.Texts
import io.github.enerccio.nomd.app.core.baseUnit
import io.github.enerccio.nomd.app.core.grams
import io.github.enerccio.nomd.app.core.portion
import io.github.enerccio.nomd.protocol.Bytes
import io.github.enerccio.nomd.protocol.Cookware
import io.github.enerccio.nomd.protocol.CookwareAnswer
import io.github.enerccio.nomd.protocol.CookwareInput
import io.github.enerccio.nomd.protocol.CookwareRequest
import io.github.enerccio.nomd.protocol.Stack
import io.github.enerccio.nomd.protocol.StackInput
import io.github.enerccio.nomd.protocol.StackItemInput
import io.github.enerccio.nomd.protocol.Storage
import io.github.enerccio.nomd.protocol.StorageInput
import io.github.enerccio.nomd.protocol.StorageWeigh
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

// ---- supplement stacks

/** The user's supplement stacks: what is taken together, on which days, at what time. */
@Composable
fun StacksScreen() {
    val model = LocalModel.current
    var stacks by remember { mutableStateOf<List<Stack>?>(null) }
    var editing by remember { mutableStateOf<Stack?>(null) }
    var creating by remember { mutableStateOf(false) }

    suspend fun load() {
        model.load { model.api.stacks() }?.let { stacks = it }
    }
    LaunchedEffect(Unit) { load() }
    Screen(stringResource(R.string.supplements), { IconAction(Icons.Filled.AddCircle, stringResource(R.string.new_stack), tint = MaterialTheme.colorScheme.primary) { creating = true } }) {
        val shown = stacks ?: return@Screen Loading()
        Page(::load) {
            if (shown.isEmpty()) item { Tiles { TextLine(stringResource(R.string.no_stacks_a_stack_is_supplements_taken), secondary) } }
            tiles(shown, { it.id }) { stack ->
                val delete = stringResource(R.string.delete)
                val days = if (stack.days.size == 7 || stack.days.isEmpty()) stringResource(R.string.every_day) else stack.days.joinToString(" ") { Days.weekdayShort(it) }
                TileRow({ editing = stack }) {
                    TitleAndNote(stack.name, stack.items.joinToString(", ") { it.food.name } + "\n" + listOfNotNull(days, stack.time, if (stack.autoLog) stringResource(R.string.logs_itself) else null).joinToString(" · "), 4)
                    MenuButton({
                        listOf(MenuItem(delete, Icons.Outlined.Delete, destructive = true) {
                            model.scope.launch {
                                model.attempt { model.api.removeStack(stack.id) }
                                load()
                                model.diaryChanged()
                            }
                        })
                    }, stack.name)
                }
            }
        }
    }
    if (creating || editing != null) {
        val close = {
            creating = false
            editing = null
            model.scope.launch { load() }
            Unit
        }
        Sheet(close) { StackEditorScreen(editing, close) }
    }
}

@Serializable
private data class StackDraft(
    val name: String, val items: List<EditIngredient>, val days: Set<String>, val time: String, val autoLog: Boolean, val from: String?, val to: String?,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StackEditorScreen(stack: Stack?, close: () -> Unit) {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    val key = "stack." + (stack?.id ?: "new")
    var draft by remember {
        mutableStateOf(StackDraft(
            stack?.name.orEmpty(), stack?.items.orEmpty().map { EditIngredient(it.food, it.amount, it.portion) }, (stack?.days ?: Days.weekdays).toSet(), stack?.time.orEmpty(),
            stack?.autoLog == true, stack?.activeFrom?.ifEmpty { null }, stack?.activeTo?.ifEmpty { null },
        ))
    }
    Screen(if (stack == null) stringResource(R.string.new_stack) else stringResource(R.string.stack), {
        BarButton(stringResource(R.string.save), draft.name.isNotBlank() && draft.items.isNotEmpty() && draft.days.isNotEmpty()) {
            val input = StackInput(draft.name, draft.items.map { StackItemInput(it.food.id, it.amount, it.portion) }, Days.weekdays.filter { it in draft.days }, draft.time, draft.autoLog, draft.from.orEmpty(), draft.to.orEmpty())
            if (model.attempt { if (stack != null) model.api.changeStack(stack.id, input) else model.api.createStack(input) }) {
                Drafts.remove(key)
                model.diaryChanged()
                close()
            }
        }
    }, onClose = {
        Drafts.remove(key)
        close()
    }) {
        Form {
            KeepsDraft(key, draft.name, draft) { draft = it }
            Tiles { TextRow(stringResource(R.string.name_morning_evening), draft.name, capitalize = true) { draft = draft.copy(name = it) } }
            Section(stringResource(R.string.supplements)) {
                draft.items.forEachIndexed { index, item ->
                    TileRow({
                        navigator.open {
                            PickAmountScreen(item.food, item.amount, item.portion) { amount, portion ->
                                draft = draft.copy(items = draft.items.mapIndexed { i, old -> if (i == index) old.copy(amount = amount, portion = portion) else old })
                                navigator.close()
                            }
                        }
                    }) {
                        Text(item.food.name, Modifier.weight(1f))
                        Text(Format.number(item.amount) + " " + (item.food.portion(item.portion)?.name ?: item.food.baseUnit), color = secondary)
                        IconAction(Icons.Outlined.Delete, stringResource(R.string.remove), tint = secondary) { draft = draft.copy(items = draft.items.filterIndexed { i, _ -> i != index }) }
                    }
                }
                val title = stringResource(R.string.supplement)
                ActionRow(stringResource(R.string.add), Icons.Filled.Add) {
                    navigator.open { FoodSearchScreen(SearchMode.Pick(title) { food, amount, portion -> draft = draft.copy(items = draft.items + EditIngredient(food, amount, portion)) }, navigator::close) }
                }
            }
            Section(stringResource(R.string.text_when)) {
                FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(6.dp)) {
                    Days.weekdays.forEach { day ->
                        val on = day in draft.days
                        FilterChip(on, { draft = draft.copy(days = if (on) draft.days - day else draft.days + day) }, { Text(Days.weekdayShort(day)) })
                    }
                }
                TimeRow(stringResource(R.string.time), draft.time) { draft = draft.copy(time = it) }
                ToggleRow(stringResource(R.string.logs_itself_2), draft.autoLog) { draft = draft.copy(autoLog = it) }
                OptionalDayRows(stringResource(R.string.active_from), draft.from, stringResource(R.string.first_day)) { draft = draft.copy(from = it) }
                OptionalDayRows(stringResource(R.string.active_to), draft.to, stringResource(R.string.last_day)) { draft = draft.copy(to = it) }
            }
        }
    }
}

// ---- kitchenware

private enum class CookwareSheet { NEW, PHOTO }

@Composable
fun CookwareScreen() {
    val model = LocalModel.current
    var pieces by remember { mutableStateOf<List<Cookware>?>(null) }
    var editing by remember { mutableStateOf<Cookware?>(null) }
    var sheet by remember { mutableStateOf<CookwareSheet?>(null) }

    suspend fun load() {
        model.load { model.api.cookware() }?.let { pieces = it }
    }
    LaunchedEffect(Unit) { load() }
    Screen(stringResource(R.string.kitchenware), {
        val new = stringResource(R.string.new_piece)
        val photo = stringResource(R.string.from_a_photo)
        MenuButton({ listOf(MenuItem(new, Icons.Filled.Add) { sheet = CookwareSheet.NEW }, MenuItem(photo, Icons.Outlined.PhotoCamera) { sheet = CookwareSheet.PHOTO }) }, stringResource(R.string.add), Icons.Filled.AddCircle, tint = MaterialTheme.colorScheme.primary)
    }) {
        val shown = pieces ?: return@Screen Loading()
        Page(::load) {
            if (shown.isEmpty()) item { Tiles { TextLine(stringResource(R.string.your_pots_pans_bowls_and_boxes_with_their), secondary) } }
            tiles(shown, { it.id }) { piece ->
                val delete = stringResource(R.string.delete)
                TileRow({ editing = piece }) {
                    if (piece.hasPhoto) ServerPhoto(PhotoSource.Cookware(piece.id))
                    TitleAndNote(piece.name, cookwareWeights(piece))
                    MenuButton({
                        listOf(MenuItem(delete, Icons.Outlined.Delete, destructive = true) {
                            model.scope.launch {
                                model.attempt { model.api.removeCookware(piece.id) }
                                load()
                            }
                        })
                    }, piece.name)
                }
            }
        }
    }
    val piece = editing
    if (piece != null || sheet != null) {
        val close = {
            editing = null
            sheet = null
            model.scope.launch { load() }
            Unit
        }
        Sheet(close) { if (sheet == CookwareSheet.PHOTO) CookwareFromPhotoScreen(close) else CookwareEditorScreen(piece, close) }
    }
}

/** "empty 1120 g · lid 330 g". */
private fun cookwareWeights(piece: Cookware): String =
    listOfNotNull(piece.emptyWeight?.let { Texts.get(R.string.empty, Format.grams(it)) }, piece.lidWeight?.let { Texts.get(R.string.lid, Format.grams(it)) }).joinToString(" · ")

/** A piece of the kitchenware, or none. */
@Composable
fun CookwarePicker(title: String, none: String, pieces: List<Cookware>, piece: String?, onPick: (String?) -> Unit) {
    PickerRow(title, listOf<Pair<String?, String>>(null to none) + pieces.map { it.id to listOf(it.name, cookwareWeights(it)).filter { part -> part.isNotEmpty() }.joinToString(" · ") }, piece, onPick = onPick)
}

/** The fields kept while they are not saved (new photos are not). */
@Serializable
private data class CookwareDraft(val name: String, val empty: Double?, val lid: Double?, val kept: List<String>)

@Composable
private fun CookwareEditorScreen(piece: Cookware?, close: () -> Unit) {
    val model = LocalModel.current
    val key = "cookware." + (piece?.id ?: "new")
    var draft by remember { mutableStateOf(CookwareDraft(piece?.name.orEmpty(), piece?.emptyWeight, piece?.lidWeight, piece?.photos.orEmpty())) }
    var photos by remember { mutableStateOf(emptyList<Bytes>()) }
    Screen(if (piece == null) stringResource(R.string.new_piece) else stringResource(R.string.piece), {
        BarButton(stringResource(R.string.save), draft.name.isNotBlank()) {
            val removed = piece?.photos.orEmpty().filter { it !in draft.kept }
            val input = CookwareInput(draft.name, draft.empty, draft.lid, photos = photos.ifEmpty { null }, removePhotos = removed.ifEmpty { null })
            if (model.attempt { if (piece != null) model.api.changeCookware(piece.id, input) else model.api.createCookware(input) }) {
                piece?.let { model.forgetPhoto(PhotoSource.Cookware(it.id)) }
                Drafts.remove(key)
                close()
            }
        }
    }, onClose = {
        Drafts.remove(key)
        close()
    }) {
        Form {
            KeepsDraft(key, draft.name, draft) { draft = it }
            Section {
                TextRow(stringResource(R.string.name), draft.name, capitalize = true) { draft = draft.copy(name = it) }
                NumberRow(stringResource(R.string.empty_weight), draft.empty, "g") { draft = draft.copy(empty = it) }
                NumberRow(stringResource(R.string.lid_weight), draft.lid, "g") { draft = draft.copy(lid = it) }
            }
            Section(footer = stringResource(R.string.with_the_lid_and_without_say_the_first_is)) {
                PhotoStrip(photos, if (piece == null) emptyList() else draft.kept.map { PhotoSource.CookwarePhoto(piece.id, it) }, { source ->
                    draft = draft.copy(kept = draft.kept.filterNot { it == (source as PhotoSource.CookwarePhoto).photo })
                }) { index -> photos = photos.filterIndexed { i, _ -> i != index } }
                PhotoRow(stringResource(R.string.add_photos)) { photos = photos + it }
            }
        }
    }
}

/** A piece from photos of it on the scale (with the lid and without, say) and its weights in words; the model saves it with the photos. */
@Composable
private fun CookwareFromPhotoScreen(close: () -> Unit) {
    val model = LocalModel.current
    var photos by remember { mutableStateOf(emptyList<Bytes>()) }
    var text by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf<CookwareAnswer?>(null) }
    Screen(stringResource(R.string.from_a_photo), onClose = close) {
        Form {
            Section(footer = stringResource(R.string.best_on_the_kitchen_scale_only_weights_the)) {
                PhotoStrip(photos) { index -> photos = photos.filterIndexed { i, _ -> i != index } }
                PhotoRow(stringResource(R.string.photos_of_the_empty_piece)) { photos = photos + it }
                TextRow(stringResource(R.string.its_weights_with_the_lid_1450_g_without_1120), text, 1..4) { text = it }
                AsyncRow(stringResource(R.string.read_the_piece), Icons.Outlined.AutoAwesome, photos.isNotEmpty()) {
                    model.load { model.api.assistantCookware(CookwareRequest(text.ifBlank { null }, photos = photos)) }?.let { answer = it }
                }
            }
            answer?.let {
                Tiles {
                    Markdown(it.text, Modifier.padding(rowPadding))
                    it.saved.forEach { piece ->
                        TileRow {
                            if (piece.hasPhoto) ServerPhoto(PhotoSource.Cookware(piece.id))
                            TitleAndNote(piece.name, cookwareWeights(piece))
                        }
                    }
                }
            }
        }
    }
}

// ---- weighing

/** What the food in a pot weighs: the scale less the pot (and its lid). */
@Stable
class Weighing {
    var pieces by mutableStateOf(emptyList<Cookware>())
    var piece by mutableStateOf<String?>(null)
    var scale by mutableStateOf<Double?>(null)
    var withLid by mutableStateOf(false)
    val chosen: Cookware? get() = pieces.firstOrNull { it.id == piece }
    val result: Double? get() = scale?.let { maxOf(0.0, it - (chosen?.emptyWeight ?: 0.0) - if (withLid) chosen?.lidWeight ?: 0.0 else 0.0) }
}

@Composable
private fun WeighCalculator(weighing: Weighing) {
    val model = LocalModel.current
    LaunchedEffect(Unit) { weighing.pieces = model.quiet { model.api.cookware() }.orEmpty() }
    Section(footer = if (weighing.pieces.isEmpty()) stringResource(R.string.add_your_pots_in_kitchenware_to_weigh_in_them) else null) {
        CookwarePicker(stringResource(R.string.pot), stringResource(R.string.none), weighing.pieces, weighing.piece) { weighing.piece = it }
        weighing.chosen?.takeIf { it.hasPhoto }?.let { TileRow { ZoomablePhoto(PhotoSource.Cookware(it.id), 72.dp) } }
        NumberRow(stringResource(R.string.the_scale_shows), weighing.scale, "g") { weighing.scale = it }
        if (weighing.chosen?.lidWeight != null) ToggleRow(stringResource(R.string.with_the_lid), weighing.withLid) { weighing.withLid = it }
        ValueRow(stringResource(R.string.the_food_weighs), Format.grams(weighing.result))
    }
}

/** The calculator alone (More): what the food weighs, which can be set as what is left of a stored recipe (moved into the piece weighed). */
@Composable
fun WeighToolScreen() {
    val model = LocalModel.current
    val weighing = remember { Weighing() }
    var stored by remember { mutableStateOf(emptyList<Storage>()) }
    var recipe by remember { mutableStateOf<String?>(null) }
    var done by remember(weighing.piece, weighing.scale, weighing.withLid) { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { stored = model.quiet { model.api.stored() }.orEmpty() }
    Screen(stringResource(R.string.weighing)) {
        Form {
            WeighCalculator(weighing)
            if (stored.isNotEmpty()) Section(footer = done ?: stringResource(R.string.the_stored_recipe_is_now_in_the_pot_picked)) {
                PickerRow(stringResource(R.string.what_is_left_of), listOf<Pair<String?, String>>(null to stringResource(R.string.none)) + stored.map { it.food to it.name }, recipe) { recipe = it }
                AsyncRow(stringResource(R.string.set_what_is_left), Icons.Outlined.Scale, recipe != null && weighing.scale != null) {
                    val storage = stored.firstOrNull { it.food == recipe } ?: return@AsyncRow
                    model.load {
                        model.api.changeStorage(storage.food, StorageInput(weighing.piece, storage.place, storage.madeOn, storage.keepForDays))
                        model.api.weighStorage(storage.food, StorageWeigh(weighing.scale!!, weighing.withLid))
                    }?.let { now ->
                        done = storageStatus(now)
                        model.quiet { model.api.stored() }?.let { stored = it }
                    }
                }
            }
        }
    }
}

/** The calculator for a recipe's final weight. */
@Composable
fun WeighScreen(use: (Double) -> Unit) {
    val weighing = remember { Weighing() }
    Screen(stringResource(R.string.weighed_in_a_pot), { BarButton(stringResource(R.string.use), weighing.result != null) { weighing.result?.let(use) } }) { Form { WeighCalculator(weighing) } }
}
