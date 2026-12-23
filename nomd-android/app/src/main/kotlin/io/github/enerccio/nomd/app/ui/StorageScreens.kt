package io.github.enerccio.nomd.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Kitchen
import androidx.compose.material.icons.outlined.Scale
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.Days
import io.github.enerccio.nomd.app.core.Format
import io.github.enerccio.nomd.app.core.PhotoSource
import io.github.enerccio.nomd.app.core.Texts
import io.github.enerccio.nomd.app.core.grams
import io.github.enerccio.nomd.protocol.Cookware
import io.github.enerccio.nomd.protocol.Storage
import io.github.enerccio.nomd.protocol.StorageInput
import io.github.enerccio.nomd.protocol.StoragePlace
import io.github.enerccio.nomd.protocol.StorageRequest
import io.github.enerccio.nomd.protocol.StorageWeigh
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Where a stored recipe is: the fridge or the freezer, and its container. */
fun storageWhere(storage: Storage): String {
    val place = when (storage.place) {
        StoragePlace.FREEZER -> Texts.get(R.string.freezer)
        StoragePlace.ROOM -> Texts.get(R.string.room_temperature)
        else -> Texts.get(R.string.fridge)
    }
    return storage.cookware?.let { place + " · " + it.name } ?: place
}

/** "640 g left · use by 7 Dec 2026", or that it is past its use-by day. */
fun storageStatus(storage: Storage): String {
    val useBy = storage.useBy
    return listOfNotNull(
        storage.remaining?.let { Texts.get(R.string.left, Format.grams(it)) },
        if (useBy == null) Texts.get(R.string.how_long_it_keeps_is_not_set) else if (storage.expired) Texts.get(R.string.past_its_use_by_day, Days.medium(useBy)) else Texts.get(R.string.use_by, Days.medium(useBy)),
    ).joinToString(" · ")
}

/**
 * The storage of the user's recipe on its page: store it, or where it is, since when, how long it keeps and what is left; weigh what is
 * left, gauge the days with the assistant, eaten up or thrown away. Each change is saved at once.
 */
@Composable
fun StorageSection(recipe: String, storage: Storage?, onChange: (Storage?) -> Unit) {
    val model = LocalModel.current
    val changed by rememberUpdatedState(onChange)
    var pieces by remember { mutableStateOf(emptyList<Cookware>()) }
    var weighing by remember { mutableStateOf(false) }
    var gauging by remember { mutableStateOf(false) }
    var throwing by remember { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { pieces = model.quiet { model.api.cookware() }.orEmpty() }
    if (storage == null) {
        Section(stringResource(R.string.storage), stringResource(R.string.store_it_to_follow_what_is_left_and_how_long)) {
            AsyncRow(stringResource(R.string.store), Icons.Outlined.Kitchen) { model.load { model.api.store(recipe) }?.let { changed(it) } }
        }
        return
    }

    /** Saves the storage with the change: the container and the days as they are now unless changed. */
    fun change(edit: (StorageInput) -> StorageInput) = model.scope.launch {
        val input = edit(StorageInput(storage.cookware?.id, storage.place, storage.madeOn, storage.keepForDays))
        model.load { model.api.changeStorage(recipe, input) }?.let { changed(it) }
    }

    suspend fun close(status: String) {
        if (model.attempt { model.api.closeStorage(recipe, status) }) changed(null)
    }
    Section(stringResource(R.string.storage)) {
        TextLine(storageStatus(storage), if (storage.expired) MaterialTheme.colorScheme.error else secondary, LocalTextStyle.current.copy(fontWeight = if (storage.expired) FontWeight.SemiBold else null))
        CookwarePicker(stringResource(R.string.container), stringResource(R.string.no_container), pieces, storage.cookware?.id) { id -> change { it.copy(cookware = id) } }
        PickerRow(stringResource(R.string.kept_in), listOf(StoragePlace.FRIDGE to stringResource(R.string.fridge), StoragePlace.FREEZER to stringResource(R.string.freezer), StoragePlace.ROOM to stringResource(R.string.room_temperature)), storage.place) { place -> change { it.copy(place = place) } }
        DayRow(stringResource(R.string.made_on), storage.madeOn ?: Days.today()) { day -> change { it.copy(madeOn = day) } }
        val days = storage.keepForDays
        TileRow({ typing = true }) {
            Text(stringResource(R.string.keeps_for), Modifier.weight(1f))
            IconAction(Icons.Filled.Remove, stringResource(R.string.a_day_less), (days ?: 0) > 0) { change { it.copy(keepForDays = (days ?: 0) - 1) } }
            Text(days?.let { stringResource(R.string.days_2, it) } ?: stringResource(R.string.not_set), color = MaterialTheme.colorScheme.primary)
            IconAction(Icons.Filled.Add, stringResource(R.string.a_day_more)) { change { it.copy(keepForDays = (days ?: 0) + 1) } }
        }
        storage.keepForNote?.let { TextLine(it, secondary, MaterialTheme.typography.bodySmall) }
        ActionRow(stringResource(R.string.gauge_with_ai), Icons.Outlined.AutoAwesome) { gauging = true }
        ActionRow(stringResource(R.string.weigh_what_is_left), Icons.Outlined.Scale) { weighing = true }
        AsyncRow(stringResource(R.string.eaten_up), Icons.Outlined.CheckCircle) { close("finished") }
        ActionRow(stringResource(R.string.thrown_away), Icons.Outlined.Delete, destructive = true) { throwing = true }
    }
    if (typing) NumberDialog(stringResource(R.string.keeps_for), stringResource(R.string.days_from_the_day_it_was_made), stringResource(R.string.days), storage.keepForDays?.toDouble(), stringResource(R.string.save), { typing = false }) { days -> change { it.copy(keepForDays = days.roundToInt().coerceIn(0, 730)) } }
    if (weighing) Sheet({ weighing = false }) {
        StorageWeighScreen(recipe, storage) {
            changed(it)
            weighing = false
        }
    }
    if (gauging) Sheet({ gauging = false }) { StorageGaugeScreen(recipe) { changed(it) } }
    if (throwing) Confirm(stringResource(R.string.thrown_away_it_is_no_longer_stored_and_the), stringResource(R.string.thrown_away), onClose = { throwing = false }) { model.scope.launch { close("discarded") } }
}

/** Weighs what is left of a stored recipe: the scale with its container (and lid), or the food alone. */
@Composable
private fun StorageWeighScreen(recipe: String, storage: Storage, weighed: (Storage) -> Unit) {
    val model = LocalModel.current
    var scale by remember { mutableStateOf<Double?>(null) }
    var withLid by remember { mutableStateOf(false) }
    Screen(stringResource(R.string.weigh_what_is_left), {
        BarButton(stringResource(R.string.save), scale != null) { scale?.let { shown -> model.load { model.api.weighStorage(recipe, StorageWeigh(shown, withLid)) }?.let(weighed) } }
    }) {
        Form {
            Section(footer = storage.cookware?.let { stringResource(R.string.weigh_it_in_its_weight_is_taken_off, it.name) }) {
                NumberRow(if (storage.cookware == null) stringResource(R.string.what_is_left) else stringResource(R.string.the_scale_shows), scale, "g") { scale = it }
                if (storage.cookware?.lidWeight != null) ToggleRow(stringResource(R.string.with_the_lid), withLid) { withLid = it }
                scale?.let { ValueRow(stringResource(R.string.the_food_weighs), Format.grams(leftOf(storage, it, withLid))) }
            }
        }
    }
}

/**
 * Gauges with the assistant how long a stored recipe keeps: it opens asking, the assistant may ask how it was cooked and kept, and the user
 * may say it went into the freezer. The assistant sets the days.
 */
@Composable
private fun StorageGaugeScreen(recipe: String, changed: (Storage) -> Unit) {
    val model = LocalModel.current
    var conversation by remember { mutableStateOf(Conversation()) }
    // the first question, asked on opening, is waiting for its answer
    var opening by remember { mutableStateOf(true) }

    suspend fun send(said: Said) = model.turn(said, { conversation }, { conversation = it }) { messages ->
        val answer = model.api.assistantStorage(StorageRequest(recipe, messages))
        changed(answer.storage)
        answer.text
    }
    val question = stringResource(R.string.how_long_does_it_keep)
    LaunchedEffect(Unit) {
        model.scope.launch {
            send(Said(question, emptyList(), emptyList()))
            opening = false
        }
    }
    Screen(stringResource(R.string.gauge_with_ai)) {
        ChatPanel(conversation, stringResource(R.string.how_it_was_cooked_and_kept), photos = false, send = ::send) { if (opening) item { Loading() } }
    }
}

/** The stored recipes: what is in the fridge and the freezer, the expired ones marked; a tap opens the recipe. */
@Composable
fun StoredFoodScreen() {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    var stored by remember { mutableStateOf<List<Storage>?>(null) }

    suspend fun load() {
        model.load { model.api.stored() }?.let { stored = it }
    }
    LaunchedEffect(LocalShown.current) { load() }
    Screen(stringResource(R.string.stored_food)) {
        val shown = stored ?: return@Screen Loading()
        Page(::load) {
            if (shown.isEmpty()) item { Tiles { TextLine(stringResource(R.string.nothing_is_stored_store_a_recipe_on_its_page), secondary) } }
            tiles(shown, { it.id }) { storage ->
                TileRow({ navigator.open { FoodDetailScreen(storage.food) } }) {
                    if (storage.hasPhoto) ServerPhoto(PhotoSource.Food(storage.food))
                    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                        val small = MaterialTheme.typography.bodySmall
                        Text(storage.name)
                        Text(storageWhere(storage), style = small, color = secondary)
                        Text(storageStatus(storage), style = small, color = if (storage.expired) MaterialTheme.colorScheme.error else secondary)
                    }
                }
            }
        }
    }
}
