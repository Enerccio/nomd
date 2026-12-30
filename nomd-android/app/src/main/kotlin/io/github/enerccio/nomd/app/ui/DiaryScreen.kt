package io.github.enerccio.nomd.app.ui

import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.BeachAccess
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LayersClear
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.AppModel
import io.github.enerccio.nomd.app.core.Days
import io.github.enerccio.nomd.app.core.Format
import io.github.enerccio.nomd.app.core.mealGrams
import io.github.enerccio.nomd.client.EntryUnit
import io.github.enerccio.nomd.protocol.Biometric
import io.github.enerccio.nomd.protocol.DayChange
import io.github.enerccio.nomd.protocol.DiaryDay
import io.github.enerccio.nomd.protocol.DiaryEntry
import io.github.enerccio.nomd.protocol.EntryArrange
import io.github.enerccio.nomd.protocol.EntryCopy
import io.github.enerccio.nomd.protocol.EntryUnbundle
import io.github.enerccio.nomd.protocol.Exercise
import io.github.enerccio.nomd.protocol.MealGroup
import io.github.enerccio.nomd.protocol.MealSkip
import io.github.enerccio.nomd.protocol.Share
import io.github.enerccio.nomd.protocol.StackOnDay
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the diary opens over itself. */
private sealed interface DiarySheet {
    data class Add(val group: String?) : DiarySheet
    data class Edit(val entry: DiaryEntry) : DiarySheet
    data class Assistant(val group: String?) : DiarySheet
    data class EditExercise(val exercise: Exercise?) : DiarySheet
    data class EditBiometric(val biometric: Biometric?) : DiarySheet
    data object Note : DiarySheet

    /** What the user tells the evaluator about the day. */
    data object Opinion : DiarySheet
    data object Chat : DiarySheet
    data object Eat : DiarySheet
    data object Search : DiarySheet
    data class Copy(val entries: List<String>, val group: String) : DiarySheet
    data class Share(val entries: List<String>, val name: String) : DiarySheet

    /** A group of foods of a meal: a new one starting with the entries chosen, or the group of the key. */
    data class Bundle(val group: String, val key: String?, val chosen: List<String>, val name: String) : DiarySheet
}

/** The day shown and what is done with it. */
private class Diary(val model: AppModel, private val scope: CoroutineScope) {
    /** The day asked for; null: the one the diary was left on. */
    var day by mutableStateOf<String?>(null)
    var shown by mutableStateOf<DiaryDay?>(null)
    var loading by mutableStateOf(false)
    var sheet by mutableStateOf<DiarySheet?>(null)

    /** The evaluator is at work. */
    var evaluating by mutableStateOf(false)

    /** Entries being moved to another meal (an entry, or a group of foods whole) and the meal they are in. */
    var moving by mutableStateOf<Pair<List<String>, String>?>(null)

    fun launch(work: suspend () -> Unit) {
        scope.launch { work() }
    }

    fun go(days: Int) {
        day = Days.adding(days, shown?.day ?: day ?: Days.today())
    }

    suspend fun load() {
        if (!model.signedIn) return
        loading = true
        try {
            // the day the diary was left on (today when it was left on today)
            val asked = day
            val loaded = model.load { model.api.day(asked ?: model.diaryDay(Days.today())) } ?: return
            // another day was picked meanwhile
            if (day != asked) return
            shown = loaded
            if (day == null) {
                // between midnight and the day start of the user's settings today is still the day before
                day = if (asked == null && loaded.day == Days.today() && loaded.today < loaded.day) loaded.today else loaded.day
                if (day != loaded.day) return
            }
            model.showDiary(loaded.day, loaded.today)
        } finally {
            loading = false
        }
    }

    /** Sleeps until the next day start (by this device's clock), then follows the server's today; when the server's day has not turned yet (another time zone), asks again every quarter of an hour. */
    suspend fun waitForDayTurn() {
        val next = shown?.dayStart?.let { Days.nextStart(it, ZonedDateTime.now()) } ?: return
        var wait = Duration.between(Instant.now(), next).toMillis() + 5_000
        while (true) {
            delay(maxOf(wait, 1_000))
            if (followToday()) return
            wait = 15 * 60_000
        }
    }

    /** When the server's today changed: a diary on the old today goes to the new one, another day only learns it. Returns whether it changed. */
    suspend fun followToday(): Boolean {
        val before = shown ?: return false
        if (!model.signedIn) return false
        val fresh = model.quiet { model.api.day(before.day) } ?: return false
        if (fresh.today == before.today) return false
        if (before.day == before.today) day = fresh.today else shown = fresh
        return true
    }

    fun change(work: suspend () -> Unit) = launch { changed(work) }

    suspend fun changed(work: suspend () -> Unit) {
        if (model.attempt(work)) load()
    }

    /** A change whose answer is the day. */
    fun answered(work: suspend (DiaryDay) -> DiaryDay) = launch {
        val day = shown ?: return@launch
        model.attempt { shown = work(day) }
    }

    /** Asks for the evaluation of the day; its button waits meanwhile, also when the opinion's dialog asked. */
    fun evaluate(day: String) = launch {
        if (evaluating) return@launch
        evaluating = true
        try {
            changed { model.api.evaluate(day) }
        } finally {
            evaluating = false
        }
    }

    fun mark(group: String, state: String) = shown?.let { day -> change { model.api.changeDay(day.day, DayChange(skipMeal = MealSkip(group, state))) } }

    /** Copies entries into a group of a day (this one when none), at its end. */
    fun copy(ids: List<String>, day: String?, group: String, planned: Boolean = false) = shown?.let { shown ->
        change { model.logged(model.api.copyEntries(EntryCopy(ids, day ?: shown.day, group, true.takeIf { planned }))) }
    }

    // ---- the meals

    /** The entries of a meal group (not the supplements' own), in their order. */
    fun entries(group: String): List<DiaryEntry> = shown?.entries.orEmpty().filter { (it.mealGroup ?: "") == group && it.fromStack != true }

    fun rows(group: String): List<MealRow> = MealRow.rows(EntryUnit.units(entries(group))) + if (shown?.completed == true) emptyList() else listOf(MealRow.Add)

    /** Whether an empty meal is skipped ("skipped") or planned to be ("planned"); null: neither. */
    fun skip(group: String): String? = if (entries(group).isNotEmpty()) null else shown?.skippedMeals?.firstOrNull { it.mealGroup == group }?.state

    /** The user's own meals can be skipped, not Other (nor on a server that does not know of skipping). */
    fun canSkip(group: String): Boolean = shown.let { it != null && !it.completed && it.skippedMeals != null && it.mealGroups.any { meal -> meal.key == group } }

    /** Moves entries (a group of foods whole) to the end of another meal. */
    fun move(ids: List<String>, group: String) = launch {
        val units = EntryUnit.units(entries(group))
        arrange(ids, group, units, units.size)
    }

    /** Puts what was dragged where it was let go: into a group of foods when the place is before one of its foods, else among the meal's foods and groups. */
    fun drop(row: MealRow, place: EntryDrag.Place) = launch {
        val group = place.row.group
        val units = EntryUnit.units(entries(group))
        val rows = MealRow.rows(units) + MealRow.Add
        val index = rows.indexOfFirst { it.id == place.row.row }
        val offset = if (place.row.row == RowKey.HEADER) rows.lastIndex else if (index < 0) return@launch else if (place.before) index else index + 1
        val into = MealRow.into(rows, offset)
        val ids = row.entries.map { it.id }
        if (into != null) join(ids, group, units, into.first, into.second) else arrange(ids, group, units, MealRow.unitOffset(rows, offset))
    }

    private fun movable(ids: List<String>): List<String> {
        val day = shown?.takeIf { !it.completed } ?: return emptyList()
        return ids.filter { id -> day.entries.any { it.id == id && it.fromStack != true } }
    }

    /** Puts entries into a meal before the unit at the place; the rest of the meal keeps its order. Entries of other meals leave theirs. */
    private suspend fun arrange(ids: List<String>, group: String, units: List<EntryUnit>, offset: Int) {
        val moving = movable(ids).ifEmpty { return }
        val ordered = EntryUnit.placed(units, moving, offset)
        if (ordered == units.flatMap { it.entries }.map { it.id }) return
        model.attempt { shown = model.api.arrangeEntries(shown!!.day, EntryArrange(ordered, group)) }
    }

    /** Puts entries into a group of foods of the meal at a place among its foods; those not in it join it. */
    private suspend fun join(ids: List<String>, group: String, units: List<EntryUnit>, bundle: String, index: Int) {
        val moving = movable(ids).ifEmpty { return }
        val members = units.firstOrNull { it.id == "bundle-$bundle" }?.entries.orEmpty().map { it.id }
        val joining = moving.filterNot { it in members }
        val ordered = EntryUnit.joined(units, moving, bundle, index)
        if (ordered == units.flatMap { it.entries }.map { it.id } && joining.isEmpty()) return
        model.attempt { shown = model.api.arrangeEntries(shown!!.day, EntryArrange(ordered, group, bundle.takeIf { joining.isNotEmpty() }, joining.ifEmpty { null })) }
    }
}

/** A day of the diary: the budget, the foods by meal group, supplements, exercise and measurements, and what to do with them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiaryScreen() {
    val model = LocalModel.current
    val diary = remember { Diary(model, model.scope) }
    var picking by remember { mutableStateOf(false) }
    val shown = diary.shown
    LaunchedEffect(diary.day, model.diaryVersion, model.signedIn) { diary.load() }
    // at the day start of the user's settings a diary on today moves on to the new day
    LaunchedEffect(shown?.today, shown?.dayStart) { diary.waitForDayTurn() }
    LifecycleResumeEffect(Unit) {
        diary.launch { diary.followToday() }
        onPauseOrDispose { }
    }
    Screen(
        shown?.let { dayTitle(it.day, it.today) } ?: stringResource(R.string.diary),
        leading = { IconAction(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.the_day_before)) { diary.go(-1) } },
        onTitle = stringResource(R.string.another_day) to { picking = true },
        actions = {
            if (shown != null && shown.day != shown.today) TextButton({ diary.day = shown.today }) { Text(stringResource(R.string.today)) }
            IconAction(Icons.Filled.Search, stringResource(R.string.search_the_diary)) { diary.sheet = DiarySheet.Search }
            val addFood = stringResource(R.string.add_food)
            val byWords = stringResource(R.string.log_by_words_or_photos)
            val exercise = stringResource(R.string.add_exercise)
            val measurement = stringResource(R.string.add_a_measurement)
            MenuButton({
                listOf(
                    MenuItem(addFood, Icons.Filled.Search) { diary.sheet = DiarySheet.Add(null) },
                    MenuItem(byWords, Icons.Outlined.AutoAwesome) { diary.sheet = DiarySheet.Assistant(null) },
                    MenuItem(exercise, Icons.AutoMirrored.Filled.DirectionsRun) { diary.sheet = DiarySheet.EditExercise(null) },
                    MenuItem(measurement, Icons.Outlined.MonitorHeart) { diary.sheet = DiarySheet.EditBiometric(null) },
                )
            }, stringResource(R.string.add), Icons.Filled.AddCircle, shown?.completed == false, MaterialTheme.colorScheme.primary)
            IconAction(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.the_day_after)) { diary.go(1) }
        },
    ) {
        if (shown == null) {
            if (diary.loading) Loading()
            return@Screen
        }
        var refreshing by remember { mutableStateOf(false) }
        PullToRefreshBox(refreshing, {
            refreshing = true
            diary.launch {
                try {
                    diary.load()
                } finally {
                    refreshing = false
                }
            }
        }, Modifier.fillMaxSize()) {
            val wide = LocalWide.current
            // each layout starts with other rows, so each keeps its own place
            val meals = key(wide) { rememberLazyListState() }
            // a swipe over the day goes to the next or the one before
            val swipe = Modifier.pointerInput(Unit) {
                var way = 0f
                detectHorizontalDragGestures({ way = 0f }, { if (abs(way) > 80.dp.toPx()) diary.go(if (way < 0) 1 else -1) }) { change, by ->
                    change.consume()
                    way += by
                }
            }
            if (wide) {
                Row(Modifier.fillMaxSize().then(swipe)) {
                    Box(Modifier.weight(1.15f)) { MealList(diary, meals, 760.dp) { meals(diary, shown) } }
                    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 8.dp, end = 16.dp, top = 4.dp, bottom = 32.dp)) {
                        overview(diary, shown)
                        rest(diary, shown)
                    }
                }
            } else {
                Box(Modifier.fillMaxSize().then(swipe), contentAlignment = Alignment.TopCenter) {
                    MealList(diary, meals, 720.dp) {
                        overview(diary, shown)
                        meals(diary, shown)
                        rest(diary, shown)
                    }
                }
            }
        }
    }
    if (picking) DayPicker(shown?.day ?: Days.today(), onClose = { picking = false }) { diary.day = it }
    diary.moving?.let { (ids, from) ->
        AlertDialog({ diary.moving = null }, { TextButton({ diary.moving = null }) { Text(stringResource(R.string.cancel)) } }, title = { Text(stringResource(R.string.move_to_another_meal)) }, text = {
            Column {
                groups(shown).filter { it.key != from }.forEach { target ->
                    TileRow({
                        diary.moving = null
                        diary.move(ids, target.key)
                    }) { Text(target.name) }
                }
            }
        })
    }
    diary.sheet?.let { SheetOf(diary, it) }
}

/** "Today", "Yesterday", "Tomorrow" or the day as the device writes dates. */
@Composable
fun dayTitle(day: String, today: String?): String = when {
    today == null -> Days.long(day)
    day == today -> stringResource(R.string.today)
    day == Days.adding(-1, today) -> stringResource(R.string.yesterday)
    day == Days.adding(1, today) -> stringResource(R.string.tomorrow)
    else -> Days.long(day)
}

/** The meal groups of the day, then Other (entries of no group). */
@Composable
private fun groups(diary: DiaryDay?): List<MealGroup> {
    val groups = diary?.mealGroups.orEmpty()
    val known = groups.map { it.key }.toSet()
    val more = diary?.entries.orEmpty().filter { it.fromStack != true }.mapNotNull { it.mealGroup }.filter { it.isNotEmpty() && it !in known }.distinct()
    return groups + more.map { MealGroup(it, it) } + MealGroup("", stringResource(R.string.other))
}

@Composable
private fun SheetOf(diary: Diary, sheet: DiarySheet) {
    val shown = diary.shown
    val day = shown?.day ?: Days.today()
    val groups = shown?.mealGroups.orEmpty()
    val close = {
        diary.sheet = null
        diary.launch { diary.load() }
    }
    when (sheet) {
        is DiarySheet.Add -> Sheet(close) { FoodSearchScreen(SearchMode.Log(day, sheet.group, groups), close) }
        is DiarySheet.Edit -> Sheet(close) { EntryEditScreen(sheet.entry, groups, shown?.today, close) }
        is DiarySheet.Assistant -> Sheet(close) { AssistantLogScreen(day, sheet.group, groups, close) }
        is DiarySheet.EditExercise -> Sheet(close) { ExerciseEditScreen(day, sheet.exercise, close) }
        is DiarySheet.EditBiometric -> Sheet(close) { BiometricEditScreen(day, sheet.biometric, close) }
        DiarySheet.Note -> Sheet(close) { NoteEditScreen(day, shown?.note.orEmpty(), close) }
        DiarySheet.Opinion -> Sheet(close) {
            OpinionEditScreen(day, shown?.opinion.orEmpty(), !diary.evaluating, close) {
                close()
                diary.evaluate(day)
            }
        }
        DiarySheet.Chat -> Sheet(close) { DayChatScreen(day, close) }
        DiarySheet.Eat -> Sheet(close) { EatScreen(day, shown?.today, groups, close) }
        DiarySheet.Search -> {
            val all = groups(shown)
            Sheet({ diary.sheet = null }) {
                DiarySearchScreen(all) {
                    diary.sheet = null
                    diary.day = it
                }
            }
        }
        is DiarySheet.Copy -> Sheet(close) { CopyEntriesScreen(sheet.entries, day, sheet.group, groups, close) }
        is DiarySheet.Share -> Sheet(close) { ShareScreen(sheet.name, entries = sheet.entries, onDone = close) }
        is DiarySheet.Bundle -> Sheet(close) { BundleEditScreen(day, diary.entries(sheet.group), sheet.key, sheet.chosen, sheet.name, close) }
    }
}

// ---- the list with its drag

/** The list of the meals; a food held in it lifts and moves within its meal, into another, or into a group of foods. */
@Composable
private fun MealList(diary: Diary, state: LazyListState, maxWidth: Dp, content: LazyListScope.() -> Unit) {
    val drag = remember { EntryDrag() }
    var box by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var height by remember { mutableFloatStateOf(0f) }
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val movable by rememberUpdatedState(diary.shown?.completed == false)
    // held near an edge, the list goes on under the finger
    LaunchedEffect(drag.dragged != null) {
        if (drag.dragged == null) return@LaunchedEffect
        val edge = with(density) { 72.dp.toPx() }
        while (true) {
            val by = when {
                drag.at.y < edge -> -(edge - drag.at.y) / 6
                drag.at.y > height - edge -> (drag.at.y - height + edge) / 6
                else -> 0f
            }
            if (by != 0f) {
                state.scrollBy(by)
                drag.aim()
            }
            delay(16)
        }
    }
    Box(
        Modifier.widthIn(max = maxWidth).fillMaxSize().onGloballyPositioned {
            box = it
            height = it.size.height.toFloat()
        }.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                if (!movable || !drag.start(held.position, diary::rows)) return@awaitEachGesture
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                try {
                    while (true) {
                        // before the list and the rows, which would scroll and open
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == held.id } ?: break
                        change.consume()
                        if (!change.pressed) {
                            drag.end()?.let { (row, place) -> diary.drop(row, place) }
                            break
                        }
                        drag.move(change.positionChangeIgnoreConsumed())
                    }
                } finally {
                    drag.cancel()
                }
            }
        },
    ) {
        CompositionLocalProvider(LocalDrag provides DragPlaces(drag) { box }) {
            LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp), content = content)
        }
        drag.place?.let { place ->
            Box(Modifier.offset { IntOffset(0, (place.line - 2.dp.toPx()).roundToInt()) }.fillMaxWidth().padding(horizontal = 24.dp).height(4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        }
        drag.dragged?.let { row ->
            Surface(
                Modifier.offset { IntOffset(24.dp.roundToPx(), (drag.at.y - 28.dp.toPx()).roundToInt()) }.widthIn(max = 340.dp).padding(end = 48.dp),
                RoundedCornerShape(14.dp), MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 8.dp,
            ) {
                TileRow {
                    when (row) {
                        is MealRow.Bundle -> BundleParts(row.name, row.entries)
                        else -> row.entries.firstOrNull()?.let { EntryParts(it) }
                    }
                }
            }
        }
    }
}

private class DragPlaces(val drag: EntryDrag, val box: () -> LayoutCoordinates?)

private val LocalDrag = androidx.compose.runtime.staticCompositionLocalOf<DragPlaces?> { null }

/** Keeps the row's place in the list while it is shown. */
@Composable
private fun placed(key: RowKey): Modifier {
    val places = LocalDrag.current ?: return Modifier
    DisposableEffect(key) { onDispose { places.drag.frames.remove(key) } }
    return Modifier.onGloballyPositioned { row ->
        places.box()?.takeIf { it.isAttached }?.let { places.drag.frames[key] = Rect(it.localPositionOf(row, Offset.Zero), androidx.compose.ui.geometry.Size(row.size.width.toFloat(), row.size.height.toFloat())) }
    }
}

// ---- what the day shows

private fun LazyListScope.overview(diary: Diary, day: DiaryDay) {
    val model = diary.model
    // one item: a banner put in as its own would come above what the list shows
    item("budget") {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (model.offline || model.pending.isNotEmpty()) OfflineBanner { diary.load() }
            Tiles { BudgetView(day) }
        }
    }
    gap()
    item("water") {
        Tiles {
            WaterView(day, { ml -> diary.answered { model.api.changeDay(it.day, DayChange(waterAdd = ml)) } }, { ml -> diary.answered { model.api.changeDay(it.day, DayChange(water = ml)) } })
        }
    }
    gap()
}

private fun LazyListScope.meals(diary: Diary, day: DiaryDay) {
    val cooking = day.cooking.orEmpty()
    if (cooking.isNotEmpty()) {
        item("to-cook") { Section(stringResource(R.string.to_cook)) { cooking.forEach { PlanRow(it, named = true) { diary.load() } } } }
        gap()
    }
    val known = day.mealGroups.map { it.key }.toSet()
    val keys = day.mealGroups.map { it.key } + day.entries.filter { it.fromStack != true }.mapNotNull { it.mealGroup }.filter { it.isNotEmpty() && it !in known }.distinct() + ""
    keys.forEach { group ->
        val entries = diary.entries(group)
        val rows = diary.rows(group)
        item("header-$group") {
            val groups = groups(day)
            val name = groups.firstOrNull { it.key == group }?.name ?: group
            Box(placed(RowKey(group, RowKey.HEADER))) {
                SectionHeader(name) {
                    MealSums(entries)
                    diary.skip(group)?.let {
                        Text(if (it == "planned") stringResource(R.string.planned_to_skip) else stringResource(R.string.skipped), style = MaterialTheme.typography.bodySmall, color = secondary, fontStyle = if (it == "planned") FontStyle.Italic else null)
                    }
                    if (entries.isNotEmpty()) MealMenu(diary, day, group, name, entries, groups) else if (diary.canSkip(group)) SkipMenu(diary, day, group)
                    else Box(Modifier.size(12.dp, 40.dp))
                }
            }
        }
        itemsIndexed(rows, { _, row -> "$group|${row.id}" }) { index, row ->
            Box(Modifier.animateItem().then(placed(RowKey(group, row.id))).padding(bottom = if (index == rows.lastIndex) 0.dp else 2.dp).fillMaxWidth().clip(tileShape(index, rows.size)).background(LocalMeaning.current.tile)) {
                when (row) {
                    MealRow.Add -> ActionRow(stringResource(R.string.add_food), Icons.Filled.Add) { diary.sheet = DiarySheet.Add(group.ifEmpty { null }) }
                    is MealRow.Single -> EntryRow(diary, day, row.entry, group, false)
                    is MealRow.Member -> EntryRow(diary, day, row.entry, group, true)
                    is MealRow.Bundle -> BundleRow(diary, day, row, group)
                }
            }
        }
        item("gap-$group") { Box(Modifier.size(14.dp)) }
    }
    val fromStacks = day.entries.filter { it.fromStack == true }
    if (day.stacks.isNotEmpty() || fromStacks.isNotEmpty()) {
        item("supplements") {
            Section(stringResource(R.string.supplements), trailing = {
                MealSums(fromStacks)
                Box(Modifier.size(12.dp))
            }) {
                day.stacks.forEach { stack -> StackRow(diary, stack, !day.completed) }
                fromStacks.forEach { entry ->
                    TileRow({ diary.sheet = DiarySheet.Edit(entry) }) {
                        EntryParts(entry, diary.model.waiting(entry))
                        val delete = stringResource(R.string.delete)
                        if (!day.completed) MenuButton({ listOf(MenuItem(delete, Icons.Outlined.Delete, destructive = true) { diary.change { diary.model.api.removeEntry(entry.id) } }) }, entry.food.name)
                    }
                }
            }
        }
        gap()
    }
}

@Composable
private fun MealSums(entries: List<DiaryEntry>) {
    if (entries.isEmpty()) return
    val style = MaterialTheme.typography.bodyMedium.digits
    mealGrams(entries)?.let { Text(Format.number(it, 0) + " g", style = style, color = secondary) }
    Text(Format.kcal(entries.sumOf { it.energy ?: 0.0 }), Modifier.padding(start = 10.dp), style = style, fontWeight = FontWeight.Medium)
}

@Composable
private fun StackRow(diary: Diary, stack: StackOnDay, enabled: Boolean) {
    val note = stack.time?.let { it + if (stack.autoLog) " · " + stringResource(R.string.logs_itself) else "" }
    ToggleRow(stack.name, stack.taken, note, enabled) { taken -> diary.answered { diary.model.api.takeStack(it.day, stack.stack, taken) } }
}

/** An entry of a meal (on its own or in a group of foods): tapped it is edited, held it moves, its menu has the rest. */
@Composable
private fun EntryRow(diary: Diary, day: DiaryDay, entry: DiaryEntry, group: String, inBundle: Boolean) {
    val api = diary.model.api
    val eaten = stringResource(R.string.eaten_2)
    val copy = stringResource(R.string.copy)
    val move = stringResource(R.string.move)
    val ungroup = stringResource(R.string.remove_from_group)
    val bundle = stringResource(R.string.group)
    val delete = stringResource(R.string.delete)
    TileRow({ diary.sheet = DiarySheet.Edit(entry) }, modifier = if (inBundle) Modifier.padding(start = 20.dp) else Modifier) {
        EntryParts(entry, diary.model.waiting(entry))
        MenuButton({
            buildList {
                if (!day.completed) {
                    if (entry.planned == true && !Days.isAhead(day.day)) add(MenuItem(eaten, Icons.Filled.Check) { diary.change { diary.model.logged(api.eatEntry(entry.id)) } })
                    add(MenuItem(copy, Icons.Outlined.ContentCopy) { diary.sheet = DiarySheet.Copy(listOf(entry.id), group) })
                    add(MenuItem(move, Icons.Outlined.SwapVert) { diary.moving = listOf(entry.id) to group })
                    if (inBundle) add(MenuItem(ungroup, Icons.Outlined.LayersClear) { diary.change { api.unbundleEntries(day.day, EntryUnbundle(listOf(entry.id))) } })
                    else add(MenuItem(bundle, Icons.Outlined.Layers) { diary.sheet = DiarySheet.Bundle(group, null, listOf(entry.id), "") })
                }
                add(MenuItem(delete, Icons.Outlined.Delete, enabled = !day.completed, destructive = true) { diary.change { api.removeEntry(entry.id) } })
            }
        }, entry.food.name)
    }
}

/** A group of foods of a meal: its name and its calories; tapped it is changed, held it moves whole. */
@Composable
private fun BundleRow(diary: Diary, day: DiaryDay, row: MealRow.Bundle, group: String) {
    val ids = row.entries.map { it.id }
    val copy = stringResource(R.string.copy)
    val move = stringResource(R.string.move)
    val disband = stringResource(R.string.disband)
    TileRow(if (day.completed) null else ({ diary.sheet = DiarySheet.Bundle(group, row.key, ids, row.name.orEmpty()) })) {
        BundleParts(row.name, row.entries)
        if (!day.completed) MenuButton({
            listOf(
                MenuItem(copy, Icons.Outlined.ContentCopy) { diary.sheet = DiarySheet.Copy(ids, group) },
                MenuItem(move, Icons.Outlined.SwapVert) { diary.moving = ids to group },
                MenuItem(disband, Icons.Outlined.LayersClear) { diary.change { diary.model.api.disbandBundle(day.day, row.key) } },
            )
        }, row.name ?: stringResource(R.string.group))
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.BundleParts(name: String?, members: List<DiaryEntry>) {
    val color = MaterialTheme.colorScheme.primary
    Icon(Icons.Outlined.Layers, null, tint = color)
    Text(name ?: stringResource(R.string.group), Modifier.weight(1f), color = color, fontWeight = FontWeight.Medium)
    mealGrams(members)?.let { Text(Format.number(it, 0) + " g", style = LocalTextStyle.current.digits, color = secondary) }
    Text(Format.number(members.sumOf { it.energy ?: 0.0 }, 0), style = LocalTextStyle.current.digits)
}

/** An empty meal's menu (beside its name): skip it, plan to, or take that back. A later day only plans, an earlier one is only skipped. */
@Composable
private fun SkipMenu(diary: Diary, day: DiaryDay, group: String) {
    val state = diary.skip(group)
    val skip = stringResource(R.string.skip_the_meal)
    val plan = stringResource(R.string.plan_to_skip_the_meal)
    val undo = stringResource(R.string.dont_skip_the_meal)
    MenuButton({
        buildList {
            if (day.day <= day.today && state != "skipped") add(MenuItem(skip, Icons.Outlined.Block) { diary.mark(group, "skipped") })
            if (day.day >= day.today && state != "planned") add(MenuItem(plan, Icons.AutoMirrored.Outlined.EventNote) { diary.mark(group, "planned") })
            if (state != null) add(MenuItem(undo, Icons.AutoMirrored.Outlined.Undo) { diary.mark(group, "none") })
        }
    }, stringResource(R.string.the_meal))
}

/** A meal's menu (beside its name): copy all of it (into a meal of this day, of today, or another day), or share it. */
@Composable
private fun MealMenu(diary: Diary, day: DiaryDay, group: String, name: String, entries: List<DiaryEntry>, groups: List<MealGroup>) {
    val ids = entries.map { it.id }
    val thisDay = stringResource(R.string.this_day)
    val asPlanned = stringResource(R.string.this_day_as_planned)
    val toToday = stringResource(R.string.copy_to_today)
    val toTodayPlanned = stringResource(R.string.copy_to_today_as_planned)
    val another = stringResource(R.string.another_day_2)
    val copyTo = stringResource(R.string.copy_the_meal_to)
    val share = stringResource(R.string.share)

    fun into(target: String?, planned: Boolean) = groups.map { MenuItem(it.name) { diary.copy(ids, target, it.key, planned) } }
    MenuButton({
        buildList {
            add(MenuItem(copyTo))
            add(MenuItem(thisDay, Icons.Outlined.ContentCopy, items = into(null, false)))
            // on a later day what is copied is planned anyway
            if (!Days.isAhead(day.day)) add(MenuItem(asPlanned, Icons.AutoMirrored.Outlined.EventNote, items = into(null, true)))
            // into a meal of today at once; the day shown stays, so more can follow
            if (day.day != day.today) {
                add(MenuItem(toToday, Icons.Outlined.ContentCopy, items = into(day.today, false)))
                add(MenuItem(toTodayPlanned, Icons.AutoMirrored.Outlined.EventNote, items = into(day.today, true)))
            }
            add(MenuItem(another, Icons.Outlined.CalendarMonth) { diary.sheet = DiarySheet.Copy(ids, group) })
            add(MenuItem(""))
            add(MenuItem(share, Icons.Outlined.Group) { diary.sheet = DiarySheet.Share(ids, name) })
        }
    }, stringResource(R.string.the_meal))
}

private fun LazyListScope.rest(diary: Diary, day: DiaryDay) {
    val api = diary.model.api
    item("exercise") {
        val delete = stringResource(R.string.delete)
        Section(stringResource(R.string.exercise)) {
            day.exercises.forEach { exercise ->
                TileRow({ diary.sheet = DiarySheet.EditExercise(exercise) }) {
                    TitleAndNote(exercise.name ?: stringResource(R.string.exercise), listOfNotNull(exercise.minutes?.let { Format.number(it, 0) + " min" }, exercise.time).joinToString(" · "))
                    Text("−" + Format.kcal(exercise.energy), style = LocalTextStyle.current.digits, color = secondary)
                    MenuButton({ listOf(MenuItem(delete, Icons.Outlined.Delete, destructive = true) { diary.change { api.removeExercise(exercise.id) } }) }, exercise.name ?: stringResource(R.string.exercise))
                }
            }
            ActionRow(stringResource(R.string.add_exercise), Icons.AutoMirrored.Filled.DirectionsRun) { diary.sheet = DiarySheet.EditExercise(null) }
        }
    }
    gap()
    item("measurements") {
        val delete = stringResource(R.string.delete)
        Section(stringResource(R.string.measurements)) {
            day.biometrics.forEach { biometric ->
                val name = diary.model.metric(biometric.metric)?.name ?: biometric.metric
                TileRow({ diary.sheet = DiarySheet.EditBiometric(biometric) }) {
                    Text(name, Modifier.weight(1f))
                    if (biometric.hasPhoto) BodyPhotoThumbnail(biometric)
                    else Text(Format.number(biometric.value) + " " + biometric.unit.orEmpty(), style = LocalTextStyle.current.digits, color = secondary)
                    MenuButton({ listOf(MenuItem(delete, Icons.Outlined.Delete, destructive = true) { diary.change { api.removeBiometric(biometric.id) } }) }, name)
                }
            }
            ActionRow(stringResource(R.string.add_a_measurement), Icons.Outlined.MonitorHeart) { diary.sheet = DiarySheet.EditBiometric(null) }
        }
    }
    gap()
    item("notes") {
        Section(stringResource(R.string.notes)) {
            day.note?.takeIf { it.isNotEmpty() }?.let { TextLine(it) }
            ActionRow(if (day.note.isNullOrEmpty()) stringResource(R.string.write_a_note) else stringResource(R.string.change_the_note), Icons.AutoMirrored.Outlined.StickyNote2) { diary.sheet = DiarySheet.Note }
            day.aiNote?.takeIf { it.isNotEmpty() }?.let { Box(Modifier.padding(rowPadding)) { Markdown(it) } }
            day.opinion?.takeIf { it.isNotEmpty() }?.let { TextLine(stringResource(R.string.your_opinion, it), style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic)) }
            ActionRow(if (day.opinion.isNullOrEmpty()) stringResource(R.string.my_opinion_for_the_evaluator) else stringResource(R.string.change_my_opinion), Icons.Outlined.RateReview) { diary.sheet = DiarySheet.Opinion }
            ActionRow(if (day.aiNote.isNullOrEmpty()) stringResource(R.string.evaluate_the_day) else stringResource(R.string.evaluate_again), Icons.Outlined.AutoAwesome, busy = diary.evaluating) { diary.evaluate(day.day) }
            ActionRow(stringResource(R.string.ask_about_the_diary), Icons.Outlined.Forum) { diary.sheet = DiarySheet.Chat }
            ActionRow(stringResource(R.string.what_to_eat), Icons.Outlined.Restaurant) { diary.sheet = DiarySheet.Eat }
        }
    }
    gap()
    item("day") { DayActions(diary, day) }
}

/** The cheat meal, the calories saved for the next day, and finishing the day. */
@Composable
private fun DayActions(diary: Diary, day: DiaryDay) {
    val api = diary.model.api
    val cheat = day.cheat
    var repaying by remember { mutableStateOf(false) }
    val saving = day.saving
    var savingOpen by remember { mutableStateOf(false) }
    val blockedBy = cheat?.blockedBy
    val holiday = day.holiday
    val holidayRaises = (holiday?.raise ?: 0.0) >= 0.5
    val holidayHint = when {
        day.completed || holiday == null || holiday.on -> null
        holidayRaises -> stringResource(R.string.a_holiday_the_budget_rises_to_what_you_burn)
        else -> stringResource(R.string.a_holiday_needs_a_calorie_limit_below)
    }
    val hint = when {
        day.beforeStart == true -> stringResource(R.string.before_the_start_of_the_tracking_settings)
        day.completed && saving?.blockedBy != null -> stringResource(R.string.calories_cant_be_saved_two_days_in_a_row)
        day.completed -> stringResource(R.string.a_finished_day_cant_be_changed_until_it_is)
        cheat != null && !cheat.on && blockedBy != null -> stringResource(R.string.the_cheat_meal_of_is_within_7_days_of_this, dayTitle(blockedBy, day.today))
        cheat?.on == false -> stringResource(R.string.a_cheat_meal_what_the_day_eats_over_its)
        else -> null
    }
    val footer = listOfNotNull(holidayHint, hint).joinToString("\n").ifEmpty { null }
    Section(footer = footer) {
        // it raises the limit to what the user burns: off when it would not
        if (!day.completed && holiday != null) AsyncRow(stringResource(if (holiday.on) R.string.take_back_the_holiday else R.string.holiday), Icons.Outlined.BeachAccess, holiday.on || holidayRaises) {
            diary.changed { api.changeDay(day.day, DayChange(holiday = !holiday.on)) }
        }
        // one cheat meal within 7 days: another near this day keeps it from having one
        if (!day.completed && cheat != null) AsyncRow(if (cheat.on) stringResource(R.string.take_back_the_cheat_meal) else stringResource(R.string.cheat_meal), Icons.Outlined.CardGiftcard, cheat.on || blockedBy == null) {
            diary.changed { api.changeDay(day.day, DayChange(cheat = !cheat.on)) }
        }
        if (!day.completed && cheat?.day != null && cheat.day != day.day && ((cheat.remaining ?: 0.0) > 0 || (cheat.repay ?: 0.0) > 0)) {
            ActionRow(stringResource(R.string.repay_early), Icons.Outlined.Savings) { repaying = true }
        }
        if (day.completed && day.beforeStart != true && saving != null && (saving.available != null || saving.blockedBy != null)) {
            ActionRow(stringResource(R.string.save_calories), Icons.Outlined.Savings, enabled = saving.available != null) { savingOpen = true }
        }
        if (day.beforeStart != true) AsyncRow(if (day.completed) stringResource(R.string.reopen_the_day) else stringResource(R.string.finish_the_day), if (day.completed) Icons.Outlined.LockOpen else Icons.Outlined.Verified) {
            diary.changed { api.changeDay(day.day, DayChange(completed = !day.completed)) }
        }
    }
    if (repaying && cheat != null) {
        val repay = cheat.repay ?: 0.0
        val remaining = cheat.remaining ?: 0.0
        val deficit = cheat.deficit ?: 0.0
        NumberDialog(
            stringResource(R.string.repay_early),
            stringResource(R.string.extra_kcal_off_this_day_on_top_of_its_share, Format.kcal(deficit - repay), Format.kcal(remaining + deficit)),
            // what was repaid so far, else all of the debt left after the day's share
            "kcal", (if (repay > 0) repay else remaining + repay).roundToInt().toDouble(), stringResource(R.string.save), { repaying = false },
        ) { kcal -> diary.change { api.changeDay(day.day, DayChange(cheatRepay = kcal)) } }
    }
    val available = saving?.available
    if (savingOpen && saving != null && available != null) {
        NumberDialog(
            stringResource(R.string.save_calories),
            stringResource(R.string.of_the_budget_are_left_what_you_move, Format.kcal(available)),
            "kcal", (if (saving.moved > 0) saving.moved else available).roundToInt().toDouble(), stringResource(R.string.save), { savingOpen = false },
        ) { kcal -> diary.change { api.changeDay(day.day, DayChange(saveEnergy = kcal)) } }
    }
}
