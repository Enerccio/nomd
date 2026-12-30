package io.github.enerccio.nomd.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.outlined.BeachAccess
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.Format
import io.github.enerccio.nomd.app.core.PhotoSource
import io.github.enerccio.nomd.app.core.value
import io.github.enerccio.nomd.protocol.Biometric
import io.github.enerccio.nomd.protocol.DiaryDay
import kotlin.math.abs

/** Over the diary while the server can't be reached or changes wait: what the diary shows, how many changes wait, and a button that tries to send them now. */
@Composable
fun OfflineBanner(reload: suspend () -> Unit) {
    val model = LocalModel.current
    Tiles {
        Column(Modifier.fillMaxWidth().padding(rowPadding), Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (model.offline) Icons.Outlined.CloudOff else Icons.Outlined.Sync, null, tint = LocalMeaning.current.warning)
                Text(if (model.offline) stringResource(R.string.no_connection_to_the_server) else stringResource(R.string.sending_changes), fontWeight = FontWeight.SemiBold)
            }
            if (model.offline) Text(
                stringResource(R.string.the_diary_shows_the_day_as_it_was_last_loaded),
                style = MaterialTheme.typography.bodySmall, color = secondary,
            )
            if (model.pending.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.changes_waiting, model.pending.size), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                AsyncButton(stringResource(R.string.try_again)) {
                    model.sendWaiting()
                    reload()
                }
            }
        }
    }
}

/** Eaten, burned, the limit and what is left, with the macronutrients. */
@Composable
fun BudgetView(day: DiaryDay) {
    val budget = day.budget
    val left = budget.left
    val limit = budget.budget ?: budget.limit
    val over = (left ?: 0.0) < 0
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(Format.number(left, 0), style = MaterialTheme.typography.displaySmall.digits, fontWeight = FontWeight.Bold, color = if (over) colors.error else colors.onSurface)
                Text(if (over) stringResource(R.string.kcal_over) else stringResource(R.string.kcal_left), style = MaterialTheme.typography.bodySmall, color = secondary)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val style = MaterialTheme.typography.bodyMedium.digits
                Text(stringResource(R.string.eaten, Format.kcal(budget.eaten)), style = style, color = secondary)
                if (budget.burned > 0) Text(stringResource(R.string.burned, Format.kcal(budget.burned)), style = style, color = secondary)
                if (limit != null) Text(stringResource(R.string.budget, Format.kcal(limit)), style = style, color = secondary)
            }
        }
        if (limit != null && limit > 0) Bar(budget.eaten / limit, if (budget.eaten > limit) colors.error else colors.primary, 8.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Macro(day, stringResource(R.string.protein), "protein")
            Macro(day, stringResource(R.string.carbs), "carbs")
            Macro(day, stringResource(R.string.fat), "fat")
            Macro(day, stringResource(R.string.fiber), "fiber")
        }
        val cheat = day.cheat
        val cheatDay = cheat?.day
        val until = cheat?.until
        day.holiday?.takeIf { it.on }?.let { holiday ->
            val raise = holiday.raise ?: 0.0
            SavingNote(if (raise >= 0.5) stringResource(R.string.holiday_added_to_the_budget, Format.kcal(raise)) else stringResource(R.string.holiday_the_budget_stays), Icons.Outlined.BeachAccess)
        }
        // on a holiday nothing is paid of the debt that is left
        val shown = cheatDay == day.day || (cheat?.deficit ?: 0.0) >= 0.5 || (cheat?.remaining ?: 0.0) < 0.5
        if (budget.limit != null && cheatDay != null && until != null && shown) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val color = LocalMeaning.current.warning
                val style = MaterialTheme.typography.bodySmall
                Icon(Icons.Outlined.CardGiftcard, null, Modifier.size(18.dp), tint = color)
                Column {
                    val repay = cheat.repay ?: 0.0
                    Text(
                        when {
                            cheatDay == day.day -> stringResource(R.string.cheat_meal_over_the_budget_a_day_off_the_next, Format.kcal(cheat.over), Format.kcal(cheat.perDay), dayTitle(until, day.today))
                            (cheat.deficit ?: 0.0) < 0.5 -> stringResource(R.string.cheat_meal_of_paid_off, dayTitle(cheatDay, day.today))
                            else -> stringResource(R.string.cheat_meal_of_off_this_days_budget_until, dayTitle(cheatDay, day.today), Format.kcal(cheat.deficit), dayTitle(until, day.today))
                        }, style = style, color = color,
                    )
                    if (cheatDay != day.day && (cheat.deficit ?: 0.0) >= 0.5 && repay >= 0.5) Text(stringResource(R.string.of_it_repaid_early_on_this_day, Format.kcal(repay)), style = style, color = color)
                }
            }
        }
        val saving = day.saving
        if (budget.limit != null && saving != null) {
            if (saving.received >= 0.5) SavingNote(stringResource(R.string.saved_on_the_day_before, Format.kcal(saving.received)))
            if (day.completed && saving.moved >= 0.5) SavingNote(stringResource(R.string.saved_for_the_next_day, Format.kcal(saving.moved)))
        }
        if (day.completed) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val color = LocalMeaning.current.good
            Icon(Icons.Filled.Verified, null, Modifier.size(18.dp), tint = color)
            Text(stringResource(R.string.finished), style = MaterialTheme.typography.bodySmall, color = color)
        }
    }
}

@Composable
fun Bar(part: Double, color: Color, height: Dp = 5.dp) {
    LinearProgressIndicator(
        { part.coerceIn(0.0, 1.0).toFloat() }, Modifier.fillMaxWidth().height(height), color, MaterialTheme.colorScheme.surfaceVariant,
        StrokeCap.Round, 0.dp, {},
    )
}

/** Calories saved: those the day before moved here, or those this day moved on. */
@Composable
private fun SavingNote(text: String, icon: ImageVector = Icons.Outlined.Savings) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    val color = LocalMeaning.current.good
    Icon(icon, null, Modifier.size(18.dp), tint = color)
    Text(text, style = MaterialTheme.typography.bodySmall, color = color)
}

/** A macronutrient's grams, with its target and a bar toward it when it has one; orange outside its limits. */
@Composable
private fun RowScope.Macro(day: DiaryDay, name: String, code: String) {
    val amount = day.totals.value(code) ?: 0.0
    val target = day.budget.macros?.firstOrNull { it.nutrient == code }
    val high = target?.above?.let { amount > it } == true
    val low = target != null && target.belowNow && target.below?.let { amount < it } == true
    val warning = LocalMeaning.current.warning
    Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
        Text(Format.number(day.totals.value(code), 0) + " g", style = MaterialTheme.typography.titleMedium.digits, color = if (high || low) warning else Color.Unspecified, maxLines = 1)
        val goal = target?.target ?: 0.0
        if (goal > 0) {
            Text(stringResource(R.string.of_g, Format.number(goal, 0)), style = MaterialTheme.typography.labelSmall.digits, color = secondary, maxLines = 1)
            Bar(amount / goal, if (high || low) warning else MaterialTheme.colorScheme.primary)
        }
        Text(name, style = MaterialTheme.typography.labelSmall, color = secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The sizes the menu beside the glass offers, ml (as the web's). */
private val glasses = listOf(100.0, 200.0, 330.0, 500.0, 750.0, 1000.0)

/** What a dialog of the water asks for. */
private enum class WaterAmount { ADD, REMOVE, SET }

/**
 * The day's water against its goal: a bar, a glass more or less, and the amount typed. The goal is the user's own (Profile) or recommended
 * from the body; a finished day can't be changed.
 */
@Composable
fun WaterView(day: DiaryDay, add: (Double) -> Unit, set: (Double) -> Unit) {
    val water = day.water
    // the water in the food and drinks counts toward the goal too, as in the web's water bar
    val food = maxOf(0.0, water.food ?: 0.0)
    val estimated = maxOf(0.0, water.estimated ?: 0.0)
    val total = water.amount + food + estimated
    val tint = if (day.completed && total < water.goal) LocalMeaning.current.warning else LocalMeaning.current.water
    val open = !day.completed
    var asking by remember { mutableStateOf<WaterAmount?>(null) }
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.WaterDrop, null, Modifier.size(20.dp), tint = tint)
            Text(stringResource(R.string.water), Modifier.weight(1f), color = tint, fontWeight = FontWeight.Medium)
            Text(stringResource(R.string.of_ml, Format.number(total, 0), Format.number(water.goal, 0)), style = LocalTextStyle.current.digits, color = secondary)
        }
        // the water drunk in full color, the known water of the food lighter, the estimated water lightest
        val track = MaterialTheme.colorScheme.surfaceVariant
        Box(Modifier.fillMaxWidth().height(6.dp).drawBehind {
            val scale = size.width / maxOf(water.goal, total, 1.0).toFloat()
            fun part(ml: Double, color: Color) {
                if (ml > 0) drawRoundRect(color, size = Size(ml.toFloat() * scale, size.height), cornerRadius = CornerRadius(size.height / 2))
            }
            drawRoundRect(track, cornerRadius = CornerRadius(size.height / 2))
            part(total, tint.copy(alpha = 0.3f))
            part(water.amount + food, tint.copy(alpha = 0.45f))
            part(water.amount, tint)
        })
        val small = MaterialTheme.typography.bodySmall
        if (food + estimated > 0) {
            val drunk = Format.number(water.amount, 0)
            val eaten = Format.number(food + estimated, 0)
            Text(
                if (estimated > 0) stringResource(R.string.ml_logged_ml_in_food_and_drinks_ml_of_it, drunk, eaten, Format.number(estimated, 0))
                else stringResource(R.string.ml_logged_ml_in_food_and_drinks, drunk, eaten),
                style = small, color = secondary,
            )
        }
        if (water.goalAutomatic) Text(stringResource(R.string.the_goal_is_recommended_from_your_body_set), style = small, color = secondary)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            FilledTonalIconButton({ add(-water.glass) }, enabled = open && water.amount > 0) { Icon(Icons.Filled.Remove, stringResource(R.string.take_off_a_glass)) }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                val glass = stringResource(R.string.add_a_glass)
                FilledTonalButton({ add(water.glass) }, Modifier.semantics { contentDescription = glass }, open) {
                    Icon(Icons.Outlined.WaterDrop, null, Modifier.padding(end = 6.dp).size(18.dp))
                    Text("+" + Format.number(water.glass, 0) + " ml")
                }
                val more = stringResource(R.string.add_another_amount)
                val less = stringResource(R.string.remove_another_amount)
                MenuButton({
                    glasses.filter { abs(it - water.glass) >= 1 }.map { ml -> MenuItem("+" + Format.number(ml, 0) + " ml") { add(ml) } } + MenuItem("") +
                        MenuItem(more) { asking = WaterAmount.ADD } + MenuItem(less, enabled = water.amount > 0) { asking = WaterAmount.REMOVE }
                }, stringResource(R.string.other_amounts), Icons.Filled.KeyboardArrowDown, open)
            }
            FilledTonalIconButton({ asking = WaterAmount.SET }, enabled = open) { Icon(Icons.Outlined.Edit, stringResource(R.string.set_the_amount_drunk)) }
        }
    }
    val close = { asking = null }
    when (asking) {
        WaterAmount.ADD -> NumberDialog(stringResource(R.string.add_water), stringResource(R.string.millilitres_to_add_to_this_day), "ml", water.glass, stringResource(R.string.add), close) { if (it >= 1) add(minOf(it, 20_000.0)) }
        // never more off than was drunk
        WaterAmount.REMOVE -> NumberDialog(stringResource(R.string.remove_water), stringResource(R.string.millilitres_to_take_off_this_day), "ml", minOf(water.glass, water.amount), stringResource(R.string.remove), close) { if (it >= 1) add(-minOf(it, water.amount)) }
        WaterAmount.SET -> NumberDialog(stringResource(R.string.water_drunk), stringResource(R.string.millilitres_drunk_on_this_day), "ml", water.amount.takeIf { it > 0 }, stringResource(R.string.save), close, set)
        null -> {}
    }
}

/** A body photo in the diary's row: its thumbnail, or a closed eye when it is private. */
@Composable
fun BodyPhotoThumbnail(biometric: Biometric) {
    if (biometric.private == true) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(7.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.VisibilityOff, stringResource(R.string.private_photo), Modifier.size(20.dp), tint = secondary)
        }
    } else {
        ServerPhoto(PhotoSource.Biometric(biometric.id), 40.dp)
    }
}
