package io.github.enerccio.nomd.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.AppModel
import io.github.enerccio.nomd.app.core.Drafts
import io.github.enerccio.nomd.app.core.Format
import io.github.enerccio.nomd.app.core.amountText
import io.github.enerccio.nomd.app.core.baseUnit
import io.github.enerccio.nomd.app.core.factor
import io.github.enerccio.nomd.app.core.grams
import io.github.enerccio.nomd.app.core.portion
import io.github.enerccio.nomd.client.adding
import io.github.enerccio.nomd.protocol.AcceptRequest
import io.github.enerccio.nomd.protocol.Bytes
import io.github.enerccio.nomd.protocol.ChatMessage
import io.github.enerccio.nomd.protocol.ChatRequest
import io.github.enerccio.nomd.protocol.DocumentInput
import io.github.enerccio.nomd.protocol.FoodSummary
import io.github.enerccio.nomd.protocol.FoodsRequest
import io.github.enerccio.nomd.protocol.LogRequest
import io.github.enerccio.nomd.protocol.MealGroup
import io.github.enerccio.nomd.protocol.ProposedEntry
import io.github.enerccio.nomd.protocol.ProposedInput
import io.github.enerccio.nomd.protocol.StockProposal
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer

/** The messages of a conversation with the assistant, as the API takes them (the whole conversation each turn). */
@Serializable
data class Conversation(
    val messages: List<ChatMessage> = emptyList(),
    /** The changes of the inventory the assistant proposed that wait for the user. */
    val changes: List<StockProposal> = emptyList(),
) {
    fun user(text: String, photos: List<Bytes> = emptyList(), documents: List<DocumentInput> = emptyList()) =
        copy(messages = messages + ChatMessage("user", text.ifEmpty { null }, photos.ifEmpty { null }, documents.ifEmpty { null }))

    fun assistant(text: String) = copy(messages = messages + ChatMessage("assistant", text))

    fun propose(more: List<StockProposal>?) = if (more.isNullOrEmpty()) this else copy(changes = changes.adding(more))
}

/** What the user sends in a turn. */
class Said(val text: String, val photos: List<Bytes>, val documents: List<DocumentInput>)

/** The messages, then what the user writes and the photos and PDFs they add. */
@Composable
fun ChatPanel(
    conversation: Conversation,
    placeholder: String,
    photos: Boolean = true,
    /** Keeps the text written and not sent under this key, so it outlives the app being stopped. */
    draftKey: String? = null,
    /** Off while nothing can be said. */
    enabled: Boolean = true,
    top: (@Composable () -> Unit)? = null,
    send: suspend (Said) -> Unit,
    extra: LazyListScope.() -> Unit,
) {
    val model = LocalModel.current
    val textKey = draftKey?.let { "chat-text.$it" }
    var text by remember { mutableStateOf(textKey?.let { Drafts.load(serializer<String>(), it, "") }.orEmpty()) }
    var attached by remember { mutableStateOf(emptyList<Bytes>()) }
    var documents by remember { mutableStateOf(emptyList<DocumentInput>()) }
    var sending by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    val focus = LocalFocusManager.current

    fun write(now: String) {
        text = now
        if (textKey != null) if (now.isEmpty()) Drafts.remove(textKey) else Drafts.save(serializer(), textKey, "", "", now)
    }

    fun submit() {
        val said = Said(text.trim(), attached, documents)
        write("")
        attached = emptyList()
        documents = emptyList()
        // the keyboard goes away so the answer and its proposal can be read; a tap on the field brings it back
        focus.clearFocus()
        sending = true
        model.scope.launch {
            try {
                send(said)
            } finally {
                sending = false
            }
        }
    }
    val count = conversation.messages.size
    LaunchedEffect(count) { if (count > 0) list.animateScrollToItem(count - 1 + if (top != null) 1 else 0) }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        LazyColumn(Modifier.weight(1f).widthIn(max = 760.dp).fillMaxWidth(), list, PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (top != null) item { top() }
            items(conversation.messages) { Bubble(it) }
            extra()
            if (sending) item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    Text(stringResource(R.string.thinking), color = secondary)
                }
            }
        }
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer), horizontalAlignment = Alignment.CenterHorizontally) {
            PhotoStrip(attached) { index -> attached = attached.filterIndexed { i, _ -> i != index } }
            DocumentStrip(documents) { index -> documents = documents.filterIndexed { i, _ -> i != index } }
            Row(Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.Bottom) {
                if (photos) {
                    val items = photoMenu(addDocuments = { documents = documents + it }) { attached = attached + it }
                    val pick = documentPicker { documents = documents + it }
                    val pdfs = stringResource(R.string.add_pdfs)
                    MenuButton({ items() + MenuItem(pdfs, Icons.Outlined.Description, onClick = pick) }, stringResource(R.string.add_photos), Icons.Outlined.AddAPhoto)
                }
                OutlinedTextField(
                    text, ::write, Modifier.weight(1f).padding(start = if (photos) 0.dp else 8.dp), placeholder = { Text(placeholder) }, maxLines = 6, shape = RoundedCornerShape(24.dp),
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
                    colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = LocalMeaning.current.tile, unfocusedContainerColor = LocalMeaning.current.tile),
                )
                IconAction(Icons.AutoMirrored.Filled.Send, stringResource(R.string.send), enabled && !sending && (text.isNotBlank() || attached.isNotEmpty() || documents.isNotEmpty()), MaterialTheme.colorScheme.primary, ::submit)
            }
        }
    }
}

/** Runs a turn: the user's message shows at once, and goes away again when the turn fails; what they said comes back with [failed]. */
suspend fun AppModel.turn(said: Said, conversation: () -> Conversation, change: (Conversation) -> Unit, ask: suspend (List<ChatMessage>) -> String) {
    val before = conversation()
    val asked = before.user(said.text, said.photos, said.documents)
    change(asked)
    try {
        change(asked.assistant(ask(asked.messages)))
    } catch (e: Exception) {
        change(before)
        report(e)
    }
}

@Composable
fun Bubble(message: ChatMessage) {
    val user = message.role == "user"
    Column(Modifier.fillMaxWidth().padding(start = if (user) 40.dp else 0.dp, end = if (user) 0.dp else 24.dp), Arrangement.spacedBy(6.dp), if (user) Alignment.End else Alignment.Start) {
        message.images?.takeIf { it.isNotEmpty() }?.let { images ->
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) { images.forEach { PhotoThumbnail(it, 76.dp) } }
        }
        message.documents?.forEach { DocumentChip(it.name) }
        message.text?.takeIf { it.isNotEmpty() }?.let {
            Box(
                Modifier.clip(RoundedCornerShape(16.dp)).background(if (user) MaterialTheme.colorScheme.primaryContainer else LocalMeaning.current.tile)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) { Markdown(it, style = MaterialTheme.typography.bodyLarge) }
        }
    }
}

/** What a chat says before its first message. */
fun LazyListScope.chatHint(text: @Composable () -> String) = item { Text(text(), color = secondary, style = MaterialTheme.typography.bodyMedium) }

// ---- logging by words and photos

/** The conversation and its proposal, kept until they are logged or closed. */
@Serializable
private data class LogDraft(val group: String, val conversation: Conversation = Conversation(), val proposal: List<ProposedEntry> = emptyList())

/**
 * Logging from words and photos: the model reads them, finds (or makes) the foods and proposes entries; the user changes the amounts and
 * logs them.
 */
@Composable
fun AssistantLogScreen(day: String, group: String?, groups: List<MealGroup>, close: () -> Unit) {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    val key = "chat.log.$day"
    var draft by remember { mutableStateOf(LogDraft(group.orEmpty())) }

    fun inputs() = draft.proposal.map { ProposedInput(it.food.id, it.amount, it.portion, it.amountText, it.note) }
    Screen(stringResource(R.string.log_by_words), onClose = {
        Drafts.remove(key)
        close()
    }) {
        ChatPanel(draft.conversation, stringResource(R.string.what_did_you_eat_2_eggs_a_coffee_with_milk), draftKey = key, top = { KeepsDraft(key, "", draft) { draft = it } }, send = { said ->
            model.turn(said, { draft.conversation }, { draft = draft.copy(conversation = it) }) { messages ->
                val answer = model.api.assistantLog(LogRequest(day, draft.group.ifEmpty { null }, messages, inputs().ifEmpty { null }))
                draft = draft.copy(proposal = answer.proposal)
                answer.text
            }
        }) {
            if (draft.conversation.messages.isEmpty()) {
                chatHint { stringResource(R.string.write_what_you_ate_or_add_photos_of_the_plate) }
                chatHint { stringResource(R.string.a_pdf_a_restaurants_nutrition_table_say_goes) }
            }
            if (draft.proposal.isNotEmpty()) item {
                Section(stringResource(R.string.proposal)) {
                    val change = stringResource(R.string.change_the_amount)
                    val remove = stringResource(R.string.remove)
                    draft.proposal.forEachIndexed { index, entry ->
                        val edit = {
                            navigator.open {
                                PickAmountScreen(entry.food, entry.amount, entry.portion) { amount, portion ->
                                    draft = draft.copy(proposal = draft.proposal.mapIndexed { i, old -> if (i == index) old.with(amount, portion) else old })
                                    navigator.close()
                                }
                            }
                        }
                        TileRow(edit) {
                            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                                Text(entry.food.name)
                                Text(amountText(entry), style = MaterialTheme.typography.bodySmall, color = secondary)
                                entry.note?.takeIf { it.isNotEmpty() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = secondary) }
                            }
                            Text(Format.number(entry.energy, 0), style = LocalTextStyle.current.digits)
                            MenuButton({
                                listOf(MenuItem(change, onClick = edit), MenuItem(remove, destructive = true) { draft = draft.copy(proposal = draft.proposal.filterIndexed { i, _ -> i != index }) })
                            }, entry.food.name)
                        }
                    }
                    GroupRow(groups, draft.group) { draft = draft.copy(group = it) }
                    AsyncRow(stringResource(R.string.log_on_the_diary, draft.proposal.size), Icons.Filled.CheckCircle) {
                        if (model.attempt { model.logged(model.api.acceptProposal(AcceptRequest(day, draft.group.ifEmpty { null }, inputs()))) }) {
                            Drafts.remove(key)
                            model.diaryChanged()
                            close()
                        }
                    }
                }
            }
        }
    }
}

/** The proposal with another amount, its values counted again. */
internal fun ProposedEntry.with(amount: Double, portion: String?): ProposedEntry {
    val factor = food.factor(amount, portion) ?: return copy(amount = amount, portion = portion, amountText = null)
    return copy(
        amount = amount, portion = portion, amountText = null, grams = food.grams(amount, portion), energy = food.energy?.times(factor),
        protein = food.protein?.times(factor), carbs = food.carbs?.times(factor), fat = food.fat?.times(factor),
    )
}

private fun amountText(entry: ProposedEntry): String {
    // the server writes the amount as the web shows it; the app's own text only when it sends none
    entry.amountText?.takeIf { it.isNotEmpty() }?.let { return it }
    val portion = entry.food.portion(entry.portion) ?: return Format.number(entry.amount) + " " + entry.food.baseUnit
    return Format.number(entry.amount) + " × " + portion.name + (entry.grams?.let { " (" + Format.grams(it) + ")" } ?: "")
}

// ---- foods from label photos

/** Photos of labels (and words): the model finds the foods or creates them with the label's values. [use] picks one of them (a recipe's new ingredient); without it they open. */
@Composable
fun FoodsFromPhotosScreen(close: () -> Unit, use: ((FoodSummary) -> Unit)? = null) {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    var conversation by remember { mutableStateOf(Conversation()) }
    var created by remember { mutableStateOf(emptyList<FoodSummary>()) }
    Screen(stringResource(R.string.foods_from_photos), onClose = close) {
        ChatPanel(conversation, stringResource(R.string.anything_the_photos_dont_show), send = { said ->
            model.turn(said, { conversation }, { conversation = it }) { messages ->
                val answer = model.api.assistantFoods(FoodsRequest(messages))
                created = (created + answer.created).distinctBy { it.id }
                answer.text
            }
        }) {
            if (conversation.messages.isEmpty()) {
                chatHint { stringResource(R.string.add_photos_of_a_product_the_front_the) }
                chatHint { stringResource(R.string.a_pdf_a_restaurants_nutrition_table_say_goes) }
            }
            if (created.isNotEmpty()) item {
                Section(stringResource(R.string.made)) {
                    created.forEach { food ->
                        TileRow({ navigator.open { FoodDetailScreen(food.id) } }) {
                            FoodParts(food)
                            if (use != null) Button({ use(food) }) { Text(stringResource(R.string.use)) }
                        }
                    }
                }
            }
        }
    }
}

// ---- asking about the diary

@Composable
fun DayChatScreen(day: String, close: () -> Unit) {
    val model = LocalModel.current
    val key = "chat.day.$day"
    var conversation by remember { mutableStateOf(Conversation()) }
    Screen(stringResource(R.string.ask), onClose = {
        Drafts.remove(key)
        close()
    }) {
        ChatPanel(conversation, stringResource(R.string.ask_about_your_diary), photos = false, draftKey = key, top = { KeepsDraft(key, "", conversation) { conversation = it } }, send = { said ->
            var proposed: List<StockProposal>? = null
            model.turn(said, { conversation }, { conversation = it }) { messages ->
                val answer = model.api.assistantChat(ChatRequest(day, messages))
                proposed = answer.changes
                answer.text
            }
            conversation = conversation.propose(proposed)
        }) {
            if (conversation.messages.isEmpty()) chatHint { stringResource(R.string.ask_anything_about_your_diary_what_you_ate) }
            proposedChanges(conversation) { conversation = conversation.copy(changes = emptyList()) }
        }
    }
}
