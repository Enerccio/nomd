package io.github.enerccio.nomd.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.Days
import io.github.enerccio.nomd.app.core.Drafts
import io.github.enerccio.nomd.app.core.Format
import io.github.enerccio.nomd.app.core.PhotoSource
import io.github.enerccio.nomd.app.core.StockText
import io.github.enerccio.nomd.app.core.amountText
import io.github.enerccio.nomd.app.core.portion
import io.github.enerccio.nomd.protocol.Activity
import io.github.enerccio.nomd.protocol.Biometric
import io.github.enerccio.nomd.protocol.BiometricInput
import io.github.enerccio.nomd.protocol.BundleChange
import io.github.enerccio.nomd.protocol.Bytes
import io.github.enerccio.nomd.protocol.DayChange
import io.github.enerccio.nomd.protocol.DiaryEntry
import io.github.enerccio.nomd.protocol.EntryBundle
import io.github.enerccio.nomd.protocol.EntryChange
import io.github.enerccio.nomd.protocol.EntryCopy
import io.github.enerccio.nomd.protocol.EntryReplace
import io.github.enerccio.nomd.protocol.EntryUnbundle
import io.github.enerccio.nomd.protocol.Exercise
import io.github.enerccio.nomd.protocol.ExerciseInput
import io.github.enerccio.nomd.protocol.FoodKind
import io.github.enerccio.nomd.protocol.MealGroup
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
private data class EntryDraft(val amount: Double?, val portion: String?, val group: String, val time: String, val planned: Boolean)

/** An entry of the diary: its amount, meal and time, and what else is done with it. */
@Composable
fun EntryEditScreen(entry: DiaryEntry, groups: List<MealGroup>, today: String?, close: () -> Unit) {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    val key = "entry." + entry.id
    var draft by remember { mutableStateOf(EntryDraft(entry.amount, entry.portion, entry.mealGroup.orEmpty(), entry.time.orEmpty(), entry.planned == true)) }
    var fromStock by remember { mutableStateOf(entry.notFromStock != true) }
    // the food is at home, so the entry can take from it
    var atHome by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (entry.food.kind != FoodKind.RECIPE && !model.waiting(entry)) atHome = !model.quiet { model.api.foodStock(entry.food.id) }?.items.isNullOrEmpty()
    }
    Screen(stringResource(R.string.entry), onClose = {
        Drafts.remove(key)
        close()
    }, actions = {
        BarButton(stringResource(R.string.save), (draft.amount ?: 0.0) > 0) {
            val change = EntryChange(draft.amount, draft.portion.orEmpty(), draft.time, draft.group, draft.planned)
            if (model.attempt { model.logged(model.api.changeEntry(entry.id, change)) }) {
                if (fromStock == (entry.notFromStock == true)) model.attempt { model.api.setFromStock(entry.id, fromStock) }
                model.inventoryChanged()
                Drafts.remove(key)
                close()
            }
        }
    }) {
        Form {
            KeepsDraft(key, entry.food.name, draft) { draft = it }
            Tiles { FoodRow(entry.food) { navigator.open { FoodDetailScreen(entry.food.id) } } }
            AmountSection(entry.food, draft.amount, draft.portion, { draft = draft.copy(amount = it) }) { draft = draft.copy(portion = it) }
            val taken = entry.stock.orEmpty()
            if (atHome || taken.isNotEmpty()) Section {
                if (taken.isNotEmpty()) TextLine(stringResource(R.string.from_the_inventory, StockText.taken(taken, entry.food)), secondary)
                ToggleRow(stringResource(R.string.take_from_the_inventory), fromStock) { fromStock = it }
            }
            Section {
                GroupRow(groups, draft.group) { draft = draft.copy(group = it) }
                TimeRow(stringResource(R.string.time), draft.time) { draft = draft.copy(time = it) }
                PlannedRow(draft.planned, Days.isAhead(entry.day)) { planned ->
                    // eaten now: the time is now on today, to be changed if it was earlier
                    val now = !planned && draft.planned && entry.day == Days.today()
                    draft = draft.copy(planned = planned, time = if (now) Days.timeNow() else draft.time)
                }
            }
            Section {
                LinkRow(stringResource(R.string.the_food)) { navigator.open { FoodDetailScreen(entry.food.id) } }
                LinkRow(stringResource(R.string.copy_to_another_day_or_meal)) { navigator.open { CopyEntriesScreen(listOf(entry.id), entry.day, entry.mealGroup.orEmpty(), groups, close) } }
                if (today != null && today != entry.day) {
                    // into a meal of today at once; the day shown stays
                    CopyToToday(stringResource(R.string.copy_to_today), entry, today, groups, false, close)
                    CopyToToday(stringResource(R.string.copy_to_today_as_planned), entry, today, groups, true, close)
                }
                LinkRow(stringResource(R.string.replace_food_2)) {
                    navigator.open {
                        FoodSearchScreen(SearchMode.Replace(1) { food ->
                            model.scope.launch { if (model.attempt { model.api.replaceFood(EntryReplace(listOf(entry.id), food.id)) }) close() }
                        }, navigator::close)
                    }
                }
                AsyncRow(stringResource(R.string.delete), destructive = true) {
                    if (model.attempt { model.api.removeEntry(entry.id) }) {
                        Drafts.remove(key)
                        close()
                    }
                }
            }
        }
    }
}

@Composable
private fun CopyToToday(title: String, entry: DiaryEntry, today: String, groups: List<MealGroup>, planned: Boolean, close: () -> Unit) {
    val model = LocalModel.current
    var open by remember { mutableStateOf(false) }
    val other = stringResource(R.string.other)
    Box {
        LinkRow(title) { open = true }
        Menu(open, { open = false }) {
            (groups.filter { it.key.isNotEmpty() } + MealGroup("", other)).map { target ->
                MenuItem(target.name) {
                    model.scope.launch {
                        if (model.attempt { model.logged(model.api.copyEntries(EntryCopy(listOf(entry.id), today, target.key, true.takeIf { planned }))) }) close()
                    }
                }
            }
        }
    }
}

/** Copies entries to a meal of another day (or this one): the day and the meal, the entries' own at first. */
@Composable
fun CopyEntriesScreen(entries: List<String>, day: String, group: String, groups: List<MealGroup>, close: () -> Unit) {
    val model = LocalModel.current
    var to by remember { mutableStateOf(day) }
    var meal by remember { mutableStateOf(group) }
    var planned by remember { mutableStateOf(false) }
    Screen(if (entries.size == 1) stringResource(R.string.copy_the_entry) else stringResource(R.string.copy_the_meal), {
        BarButton(stringResource(R.string.copy)) { if (model.attempt { model.logged(model.api.copyEntries(EntryCopy(entries, to, meal, true.takeIf { planned }))) }) close() }
    }) {
        Form {
            Section {
                DayRow(stringResource(R.string.day), to) { to = it }
                GroupRow(groups, meal) { meal = it }
                PlannedRow(planned, Days.isAhead(to)) { planned = it }
            }
        }
    }
}

/** A group of foods of a meal: its name and which of the meal's foods are in it. A new group starts with the foods chosen; a food of another group brings that group in. */
@Composable
fun BundleEditScreen(day: String, meal: List<DiaryEntry>, key: String?, original: List<String>, originalName: String, close: () -> Unit) {
    val model = LocalModel.current
    var chosen by remember { mutableStateOf(original.toSet()) }
    var name by remember { mutableStateOf(originalName) }
    Screen(if (key == null) stringResource(R.string.group_foods) else stringResource(R.string.group), {
        BarButton(stringResource(R.string.save), chosen.size >= 2) {
            val saved = model.attempt {
                val ids = meal.map { it.id }.filter { it in chosen }
                val removed = original.filterNot { it in chosen }
                if (key != null && removed.isNotEmpty()) model.api.unbundleEntries(day, EntryUnbundle(removed))
                if (key == null || ids.any { it !in original }) model.api.bundleEntries(day, EntryBundle(ids, name))
                else if (name != originalName) model.api.renameBundle(day, key, BundleChange(name))
            }
            if (saved) close()
        }
    }) {
        Form {
            Tiles { TextRow(stringResource(R.string.name_optional_e_g_salad), name, capitalize = true) { name = it } }
            Section(stringResource(R.string.foods_of_the_meal), if (chosen.size < 2) stringResource(R.string.a_group_needs_two_foods_of_the_meal) else null) {
                meal.forEach { entry ->
                    val other = if (entry.bundle != null && entry.bundle != key) entry.bundleName ?: stringResource(R.string.group) else null
                    ToggleRow(entry.food.name, entry.id in chosen, listOfNotNull(entry.amountText, other).joinToString(" · ")) { chosen = if (it) chosen + entry.id else chosen - entry.id }
                }
            }
            if (key != null) Tiles { AsyncRow(stringResource(R.string.disband_the_group), destructive = true) { if (model.attempt { model.api.disbandBundle(day, key) }) close() } }
        }
    }
}

// ---- the note and the opinion

@Composable
fun NoteEditScreen(day: String, start: String, close: () -> Unit) {
    val model = LocalModel.current
    val key = "note.$day"
    var note by remember { mutableStateOf(start) }
    Screen(stringResource(R.string.note), onClose = {
        Drafts.remove(key)
        close()
    }, actions = {
        BarButton(stringResource(R.string.save)) {
            if (model.attempt { model.api.changeDay(day, DayChange(note = note)) }) {
                Drafts.remove(key)
                close()
            }
        }
    }) {
        Form {
            KeepsDraft(key, "", note) { note = it }
            Tiles { TextRow(stringResource(R.string.a_note_of_the_day), note, 5..14) { note = it } }
        }
    }
}

/** What the user tells the evaluator about the day: kept on it, and the day evaluated with it at once if they want ([evaluate] closes the screen too). */
@Composable
fun OpinionEditScreen(day: String, start: String, canEvaluate: Boolean, close: () -> Unit, evaluate: () -> Unit) {
    val model = LocalModel.current
    val key = "opinion.$day"
    var opinion by remember { mutableStateOf(start) }

    suspend fun save(then: () -> Unit) {
        if (!model.attempt { model.api.changeDay(day, DayChange(opinion = opinion)) }) return
        Drafts.remove(key)
        then()
    }
    Screen(stringResource(R.string.my_opinion), onClose = {
        Drafts.remove(key)
        close()
    }, actions = { BarButton(stringResource(R.string.save)) { save(close) } }) {
        Form {
            KeepsDraft(key, "", opinion) { opinion = it }
            Section(footer = stringResource(R.string.tell_the_evaluator_how_you_see_the_day_why)) {
                TextRow(stringResource(R.string.my_opinion), opinion, 5..14) { opinion = it }
            }
            Tiles { AsyncRow(stringResource(R.string.save_and_evaluate), Icons.Outlined.AutoAwesome, canEvaluate) { save(evaluate) } }
        }
    }
}

// ---- exercise and measurements

@Serializable
private data class ExerciseDraft(val activity: Activity?, val minutes: Double?, val energy: Double?, val time: String)

@Composable
fun ExerciseEditScreen(day: String, exercise: Exercise?, close: () -> Unit) {
    val model = LocalModel.current
    val key = "exercise." + (exercise?.id ?: "new-$day")
    var draft by remember { mutableStateOf(ExerciseDraft(null, exercise?.minutes, exercise?.energy, exercise?.time.orEmpty())) }
    var query by remember { mutableStateOf("") }
    var activities by remember { mutableStateOf(emptyList<Activity>()) }
    LaunchedEffect(query) {
        if (query.trim().length < 2) {
            activities = emptyList()
            return@LaunchedEffect
        }
        delay(300)
        model.quiet { model.api.activities(query.trim()) }?.let { activities = it }
    }
    Screen(if (exercise == null) stringResource(R.string.exercise) else stringResource(R.string.change_exercise), onClose = {
        Drafts.remove(key)
        close()
    }, actions = {
        BarButton(stringResource(R.string.save), exercise != null || draft.activity != null && draft.minutes != null) {
            val input = ExerciseInput(
                draft.activity?.code, draft.minutes, draft.time.ifEmpty { null },
                // another activity with the energy left as it was: counted again
                draft.energy.takeUnless { draft.activity != null && it == exercise?.energy },
            )
            if (model.attempt { if (exercise != null) model.api.changeExercise(exercise.id, input) else model.api.addExercise(day, input) }) {
                Drafts.remove(key)
                close()
            }
        }
    }) {
        Form {
            KeepsDraft(key, "", draft) { draft = it }
            Section(stringResource(R.string.activity)) {
                val activity = draft.activity
                if (activity != null) {
                    TileRow {
                        TitleAndNote(activity.description, activity.heading)
                        TextButton({ draft = draft.copy(activity = null) }) { Text(stringResource(R.string.change)) }
                    }
                } else {
                    if (exercise != null && query.isEmpty()) TextLine(exercise.name ?: stringResource(R.string.exercise))
                    TextRow(stringResource(R.string.search_activities_running_cycling), query) { query = it }
                    activities.forEach { item ->
                        TileRow({
                            draft = draft.copy(activity = item)
                            query = ""
                        }) { TitleAndNote(item.description, item.heading + " · MET " + Format.number(item.met)) }
                    }
                }
            }
            Section(footer = stringResource(R.string.leave_the_energy_empty_to_have_it_counted)) {
                NumberRow(stringResource(R.string.minutes), draft.minutes, "min") { draft = draft.copy(minutes = it) }
                NumberRow(stringResource(R.string.energy), draft.energy, "kcal") { draft = draft.copy(energy = it) }
                TimeRow(stringResource(R.string.time), draft.time) { draft = draft.copy(time = it) }
            }
        }
    }
}

/** The fields kept while they are not saved (a photo is not). */
@Serializable
private data class BiometricDraft(val metric: String, val value: Double?, val isPrivate: Boolean)

private const val BODY_PHOTO = "body_photo"

@Composable
fun BiometricEditScreen(day: String, biometric: Biometric?, close: () -> Unit) {
    val model = LocalModel.current
    val key = "biometric." + (biometric?.id ?: "new-$day")
    var draft by remember { mutableStateOf(BiometricDraft(biometric?.metric ?: "weight", biometric?.value, biometric?.private == true)) }
    var photo by remember { mutableStateOf(emptyList<Bytes>()) }
    var revealed by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    val isPhoto = draft.metric == BODY_PHOTO
    Screen(stringResource(R.string.measurement), onClose = {
        Drafts.remove(key)
        close()
    }, actions = {
        BarButton(stringResource(R.string.save), if (isPhoto) photo.isNotEmpty() || biometric != null else draft.value != null) {
            val input = BiometricInput(draft.metric, draft.value.takeUnless { isPhoto }, photo = photo.firstOrNull(), private = draft.isPrivate.takeIf { isPhoto })
            if (model.attempt { if (biometric != null) model.api.changeBiometric(biometric.id, input) else model.api.addBiometric(day, input) }) {
                biometric?.let { model.forgetPhoto(PhotoSource.Biometric(it.id)) }
                Drafts.remove(key)
                close()
            }
        }
    }) {
        Form {
            KeepsDraft(key, "", draft) { draft = it }
            Section {
                val metrics = model.catalog?.metrics.orEmpty().filter { it.manual || it.code == draft.metric }
                PickerRow(stringResource(R.string.measurement), metrics.map { it.code to it.name }, draft.metric, biometric == null) { draft = draft.copy(metric = it) }
                when {
                    !isPhoto -> NumberRow(stringResource(R.string.value), draft.value, model.metric(draft.metric)?.unit) { draft = draft.copy(value = it) }
                    biometric?.hasPhoto == true ->
                        if (biometric.private == true && !revealed) ActionRow(stringResource(R.string.show_the_photo), Icons.Outlined.Visibility) { asking = true }
                        else WidePhoto(PhotoSource.Biometric(biometric.id))
                    else -> {
                        PhotoStrip(photo) { photo = emptyList() }
                        PhotoRow(stringResource(R.string.photo), multiple = false) { photo = it }
                    }
                }
            }
            if (isPhoto) Section(footer = stringResource(R.string.no_thumbnail_in_the_diary_the_photo_shows)) {
                ToggleRow(stringResource(R.string.text_private), draft.isPrivate) { draft = draft.copy(isPrivate = it) }
            }
        }
    }
    if (asking) Confirm(stringResource(R.string.this_photo_is_private_show_it_now_make_sure), stringResource(R.string.show), destructive = false, onClose = { asking = false }) { revealed = true }
}
