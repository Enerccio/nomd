package io.github.enerccio.nomd.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.Days
import io.github.enerccio.nomd.app.core.Format
import io.github.enerccio.nomd.client.FoodOrder
import io.github.enerccio.nomd.client.Formula
import io.github.enerccio.nomd.protocol.InputUnit
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import kotlin.math.abs
import kotlinx.coroutines.launch

/** Whether the window is a tablet's in both directions: dialogs float on it. */
@Composable
fun isTablet(): Boolean = LocalConfiguration.current.let { it.screenWidthDp >= 600 && it.screenHeightDp >= 520 }

val secondary: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

/** Digits of one width, so numbers under each other line up. */
val TextStyle.digits: TextStyle get() = copy(fontFeatureSettings = "tnum")

// ---- forms and sections

/** The page of a form: its sections under each other, scrolled. */
@Composable
fun Form(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier.widthIn(max = 720.dp).fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp), content = content,
        )
    }
}

/** A page whose rows are made as they come into sight. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(onRefresh: (suspend () -> Unit)? = null, maxWidth: Dp = 720.dp, content: LazyListScope.() -> Unit) {
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val list = @Composable {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.widthIn(max = maxWidth).fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
                content = content,
            )
        }
    }
    if (onRefresh == null) return list()
    PullToRefreshBox(refreshing, onRefresh = {
        refreshing = true
        scope.launch {
            try {
                onRefresh()
            } finally {
                refreshing = false
            }
        }
    }, modifier = Modifier.fillMaxSize()) { list() }
}

/** Rows that belong together, each on its tile, with a title over them and a note under them. */
@Composable
fun Section(
    header: String? = null,
    footer: String? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    note: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        if (header != null || trailing != null) SectionHeader(header.orEmpty(), trailing)
        Tiles(content = content)
        if (footer != null) Footnote(footer)
        if (note != null) Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp)) { note() }
    }
}

@Composable
fun SectionHeader(title: String, trailing: (@Composable RowScope.() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = if (trailing == null) 16.dp else 4.dp, bottom = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        trailing?.invoke(this)
    }
}

@Composable
fun Footnote(text: String, color: Color = secondary) {
    Text(text, Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp), style = MaterialTheme.typography.bodySmall, color = color)
}

/** Rows under each other, each on a tile of its own, with a thin gap between them and round corners around them all. */
@Composable
fun Tiles(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val color = LocalMeaning.current.tile
    var spans by remember { mutableStateOf(emptyList<Pair<Int, Int>>()) }
    Layout(content, modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).drawBehind {
        spans.forEach { (top, height) -> drawRect(color, Offset(0f, top.toFloat()), Size(size.width, height.toFloat())) }
    }) { measurables, constraints ->
        val rows = measurables.map { it.measure(Constraints(minWidth = constraints.maxWidth, maxWidth = constraints.maxWidth)) }.filter { it.height > 0 }
        val gap = 2.dp.roundToPx()
        var y = 0
        val tops = rows.map { row -> y.also { y += row.height + gap } }
        spans = rows.mapIndexed { index, row -> tops[index] to row.height }
        layout(constraints.maxWidth, maxOf(0, y - gap)) { rows.forEachIndexed { index, row -> row.place(0, tops[index]) } }
    }
}

/** Many rows of a [Page] on tiles, as [Tiles] draws them. */
fun <E> LazyListScope.tiles(list: List<E>, key: (E) -> Any, row: @Composable (E) -> Unit) {
    itemsIndexed(list, { _, item -> key(item) }) { index, item ->
        Box(
            Modifier.padding(bottom = if (index == list.lastIndex) 0.dp else 2.dp).fillMaxWidth()
                .clip(tileShape(index, list.size)).background(LocalMeaning.current.tile),
        ) { row(item) }
    }
}

fun tileShape(index: Int, count: Int): RoundedCornerShape {
    val top = if (index == 0) 18.dp else 0.dp
    val bottom = if (index == count - 1) 18.dp else 0.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}

/** A gap between the sections of a [Page]. */
fun LazyListScope.gap() = item { Box(Modifier.size(16.dp)) }

// ---- rows

val rowPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)

/** A row of anything, tapped when it has [onClick]. */
@Composable
fun TileRow(onClick: (() -> Unit)? = null, enabled: Boolean = true, marked: Boolean = false, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth()
            .then(if (marked) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier)
            .then(if (onClick != null) Modifier.clickable(enabled, onClick = onClick) else Modifier)
            .heightIn(min = 52.dp).padding(rowPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically, content = content,
    )
}

/** A title with a small line under it. */
@Composable
fun RowScope.TitleAndNote(title: String, note: String? = null, noteLines: Int = 2, noteColor: Color = secondary) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title)
        if (!note.isNullOrEmpty()) {
            Text(note, style = MaterialTheme.typography.bodySmall, color = noteColor, maxLines = noteLines, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Opens a screen. */
@Composable
fun LinkRow(title: String, note: String? = null, value: String? = null, icon: ImageVector? = null, badge: Int = 0, marked: Boolean = false, onClick: () -> Unit) {
    TileRow(onClick, marked = marked) {
        if (icon != null) Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        TitleAndNote(title, note)
        if (value != null) Text(value, color = secondary, textAlign = TextAlign.End)
        if (badge > 0) androidx.compose.material3.Badge { Text(badge.toString()) }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = secondary, modifier = Modifier.size(20.dp))
    }
}

/** Does something: an icon and its words in the accent's color. */
@Composable
fun ActionRow(title: String, icon: ImageVector? = null, enabled: Boolean = true, destructive: Boolean = false, busy: Boolean = false, onClick: () -> Unit) {
    val color = when {
        !enabled || busy -> LocalContentColor.current.copy(alpha = 0.4f)
        destructive -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }
    TileRow(onClick, enabled && !busy) {
        if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) else if (icon != null) Icon(icon, null, tint = color)
        Text(title, color = color, fontWeight = FontWeight.Medium)
    }
}

/** An [ActionRow] whose work takes a while; it waits for its end. */
@Composable
fun AsyncRow(title: String, icon: ImageVector? = null, enabled: Boolean = true, destructive: Boolean = false, action: suspend () -> Unit) {
    val (busy, run) = rememberBusy()
    ActionRow(title, icon, enabled, destructive, busy) { run(action) }
}

@Composable
fun ValueRow(title: String, value: String, color: Color = secondary) {
    TileRow {
        Text(title, Modifier.weight(1f))
        Text(value, color = color, style = LocalTextStyle.current.digits, textAlign = TextAlign.End)
    }
}

@Composable
fun TextLine(text: String, color: Color = Color.Unspecified, style: TextStyle = LocalTextStyle.current) {
    Text(text, Modifier.fillMaxWidth().padding(rowPadding), color = color, style = style)
}

@Composable
fun ToggleRow(title: String, checked: Boolean, note: String? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    TileRow({ onChange(!checked) }, enabled) {
        TitleAndNote(title, note, noteLines = 4)
        Switch(checked, onChange, enabled = enabled)
    }
}

/** Picks one of a few values from a menu. */
@Composable
fun <V> PickerRow(title: String, options: List<Pair<V, String>>, value: V, enabled: Boolean = true, onPick: (V) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TileRow({ open = true }, enabled) {
            Text(title)
            Row(Modifier.weight(1f), Arrangement.End, Alignment.CenterVertically) {
                Text(options.firstOrNull { it.first == value }?.second ?: "–", Modifier.weight(1f, false), color = if (enabled) MaterialTheme.colorScheme.primary else secondary, textAlign = TextAlign.End)
                Icon(Icons.Filled.ArrowDropDown, null, tint = secondary)
            }
        }
        Box(Modifier.align(Alignment.BottomEnd)) {
            DropdownMenu(open, { open = false }) {
                options.forEach { (option, name) ->
                    DropdownMenuItem({ Text(name) }, {
                        open = false
                        onPick(option)
                    }, trailingIcon = { if (option == value) Icon(Icons.Filled.Check, null) })
                }
            }
        }
    }
}

/** A field of text over the row's width. */
@Composable
fun TextRow(
    label: String,
    value: String,
    lines: IntRange = 1..1,
    keyboard: KeyboardType = KeyboardType.Text,
    capitalize: Boolean = lines.last > 1,
    password: Boolean = false,
    onDone: (() -> Unit)? = null,
    imeAction: ImeAction = if (onDone != null) ImeAction.Done else ImeAction.Default,
    modifier: Modifier = Modifier,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value, onChange, modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), label = { Text(label) },
        singleLine = lines.last == 1, minLines = lines.first, maxLines = lines.last,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            capitalization = if (capitalize) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
            keyboardType = if (password) KeyboardType.Password else keyboard, imeAction = imeAction,
            autoCorrectEnabled = if (password || keyboard != KeyboardType.Text) false else null,
        ),
        keyboardActions = KeyboardActions { if (onDone != null) onDone() else defaultKeyboardAction(imeAction) },
        shape = RoundedCornerShape(12.dp),
    )
}

/** The keys of a calculation: the operators and parentheses, shown under the field while it is typed in. */
@Composable
private fun operators(): List<Pair<String, String>> = listOf(
    "+" to stringResource(R.string.plus), "−" to stringResource(R.string.minus), "×" to stringResource(R.string.times), "÷" to stringResource(R.string.divided_by), "(" to stringResource(R.string.opening_parenthesis), ")" to stringResource(R.string.closing_parenthesis),
)

/**
 * A number of an optional value. It takes a calculation too (`144/30`, `3*60`), with the operators in a row under it while it is typed in,
 * and shows its result once left; text that is neither is shown red.
 */
@Composable
fun NumberRow(
    title: String,
    value: Double?,
    unit: String? = null,
    /** The units the value may be typed in: the unit is a menu of them. */
    units: List<InputUnit> = emptyList(),
    pickUnit: (InputUnit) -> Unit = {},
    enabled: Boolean = true,
    focus: FocusRequester? = null,
    onChange: (Double?) -> Unit,
) {
    var text by remember { mutableStateOf(TextFieldValue(Format.field(value))) }
    // the text is the truth while it says the same number: "1," stays as typed
    if (!same(Format.parse(text.text), value)) {
        LaunchedEffect(value) { if (!same(Format.parse(text.text), value)) text = TextFieldValue(Format.field(value)) }
    }
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val requester = focus ?: remember { FocusRequester() }
    val wrong = text.text.isNotBlank() && value == null && !focused
    Column(Modifier.clickable(enabled = enabled, interactionSource = null, indication = null) { requester.requestFocus() }) {
        TileRow {
            Text(title, Modifier.weight(1f))
            BasicTextField(
                text, {
                    text = it
                    val parsed = Format.parse(it.text)
                    if (parsed != value) onChange(parsed)
                },
                Modifier.widthIn(min = 72.dp, max = 140.dp).focusRequester(requester).onFocusChanged {
                    if (it.isFocused) text = text.copy(selection = TextRange(0, text.text.length))
                    // a calculation is replaced by its result once the field is left
                    else if (value != null && Formula.isCalculation(text.text)) text = TextFieldValue(Format.field(value))
                }.semantics { contentDescription = title },
                enabled = enabled, singleLine = true, interactionSource = source,
                textStyle = LocalTextStyle.current.digits.copy(
                    color = if (wrong) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.End,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                decorationBox = { field ->
                    Box(
                        Modifier.background(MaterialTheme.colorScheme.background, RoundedCornerShape(8.dp))
                            .then(if (focused) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp)) else Modifier)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        if (text.text.isEmpty()) Text("–", color = secondary)
                        field()
                    }
                },
            )
            if (unit != null) Box(Modifier.widthIn(min = 52.dp)) {
                if (units.size > 1) UnitMenu(unit, units, pickUnit) else Text(unit, Modifier.padding(4.dp), color = secondary)
            }
        }
        if (focused) {
            Row(Modifier.fillMaxWidth().padding(end = 8.dp, bottom = 6.dp), Arrangement.End) {
                operators().forEach { (symbol, name) ->
                    TextButton({
                        val at = text.selection
                        text = TextFieldValue(text.text.replaceRange(at.min, at.max, symbol), TextRange(at.min + 1))
                        onChange(Format.parse(text.text))
                    }, Modifier.semantics { contentDescription = name }.size(44.dp), contentPadding = PaddingValues(0.dp)) {
                        Text(symbol, style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
    }
}

/** Whether two numbers are the same but for the rounding of a conversion between units (or of the field's decimals). */
private fun same(typed: Double?, value: Double?): Boolean =
    typed == value || typed != null && value != null && (abs(typed - value) <= 1e-9 * abs(value) || Format.field(typed) == Format.field(value))

@Composable
private fun UnitMenu(unit: String, units: List<InputUnit>, pick: (InputUnit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = stringResource(R.string.shows_and_types_the_value_in_another_unit)) { open = true }.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(unit, color = MaterialTheme.colorScheme.primary)
            Icon(Icons.Filled.ArrowDropDown, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        }
        DropdownMenu(open, { open = false }) {
            units.forEach {
                DropdownMenuItem({ Text(it.symbol) }, {
                    open = false
                    pick(it)
                })
            }
        }
    }
}

// ---- days and times

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayPicker(day: String, last: String? = null, onClose: () -> Unit, onPick: (String) -> Unit) {
    val until = Days.date(last)
    val state = rememberDatePickerState(
        initialSelectedDateMillis = Days.date(day)?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = until == null || !date(utcTimeMillis).isAfter(until)
            override fun isSelectableYear(year: Int) = until == null || year <= until.year
        },
    )
    DatePickerDialog(onClose, {
        TextButton({
            state.selectedDateMillis?.let { onPick(date(it).toString()) }
            onClose()
        }, enabled = state.selectedDateMillis != null) { Text(stringResource(R.string.ok)) }
    }, dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } }) { DatePicker(state) }
}

private fun date(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()

@Composable
fun DayRow(title: String, day: String, last: String? = null, onPick: (String) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    TileRow({ picking = true }) {
        Text(title, Modifier.weight(1f))
        Text(Days.medium(day), color = MaterialTheme.colorScheme.primary)
        Icon(Icons.Outlined.CalendarMonth, null, tint = secondary)
    }
    if (picking) DayPicker(day, last, { picking = false }, onPick)
}

/** A day that may be left out: a switch, and the day when it is on. */
@Composable
fun OptionalDayRows(title: String, day: String?, dayTitle: String = title, onChange: (String?) -> Unit) {
    ToggleRow(title, day != null) { onChange(if (it) Days.today() else null) }
    if (day != null) DayRow(dayTitle, day) { onChange(it) }
}

/** A time of the day (`08:15`), or none (empty). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeRow(title: String, time: String, onChange: (String) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    TileRow({ if (time.isEmpty()) onChange(Days.timeNow()) else picking = true }) {
        Text(title, Modifier.weight(1f))
        if (time.isNotEmpty()) {
            Text(time, color = MaterialTheme.colorScheme.primary, style = LocalTextStyle.current.digits)
            Icon(Icons.Filled.Schedule, null, tint = secondary)
        }
        Switch(time.isNotEmpty(), { onChange(if (it) Days.timeNow() else "") })
    }
    if (picking) {
        val start = Days.time(time) ?: LocalTime.NOON
        val state = rememberTimePickerState(start.hour, start.minute, true)
        AlertDialog({ picking = false }, {
            TextButton({
                picking = false
                onChange(Days.timeText(LocalTime.of(state.hour, state.minute)))
            }) { Text(stringResource(R.string.ok)) }
        }, dismissButton = { TextButton({ picking = false }) { Text(stringResource(R.string.cancel)) } }, text = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(state) }
        })
    }
}

// ---- buttons and menus

/** Whether work runs, and what starts it. The work outlives the screen: a save goes on when its screen is closed. */
@Composable
fun rememberBusy(): Pair<Boolean, (suspend () -> Unit) -> Unit> {
    val model = LocalModel.current
    var busy by remember { mutableStateOf(false) }
    return busy to { work ->
        if (!busy) {
            busy = true
            model.scope.launch {
                try {
                    work()
                } finally {
                    busy = false
                }
            }
        }
    }
}

/** The button of a screen's bar that finishes it: Save, Log, Copy. */
@Composable
fun BarButton(title: String, enabled: Boolean = true, action: suspend () -> Unit) {
    val (busy, run) = rememberBusy()
    Button({ run(action) }, Modifier.padding(end = 8.dp), enabled = enabled && !busy, contentPadding = PaddingValues(horizontal = 18.dp)) {
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text(title)
    }
}

@Composable
fun AsyncButton(title: String, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, action: suspend () -> Unit) {
    val (busy, run) = rememberBusy()
    FilledTonalButton({ run(action) }, modifier, enabled = enabled && !busy) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            if (icon != null) Icon(icon, null, Modifier.padding(end = 8.dp).size(18.dp))
            Text(title)
        }
    }
}

@Composable
fun AsyncTextButton(title: String, enabled: Boolean = true, action: suspend () -> Unit) {
    val (busy, run) = rememberBusy()
    TextButton({ run(action) }, enabled = enabled && !busy) { Text(title) }
}

@Composable
fun IconAction(icon: ImageVector, name: String, enabled: Boolean = true, tint: Color = LocalContentColor.current, onClick: () -> Unit) {
    IconButton(onClick, enabled = enabled) { Icon(icon, name, tint = if (enabled) tint else tint.copy(alpha = 0.38f)) }
}

/** An item of a menu: does something, opens a menu of its own ([items]), or is a title over the next ones (neither). */
class MenuItem(
    val title: String,
    val icon: ImageVector? = null,
    val enabled: Boolean = true,
    val destructive: Boolean = false,
    val checked: Boolean = false,
    val items: List<MenuItem>? = null,
    val onClick: (() -> Unit)? = null,
)

@Composable
fun MenuButton(items: () -> List<MenuItem>, name: String, icon: ImageVector = Icons.Filled.MoreVert, enabled: Boolean = true, tint: Color = secondary) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconAction(icon, name, enabled, tint) { open = true }
        Menu(open, { open = false }, items)
    }
}

@Composable
fun Menu(open: Boolean, onClose: () -> Unit, items: () -> List<MenuItem>) {
    var inside by remember(open) { mutableStateOf<MenuItem?>(null) }
    DropdownMenu(open, onClose) {
        inside?.let { parent ->
            Text(parent.title, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.labelMedium, color = secondary)
        }
        (inside?.items ?: if (open) items() else emptyList()).forEach { item ->
            if (item.items == null && item.onClick == null) {
                if (item.title.isEmpty()) HorizontalDivider()
                else Text(item.title, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.labelMedium, color = secondary)
            } else {
                val color = if (item.destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                DropdownMenuItem(
                    { Text(item.title, color = if (item.enabled) color else color.copy(alpha = 0.38f)) },
                    {
                        if (item.items != null) {
                            inside = item
                        } else {
                            onClose()
                            item.onClick?.invoke()
                        }
                    },
                    leadingIcon = item.icon?.let { { Icon(it, null, tint = if (item.destructive) color else secondary) } },
                    trailingIcon = when {
                        item.items != null -> ({ Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) })
                        item.checked -> ({ Icon(Icons.Filled.Check, null) })
                        else -> null
                    },
                    enabled = item.enabled,
                )
            }
        }
    }
}

/** The sort of a list of foods: by which value, then which way, named for the value (A to Z, newest first). */
@Composable
fun SortMenu(order: FoodOrder, keys: List<FoodOrder.Key>, onChange: (FoodOrder) -> Unit) {
    val names = mapOf(
        FoodOrder.Key.MATCH to stringResource(R.string.best_match), FoodOrder.Key.NAME to stringResource(R.string.name), FoodOrder.Key.BRAND to stringResource(R.string.brand), FoodOrder.Key.CATEGORY to stringResource(R.string.category),
        FoodOrder.Key.ENERGY to stringResource(R.string.energy), FoodOrder.Key.CREATED to stringResource(R.string.created), FoodOrder.Key.MODIFIED to stringResource(R.string.last_modified),
    )
    val (up, down) = when (order.key) {
        FoodOrder.Key.ENERGY -> stringResource(R.string.lowest_first) to stringResource(R.string.highest_first)
        FoodOrder.Key.CREATED, FoodOrder.Key.MODIFIED -> stringResource(R.string.oldest_first) to stringResource(R.string.newest_first)
        else -> stringResource(R.string.a_to_z) to stringResource(R.string.z_to_a)
    }
    val byTitle = stringResource(R.string.sort_by)
    val orderTitle = stringResource(R.string.order)
    MenuButton({
        listOf(MenuItem(byTitle)) + keys.map { key ->
            // the value picked starts the way it is mostly sorted: a bigger number or a newer date first, text from A
            MenuItem(names.getValue(key), checked = key == order.key) {
                if (key != order.key) onChange(FoodOrder(key, key in setOf(FoodOrder.Key.ENERGY, FoodOrder.Key.CREATED, FoodOrder.Key.MODIFIED)))
            }
        } + if (order.key == FoodOrder.Key.MATCH) emptyList() else listOf(
            MenuItem(orderTitle),
            MenuItem(up, checked = !order.descending) { onChange(order.copy(descending = false)) },
            MenuItem(down, checked = order.descending) { onChange(order.copy(descending = true)) },
        )
    }, stringResource(R.string.sort), Icons.Filled.SwapVert)
}

// ---- dialogs

/** Asks before something that can't be taken back at once. */
@Composable
fun Confirm(title: String, action: String, text: String? = null, destructive: Boolean = true, onClose: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(onClose, {
        TextButton({
            onClose()
            onConfirm()
        }) { Text(action, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) }
    }, dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } }, title = { Text(title) }, text = text?.let { { Text(it) } })
}

/** Asks for a number. */
@Composable
fun NumberDialog(title: String, text: String, unit: String, start: Double?, action: String, onClose: () -> Unit, onValue: (Double) -> Unit) {
    var value by remember { mutableStateOf(start) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(onClose, {
        TextButton({
            onClose()
            value?.let(onValue)
        }, enabled = (value ?: -1.0) >= 0) { Text(action) }
    }, dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } }, title = { Text(title) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(text)
            Tiles { NumberRow(unit, value, focus = focus) { value = it } }
        }
    })
}

@Composable
fun Loading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

/** A circle in the middle of the screen while something is looked for. */
@Composable
fun BoxScope.Searching(shown: Boolean) {
    if (shown) CircularProgressIndicator(Modifier.align(Alignment.Center))
}

@Composable
fun Hint(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) { Text(text, color = secondary, textAlign = TextAlign.Center) }
}
