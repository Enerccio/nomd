package io.github.enerccio.nomd.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SoupKitchen
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.Days
import io.github.enerccio.nomd.app.core.Format
import io.github.enerccio.nomd.app.core.StockText
import io.github.enerccio.nomd.app.core.Texts
import io.github.enerccio.nomd.client.answers
import io.github.enerccio.nomd.client.hasSaid
import io.github.enerccio.nomd.client.isOpen
import io.github.enerccio.nomd.client.said
import io.github.enerccio.nomd.protocol.ChatMessage
import io.github.enerccio.nomd.protocol.IngredientHave
import io.github.enerccio.nomd.protocol.PlannerChat
import io.github.enerccio.nomd.protocol.PlannerChatSummary
import io.github.enerccio.nomd.protocol.PlannerChoice
import io.github.enerccio.nomd.protocol.PlannerConfirm
import io.github.enerccio.nomd.protocol.PlannerDish
import io.github.enerccio.nomd.protocol.PlannerDishChange
import io.github.enerccio.nomd.protocol.PlannerDishState
import io.github.enerccio.nomd.protocol.PlannerHome
import io.github.enerccio.nomd.protocol.PlannerItem
import io.github.enerccio.nomd.protocol.PlannerOrigin
import io.github.enerccio.nomd.protocol.PlannerQuestion
import io.github.enerccio.nomd.protocol.ProfileInput
import io.github.enerccio.nomd.protocol.StockChange
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.net.URI
import java.time.Instant
import java.util.Locale
import java.util.UUID

/** The site of a page's address, as it is shown. */
internal fun host(url: String): String = runCatching { URI(url).host?.removePrefix("www.") }.getOrNull() ?: url

/** Something said whose sending failed: kept to be sent again. */
private data class Unsent(val chat: String, val begins: Boolean, val text: String)

/**
 * The cooking planner: the user says what they want to cook, the model asks what it needs, finds a real recipe and puts the dish on a card,
 * which is saved, planned and shopped for with one confirmation. The model answers on the server, also while the app is closed; the
 * conversation goes on when the planner is opened again.
 */
@Composable
fun PlannerScreen(close: () -> Unit) {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    var home by remember { mutableStateOf<PlannerHome?>(null) }
    var chat by remember { mutableStateOf<PlannerChat?>(null) }
    var unsent by remember { mutableStateOf<Unsent?>(null) }

    suspend fun send(what: Unsent) {
        unsent = what
        val answer = model.load {
            if (what.begins) model.api.beginPlanner(what.chat, what.text) else model.api.sayToPlanner(what.chat, what.text)
        } ?: return
        unsent = null
        chat = answer
    }

    /** Sends it again, unless it had arrived and only the answer was lost. */
    suspend fun resend(what: Unsent) {
        val there = model.quiet { model.api.plannerChat(what.chat) }?.takeIf { it.hasSaid(what.text) }
        if (there == null) return send(what)
        unsent = null
        chat = there
    }

    suspend fun say(text: String) = send(Unsent(chat?.id ?: UUID.randomUUID().toString(), chat == null, text))

    suspend fun loadHome() {
        home = model.load { model.api.planner() } ?: return if (home == null) close() else Unit
    }
    LaunchedEffect(Unit) {
        loadHome()
        // what is going on is shown again: an answer that came while the app was closed, a question, a dish not confirmed
        val last = home?.chats?.firstOrNull() ?: return@LaunchedEffect
        if (chat == null) chat = model.quiet { model.api.plannerChat(last.id) }?.takeIf { it.isOpen }
    }
    val working = chat?.takeIf { it.working }?.id
    LaunchedEffect(working) {
        while (working != null) {
            delay(1500)
            val now = model.quiet { model.api.plannerChat(working) } ?: continue
            if (chat?.id == working) chat = now
            if (!now.working) break
        }
    }
    Screen(stringResource(R.string.cooking_planner), {
        IconAction(Icons.Outlined.History, stringResource(R.string.earlier_conversations), home?.chats?.isNotEmpty() == true || chat != null) {
            navigator.open {
                EarlierPlannerChats(gone = { if (chat?.id == it) chat = null }) { id ->
                    model.scope.launch {
                        model.load { model.api.plannerChat(id) }?.let {
                            unsent = null
                            chat = it
                        }
                    }
                    navigator.close()
                }
            }
        }
        IconAction(Icons.Filled.Add, stringResource(R.string.new_conversation), chat != null || unsent != null) {
            chat = null
            unsent = null
        }
    }, close) {
        val about = home ?: return@Screen Loading()
        val shown = chat
        val messages = shown?.messages.orEmpty().map { ChatMessage(it.role, it.text.ifBlank { "–" }) } + listOfNotNull(unsent?.let { ChatMessage("user", it.text) })
        ChatPanel(Conversation(messages), stringResource(R.string.planner_placeholder), photos = false, draftKey = "planner", enabled = about.model && working == null, send = { say(it.text) }) {
            if (about.model && about.country == null) item { ShopCountry(about.proposedCountry) { loadHome() } }
            if (shown == null && unsent == null) {
                chatHint { stringResource(if (about.model) R.string.planner_welcome else R.string.no_model) }
                if (about.model && !about.webSearch) chatHint { stringResource(R.string.planner_no_web) }
            }
            unsent?.let { what -> item { Tiles { AsyncRow(stringResource(R.string.try_again), Icons.Outlined.Refresh) { resend(what) } } } }
            shown ?: return@ChatPanel
            shown.dishes.forEach { dish ->
                item("dish-${shown.id}-${dish.number}") {
                    if (dish.state == PlannerDishState.PROPOSED) ProposedDish(shown.id, dish, shown.working, { chat = it }, ::say) else ConfirmedDish(dish)
                }
            }
            if (!shown.working && !shown.unanswered && shown.questions.isNotEmpty()) item("questions") { Questions(shown.questions, ::say) }
            if (shown.working) item("working") {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    Text(shown.progress ?: stringResource(R.string.thinking), Modifier.weight(1f), color = secondary)
                    AsyncTextButton(stringResource(R.string.stop)) { model.load { model.api.stopPlanner(shown.id) }?.let { chat = it } }
                }
            }
            if (shown.unanswered && !shown.working && unsent == null) item("unanswered") {
                Tiles {
                    TextLine(shown.error ?: stringResource(R.string.no_answer_yet), if (shown.error == null) secondary else MaterialTheme.colorScheme.error)
                    AsyncRow(stringResource(R.string.ask_again), Icons.Outlined.Refresh, about.model) { model.load { model.api.sayToPlanner(shown.id, null) }?.let { chat = it } }
                }
            }
        }
    }
}

/** The conversations kept: a tap goes on with one, a deleted one is forgotten. */
@Composable
private fun EarlierPlannerChats(gone: (String) -> Unit, open: (String) -> Unit) {
    val model = LocalModel.current
    var chats by remember { mutableStateOf<List<PlannerChatSummary>?>(null) }
    var removing by remember { mutableStateOf<PlannerChatSummary?>(null) }
    LaunchedEffect(Unit) { chats = model.load { model.api.planner().chats }.orEmpty() }
    val delete = stringResource(R.string.delete)
    Screen(stringResource(R.string.earlier_conversations)) {
        val all = chats ?: return@Screen Loading()
        Page {
            tiles(all, { it.id }) { one ->
                TileRow({ open(one.id) }) {
                    TitleAndNote(one.title, if (one.working) stringResource(R.string.thinking) else Days.moment(Instant.parse(one.at)))
                    MenuButton({ listOf(MenuItem(delete, Icons.Outlined.Delete, destructive = true) { removing = one }) }, stringResource(R.string.more) + ": " + one.title)
                }
            }
        }
    }
    removing?.let { one ->
        Confirm(stringResource(R.string.delete_conversation), delete, onClose = { removing = null }) {
            model.scope.launch {
                if (model.attempt { model.api.forgetPlannerChat(one.id) }) {
                    chats = chats?.filter { it.id != one.id }
                    gone(one.id)
                }
            }
        }
    }
}

/** Asks once where the user shops, proposing the country of their language; it is their setting. */
@Composable
private fun ShopCountry(proposed: String?, saved: suspend () -> Unit) {
    val model = LocalModel.current
    var country by remember { mutableStateOf(proposed) }
    val countries = remember { Locale.getISOCountries().map { it to Locale.of("", it).displayCountry }.sortedWith(compareBy(java.text.Collator.getInstance()) { it.second }) }
    Section(footer = stringResource(R.string.shop_country_hint)) {
        PickerRow(stringResource(R.string.shop_country), countries, country) { country = it }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            AsyncButton(stringResource(R.string.save), enabled = country != null) { if (model.attempt { model.api.saveProfile(ProfileInput(country = country)) }) saved() }
        }
    }
}

/** What the model asks, with answers to tap: one answer to one question goes at once, more of them together. */
@Composable
private fun Questions(questions: List<PlannerQuestion>, say: suspend (String) -> Unit) {
    val uris = LocalUriHandler.current
    var picked by remember(questions) { mutableStateOf(questions.map { emptySet<PlannerChoice>() }) }
    val (busy, run) = rememberBusy()
    val atOnce = questions.size == 1 && !questions[0].several
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        questions.forEachIndexed { index, question ->
            Text(question.question, fontWeight = FontWeight.SemiBold)
            question.choices.forEach { choice ->
                val on = choice in picked[index]
                val pick = {
                    if (atOnce) run { say(choice.said) } else {
                        val now = if (on) picked[index] - choice else if (question.several) picked[index] + choice else setOf(choice)
                        picked = picked.mapIndexed { i, old -> if (i == index) now else old }
                    }
                }
                Tiles {
                    TileRow(pick, !busy, marked = on) {
                        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                            Text(choice.text)
                            choice.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = secondary) }
                            choice.url?.let { url -> TextButton({ uris.openUri(url) }, contentPadding = PaddingValues(0.dp)) { Text(host(url)) } }
                        }
                        if (on) Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        val answer = questions.answers(picked)
        if (!atOnce) Button({ run { say(answer) } }, enabled = answer.isNotEmpty() && !busy) { Text(stringResource(R.string.send)) }
    }
}

/** A dish that is saved: its recipe and the shopping list are a tap away. */
@Composable
private fun ConfirmedDish(dish: PlannerDish) {
    val navigator = LocalNavigator.current
    Section(dish.name) {
        TextLine(stringResource(if (dish.planned == true) R.string.cooking_planned else R.string.dish_confirmed), secondary)
        dish.saved?.let { recipe -> ActionRow(stringResource(R.string.open_recipe), Icons.Outlined.SoupKitchen) { navigator.open { FoodDetailScreen(recipe.id) } } }
        if (dish.planned == true) ActionRow(stringResource(R.string.shopping_list), Icons.Outlined.Checklist) { navigator.open { ShoppingListScreen(navigator::close) } }
    }
}

/** The dish to confirm: where its recipe comes from, how much and when, what it gives, what is at home and what is to be bought. */
@Composable
private fun ProposedDish(chat: String, dish: PlannerDish, working: Boolean, changed: (PlannerChat) -> Unit, say: suspend (String) -> Unit) {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    val uris = LocalUriHandler.current
    var portions by remember(dish.number, dish.portions) { mutableStateOf<Double?>(dish.portions) }
    var plan by remember(dish.number) { mutableStateOf(true) }
    var shopping by remember(dish.number) { mutableStateOf(true) }
    var steps by remember(dish.number) { mutableStateOf(false) }
    val latest by rememberUpdatedState(changed)

    suspend fun change(what: PlannerDishChange) = model.load { model.api.changeDish(chat, dish.number, what) }?.let { latest(it) } != null
    LaunchedEffect(portions) {
        val much = portions ?: return@LaunchedEffect
        if (much > 0 && much != dish.portions) {
            delay(700)   // while it is typed
            change(PlannerDishChange(portions = much))
        }
    }
    Section(dish.name) {
        when {
            dish.origin == PlannerOrigin.MODEL -> TextLine(stringResource(R.string.recipe_by_model), LocalMeaning.current.warning, MaterialTheme.typography.bodyMedium)
            dish.asItIs -> TextLine(stringResource(R.string.your_own_recipe), secondary, MaterialTheme.typography.bodyMedium)
            dish.recipe != null -> TextLine(stringResource(R.string.copy_of_recipe, dish.recipe!!.name), secondary, MaterialTheme.typography.bodyMedium)
        }
        dish.source?.let { url -> LinkRow(stringResource(R.string.recipe_page), value = host(url), icon = Icons.Outlined.OpenInNew) { uris.openUri(url) } }
        NumberRow(if (dish.servings == null) stringResource(R.string.how_many) else stringResource(R.string.portions), portions) { portions = it }
        ToggleRow(stringResource(R.string.some_day).replaceFirstChar { it.uppercase() }, dish.day == null) { on ->
            model.scope.launch { change(if (on) PlannerDishChange(someDay = true) else PlannerDishChange(day = Days.today())) }
        }
        dish.day?.let { day -> DayRow(stringResource(R.string.day), day) { model.scope.launch { change(PlannerDishChange(day = maxOf(it, Days.today()))) } } }
        TextLine(nutrients(dish), secondary, MaterialTheme.typography.bodySmall)
        if (dish.unknown.isNotEmpty()) TextLine(stringResource(R.string.no_values_for, dish.unknown.joinToString(", ")), LocalMeaning.current.warning, MaterialTheme.typography.bodySmall)
        val home = dish.items.filter { it.have != IngredientHave.MISSING }
        val buy = dish.items.filter { it.have != IngredientHave.HAVE }
        if (home.isNotEmpty()) {
            TextLine(stringResource(R.string.at_home_2), style = MaterialTheme.typography.titleSmall)
            home.forEach { ItemRow(chat, it, true, working, changed, say) }
        }
        if (buy.isNotEmpty()) {
            TextLine(stringResource(R.string.to_buy), style = MaterialTheme.typography.titleSmall)
            buy.forEach { ItemRow(chat, it, false, working, changed, say) }
        }
        dish.standIns.forEach { one ->
            ToggleRow(stringResource(R.string.stands_for, one.name, one.ingredient), one.accepted) { on ->
                val accepted = dish.standIns.filter { if (it.item == one.item) on else it.accepted }.map { it.item }
                model.scope.launch { change(PlannerDishChange(standIns = accepted)) }
            }
        }
        dish.steps?.ifBlank { null }?.let { text ->
            ActionRow(stringResource(R.string.steps), if (steps) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore) { steps = !steps }
            if (steps) TextLine(text, style = MaterialTheme.typography.bodyMedium)
        }
        ToggleRow(stringResource(R.string.plan_to_cook), plan) { plan = it }
        if (plan) ToggleRow(stringResource(R.string.missing_to_list), shopping) { shopping = it }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
            AsyncButton(stringResource(R.string.confirm), enabled = !working && (plan || !dish.asItIs) && (portions ?: 0.0) > 0) {
                val much = portions
                if (much != null && much != dish.portions && !change(PlannerDishChange(portions = much))) return@AsyncButton
                val answer = model.load { model.api.confirmDish(chat, dish.number, PlannerConfirm(plan, plan && shopping)) } ?: return@AsyncButton
                changed(answer)
                model.notice = Texts.get(if (plan) R.string.cooking_planned else R.string.dish_confirmed)
                model.foodsChanged()
                model.inventoryChanged()
                answer.dishes.firstOrNull { it.number == dish.number }?.saved?.let { recipe -> navigator.open { FoodDetailScreen(recipe.id) } }
            }
            AsyncTextButton(stringResource(R.string.discard), !working) { model.load { model.api.dropDish(chat, dish.number) }?.let(changed) }
        }
    }
}

@Composable
private fun nutrients(dish: PlannerDish): String {
    val values = listOf(
        Format.kcal(dish.energy), stringResource(R.string.protein) + " " + Format.grams(dish.protein), stringResource(R.string.carbs) + " " + Format.grams(dish.carbs),
        stringResource(R.string.fat) + " " + Format.grams(dish.fat), stringResource(R.string.fiber) + " " + Format.grams(dish.fiber),
    ).joinToString(" · ")
    val whole = stringResource(if (dish.servings == null) R.string.whole_recipe else R.string.one_portion).replaceFirstChar { it.uppercase() }
    val left = dish.left ?: return "$whole: $values"
    return "$whole: $values\n" + if (left >= 0) stringResource(R.string.left_of_day, Format.kcal(left)) else stringResource(R.string.over_day, Format.kcal(-left))
}

/** An ingredient: what of it is at home or has to be bought, what it replaces, and what at home may be it. */
@Composable
private fun ItemRow(chat: String, item: PlannerItem, home: Boolean, working: Boolean, changed: (PlannerChat) -> Unit, say: suspend (String) -> Unit) {
    val model = LocalModel.current
    // what is there only in part is in both lists: its replacement is told once
    val replaced = item.insteadOf?.takeIf { home || item.have == IngredientHave.MISSING }
    val much = if (!home) item.lacking ?: item.needed else if (item.have == IngredientHave.HAVE) item.needed else item.available
    TileRow {
        TitleAndNote(item.name, listOfNotNull(
            replaced?.let { stringResource(R.string.instead_of, it) + (item.effect?.let { effect -> ": $effect" } ?: "") },
            item.standsFor?.takeIf { home }?.let { stringResource(R.string.stands_for, item.name, it) },
        ).joinToString("\n").ifEmpty { null }, noteLines = 5)
        much?.let { Text(Format.number(it, 0) + " " + item.unit) }
    }
    if (replaced != null) {
        val original = stringResource(R.string.keep_original_say, replaced, item.name)
        Row(Modifier.padding(horizontal = 8.dp)) { AsyncTextButton(stringResource(R.string.keep_original), !working) { say(original) } }
    }
    val food = item.food
    if (!home && food != null) item.maybe.forEach { lot ->
        val remembered = stringResource(R.string.stand_in_remembered)
        Row(Modifier.padding(horizontal = 8.dp)) {
            AsyncTextButton(stringResource(R.string.is_it_this, StockText.name(lot))) {
                if (model.attempt { model.api.changeStock(lot.id, StockChange(food = food)) }) {
                    model.notice = remembered
                    model.inventoryChanged()
                    model.quiet { model.api.plannerChat(chat) }?.let(changed)
                }
            }
        }
    }
}
