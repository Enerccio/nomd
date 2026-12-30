package io.github.enerccio.nomd.app.ui

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ManageSearch
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.LocalDining
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.SoupKitchen
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.Days
import io.github.enerccio.nomd.app.core.Drafts
import io.github.enerccio.nomd.app.core.Format
import io.github.enerccio.nomd.app.core.PhotoSource
import io.github.enerccio.nomd.app.core.grams
import io.github.enerccio.nomd.app.core.summary
import io.github.enerccio.nomd.client.ConnectionError
import io.github.enerccio.nomd.client.FoodOrder
import io.github.enerccio.nomd.client.ServerError
import io.github.enerccio.nomd.protocol.DiaryDay
import io.github.enerccio.nomd.protocol.Food
import io.github.enerccio.nomd.protocol.FoodKind
import io.github.enerccio.nomd.protocol.FoodSummary
import io.github.enerccio.nomd.protocol.NutrientValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class FoodsSheet { FOOD, SUPPLEMENT, RECIPE, PHOTOS, SEARCH, ADVANCED, FINDER, PLANNER }

/** The user's own foods, recipes and supplements; new ones by hand or from photos of their labels. A food opens over the list, on a wide tablet beside it. */
@Composable
fun FoodsScreen() {
    val nav = remember { Nav() }
    ListAndDetail(nav, placeholder = { Hint(stringResource(R.string.pick_a_food_to_see_it_here)) }) { FoodList(nav) }
}

/** The sort of a list, kept on the device. */
@Composable
private fun rememberOrder(key: String, fallback: FoodOrder): Pair<FoodOrder, (FoodOrder) -> Unit> {
    val settings = LocalModel.current.settings
    var order by remember(key) { mutableStateOf(FoodOrder.of(settings["sort.$key"].orEmpty(), fallback)) }
    return order to {
        order = it
        settings["sort.$key"] = it.stored
    }
}

@Composable
private fun FoodList(nav: Nav) {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    var kindValue by rememberSaveable { mutableStateOf(FoodKind.FOOD.value) }
    val kind = FoodKind(kindValue)
    var foods by remember { mutableStateOf<List<FoodSummary>?>(null) }
    var filter by rememberSaveable { mutableStateOf("") }
    var sheet by remember { mutableStateOf<FoodsSheet?>(null) }
    // the foods and recipes being written and not saved (the app may have been stopped meanwhile)
    var unsaved by remember { mutableStateOf(emptyList<Drafts.Info>()) }
    var resume by remember { mutableStateOf<Drafts.Info?>(null) }
    val name = FoodOrder(FoodOrder.Key.NAME, false)
    val (order, setOrder) = rememberOrder(when (kind) {
        FoodKind.RECIPE -> "recipes"
        FoodKind.SUPPLEMENT -> "supplements"
        else -> "foods"
    }, name)

    fun findUnsaved() {
        unsaved = Drafts.list("food.") + Drafts.list("recipe.")
    }

    suspend fun load() {
        val asked = kindValue
        val loaded = model.load { model.api.ownFoods(kind) } ?: return
        if (asked == kindValue) foods = loaded
    }
    LaunchedEffect(kindValue, model.foodsVersion) { load() }
    LaunchedEffect(LocalShown.current, nav.entries.size, model.foodsVersion) { findUnsaved() }
    val shown = remember(foods, filter, order) {
        val words = filter.lowercase().split(' ').filter { it.isNotEmpty() }
        order.sorted(foods.orEmpty()).filter { food ->
            val text = (food.name + " " + food.brand.orEmpty()).lowercase()
            words.all { it in text }
        }
    }
    Screen(stringResource(R.string.foods), {
        IconAction(Icons.Filled.Search, stringResource(R.string.all_foods)) { sheet = FoodsSheet.SEARCH }
        val advanced = stringResource(R.string.advanced_search)
        val finder = stringResource(R.string.find_with_ai)
        MenuButton({
            listOf(MenuItem(advanced, Icons.Outlined.FilterAlt) { sheet = FoodsSheet.ADVANCED }, MenuItem(finder, Icons.Outlined.AutoAwesome) { sheet = FoodsSheet.FINDER })
        }, stringResource(R.string.search_my_foods), Icons.AutoMirrored.Outlined.ManageSearch)
        val keys = listOf(FoodOrder.Key.NAME, FoodOrder.Key.BRAND, FoodOrder.Key.CATEGORY, FoodOrder.Key.ENERGY, FoodOrder.Key.CREATED, FoodOrder.Key.MODIFIED)
        SortMenu(order, if (kind == FoodKind.RECIPE) keys - FoodOrder.Key.BRAND else keys, setOrder)
        val newFood = stringResource(R.string.new_food)
        val newRecipe = stringResource(R.string.new_recipe)
        val newSupplement = stringResource(R.string.new_supplement)
        val photos = stringResource(R.string.foods_from_label_photos)
        val planner = stringResource(R.string.cooking_planner)
        MenuButton({
            listOf(
                MenuItem(newFood, Icons.Outlined.LocalDining) { sheet = FoodsSheet.FOOD }, MenuItem(newRecipe, Icons.Outlined.SoupKitchen) { sheet = FoodsSheet.RECIPE },
                MenuItem(newSupplement, Icons.Outlined.Medication) { sheet = FoodsSheet.SUPPLEMENT }, MenuItem(photos, Icons.Outlined.PhotoCamera) { sheet = FoodsSheet.PHOTOS },
                MenuItem(planner, Icons.Outlined.AutoAwesome) { sheet = FoodsSheet.PLANNER },
            )
        }, stringResource(R.string.add), Icons.Filled.AddCircle, tint = MaterialTheme.colorScheme.primary)
    }) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Segments(listOf(FoodKind.FOOD.value to stringResource(R.string.foods), FoodKind.RECIPE.value to stringResource(R.string.recipes), FoodKind.SUPPLEMENT.value to stringResource(R.string.supplements)), kindValue, Modifier.widthIn(max = 720.dp).padding(horizontal = 16.dp)) {
                kindValue = it
                foods = null
            }
            SearchField(filter, stringResource(R.string.filter)) { filter = it }
            Box(Modifier.weight(1f)) {
                Page(::load) {
                    // always there: put in later it would come above what the list shows
                    item("unsaved") {
                        if (unsaved.isNotEmpty()) {
                            val discard = stringResource(R.string.discard)
                            Section(stringResource(R.string.not_saved), modifier = Modifier.padding(bottom = 16.dp)) {
                                unsaved.forEach { draft ->
                                    TileRow({ resume = draft }) {
                                        Icon(Icons.Outlined.EditNote, null, tint = MaterialTheme.colorScheme.primary)
                                        TitleAndNote(draft.title, DateUtils.getRelativeTimeSpanString(draft.saved, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString())
                                        MenuButton({
                                            listOf(MenuItem(discard, Icons.Outlined.Delete, destructive = true) {
                                                Drafts.remove(draft.key)
                                                findUnsaved()
                                            })
                                        }, draft.title)
                                    }
                                }
                            }
                        }
                    }
                    if (foods == null) item { Loading() }
                    tiles(shown, { it.id }) { food -> FoodRow(food, marked = navigator.marks(food.id)) { navigator.open(food.id) { FoodDetailScreen(food.id) } } }
                    if (foods != null && shown.isEmpty()) item { Tiles { TextLine(if (filter.isEmpty()) stringResource(R.string.none_yet) else stringResource(R.string.none_with_these_words), secondary) } }
                }
            }
        }
    }
    val close = {
        sheet = null
        resume = null
        findUnsaved()
        model.scope.launch { load() }
        Unit
    }
    sheet?.let {
        Sheet(close, if (it == FoodsSheet.RECIPE) RECIPE_WIDTH else FORM_WIDTH) {
            when (it) {
                FoodsSheet.FOOD -> FoodEditorScreen(null, FoodKind.FOOD, close = close)
                FoodsSheet.SUPPLEMENT -> FoodEditorScreen(null, FoodKind.SUPPLEMENT, close = close)
                FoodsSheet.RECIPE -> RecipeEditorScreen(null, close)
                FoodsSheet.PHOTOS -> FoodsFromPhotosScreen(close)
                FoodsSheet.PLANNER -> PlannerScreen(close)
                FoodsSheet.SEARCH -> FoodBrowserScreen()
                FoodsSheet.ADVANCED -> FoodAdvancedSearchScreen(kind)
                FoodsSheet.FINDER -> FoodFinderScreen(kind, close)
            }
        }
    }
    resume?.let { Sheet(close, if (it.key.startsWith("recipe.")) RECIPE_WIDTH else FORM_WIDTH) { DraftEditorScreen(it.key, close) } }
}

/** The editor of a food or recipe kept as a draft (`food.new-<kind>`, `food.<id>`, `recipe.new`, `recipe.<id>`), which brings the draft back. */
@Composable
private fun DraftEditorScreen(key: String, close: () -> Unit) {
    val model = LocalModel.current
    if (key == "recipe.new") return RecipeEditorScreen(null, close)
    if (key.startsWith("food.new-")) return FoodEditorScreen(null, FoodKind(key.removePrefix("food.new-")), close = close)
    var food by remember { mutableStateOf<Food?>(null) }
    var gone by remember { mutableStateOf(false) }
    LaunchedEffect(key) {
        try {
            food = model.api.food(key.substringAfter('.'))
        } catch (e: ServerError) {
            if (e.status == 404) gone = true else model.report(e)
        } catch (e: ConnectionError) {
            model.report(e)
        }
    }
    val found = food
    when {
        found?.kind == FoodKind.RECIPE -> RecipeEditorScreen(found, close)
        found != null -> FoodEditorScreen(found, found.kind, close = close)
        else -> Screen(if (gone) stringResource(R.string.the_food_is_gone) else stringResource(R.string.food)) {
            if (!gone) return@Screen Loading()
            Form {
                Tiles {
                    TextLine(stringResource(R.string.it_was_deleted_so_its_changes_cannot_be_saved), secondary)
                    ActionRow(stringResource(R.string.discard), destructive = true) {
                        Drafts.remove(key)
                        close()
                    }
                }
            }
        }
    }
}

/** Every food (the databases' too): opens one. */
@Composable
private fun FoodBrowserScreen() {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    val focus = remember { FocusRequester() }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<FoodSummary>()) }
    var searching by remember { mutableStateOf(false) }
    val (order, setOrder) = rememberOrder("allFoods", FoodOrder(FoodOrder.Key.MATCH, false))
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(query) {
        if (query.trim().length < 2) {
            results = emptyList()
            return@LaunchedEffect
        }
        delay(350)
        searching = true
        try {
            model.load { model.api.search(query.trim()) }?.let { results = it }
        } finally {
            searching = false
        }
    }
    val shown = remember(results, order) { order.sorted(results) }
    Screen(stringResource(R.string.all_foods), { SortMenu(order, listOf(FoodOrder.Key.MATCH, FoodOrder.Key.NAME, FoodOrder.Key.BRAND, FoodOrder.Key.CATEGORY, FoodOrder.Key.ENERGY), setOrder) }) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            SearchField(query, stringResource(R.string.search_all_foods), focus) { query = it }
            Box(Modifier.weight(1f)) {
                Page { tiles(shown, { it.id }) { food -> FoodRow(food) { navigator.open { FoodDetailScreen(food.id) } } } }
                Searching(searching)
            }
        }
    }
}

// ---- a food

/** The nutrients shown at first. */
internal val mainNutrients = setOf("energy", "protein", "carbs", "fat", "fiber", "sugars", "saturated", "sodium")

/** What is written about the food, a recipe's steps, and the page a recipe was read from. */
@Composable
private fun Notes(shown: Food) {
    val uris = LocalUriHandler.current
    shown.notes?.takeIf { it.isNotEmpty() }?.let { Section(stringResource(R.string.notes)) { TextLine(it) } }
    shown.sourceUrl?.takeIf { shown.kind == FoodKind.RECIPE && it.startsWith("http") }?.let { url ->
        Tiles { LinkRow(stringResource(R.string.recipe_page), value = host(url), icon = Icons.Outlined.OpenInNew) { uris.openUri(url) } }
    }
}

/** A food whole: its values, portions and details; changed, copied, logged. */
@Composable
fun FoodDetailScreen(id: String) {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    // the food shown: a version or copy made here is shown in place of the one opened
    var food by remember { mutableStateOf<Food?>(null) }
    var editing by remember { mutableStateOf(false) }
    var logging by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var all by rememberSaveable { mutableStateOf(false) }
    var reverting by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    suspend fun load() {
        model.load { model.api.food(food?.id ?: id) }?.let { food = it }
    }
    LaunchedEffect(id) { load() }
    val shown = food
    Screen(shown?.name ?: stringResource(R.string.food), {
        // at hand above a recipe's ingredients and the nutrients, as the Log at the bottom is not
        FilledTonalButton({ logging = true }, Modifier.padding(end = 8.dp), shown != null) {
            Icon(Icons.Filled.Add, null, Modifier.padding(end = 6.dp).size(18.dp))
            Text(stringResource(R.string.log))
        }
    }) {
        if (shown == null) return@Screen Loading()
        Form {
            Section(footer = if (shown.perUnit) stringResource(R.string.values_per, shown.unitName ?: stringResource(R.string.unit)) else stringResource(R.string.values_per_100_g)) {
                Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(14.dp)) {
                    if (shown.hasPhoto) ZoomablePhoto(PhotoSource.Food(shown.id), 88.dp)
                    Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                        Text(shown.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        shown.brand?.takeIf { it.isNotEmpty() }?.let { Text(it, color = secondary) }
                        val small = MaterialTheme.typography.bodySmall
                        listOfNotNull(shown.category?.ifEmpty { null }, shown.source).takeIf { it.isNotEmpty() }?.let { Text(it.joinToString(" · "), style = small, color = secondary) }
                        shown.sharedBy?.let { Text(stringResource(R.string.shared_by, it), style = small, color = secondary) }
                        MacroLine(shown.energy, shown.protein, shown.carbs, shown.fat, Modifier.padding(top = 4.dp))
                    }
                }
                if (shown.photoSource != null) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    if (shown.hasLabelPhoto == true) ZoomablePhoto(PhotoSource.FoodLabel(shown.id), 56.dp)
                    Column(Modifier.weight(1f)) {
                        if (shown.hasLabelPhoto == true) Text(stringResource(R.string.nutrition_label), style = MaterialTheme.typography.bodySmall)
                        PhotoCredit()
                    }
                }
                // the other photos: its label, the ingredients
                val photos = shown.photos.orEmpty().drop(1)
                if (photos.isNotEmpty()) PhotoStrip(emptyList(), photos.map { PhotoSource.FoodPhoto(shown.id, it) }) {}
            }
            // eaten up or not, saved at once; its storage follows
            if (shown.kind == FoodKind.RECIPE && shown.own) shown.eatenUp?.let { eaten ->
                Tiles {
                    ToggleRow(stringResource(R.string.eaten_up), eaten) { on ->
                        food = shown.copy(eatenUp = on)
                        model.scope.launch { food = model.load { model.api.setEatenUp(shown.id, on) } ?: shown }
                    }
                }
            }
            val ingredients = shown.ingredients.orEmpty()
            if (ingredients.isNotEmpty()) {
                Section(stringResource(R.string.ingredients), if (shown.own) stringResource(R.string.a_tap_on_an_ingredient_opens_its_food_change) else null) {
                    ingredients.forEach { ingredient -> LinkRow(ingredient.food.name, value = Format.grams(ingredient.grams)) { navigator.open { FoodDetailScreen(ingredient.food.id) } } }
                    shown.frying?.let { frying -> LinkRow(frying.oil.name, stringResource(R.string.taken_in_deep_frying), Format.grams(frying.uptake)) { navigator.open { FoodDetailScreen(frying.oil.id) } } }
                    shown.rawWeight?.let { ValueRow(stringResource(R.string.raw_weight), Format.grams(it)) }
                    shown.finalWeight?.let { ValueRow(stringResource(R.string.final_weight), Format.grams(it)) }
                    if (shown.own) ActionRow(stringResource(R.string.change_the_ingredients), Icons.Outlined.Edit) { editing = true }
                }
            }
            if (shown.kind == FoodKind.RECIPE) Notes(shown)   // the steps, where one cooks from them
            if (shown.kind == FoodKind.RECIPE && shown.own) RecipeAtHomeSection(shown, ::load)
            if (shown.kind == FoodKind.RECIPE && shown.own) StorageSection(shown.id, shown.storage) { food = food?.copy(storage = it, eatenUp = if (it != null) false else food?.eatenUp) }
            if (shown.portions.isNotEmpty()) Section(stringResource(R.string.portions)) {
                shown.portions.forEach { portion ->
                    val unit = shown.unitName ?: stringResource(R.string.unit)
                    ValueRow(portion.name, listOfNotNull(portion.units?.let { Format.number(it) + " × " + unit }, portion.grams?.let(Format::grams)).joinToString(" · "))
                }
            }
            val values = if (all) shown.nutrients else shown.nutrients.filter { it.code in mainNutrients }
            Section(stringResource(R.string.nutrients), if (shown.carbsWithoutFiber == true) stringResource(R.string.the_carbohydrates_are_a_european_labels) else null) {
                values.forEach { NutrientRow(it) }
                if (all || shown.nutrients.size > values.size) ActionRow(if (all) stringResource(R.string.fewer_nutrients) else stringResource(R.string.all_nutrients_2, shown.nutrients.size)) { all = !all }
            }
            if (shown.kind != FoodKind.RECIPE) Notes(shown)
            if (shown.barcodes.isNotEmpty()) Section(stringResource(R.string.barcodes)) { TextLine(shown.barcodes.joinToString(", "), style = LocalTextStyle.current.digits) }
            shown.provenance?.takeIf { it.isNotEmpty() }?.let { Section(stringResource(R.string.where_the_values_come_from)) { TextLine(it, style = MaterialTheme.typography.bodySmall) } }
            if (!shown.own || shown.basedOn != null) Tiles {
                TextLine(when {
                    shown.own -> stringResource(R.string.your_own_version_of_a_databases_food_it_takes)
                    shown.version != null -> stringResource(R.string.you_have_your_own_version_of_this_food_which)
                    else -> stringResource(R.string.edit_for_me_makes_your_own_version_of_this)
                }, secondary, MaterialTheme.typography.bodySmall)
            }
            Section {
                ActionRow(stringResource(R.string.log), Icons.Outlined.AddCircleOutline) { logging = true }
                if (shown.own) ActionRow(stringResource(R.string.change), Icons.Outlined.Edit) { editing = true }
                if (!shown.own) {
                    // a database's food: the user's own version to correct, which takes its place for them
                    AsyncRow(if (shown.version != null) stringResource(R.string.my_version) else stringResource(R.string.edit_for_me), Icons.Outlined.EditNote) {
                        model.load { model.api.foodVersion(shown.id) }?.let {
                            food = it
                            model.foodsChanged()
                            if (shown.version == null) editing = true
                        }
                    }
                } else if (shown.basedOn != null) {
                    ActionRow(stringResource(R.string.back_to_the_original), Icons.AutoMirrored.Outlined.Undo) { reverting = true }
                }
                AsyncRow(if (shown.own) stringResource(R.string.duplicate) else stringResource(R.string.copy_as_my_own), Icons.Outlined.ContentCopy) {
                    model.load { model.api.duplicateFood(shown.id) }?.let {
                        food = it
                        model.foodsChanged()
                    }
                }
                if (shown.own) {
                    ActionRow(stringResource(R.string.share), Icons.Outlined.Group) { sharing = true }
                    ActionRow(stringResource(R.string.delete), Icons.Outlined.Delete, destructive = true) { deleting = true }
                }
            }
        }
    }
    if (shown == null) return
    if (editing) {
        val recipe = shown.kind == FoodKind.RECIPE
        val close = {
            editing = false
            model.scope.launch { load() }
            Unit
        }
        Sheet(close, if (recipe) RECIPE_WIDTH else FORM_WIDTH) { if (recipe) RecipeEditorScreen(shown, close) else FoodEditorScreen(shown, shown.kind, close = close) }
    }
    if (sharing) Sheet({ sharing = false }) { ShareScreen(shown.name, food = shown.id) { sharing = false } }
    if (logging) Sheet({ logging = false }) { LogOnDiaryDay(shown.summary) { logging = false } }
    if (deleting) Confirm(stringResource(R.string.delete_2, shown.name), stringResource(R.string.delete), stringResource(R.string.the_food_goes_to_the_trash_you_can_bring_it), onClose = { deleting = false }) {
        model.scope.launch {
            if (model.attempt { model.api.removeFood(shown.id) }) {
                model.foodsChanged()
                navigator.close()
            }
        }
    }
    if (reverting) Confirm(stringResource(R.string.your_diary_entries_and_recipes_go_back_to_the), stringResource(R.string.back_to_the_original), onClose = { reverting = false }) {
        model.scope.launch {
            model.load { model.api.revertFoodVersion(shown.id) }?.let {
                food = it
                model.foodsChanged()
            }
        }
    }
}

/** A nutrient's value; tapped, it shows in another unit when it has one. */
@Composable
private fun NutrientRow(value: NutrientValue) {
    val model = LocalModel.current
    val units = model.shownUnits(value.code)
    if (units.size < 2) return ValueRow(model.nutrientName(value.code), model.nutrientValue(value.code, value.value))
    var open by remember { mutableStateOf(false) }
    Box {
        TileRow({ open = true }) {
            Text(model.nutrientName(value.code), Modifier.weight(1f))
            Text(model.nutrientValue(value.code, value.value), color = secondary, style = LocalTextStyle.current.digits)
        }
        Box(Modifier.align(Alignment.BottomEnd)) {
            Menu(open, { open = false }) { units.map { unit -> MenuItem(unit.symbol, checked = model.inputUnit(value.code)?.key == unit.key) { model.setInputUnit(value.code, unit) } } }
        }
    }
}

/** Logs a food on the day the diary is on (from the food's page): today, or the day the diary was left on. */
@Composable
private fun LogOnDiaryDay(food: FoodSummary, done: () -> Unit) {
    val model = LocalModel.current
    var diary by remember { mutableStateOf<DiaryDay?>(null) }
    LaunchedEffect(Unit) { diary = model.load { model.api.day(model.diaryDay(Days.today())) } }
    val day = diary
    if (day == null) Screen(stringResource(R.string.log)) { Loading() } else AddEntryScreen(food, day.day, "", day.mealGroups, done)
}
