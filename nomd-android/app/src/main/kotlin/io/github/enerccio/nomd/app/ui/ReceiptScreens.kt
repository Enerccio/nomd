package io.github.enerccio.nomd.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.HideImage
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.Days
import io.github.enerccio.nomd.app.core.Format
import io.github.enerccio.nomd.app.core.StockText
import io.github.enerccio.nomd.app.core.Texts
import io.github.enerccio.nomd.app.core.baseUnit
import io.github.enerccio.nomd.client.ConnectionError
import io.github.enerccio.nomd.client.ReceiptQueue
import io.github.enerccio.nomd.client.WaitingReceipt
import io.github.enerccio.nomd.protocol.Receipt
import io.github.enerccio.nomd.protocol.ReceiptChange
import io.github.enerccio.nomd.protocol.ReceiptEffect
import io.github.enerccio.nomd.protocol.ReceiptFile
import io.github.enerccio.nomd.protocol.ReceiptFileInput
import io.github.enerccio.nomd.protocol.ReceiptLine
import io.github.enerccio.nomd.protocol.ReceiptLineChange
import io.github.enerccio.nomd.protocol.ReceiptLineKind
import io.github.enerccio.nomd.protocol.ReceiptMatch
import io.github.enerccio.nomd.protocol.ReceiptRepeated
import io.github.enerccio.nomd.protocol.ReceiptStatus
import io.github.enerccio.nomd.protocol.ReceiptText
import io.github.enerccio.nomd.protocol.StockUnit
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Whether the server is still to read it. */
internal val Receipt.isRead: Boolean get() = status == ReceiptStatus.WAITING || status == ReceiptStatus.RUNNING

/** Its shop and day, or only that it is a receipt. */
private fun name(receipt: Receipt): String = listOfNotNull(receipt.shop ?: Texts.get(R.string.receipt), receipt.day?.let(Days::medium)).joinToString(" · ")

private fun state(receipt: Receipt): Int = when {
    receipt.isRead -> R.string.the_receipt_is_being_read
    receipt.status == ReceiptStatus.FAILED -> R.string.no_receipt_could_be_read_from_it
    else -> R.string.a_receipt_waits_to_be_checked
}

private fun match(match: ReceiptMatch): Int = when (match) {
    ReceiptMatch.REMEMBERED -> R.string.remembered
    ReceiptMatch.SCANNED -> R.string.scanned
    ReceiptMatch.PROPOSED -> R.string.proposed
    else -> R.string.picked_by_you
}

private fun effect(effect: ReceiptEffect): Int = when (effect) {
    ReceiptEffect.ADDS -> R.string.will_be_added
    ReceiptEffect.PRICES -> R.string.gets_its_price
    ReceiptEffect.WEIGHS -> R.string.gets_its_weight_and_price
    ReceiptEffect.ADDS_REST -> R.string.fewer_were_scanned_the_rest_is_added
    ReceiptEffect.FEWER -> R.string.more_were_scanned_than_paid_for
    else -> R.string.left_out
}

/** How much was bought: "2 × 250 g", "512 g", "6 pcs". */
private fun amount(line: ReceiptLine): String {
    val size = line.size
    return if (line.unit == StockUnit.PACKAGE && size != null) Format.number(line.amount) + " × " + StockText.measure(size, line.food) else StockText.count(line.amount, line.unit)
}

private fun label(line: ReceiptLine): String = line.name ?: line.text ?: Texts.get(R.string.unreadable)

/** The receipt this one repeats, which is of the same day. */
private fun repeated(repeats: ReceiptRepeated, receipt: Receipt): String = receipt.day?.let { repeats.name.replace(it, Days.medium(it)) } ?: repeats.name

/** The receipts: a new one from photos or a PDF, those this phone still has to send, and the ones on the server. */
@Composable
internal fun ReceiptsScreen() {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    var receipts by remember { mutableStateOf<List<Receipt>?>(null) }
    var unreachable by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    val status = model.receiptStatus

    suspend fun load() {
        try {
            receipts = model.api.receipts()
            unreachable = false
        } catch (_: ConnectionError) {
            // the page still takes a new one
            unreachable = true
        } catch (e: Exception) {
            model.report(e)
        }
    }
    LaunchedEffect(LocalShown.current, model.inventoryVersion) { load() }
    LaunchedEffect(Unit) { model.sendReceipts() }
    val reading = receipts?.any { it.isRead } == true
    LaunchedEffect(reading) {
        while (reading) {
            delay(3000)
            model.quiet { model.api.receipts() }?.let { receipts = it }
        }
    }
    Screen(stringResource(R.string.receipts)) {
        Page({
            model.sendReceipts()
            load()
        }) {
            item {
                Tiles {
                    ActionRow(stringResource(R.string.add_a_receipt), Icons.Outlined.DocumentScanner) { adding = true }
                    LinkRow(stringResource(R.string.remembered_texts), icon = Icons.Outlined.Translate) { navigator.open { ReceiptTextsScreen() } }
                }
            }
            gap()
            if (status.receipts.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.only_on_this_phone)) }
                tiles(status.receipts, { "waiting-" + it.id }) { WaitingRow(it, status.offline) }
                if (status.offline) item { Footnote(stringResource(R.string.no_connection_the_photos_are_kept)) }
                gap()
            } else if (unreachable) {
                item { Notice(stringResource(R.string.no_connection_a_new_receipt_is_kept)) }
                gap()
            }
            val shown = receipts
            if (shown == null) {
                if (!unreachable) item { Loading() }
            } else if (shown.isEmpty()) {
                item { Tiles { TextLine(stringResource(R.string.no_receipts_yet), secondary) } }
            } else {
                tiles(shown, { it.id }) { receipt ->
                    TileRow({ navigator.open(receipt.id) { ReceiptScreen(receipt.id) } }) {
                        val done = receipt.status == ReceiptStatus.DONE
                        TitleAndNote(name(receipt), if (done) null else stringResource(state(receipt)), noteColor = if (receipt.isRead) secondary else LocalMeaning.current.warning)
                        receipt.total?.let { Text(StockText.money(it, receipt.currency), style = LocalTextStyle.current.digits) }
                    }
                }
            }
        }
    }
    if (adding) Sheet({ adding = false }) { ReceiptAddScreen { adding = false } }
}

/** A receipt this phone still has to send, or that the server refused. */
@Composable
private fun WaitingRow(receipt: WaitingReceipt, offline: Boolean) {
    val model = LocalModel.current
    val refused = receipt.refused
    val delete = stringResource(R.string.delete)
    val again = stringResource(R.string.try_again)
    TileRow {
        val added = Instant.ofEpochMilli(receipt.added).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))
        TitleAndNote(added, refused ?: if (offline) null else stringResource(R.string.sending_receipt), 4, if (refused != null) MaterialTheme.colorScheme.error else secondary)
        MenuButton({
            listOfNotNull(
                if (refused == null) null else MenuItem(again, Icons.Outlined.Refresh) {
                    model.scope.launch {
                        model.receipts?.retry(receipt.id)
                        model.inventoryChanged()
                    }
                },
                MenuItem(delete, Icons.Outlined.Delete, destructive = true) { model.scope.launch { model.receipts?.remove(receipt.id) } },
            )
        }, stringResource(R.string.more))
    }
}

/** A new receipt: the photos of its parts from top to bottom, or its PDF. It is kept on the phone and sent; the server reads it. */
@Composable
private fun ReceiptAddScreen(close: () -> Unit) {
    val model = LocalModel.current
    // a photo has no name
    val parts = remember { mutableStateListOf<ReceiptFileInput>() }

    fun add(files: List<ReceiptFileInput>) {
        parts += files.take(ReceiptQueue.MAX_FILES - parts.size)
    }
    val tooLarge = parts.sumOf { it.data.data.size.toLong() } > ReceiptQueue.MAX_BYTES
    val up = stringResource(R.string.move_up)
    val down = stringResource(R.string.move_down)
    val pdf = documentPicker { documents -> add(documents.map { ReceiptFileInput(it.name ?: "receipt.pdf", it.data) }) }
    Screen(stringResource(R.string.add_a_receipt), {
        BarButton(stringResource(R.string.send), parts.isNotEmpty() && !tooLarge) {
            if (model.attempt { model.receipts?.add(parts.toList()) }) {
                model.sendReceipts()
                close()
            }
        }
    }) {
        Form {
            Section(footer = stringResource(R.string.photos_of_one_receipt_a_long_one_in_parts)) {
                PhotoRow(
                    stringResource(if (parts.isEmpty()) R.string.add_photos else R.string.add_the_next_part), prepare = Photos::receipt,
                    addDocuments = { documents -> add(documents.map { ReceiptFileInput(it.name ?: "receipt.pdf", it.data) }) },
                ) { photos -> add(photos.map { ReceiptFileInput(data = it) }) }
                ActionRow(stringResource(R.string.add_a_pdf), Icons.Outlined.Description, onClick = pdf)
            }
            if (parts.isNotEmpty()) Tiles {
                parts.forEachIndexed { index, part ->
                    TileRow {
                        if (part.name == null) PhotoThumbnail(part.data, 56.dp) else Icon(Icons.Outlined.Description, null, Modifier.padding(16.dp), tint = secondary)
                        Text(part.name ?: stringResource(R.string.receipt_part, index + 1), Modifier.weight(1f))
                        if (parts.size > 1) {
                            IconAction(Icons.Outlined.ArrowUpward, up, index > 0) { parts.add(index - 1, parts.removeAt(index)) }
                            IconAction(Icons.Outlined.ArrowDownward, down, index < parts.lastIndex) { parts.add(index + 1, parts.removeAt(index)) }
                        }
                        IconAction(Icons.Filled.Close, stringResource(R.string.remove)) { parts.removeAt(index) }
                    }
                }
            }
            if (tooLarge) Footnote(stringResource(R.string.together_they_are_too_large_to_send_remove_one), MaterialTheme.colorScheme.error)
        }
    }
}

private enum class ReceiptSheet { HEAD, REMOVE, READ, FILES }

/** One receipt: how far its reading is, then its lines to correct and confirm; a confirmed one shows what it was. */
@Composable
private fun ReceiptScreen(id: String) {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    var receipt by remember { mutableStateOf<Receipt?>(null) }
    var line by remember { mutableStateOf<ReceiptLine?>(null) }
    var sheet by remember { mutableStateOf<ReceiptSheet?>(null) }
    var sameOpen by remember { mutableStateOf(false) }
    var outOpen by remember { mutableStateOf(false) }

    suspend fun load() {
        model.load { model.api.receipt(id) }?.let { receipt = it }
    }

    suspend fun change(work: suspend () -> Receipt): Boolean = model.load(work)?.also { receipt = it } != null

    suspend fun confirm(again: Boolean) {
        if (change { model.api.confirmReceipt(id, again) }) {
            model.inventoryChanged()
            navigator.close()
        } else {
            // it may have been confirmed or changed elsewhere
            model.quiet { model.api.receipt(id) }?.let { receipt = it }
        }
    }
    LaunchedEffect(Unit) { load() }
    val reading = receipt?.isRead == true
    LaunchedEffect(reading) {
        while (reading) {
            delay(2000)
            model.quiet { model.api.receipt(id) }?.let { receipt = it }
        }
    }
    val readAgain = stringResource(R.string.read_again)
    val removeFiles = stringResource(R.string.remove_the_photos)
    val delete = stringResource(R.string.delete)
    Screen(receipt?.let(::name).orEmpty(), {
        MenuButton({
            val now = receipt
            val files = now != null && !now.isRead && !now.files.isNullOrEmpty()
            listOfNotNull(
                if (files && now?.status != ReceiptStatus.DONE) MenuItem(readAgain, Icons.Outlined.Refresh) { sheet = ReceiptSheet.READ } else null,
                if (files) MenuItem(removeFiles, Icons.Outlined.HideImage) { sheet = ReceiptSheet.FILES } else null,
                MenuItem(delete, Icons.Outlined.Delete, destructive = true) { sheet = ReceiptSheet.REMOVE },
            )
        }, stringResource(R.string.more))
    }) {
        val shown = receipt ?: return@Screen Loading()
        val draft = shown.status == ReceiptStatus.DRAFT
        val lines = shown.lines.orEmpty()
        // what could not be read is not hidden: it may be food
        val out = lines.filter { it.out && it.kind != ReceiptLineKind.UNREADABLE }
        val same = lines.filter { draft && !it.out && it.effect == ReceiptEffect.PRICES }
        val first = lines - out.toSet() - same.toSet()
        val row = @Composable { one: ReceiptLine ->
            LineRow(one, shown.currency, draft, { line = one }) { taken ->
                model.scope.launch { change { model.api.changeReceipt(id, one.number, ReceiptLineChange(out = !taken)) } }
            }
        }
        Page(::load) {
            item {
                when {
                    shown.isRead -> Tiles { BusyRow(stringResource(R.string.the_receipt_is_being_read)) }
                    shown.status == ReceiptStatus.FAILED -> Tiles {
                        Warning(stringResource(R.string.no_receipt_could_be_read_from_it))
                        shown.error?.let { TextLine(it, secondary, MaterialTheme.typography.bodySmall) }
                        if (!shown.files.isNullOrEmpty()) AsyncRow(readAgain, Icons.Outlined.Refresh) { change { model.api.readReceipt(id) } }
                    }
                    else -> Head(shown, draft, { sheet = ReceiptSheet.HEAD }, ::confirm)
                }
            }
            gap()
            if (first.isNotEmpty()) {
                tiles(first, { "line-" + it.number }) { row(it) }
                gap()
            }
            if (same.isNotEmpty()) {
                val open = sameOpen || first.isEmpty()
                item { Fold(stringResource(R.string.as_scanned, same.size), open) { sameOpen = !open } }
                if (open) tiles(same, { "line-" + it.number }) { row(it) }
                gap()
            }
            if (out.isNotEmpty()) {
                item { Fold(stringResource(R.string.left_out_2, out.size), outOpen) { outOpen = !outOpen } }
                if (outOpen) tiles(out, { "line-" + it.number }) { row(it) }
                gap()
            }
            val missing = shown.notPaid.orEmpty()
            if (missing.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.scanned_not_on_the_receipt)) }
                tiles(missing, { "missing-" + it.item }) { ValueRow(it.name.orEmpty(), StockText.count(it.amount, it.unit)) }
                gap()
            }
            val files = shown.files.orEmpty()
            if (files.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.files)) }
                tiles(files, { "file-" + it.id }) { file ->
                    AsyncRow(file.name ?: stringResource(R.string.file), if (file.type == PDF) Icons.Outlined.Description else Icons.Outlined.Image) {
                        model.load { model.api.receiptFile(id, file.id) }?.let { open(context, file, it) { model.error = Texts.get(R.string.no_app_on_this_device_opens_the_file) } }
                    }
                }
            }
        }
    }
    line?.let { one ->
        val close = { line = null }
        Sheet(close) { LineScreen(one, receipt?.currency) { sent -> if (change { model.api.changeReceipt(id, one.number, sent) }) close() } }
    }
    val close = { sheet = null }
    when (sheet) {
        ReceiptSheet.HEAD -> receipt?.let { shown -> Sheet(close) { HeadScreen(shown) { sent -> if (change { model.api.changeReceipt(id, sent) }) close() } } }
        ReceiptSheet.REMOVE -> Confirm(stringResource(R.string.delete_the_receipt), delete, onClose = close) {
            model.scope.launch {
                if (model.attempt { model.api.removeReceipt(id) }) {
                    model.inventoryChanged()
                    navigator.close()
                }
            }
        }
        ReceiptSheet.READ -> Confirm(stringResource(R.string.read_it_again), readAgain, destructive = false, onClose = close) { model.scope.launch { change { model.api.readReceipt(id) } } }
        ReceiptSheet.FILES -> Confirm(stringResource(R.string.remove_the_photos_2), removeFiles, onClose = close) { model.scope.launch { change { model.api.removeReceiptFiles(id) } } }
        null -> Unit
    }
}

private const val PDF = "application/pdf"

/** Shows a file of a receipt in the device's app for it. */
private suspend fun open(context: Context, file: ReceiptFile, data: ByteArray, none: () -> Unit) {
    val uri = withContext(Dispatchers.IO) {
        val folder = File(context.cacheDir, "files").apply {
            deleteRecursively()
            mkdirs()
        }
        val copy = File(folder, if (file.type == PDF) "receipt.pdf" else "receipt.jpg").apply { writeBytes(data) }
        FileProvider.getUriForFile(context, context.packageName + ".files", copy)
    }
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, file.type ?: "image/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    } catch (_: ActivityNotFoundException) {
        none()
    }
}

@Composable
private fun Warning(text: String) = TileRow {
    val color = LocalMeaning.current.warning
    Icon(Icons.Outlined.WarningAmber, null, tint = color)
    Text(text, color = color)
}

/** What the receipt is of, what the user should know before confirming, and the button that confirms it. */
@Composable
private fun Head(receipt: Receipt, draft: Boolean, edit: () -> Unit, confirm: suspend (Boolean) -> Unit) = Tiles {
    val (busy, run) = rememberBusy()
    val small = MaterialTheme.typography.bodySmall
    val repeats = receipt.repeats
    val difference = receipt.difference
    val total = receipt.total
    if (repeats != null) Warning(stringResource(R.string.you_have_added_this_receipt_before_nothing_is_added, repeated(repeats, receipt)))
    if (difference != null && total != null) Warning(
        stringResource(R.string.the_lines_add_up_to_the_receipt_says_something, StockText.money(total + difference, receipt.currency), StockText.money(total, receipt.currency)),
    )
    if (draft && receipt.trip != null) TextLine(stringResource(R.string.it_completes_your_shopping_what_you_scanned_gets_its), secondary, small)
    if (draft) receipt.words?.takeIf { it.isNotEmpty() }?.let { TextLine(it, secondary, small) }
    TileRow(if (draft) edit else null) {
        TitleAndNote(receipt.shop ?: stringResource(R.string.shop), listOfNotNull(receipt.day?.let(Days::medium), receipt.time).joinToString(", "))
        if (total != null) Text(StockText.money(total, receipt.currency), style = LocalTextStyle.current.digits)
        if (draft) Icon(Icons.Outlined.Edit, stringResource(R.string.change), Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
    }
    if (draft) Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Button({ run { confirm(repeats != null) } }, Modifier.fillMaxWidth(), enabled = !busy) {
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else Text(stringResource(if (repeats == null) R.string.add_to_the_inventory else R.string.add_it_again))
        }
    }
}

/** A title that shows and hides the lines under it. */
@Composable
private fun Fold(title: String, open: Boolean, turn: () -> Unit) = Box(Modifier.padding(bottom = 2.dp)) {
    Tiles {
        TileRow(turn) {
            Text(title, Modifier.weight(1f))
            Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = secondary)
        }
    }
}

@Composable
private fun LineRow(line: ReceiptLine, currency: String?, draft: Boolean, edit: () -> Unit, take: (Boolean) -> Unit) = TileRow(if (draft) edit else null) {
    if (draft) Checkbox(!line.out, take)
    val small = MaterialTheme.typography.bodySmall
    val warning = LocalMeaning.current.warning
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Text(label(line))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            when (line.kind) {
                ReceiptLineKind.DEPOSIT -> Text(stringResource(R.string.deposit), style = small)
                ReceiptLineKind.NOT_FOOD -> Text(stringResource(R.string.not_food), style = small)
                ReceiptLineKind.UNREADABLE -> Text(stringResource(R.string.unreadable), style = small, color = warning)
                else -> Text(amount(line), style = small, fontWeight = FontWeight.SemiBold)
            }
            if (draft && !line.out) line.match?.let { Text(stringResource(match(it)), style = small, color = if (it == ReceiptMatch.PROPOSED) warning else secondary) }
        }
        if (draft && !line.out) line.effect?.let { Text(stringResource(effect(it)), style = small, color = MaterialTheme.colorScheme.primary) }
        line.text?.takeIf { it != line.name }?.let { Text(it, style = small, fontFamily = FontFamily.Monospace, color = secondary) }
    }
    line.price?.let { Text(StockText.money(it, currency), style = LocalTextStyle.current.digits) }
}

/** Corrects a line: which food it is (or only its name), how much of it, the size of one and the price. */
@Composable
private fun LineScreen(line: ReceiptLine, currency: String?, save: suspend (ReceiptLineChange) -> Unit) {
    val navigator = LocalNavigator.current
    var food by remember { mutableStateOf(line.food) }
    var name by remember { mutableStateOf(line.name.orEmpty()) }
    var unit by remember { mutableStateOf(line.unit) }
    var amount by remember { mutableStateOf<Double?>(line.amount) }
    var size by remember { mutableStateOf(line.size) }
    var price by remember { mutableStateOf(line.price) }
    val picked = food
    val typed = name.trim()
    val pick = stringResource(R.string.pick_the_food)
    Screen(label(line), {
        BarButton(stringResource(R.string.save), (amount ?: 0.0) > 0 && (picked != null || typed.isNotEmpty())) {
            save(
                ReceiptLineChange(
                    food = picked?.id?.takeIf { it != line.food?.id }, name = typed.takeIf { picked == null && (line.food != null || it != line.name) },
                    unit = unit, amount = amount, size = if (unit == StockUnit.GRAMS) null else size ?: 0.0, price = price, out = false,
                ),
            )
        }
    }) {
        Form {
            Section(footer = if (picked == null) stringResource(R.string.without_a_food_it_is_added_by_its_name) else null) {
                line.text?.let { TextLine(it, secondary, LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace)) }
                val search = { navigator.open { FoodSearchScreen(SearchMode.Choose(pick) { food = it }, navigator::close) } }
                if (picked != null) {
                    FoodRow(picked, onClick = search)
                    ActionRow(stringResource(R.string.no_food_only_a_name), Icons.Filled.Close) { food = null }
                } else {
                    ActionRow(pick, Icons.Filled.Search, onClick = search)
                    TextRow(stringResource(R.string.or_only_a_name), name, capitalize = true) { name = it }
                }
            }
            Section {
                PickerRow(
                    stringResource(R.string.amount),
                    listOf(StockUnit.PACKAGE to stringResource(R.string.packages), StockUnit.GRAMS to stringResource(R.string.by_weight), StockUnit.PIECE to stringResource(R.string.pieces)), unit,
                ) { unit = it }
                NumberRow(stringResource(R.string.how_many), amount, "g".takeIf { unit == StockUnit.GRAMS }) { amount = it }
                if (unit != StockUnit.GRAMS) NumberRow(stringResource(R.string.size_of_one), size, picked?.baseUnit ?: "g") { size = it }
                NumberRow(stringResource(R.string.price), price, currency) { price = it }
            }
        }
    }
}

/** Corrects what the receipt says of itself. */
@Composable
private fun HeadScreen(receipt: Receipt, save: suspend (ReceiptChange) -> Unit) {
    var shop by remember { mutableStateOf(receipt.shop.orEmpty()) }
    var day by remember { mutableStateOf(receipt.day ?: Days.today()) }
    var time by remember { mutableStateOf(receipt.time.orEmpty()) }
    var total by remember { mutableStateOf(receipt.total) }
    var currency by remember { mutableStateOf(receipt.currency.orEmpty()) }
    Screen(stringResource(R.string.receipt), {
        BarButton(stringResource(R.string.save)) { save(ReceiptChange(shop = shop.trim(), day = day, time = time, total = total, currency = currency.trim())) }
    }) {
        Form {
            Section {
                TextRow(stringResource(R.string.shop), shop, capitalize = true) { shop = it }
                DayRow(stringResource(R.string.day), day) { day = it }
                TimeRow(stringResource(R.string.time), time) { time = it }
                NumberRow(stringResource(R.string.total), total) { total = it }
                TextRow(stringResource(R.string.currency), currency) { currency = it }
            }
        }
    }
}

/** What the shops' short texts mean, and which food at home stands for another one, as the user confirmed it; each can be forgotten. */
@Composable
private fun ReceiptTextsScreen() {
    val model = LocalModel.current
    var texts by remember { mutableStateOf<List<ReceiptText>?>(null) }

    suspend fun load() {
        texts = model.load { model.api.receiptTexts() } ?: texts.orEmpty()
    }
    LaunchedEffect(Unit) { load() }
    val forget = stringResource(R.string.forget)
    Screen(stringResource(R.string.remembered_texts)) {
        val shown = texts ?: return@Screen Loading()
        Page(::load) {
            if (shown.isEmpty()) item { Tiles { TextLine(stringResource(R.string.nothing_is_remembered_yet), secondary) } }
            tiles(shown, { it.id }) { text ->
                TileRow {
                    TitleAndNote(
                        listOfNotNull(text.food.name, text.size?.let { StockText.measure(it, text.food) }).joinToString(" · "),
                        listOfNotNull(text.text, text.shop).joinToString(" · "),
                    )
                    MenuButton({
                        listOf(MenuItem(forget, Icons.Outlined.Delete, destructive = true) {
                            model.scope.launch { if (model.attempt { model.api.forgetReceiptText(text.id) }) texts = texts?.filterNot { it.id == text.id } }
                        })
                    }, stringResource(R.string.more))
                }
            }
            item { Footnote(stringResource(R.string.what_the_shops_short_texts_mean_as_you_confirmed)) }
            gap()
            item { StandInsSection() }
        }
    }
}
