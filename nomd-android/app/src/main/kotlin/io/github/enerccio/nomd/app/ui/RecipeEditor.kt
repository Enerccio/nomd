package io.github.enerccio.nomd.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Scale
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.Drafts
import io.github.enerccio.nomd.app.core.Format
import io.github.enerccio.nomd.app.core.baseUnit
import io.github.enerccio.nomd.app.core.grams
import io.github.enerccio.nomd.app.core.portion
import io.github.enerccio.nomd.app.core.value
import io.github.enerccio.nomd.protocol.Bytes
import io.github.enerccio.nomd.protocol.ChatMessage
import io.github.enerccio.nomd.protocol.Food
import io.github.enerccio.nomd.protocol.FoodSummary
import io.github.enerccio.nomd.protocol.Frying
import io.github.enerccio.nomd.protocol.FryingEstimate
import io.github.enerccio.nomd.protocol.FryingInput
import io.github.enerccio.nomd.protocol.FryingRequest
import io.github.enerccio.nomd.protocol.Ingredient
import io.github.enerccio.nomd.protocol.IngredientInput
import io.github.enerccio.nomd.protocol.Portion
import io.github.enerccio.nomd.protocol.RecipeDraftInput
import io.github.enerccio.nomd.protocol.RecipeInput
import io.github.enerccio.nomd.protocol.RecipePreview
import io.github.enerccio.nomd.protocol.RecipeRequest
import io.github.enerccio.nomd.protocol.StockProposal
import java.util.Collections
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable

/** The width of a form's dialog on a tablet. */
val FORM_WIDTH = 640.dp

/** The width of the recipe editor's dialog on a tablet: room for the assistant beside the recipe. */
val RECIPE_WIDTH = 1180.dp

/** An ingredient being edited. */
@Serializable
internal data class EditIngredient(val food: FoodSummary, val amount: Double, val portion: String?) {
    val input get() = IngredientInput(food.id, amount, portion)
    val grams: Double? get() = food.grams(amount, portion)
}

/**
 * A recipe's deep frying as it is edited: the oil, what it weighed before and after frying (without the fryer), the crumbs of the food left
 * in it and the oil lost otherwise. The food took in what the oil lost, plus the crumbs (they weigh on the oil after), less the loss; that
 * much oil counts as an ingredient.
 */
@Serializable
internal data class FryingEdit(
    val on: Boolean = false, val oil: FoodSummary? = null, val before: Double? = null, val after: Double? = null, val crumbs: Double? = null, val loss: Double? = null,
    val note: String? = null,
) {
    /** The oil the food took in, g: 0 until both weights are there. */
    val uptake: Double get() = if (before == null || after == null) 0.0 else maxOf(0.0, before - after + (crumbs ?: 0.0) - (loss ?: 0.0))

    /** As sent: an object without oil takes the frying away. */
    val input: FryingInput get() = if (on && oil != null) FryingInput(oil.id, before, after, crumbs, loss, note) else FryingInput()

    companion object {
        fun of(frying: Frying?) = if (frying == null) FryingEdit() else FryingEdit(true, frying.oil, frying.before, frying.after, frying.crumbs, frying.loss, frying.note)
    }
}

/** The fields kept while they are not saved. */
@Serializable
internal data class RecipeEdit(
    val name: String = "", val category: String = "", val notes: String = "", val ingredients: List<EditIngredient> = emptyList(), val finalWeight: Double? = null,
    val portions: List<Portion> = emptyList(), val defaultPortion: String? = null, val frying: FryingEdit = FryingEdit(),
) {
    val input get() = RecipeInput(
        name = name.trim(), category = category, notes = notes, portions = portions.filled, defaultPortion = portions.filled.defaultKey(defaultPortion),
        finalWeight = finalWeight ?: 0.0, ingredients = ingredients.map { it.input }, frying = frying.input,
    )

    /** The recipe as it stands, as the models are told it. */
    val told get() = RecipeDraftInput(name.ifEmpty { null }, ingredients.map { it.input }, finalWeight, portions)

    companion object {
        fun ingredients(list: List<Ingredient>?) = list.orEmpty().map { EditIngredient(it.food, it.amount ?: it.grams ?: 0.0, it.portion) }

        fun of(recipe: Food?) = if (recipe == null) RecipeEdit() else RecipeEdit(
            recipe.name, recipe.category.orEmpty(), recipe.notes.orEmpty(), ingredients(recipe.ingredients), recipe.finalWeight, recipe.portions,
            recipe.defaultPortion, FryingEdit.of(recipe.frying),
        )
    }
}

/**
 * A recipe by weight: its ingredients, the final weight (weighed in a pot of the kitchenware, less the pot and its lid), its portions; with
 * the assistant, which changes it from words and photos of the scale: beside the recipe on a tablet, over it on a phone.
 */
@Composable
fun RecipeEditorScreen(recipe: Food?, close: () -> Unit) {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    val key = "recipe." + (recipe?.id ?: "new")
    var edit by remember { mutableStateOf(RecipeEdit.of(recipe)) }
    var preview by remember { mutableStateOf<RecipePreview?>(null) }
    var conversation by remember { mutableStateOf(Conversation()) }
    var pots by remember { mutableStateOf(false) }
    val title = if (recipe == null) stringResource(R.string.new_recipe) else stringResource(R.string.change_the_recipe)
    val photosSent = stringResource(R.string.photos_sent_earlier)
    // the conversation the server kept (the assistant may have been open before the app was closed)
    LaunchedEffect(Unit) {
        val kept = model.quiet { model.api.recipeChat(recipe?.id) } ?: return@LaunchedEffect
        if (conversation.messages.isEmpty()) conversation = Conversation(kept.messages.map { message ->
            val photos = message.role == "user" && message.photos > 0
            ChatMessage(message.role, listOfNotNull(message.text.ifEmpty { null }, photosSent.takeIf { photos }).joinToString("\n\n"))
        })
    }
    LaunchedEffect(edit.ingredients, edit.finalWeight, edit.frying) {
        if (edit.ingredients.isEmpty()) {
            preview = null
            return@LaunchedEffect
        }
        delay(400)
        model.quiet { model.api.previewRecipe(RecipeInput(finalWeight = edit.finalWeight, ingredients = edit.ingredients.map { it.input }, frying = edit.frying.input)) }?.let { preview = it }
    }

    suspend fun save() {
        // the conversation held while the recipe was not saved becomes the recipe's
        val done = model.attempt { if (recipe != null) model.api.changeRecipe(recipe.id, edit.input) else model.api.createRecipe(edit.input, adoptChat = conversation.messages.isNotEmpty()) }
        if (!done) return
        Drafts.remove(key)
        model.foodsChanged()
        close()
    }
    val assistant = @Composable {
        ChatPanel(conversation, stringResource(R.string.add_200_g_of_rice_the_pot_weighs), draftKey = "recipe-chat." + (recipe?.id ?: "new"), send = { said ->
            var proposed: List<StockProposal>? = null
            model.turn(said, { conversation }, { conversation = it }) { messages ->
                val answer = model.api.assistantRecipe(RecipeRequest(recipe?.id, edit.told, messages))
                val changed = answer.draft
                edit = edit.copy(name = changed.name?.ifEmpty { null } ?: edit.name, ingredients = RecipeEdit.ingredients(changed.ingredients), finalWeight = changed.finalWeight, portions = changed.portions)
                proposed = answer.changes
                answer.text
            }
            conversation = conversation.propose(proposed)
        }) {
            if (conversation.messages.isEmpty()) {
                chatHint { stringResource(R.string.tell_the_assistant_what_goes_into_the_recipe) }
                chatHint { stringResource(R.string.a_pdf_a_restaurants_nutrition_table_say_goes) }
            }
            proposedChanges(conversation) { conversation = conversation.copy(changes = emptyList()) }
        }
    }
    val clear = @Composable {
        AsyncTextButton(stringResource(R.string.clear), conversation.messages.isNotEmpty()) { if (model.attempt { model.api.clearRecipeChat(recipe?.id) }) conversation = Conversation() }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val beside = maxWidth >= 840.dp
        Screen(title, {
            if (!beside) IconAction(Icons.Outlined.AutoAwesome, stringResource(R.string.recipe_assistant), tint = MaterialTheme.colorScheme.primary) { navigator.open { Screen(stringResource(R.string.recipe_assistant), { clear() }) { assistant() } } }
            BarButton(stringResource(R.string.save), edit.name.isNotBlank() && edit.ingredients.isNotEmpty()) { save() }
        }, onClose = {
            Drafts.remove(key)
            close()
        }) {
            Row {
                Box(Modifier.weight(1.1f)) {
                    Form {
                        KeepsDraft(key, edit.name.ifEmpty { title }, edit) { edit = it }
                        RecipeForm(edit, preview, { pots = true }) { edit = it(edit) }
                    }
                }
                if (beside) {
                    VerticalDivider()
                    Column(Modifier.weight(1f)) {
                        Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.recipe_assistant), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            clear()
                        }
                        assistant()
                    }
                }
            }
        }
    }
    if (pots) Sheet({ pots = false }) {
        WeighScreen {
            edit = edit.copy(finalWeight = it)
            pots = false
        }
    }
}

@Composable
private fun RecipeForm(edit: RecipeEdit, preview: RecipePreview?, weigh: () -> Unit, change: ((RecipeEdit) -> RecipeEdit) -> Unit) {
    val navigator = LocalNavigator.current
    Section {
        TextRow(stringResource(R.string.name), edit.name, capitalize = true) { now -> change { it.copy(name = now) } }
        TextRow(stringResource(R.string.category), edit.category, capitalize = true) { now -> change { it.copy(category = now) } }
    }
    Section(stringResource(R.string.ingredients), stringResource(R.string.tap_an_ingredient_to_change_its_amount_its)) {
        val up = stringResource(R.string.move_up)
        val down = stringResource(R.string.move_down)
        val remove = stringResource(R.string.remove)

        fun swap(index: Int, with: Int) = change { now -> now.copy(ingredients = now.ingredients.toMutableList().also { Collections.swap(it, index, with) }) }
        edit.ingredients.forEachIndexed { index, ingredient ->
            TileRow({
                navigator.open {
                    PickAmountScreen(ingredient.food, ingredient.amount, ingredient.portion) { amount, portion ->
                        change { now -> now.copy(ingredients = now.ingredients.mapIndexed { i, old -> if (i == index) old.copy(amount = amount, portion = portion) else old }) }
                        navigator.close()
                    }
                }
            }) {
                // a portion (or a unit of a supplement) says what it was; plain grams are on the right already
                val portion = ingredient.food.portion(ingredient.portion)
                TitleAndNote(ingredient.food.name, when {
                    portion != null -> Format.number(ingredient.amount) + " × " + portion.name
                    ingredient.grams == null -> Format.number(ingredient.amount) + " " + ingredient.food.baseUnit
                    else -> null
                })
                ingredient.grams?.let { Text(Format.grams(it), color = secondary, style = LocalTextStyle.current.digits) }
                MenuButton({
                    listOf(
                        MenuItem(up, Icons.Filled.KeyboardArrowUp, enabled = index > 0) { swap(index, index - 1) },
                        MenuItem(down, Icons.Filled.KeyboardArrowDown, enabled = index < edit.ingredients.lastIndex) { swap(index, index + 1) },
                        MenuItem(remove, Icons.Outlined.Delete, destructive = true) { change { now -> now.copy(ingredients = now.ingredients.filterIndexed { i, _ -> i != index }) } },
                    )
                }, ingredient.food.name)
            }
        }
        val pick = stringResource(R.string.ingredient)
        ActionRow(stringResource(R.string.add_an_ingredient), Icons.Filled.Add) {
            navigator.open { FoodSearchScreen(SearchMode.Pick(pick, creates = true) { food, amount, portion -> change { it.copy(ingredients = it.ingredients + EditIngredient(food, amount, portion)) } }, navigator::close) }
        }
    }
    Section(footer = stringResource(R.string.what_the_cooked_recipe_weighs_the_difference)) {
        NumberRow(stringResource(R.string.final_weight), edit.finalWeight, "g") { now -> change { it.copy(finalWeight = now) } }
        ActionRow(stringResource(R.string.weighed_in_a_pot), Icons.Outlined.Scale, onClick = weigh)
    }
    FryingSection(edit) { frying -> change { it.copy(frying = frying(it.frying)) } }
    PortionsSection(edit.portions, edit.defaultPortion, byCount = true) { portions, default -> change { it.copy(portions = portions, defaultPortion = default) } }
    Section(stringResource(R.string.values)) {
        if (preview == null) return@Section TextLine(stringResource(R.string.add_ingredients_to_see_the_values), secondary)
        ValueRow(stringResource(R.string.raw_weight), Format.grams(preview.rawWeight))
        ValueRow(stringResource(R.string.final_weight), Format.grams(preview.finalWeight ?: preview.rawWeight))
        ValueRow(stringResource(R.string.whole_recipe), Format.kcal(preview.totals.value("energy")))
        Column(Modifier.fillMaxWidth().padding(rowPadding), Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.per_100_g), style = MaterialTheme.typography.bodySmall, color = secondary)
            preview.per100.let { MacroLine(it.value("energy"), it.value("protein"), it.value("carbs"), it.value("fat")) }
        }
    }
    Tiles { TextRow(stringResource(R.string.notes), edit.notes, 2..8) { now -> change { it.copy(notes = now) } } }
}

/** The deep frying in the recipe editor: whether it was deep fried, in which oil, the weights and what the food took in. */
@Composable
private fun FryingSection(edit: RecipeEdit, change: ((FryingEdit) -> FryingEdit) -> Unit) {
    val navigator = LocalNavigator.current
    val frying = edit.frying
    val footer = stringResource(R.string.weigh_the_oil_without_the_fryer_before_and)
    Section(footer = footer.takeIf { frying.on }) {
        ToggleRow(stringResource(R.string.deep_fried), frying.on) { on -> change { it.copy(on = on) } }
        if (!frying.on) return@Section
        val oilTitle = stringResource(R.string.frying_oil)
        LinkRow(oilTitle, value = frying.oil?.name ?: stringResource(R.string.choose)) { navigator.open { FoodSearchScreen(SearchMode.Choose(oilTitle) { oil -> change { it.copy(oil = oil) } }, navigator::close) } }
        NumberRow(stringResource(R.string.oil_before_frying), frying.before, "g") { now -> change { it.copy(before = now) } }
        NumberRow(stringResource(R.string.oil_after_frying), frying.after, "g") { now -> change { it.copy(after = now) } }
        NumberRow(stringResource(R.string.crumbs_in_the_oil), frying.crumbs, "g") { now -> change { it.copy(crumbs = now) } }
        NumberRow(stringResource(R.string.oil_lost_otherwise), frying.loss, "g") { now -> change { it.copy(loss = now) } }
        val weighed = frying.before != null && frying.after != null
        if (weighed) {
            val grams = Format.grams(frying.uptake)
            TextLine(frying.oil?.energy?.let { stringResource(R.string.the_food_took_in_of_oil, grams, Format.kcal(it * frying.uptake / 100)) } ?: stringResource(R.string.the_food_took_in_of_oil_2, grams))
        }
        frying.note?.takeIf { it.isNotEmpty() }?.let { TextLine(it, secondary, MaterialTheme.typography.bodySmall) }
        ActionRow(stringResource(R.string.estimate_with_ai), Icons.Outlined.AutoAwesome, weighed) {
            navigator.open {
                FryingEstimateScreen(edit.told, frying.input) { estimate ->
                    change { it.copy(crumbs = estimate.crumbs, loss = estimate.loss, note = estimate.reason) }
                    navigator.close()
                }
            }
        }
    }
}

/** Asks the model for a deep frying's crumbs and oil loss, from photos of the oil and the food and words. */
@Composable
private fun FryingEstimateScreen(draft: RecipeDraftInput, frying: FryingInput, estimated: (FryingEstimate) -> Unit) {
    val model = LocalModel.current
    var photos by remember { mutableStateOf(emptyList<Bytes>()) }
    var words by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf<String?>(null) }
    Screen(stringResource(R.string.estimate_with_ai), {
        BarButton(stringResource(R.string.estimate)) {
            val message = ChatMessage("user", words.trim().ifEmpty { "No description: estimate from what you have." }, photos.ifEmpty { null })
            val result = model.load { model.api.assistantFrying(FryingRequest(draft, frying, message)) } ?: return@BarButton
            if (result.crumbs != null && result.loss != null) estimated(result) else answer = result.text
        }
    }) {
        Form {
            Section {
                TextLine(stringResource(R.string.add_photos_of_the_oil_after_frying_its), secondary, MaterialTheme.typography.bodyMedium)
                PhotoStrip(photos) { index -> photos = photos.filterIndexed { i, _ -> i != index } }
                PhotoRow(stringResource(R.string.add_photos)) { photos = photos + it }
                TextRow(stringResource(R.string.what_you_fried_and_how), words, 2..6) { words = it }
            }
            answer?.let { Tiles { Markdown(it, Modifier.padding(rowPadding)) } }
        }
    }
}
