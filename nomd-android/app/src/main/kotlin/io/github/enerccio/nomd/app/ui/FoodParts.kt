package io.github.enerccio.nomd.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Kitchen
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.SoupKitchen
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.Format
import io.github.enerccio.nomd.app.core.PhotoSource
import io.github.enerccio.nomd.app.core.amountText
import io.github.enerccio.nomd.app.core.baseUnit
import io.github.enerccio.nomd.app.core.factor
import io.github.enerccio.nomd.app.core.grams
import io.github.enerccio.nomd.app.core.subtitle
import io.github.enerccio.nomd.protocol.DiaryEntry
import io.github.enerccio.nomd.protocol.FoodKind
import io.github.enerccio.nomd.protocol.FoodSummary
import io.github.enerccio.nomd.protocol.MealGroup

/** A food in a list: its photo, name and what it is; [picked]: the one chosen, its photo larger (a tap shows it whole). */
@Composable
fun RowScope.FoodParts(food: FoodSummary, note: String? = null, picked: Boolean = false) {
    if (food.hasPhoto && picked) ZoomablePhoto(PhotoSource.Food(food.id), 72.dp)
    else if (food.hasPhoto) ServerPhoto(PhotoSource.FoodSmall(food.id), 44.dp)
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(food.name, Modifier.weight(1f, false), maxLines = 2, overflow = TextOverflow.Ellipsis)
            when (food.kind) {
                FoodKind.RECIPE -> Icon(Icons.Outlined.SoupKitchen, stringResource(R.string.recipe), Modifier.size(16.dp), tint = secondary)
                FoodKind.SUPPLEMENT -> Icon(Icons.Outlined.Medication, stringResource(R.string.supplement), Modifier.size(16.dp), tint = secondary)
            }
        }
        if (food.subtitle.isNotEmpty()) Text(food.subtitle, style = MaterialTheme.typography.bodySmall, color = secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!note.isNullOrEmpty()) Text(note, style = MaterialTheme.typography.bodySmall, color = secondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (picked && food.photoSource != null) PhotoCredit()
    }
}

/** Whose a product's photo is, where it is shown large. */
@Composable
fun PhotoCredit(modifier: Modifier = Modifier) {
    Text(stringResource(R.string.photo_credit_off), modifier, style = MaterialTheme.typography.labelSmall, color = secondary)
}

@Composable
fun FoodRow(food: FoodSummary, note: String? = null, marked: Boolean = false, onClick: () -> Unit) {
    TileRow(onClick, marked = marked) { FoodParts(food, note) }
}

/** An entry of the diary: its food, amount and time, and its calories; a planned one in italics. */
@Composable
fun RowScope.EntryParts(entry: DiaryEntry, waiting: Boolean = false) {
    val planned = entry.planned == true
    val slant = if (planned) FontStyle.Italic else null
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Text(entry.food.name, maxLines = 2, overflow = TextOverflow.Ellipsis, fontStyle = slant)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            val small = MaterialTheme.typography.bodySmall
            if (waiting) Icon(Icons.Outlined.CloudOff, stringResource(R.string.not_sent_yet), Modifier.size(15.dp), tint = secondary)
            if (planned) {
                Icon(Icons.AutoMirrored.Outlined.EventNote, null, Modifier.size(15.dp), tint = secondary)
                Text(stringResource(R.string.planned), style = small, color = secondary)
            }
            if (!entry.stock.isNullOrEmpty()) Icon(Icons.Outlined.Kitchen, stringResource(R.string.from_the_inventory_2), Modifier.size(15.dp), tint = secondary)
            Text(listOfNotNull(entry.amountText, entry.time).joinToString(" · "), style = small, color = secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    entry.energy?.let { Text(Format.number(it, 0), style = LocalTextStyle.current.digits, fontStyle = slant, color = if (planned) secondary else MaterialTheme.colorScheme.onSurface) }
}

/** The macronutrients of an amount, small. */
@Composable
fun MacroLine(energy: Double?, protein: Double?, carbs: Double?, fat: Double?, modifier: Modifier = Modifier) {
    val small = MaterialTheme.typography.bodySmall.digits
    Row(modifier, Arrangement.spacedBy(10.dp)) {
        Text(Format.kcal(energy), style = small, fontWeight = FontWeight.Bold, color = secondary)
        Text(stringResource(R.string.p, Format.number(protein, 1)), style = small, color = secondary)
        Text(stringResource(R.string.c, Format.number(carbs, 1)), style = small, color = secondary)
        Text(stringResource(R.string.f, Format.number(fat, 1)), style = small, color = secondary)
    }
}

/** The amount and its portion (grams, units or a portion of the food), with what it comes to. */
@Composable
fun AmountSection(food: FoodSummary, amount: Double?, portion: String?, onAmount: (Double?) -> Unit, onPortion: (String?) -> Unit) {
    val factor = amount?.let { food.factor(it, portion) }
    Section(note = if (factor == null) null else {
        {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                food.grams(amount, portion)?.let { Text(Format.grams(it), style = MaterialTheme.typography.bodySmall, color = secondary) }
                if (food.energy != null) MacroLine(food.energy!! * factor, food.protein?.times(factor), food.carbs?.times(factor), food.fat?.times(factor))
            }
        }
    }) {
        NumberRow(stringResource(R.string.amount), amount, onChange = onAmount)
        val portions = listOf<Pair<String?, String>>(null to food.baseUnit) + food.portions.map { it.key to it.name + (it.grams?.let { g -> " (" + Format.grams(g) + ")" } ?: "") }
        PickerRow(stringResource(R.string.unit_2), portions, portion, onPick = onPortion)
    }
}

/** Whether an entry is planned, not eaten yet: always on a day ahead. */
@Composable
fun PlannedRow(planned: Boolean, ahead: Boolean, onChange: (Boolean) -> Unit) {
    ToggleRow(stringResource(R.string.planned), planned || ahead, if (ahead) stringResource(R.string.food_on_a_later_day_is_planned_until_you_eat) else null, !ahead, onChange)
}

@Composable
fun GroupRow(groups: List<MealGroup>, group: String, onPick: (String) -> Unit) {
    PickerRow(stringResource(R.string.meal), groups.filter { it.key.isNotEmpty() }.map { it.key to it.name } + ("" to stringResource(R.string.other)), group, onPick = onPick)
}
