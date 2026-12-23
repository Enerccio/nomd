package io.github.enerccio.nomd.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.Days
import io.github.enerccio.nomd.app.core.Format
import io.github.enerccio.nomd.protocol.BloodworkRequest
import io.github.enerccio.nomd.protocol.Bytes
import io.github.enerccio.nomd.protocol.ChatMessage
import io.github.enerccio.nomd.protocol.DocumentInput
import io.github.enerccio.nomd.protocol.LabFile
import io.github.enerccio.nomd.protocol.LabFileInput
import io.github.enerccio.nomd.protocol.LabHistoryPoint
import io.github.enerccio.nomd.protocol.LabMarker
import io.github.enerccio.nomd.protocol.LabReport
import io.github.enerccio.nomd.protocol.LabReportInput
import io.github.enerccio.nomd.protocol.LabResultInput
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class BloodworkSheet { HAND, READ }

/**
 * Bloodwork: the blood test reports, the latest first, and the markers measured, each opening its history. A report is entered by hand or
 * read from photos or the lab's PDF by the language model, then checked and saved.
 */
@Composable
fun BloodworkScreen() {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    var reports by remember { mutableStateOf<List<LabReport>?>(null) }
    var markers by remember { mutableStateOf(emptyList<LabMarker>()) }
    var sheet by remember { mutableStateOf<BloodworkSheet?>(null) }

    suspend fun load() {
        model.load {
            markers = model.api.labMarkers()
            reports = model.api.labReports()
        }
    }
    val reload = {
        model.scope.launch { load() }
        Unit
    }
    LaunchedEffect(Unit) { load() }
    Screen(stringResource(R.string.bloodwork), {
        val hand = stringResource(R.string.enter_by_hand)
        val read = stringResource(R.string.read_from_photos_or_a_pdf)
        MenuButton({ listOf(MenuItem(hand, Icons.Outlined.Edit) { sheet = BloodworkSheet.HAND }, MenuItem(read, Icons.Outlined.DocumentScanner) { sheet = BloodworkSheet.READ }) }, stringResource(R.string.add_a_report), Icons.Filled.AddCircle, tint = MaterialTheme.colorScheme.primary)
    }) {
        val shown = reports ?: return@Screen Loading()
        Page(::load) {
            if (shown.isEmpty()) item { Tiles { TextLine(stringResource(R.string.no_reports_yet_enter_one_by_hand_or_read_it), secondary) } }
            else item { SectionHeader(stringResource(R.string.reports)) }
            tiles(shown, { it.id ?: it.hashCode() }) { report ->
                TileRow({ navigator.open { LabReportScreen(report.id.orEmpty(), markers, reload) } }) {
                    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                        Text(labDay(report.day, report.time))
                        Text(listOfNotNull(report.lab, stringResource(R.string.results, report.resultCount)).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = secondary)
                    }
                    if (report.outOfRange > 0) Text(stringResource(R.string.out_of_range, report.outOfRange), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
            val measured = markers.filter { it.measured }
            if (measured.isNotEmpty()) {
                gap()
                item { SectionHeader(stringResource(R.string.markers)) }
                tiles(measured, { "marker-" + it.code }) { marker -> LinkRow(marker.name, value = marker.categoryName) { navigator.open { LabHistoryScreen(marker) } } }
            }
        }
    }
    sheet?.let {
        val close = { sheet = null }
        Sheet(close) {
            val saved: (LabReport) -> Unit = {
                reload()
                close()
            }
            if (it == BloodworkSheet.HAND) LabReportEditor(null, null, emptyList(), markers, saved) else BloodworkReadScreen(markers, saved)
        }
    }
}

@Composable
private fun labDay(day: String?, time: String? = null): String = if (day == null) stringResource(R.string.no_day) else listOfNotNull(Days.medium(day), time).joinToString(" ")

/** "143 mmol/L", or the text of a result that is not a number. */
internal fun labValue(value: Double?, text: String?, unit: String?): String = if (value != null) listOfNotNull(Format.number(value), unit?.ifEmpty { null }).joinToString(" ") else text?.ifEmpty { null } ?: "–"

/** "137–145", "< 5", "> 1", null for no range. */
internal fun labRange(low: Double?, high: Double?): String? = when {
    low != null && high != null -> Format.number(low) + "–" + Format.number(high)
    low != null -> "> " + Format.number(low)
    high != null -> "< " + Format.number(high)
    else -> null
}

private fun isOut(flag: String) = flag == "low" || flag == "high"

/** A result's value over its range, in red outside it. */
@Composable
private fun LabValue(value: Double?, text: String?, unit: String?, low: Double?, high: Double?, flag: String) {
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(labValue(value, text, unit), color = if (isOut(flag)) MaterialTheme.colorScheme.error else Color.Unspecified, style = LocalTextStyle.current.digits, fontWeight = if (isOut(flag)) FontWeight.SemiBold else null)
        labRange(low, high)?.let { Text(it, style = MaterialTheme.typography.bodySmall.digits, color = secondary) }
    }
}

/** A report: its day, lab and note, the results with their ranges (out of range in red, a marker opens its history), the files; edited or moved to the trash. */
@Composable
private fun LabReportScreen(id: String, markers: List<LabMarker>, changed: () -> Unit) {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    var report by remember { mutableStateOf<LabReport?>(null) }
    var editing by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    LaunchedEffect(id) { report = model.load { model.api.labReport(id) } }
    val shown = report
    val noApp = stringResource(R.string.no_app_on_this_device_opens_the_file)

    /** Fetches the file into the cache and opens it in the device's app for it. */
    suspend fun open(file: LabFile) {
        val data = model.load { model.api.labFile(id, file.id) } ?: return
        val pdf = file.type == "application/pdf"
        val name = (file.name ?: file.id).map { if (it.isLetterOrDigit() || it in ".-_ ") it else '_' }.joinToString("")
        val uri = withContext(Dispatchers.IO) {
            val folder = File(context.cacheDir, "files").apply {
                deleteRecursively()
                mkdirs()
            }
            val copy = File(folder, if (pdf && !name.endsWith(".pdf")) "$name.pdf" else name).apply { writeBytes(data) }
            FileProvider.getUriForFile(context, context.packageName + ".files", copy)
        }
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, if (pdf) "application/pdf" else file.type ?: "image/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        } catch (_: ActivityNotFoundException) {
            model.error = noApp
        }
    }
    Screen(stringResource(R.string.report), {
        val edit = stringResource(R.string.edit)
        val delete = stringResource(R.string.delete)
        MenuButton({ listOf(MenuItem(edit, Icons.Outlined.Edit) { editing = true }, MenuItem(delete, Icons.Outlined.Delete, destructive = true) { removing = true }) }, stringResource(R.string.report), enabled = shown != null)
    }) {
        if (shown == null) return@Screen Loading()
        Form {
            Section {
                ValueRow(stringResource(R.string.day), labDay(shown.day, shown.time))
                shown.lab?.let { ValueRow(stringResource(R.string.lab), it) }
                shown.note?.let { TextLine(it) }
            }
            Section(stringResource(R.string.results_2)) {
                shown.results.orEmpty().forEach { result ->
                    val marker = markers.firstOrNull { it.code == result.marker }
                    TileRow(marker?.let { { navigator.open { LabHistoryScreen(it) } } }) {
                        TitleAndNote(result.markerName ?: result.name ?: "–", result.name?.takeIf { it != result.markerName })
                        LabValue(result.value, result.text, result.unit, result.low, result.high, result.flag)
                    }
                }
            }
            val files = shown.files.orEmpty()
            if (files.isNotEmpty()) Section(stringResource(R.string.files)) {
                val delete = stringResource(R.string.delete)
                files.forEach { file ->
                    val (busy, run) = rememberBusy()
                    TileRow({ run { open(file) } }, !busy) {
                        if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        else Icon(if (file.type == "application/pdf") Icons.Outlined.Description else Icons.Outlined.Image, null, tint = MaterialTheme.colorScheme.primary)
                        Text(file.name ?: stringResource(R.string.file), Modifier.weight(1f))
                        MenuButton({ listOf(MenuItem(delete, Icons.Outlined.Delete, destructive = true) { model.scope.launch { model.load { model.api.removeLabFile(id, file.id) }?.let { report = it } } }) }, file.name ?: stringResource(R.string.file))
                    }
                }
            }
        }
    }
    if (removing) Confirm(stringResource(R.string.move_this_report_to_the_trash), stringResource(R.string.delete), onClose = { removing = false }) {
        model.scope.launch {
            if (model.attempt { model.api.removeLabReport(id) }) {
                changed()
                navigator.close()
            }
        }
    }
    if (editing && shown != null) Sheet({ editing = false }) {
        LabReportEditor(id, shown, emptyList(), markers) {
            report = it
            editing = false
            changed()
        }
    }
}

/** A marker's results over time: the values on a chart with the latest reference range, then each report's. */
@Composable
private fun LabHistoryScreen(marker: LabMarker) {
    val model = LocalModel.current
    var points by remember { mutableStateOf<List<LabHistoryPoint>?>(null) }
    LaunchedEffect(marker.code) { points = model.load { model.api.labHistory(marker.code) } }
    Screen(marker.name) {
        val shown = points ?: return@Screen Loading()
        Form {
            val numbers = shown.filter { it.value != null && Days.date(it.day) != null }
            if (numbers.size > 1) {
                val chart = remember(shown) { numbers.map { ChartPoint(Days.date(it.day)!!, it.value!!, isOut(it.flag)) } }
                Tiles {
                    DayChart(line = chart, dots = chart, limits = listOfNotNull(numbers.last().low, numbers.last().high), height = 220.dp) { day ->
                        val point = numbers.last { it.day == day.toString() }
                        Days.medium(point.day) + " · " + labValue(point.value, point.text, point.unit)
                    }
                }
            }
            Section {
                if (shown.isEmpty()) TextLine(stringResource(R.string.no_results_of_this_marker_yet), secondary)
                shown.asReversed().forEach { point ->
                    TileRow {
                        Text(Days.medium(point.day), Modifier.weight(1f))
                        LabValue(point.value, point.text, point.unit, point.low, point.high, point.flag)
                    }
                }
            }
        }
    }
}

/** A result as it is edited. */
private data class EditedResult(
    val marker: String? = null, val name: String = "", val value: Double? = null, val text: String = "", val unit: String = "", val low: Double? = null, val high: Double? = null,
) {
    val input get() = LabResultInput(marker, name.ifEmpty { null }, value, text.ifEmpty { null }, unit.ifEmpty { null }, low, high)
    val empty get() = value == null && text.isEmpty()
}

/** Enters or changes a report: the day and time, the lab, a note and the results; files read with it (the photos, the PDF) are saved with it. */
@Composable
private fun LabReportEditor(id: String?, report: LabReport?, files: List<LabFileInput>, markers: List<LabMarker>, saved: (LabReport) -> Unit) {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    var day by remember { mutableStateOf(report?.day ?: Days.today()) }
    var time by remember { mutableStateOf(report?.time.orEmpty()) }
    var lab by remember { mutableStateOf(report?.lab.orEmpty()) }
    var note by remember { mutableStateOf(report?.note.orEmpty()) }
    var results by remember {
        mutableStateOf(report?.results.orEmpty().map { EditedResult(it.marker, it.name.orEmpty(), it.value, it.text.orEmpty(), it.unit.orEmpty(), it.low, it.high) })
    }

    fun open(index: Int) = navigator.open { results.getOrNull(index)?.let { shown -> LabResultEditor(shown, markers) { now -> results = results.mapIndexed { i, old -> if (i == index) now else old } } } }
    Screen(if (id == null) stringResource(R.string.new_report) else stringResource(R.string.edit_report), {
        BarButton(stringResource(R.string.save)) {
            val input = LabReportInput(day, time, lab, note, results.filterNot { it.empty }.map { it.input }, files.ifEmpty { null })
            model.load { model.api.saveLabReport(id, input) }?.let(saved)
        }
    }) {
        Form {
            Section {
                DayRow(stringResource(R.string.day), day) { day = it }
                TimeRow(stringResource(R.string.time_of_the_draw), time) { time = it }
                TextRow(stringResource(R.string.lab), lab, capitalize = true) { lab = it }
                TextRow(stringResource(R.string.note), note, 1..6) { note = it }
            }
            Section(stringResource(R.string.results_2), stringResource(R.string.a_result_without_a_value_or_a_text_is_left)) {
                results.forEachIndexed { index, result ->
                    TileRow({ open(index) }) {
                        Text(markers.firstOrNull { it.code == result.marker }?.name ?: result.name.ifEmpty { stringResource(R.string.pick_a_marker) }, Modifier.weight(1f))
                        Text(labValue(result.value, result.text, result.unit), color = secondary, style = LocalTextStyle.current.digits)
                        IconAction(Icons.Outlined.Delete, stringResource(R.string.remove), tint = secondary) { results = results.filterIndexed { i, _ -> i != index } }
                    }
                }
                ActionRow(stringResource(R.string.add_a_result), Icons.Filled.Add) {
                    results = results + EditedResult()
                    open(results.lastIndex)
                }
            }
            if (files.isNotEmpty()) Tiles { TextLine(stringResource(R.string.files_are_saved_with_the_report, files.size), secondary) }
        }
    }
}

/** One result: its marker (picked from the catalog and the user's own, or a new one by its name), the value or a text, the unit and the reference range. */
@Composable
private fun LabResultEditor(result: EditedResult, markers: List<LabMarker>, change: (EditedResult) -> Unit) {
    val navigator = LocalNavigator.current
    val now by rememberUpdatedState(result)
    Screen(stringResource(R.string.result)) {
        Form {
            Section {
                LinkRow(stringResource(R.string.marker), value = markers.firstOrNull { it.code == result.marker }?.name ?: stringResource(R.string.none)) {
                    navigator.open {
                        LabMarkerPicker(markers) { marker ->
                            change(now.copy(marker = marker?.code, unit = now.unit.ifEmpty { marker?.unit.orEmpty() }))
                            navigator.close()
                        }
                    }
                }
                TextRow(if (result.marker == null) stringResource(R.string.name_a_new_marker_of_yours) else stringResource(R.string.name_on_the_report), result.name) { change(now.copy(name = it)) }
            }
            val unit = result.unit.ifEmpty { null }
            Section {
                NumberRow(stringResource(R.string.value), result.value, unit) { change(now.copy(value = it)) }
                TextRow(stringResource(R.string.or_a_text_negative_0_5), result.text) { change(now.copy(text = it)) }
                TextRow(stringResource(R.string.unit_2), result.unit) { change(now.copy(unit = it)) }
            }
            Section(stringResource(R.string.reference_range)) {
                NumberRow(stringResource(R.string.low), result.low, unit) { change(now.copy(low = it)) }
                NumberRow(stringResource(R.string.high), result.high, unit) { change(now.copy(high = it)) }
            }
        }
    }
}

/** The markers by category, searchable; a pick goes back. */
@Composable
private fun LabMarkerPicker(markers: List<LabMarker>, pick: (LabMarker?) -> Unit) {
    var search by remember { mutableStateOf("") }
    val shown = markers.filter { it.name.contains(search.trim(), true) || it.code.contains(search.trim(), true) }.groupBy { it.categoryName }
    Screen(stringResource(R.string.marker)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            SearchField(search, stringResource(R.string.search)) { search = it }
            Page {
                item { Tiles { TileRow({ pick(null) }) { Text(stringResource(R.string.none), color = secondary) } } }
                shown.forEach { (category, list) ->
                    gap()
                    item { SectionHeader(category) }
                    tiles(list, { it.code }) { marker ->
                        TileRow({ pick(marker) }) {
                            Text(marker.name, Modifier.weight(1f))
                            Text(marker.unit.orEmpty(), color = secondary)
                        }
                    }
                }
            }
        }
    }
}

/** Reads a report from photos of its pages or the lab's PDF: the model fills it, the editor opens to check and save it with the files. */
@Composable
private fun BloodworkReadScreen(markers: List<LabMarker>, saved: (LabReport) -> Unit) {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    var photos by remember { mutableStateOf(emptyList<Bytes>()) }
    var documents by remember { mutableStateOf(emptyList<DocumentInput>()) }
    var text by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf<String?>(null) }
    val (busy, run) = rememberBusy()
    val pick = documentPicker { documents = documents + it }
    Screen(stringResource(R.string.read_a_report)) {
        Form {
            Section(footer = stringResource(R.string.the_language_model_reads_the_day_the_lab_and)) {
                PhotoStrip(photos) { index -> photos = photos.filterIndexed { i, _ -> i != index } }
                DocumentStrip(documents) { index -> documents = documents.filterIndexed { i, _ -> i != index } }
                PhotoRow(stringResource(R.string.add_photos), addDocuments = { documents = documents + it }) { photos = photos + it }
                ActionRow(stringResource(R.string.add_the_labs_pdf), Icons.Outlined.Description, onClick = pick)
                TextRow(stringResource(R.string.anything_to_know_optional), text, 1..5) { text = it }
            }
            Tiles {
                ActionRow(if (busy) stringResource(R.string.reading_this_can_take_a_few_minutes) else stringResource(R.string.read_the_report), Icons.Outlined.DocumentScanner, photos.isNotEmpty() || documents.isNotEmpty(), busy = busy) {
                    run {
                        val message = ChatMessage("user", text.trim().ifEmpty { "Transcribe this blood test report." }, photos.ifEmpty { null }, documents.ifEmpty { null })
                        val result = model.load { model.api.assistantBloodwork(BloodworkRequest(listOf(message))) } ?: return@run
                        answer = result.text.ifEmpty { null }
                        // saved with the report: the PDFs and the photos
                        val files = documents.map { LabFileInput(it.name, it.data) } + photos.mapIndexed { index, photo -> LabFileInput("page-${index + 1}.jpg", photo) }
                        result.report?.let { filled -> navigator.open { LabReportEditor(null, filled, files, markers, saved) } }
                    }
                }
            }
            answer?.let { Tiles { Markdown(it, Modifier.padding(rowPadding)) } }
        }
    }
}
