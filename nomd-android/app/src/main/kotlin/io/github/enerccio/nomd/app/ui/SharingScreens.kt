package io.github.enerccio.nomd.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.LocalDining
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.SoupKitchen
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.Days
import io.github.enerccio.nomd.app.core.Format
import io.github.enerccio.nomd.app.core.grams
import io.github.enerccio.nomd.protocol.Share
import io.github.enerccio.nomd.protocol.ShareAccept
import io.github.enerccio.nomd.protocol.ShareInput
import io.github.enerccio.nomd.protocol.ShareLook
import io.github.enerccio.nomd.protocol.Shares
import kotlinx.coroutines.launch

/** What the users of the server share: the offers waiting for the user's answer, and what they offered. */
@Composable
fun SharingScreen() {
    val model = LocalModel.current
    var shares by remember { mutableStateOf<Shares?>(null) }
    var looking by remember { mutableStateOf<Share?>(null) }

    suspend fun load() {
        val loaded = model.load { model.api.shares() } ?: return
        shares = loaded
        model.offersWaiting = loaded.received.size
    }

    suspend fun change(work: suspend () -> Unit) {
        model.attempt(work)
        load()
    }
    LaunchedEffect(Unit) { load() }
    Screen(stringResource(R.string.sharing)) {
        val shown = shares ?: return@Screen Loading()
        Page(::load) {
            item {
                Section(stringResource(R.string.offered_to_you)) {
                    if (shown.received.isEmpty()) TextLine(stringResource(R.string.nothing_waits_for_your_answer), secondary)
                    shown.received.forEach { share -> TileRow({ looking = share }) { ShareParts(share, true) } }
                }
            }
            gap()
            item {
                Section(stringResource(R.string.shared_by_you), stringResource(R.string.share_a_food_or_a_recipe_from_its_page_or_a)) {
                    if (shown.sent.isEmpty()) TextLine(stringResource(R.string.you_have_shared_nothing_yet), secondary)
                    val withdraw = stringResource(R.string.withdraw)
                    val remove = stringResource(R.string.remove)
                    shown.sent.forEach { share ->
                        TileRow {
                            ShareParts(share, false)
                            val food = share.food
                            if (food != null && (share.changed == true || share.status == "declined")) {
                                AsyncButton(if (share.status == "declined") stringResource(R.string.offer_again) else stringResource(R.string.send_update)) { change { model.api.share(ShareInput(share.person.login, food)) } }
                            }
                            MenuButton({
                                listOf(MenuItem(if (share.status == "pending") withdraw else remove, Icons.Outlined.Delete, destructive = true) {
                                    model.scope.launch { change { model.api.withdrawShare(share.id) } }
                                })
                            }, share.name)
                        }
                    }
                }
            }
        }
    }
    looking?.let { share ->
        val close = {
            looking = null
            model.scope.launch { load() }
            Unit
        }
        Sheet(close) { OfferScreen(share, close) }
    }
}

@Composable
private fun RowScope.ShareParts(share: Share, received: Boolean) {
    Icon(shareIcon(share.kind), null, tint = MaterialTheme.colorScheme.primary)
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        val small = MaterialTheme.typography.bodySmall
        Text(share.name)
        Text(if (received) stringResource(R.string.from_2, share.person.name) else stringResource(R.string.to_2, share.person.name) + " · " + shareStatus(share.status), style = small, color = secondary)
        if (received && share.update) Text(stringResource(R.string.a_newer_version_of_what_you_accepted), style = small, color = secondary)
        if (share.changed == true) Text(stringResource(R.string.changed_since_you_shared_it), style = small, color = secondary)
        share.message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}

private fun shareIcon(kind: String): ImageVector = when (kind) {
    "recipe" -> Icons.Outlined.SoupKitchen
    "supplement" -> Icons.Outlined.Medication
    "meal" -> Icons.Outlined.Restaurant
    else -> Icons.Outlined.LocalDining
}

@Composable
private fun shareStatus(status: String): String = when (status) {
    "accepted" -> stringResource(R.string.accepted)
    "declined" -> stringResource(R.string.declined)
    else -> stringResource(R.string.waiting_for_an_answer)
}

/** An offer to the user, looked at before it is accepted: its values, its foods and which of them the user has. */
@Composable
private fun OfferScreen(share: Share, close: () -> Unit) {
    val model = LocalModel.current
    val groups = model.catalog?.mealGroups.orEmpty()
    val meal = share.kind == "meal"
    var look by remember { mutableStateOf<ShareLook?>(null) }
    var day by remember { mutableStateOf(Days.today()) }
    // the meal of the same name, when the user has one
    var group by remember { mutableStateOf((groups.firstOrNull { it.key == share.name || it.name == share.name } ?: groups.firstOrNull())?.key.orEmpty()) }
    var planned by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { look = model.load { model.api.lookAtShare(share.id) } }

    suspend fun accept(accept: ShareAccept) {
        if (model.attempt { model.api.acceptShare(share.id, accept) }) {
            model.diaryChanged()
            close()
        }
    }
    Screen(stringResource(R.string.offered_to_you)) {
        Form {
            Tiles { TileRow { ShareParts(share, true) } }
            val shown = look ?: return@Form Loading()
            Section(if (meal) stringResource(R.string.all_of_it) else if (shown.perUnit) stringResource(R.string.in_one_unit) else stringResource(R.string.in_100_g)) {
                shown.nutrients.filter { it.code in listOf("energy", "protein", "carbs", "fat") }.forEach { ValueRow(model.nutrientName(it.code), model.nutrientValue(it.code, it.value)) }
            }
            if (shown.parts.isNotEmpty()) Section(if (meal) stringResource(R.string.foods) else stringResource(R.string.ingredients)) {
                shown.parts.forEach { part ->
                    TileRow {
                        TitleAndNote(part.name, if (part.copied) stringResource(R.string.will_be_added_to_your_foods) else stringResource(R.string.you_have_it))
                        Text(if (part.perUnit) Format.number(part.amount) + " " + (part.unitName ?: "×") else Format.grams(part.amount), color = secondary, style = LocalTextStyle.current.digits)
                    }
                }
            }
            shown.notes?.takeIf { it.isNotEmpty() }?.let { Section(stringResource(R.string.notes)) { TextLine(it) } }
            if (meal) Section {
                DayRow(stringResource(R.string.day), day) { day = it }
                GroupRow(groups, group) { group = it }
                PlannedRow(planned, Days.isAhead(day)) { planned = it }
            }
            val mine = shown.mine
            val same = shown.same
            Section(footer = when {
                mine != null -> stringResource(R.string.you_have_a_copy_of_this_update_mine_puts_this, mine.name)
                same != null -> stringResource(R.string.you_have_a_food_that_looks_the_same, same.name)
                else -> null
            }) {
                if (mine != null) {
                    AsyncRow(stringResource(R.string.update_mine)) { accept(ShareAccept(update = true)) }
                    AsyncRow(stringResource(R.string.add_as_new)) { accept(ShareAccept()) }
                } else if (meal) {
                    AsyncRow(stringResource(R.string.add_to_the_diary)) { accept(ShareAccept(day = day, mealGroup = group.ifEmpty { null }, planned = true.takeIf { planned })) }
                } else {
                    AsyncRow(stringResource(R.string.accept)) { accept(ShareAccept()) }
                }
                AsyncRow(stringResource(R.string.decline), destructive = true) { if (model.attempt { model.api.declineShare(share.id) }) close() }
            }
        }
    }
}

/** Offers the user's own food or recipe, or a meal's entries, to another user of the server. */
@Composable
fun ShareScreen(name: String, food: String? = null, entries: List<String>? = null, onDone: () -> Unit) {
    val model = LocalModel.current
    var shares by remember { mutableStateOf<Shares?>(null) }
    var login by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { shares = model.load { model.api.shares() } }

    suspend fun offer(to: String) {
        if (model.attempt { model.api.share(ShareInput(to, food, entries, message.ifEmpty { null })) }) onDone()
    }
    Screen(name, { BarButton(stringResource(R.string.offer), login.isNotBlank()) { offer(login.trim()) } }) {
        Form {
            Section(stringResource(R.string.share_with), stringResource(R.string.their_login_on_this_server)) {
                TextRow(stringResource(R.string.login), login) { login = it }
                shares?.people?.forEach { person ->
                    TileRow({ login = person.login }) {
                        TitleAndNote(person.name, person.login.takeIf { it != person.name })
                        if (login == person.login) Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Section(footer = if (food == null) stringResource(R.string.they_choose_the_day_and_the_meal_of_their)
                else stringResource(R.string.once_they_accept_they_get_a_copy_of_it_as_it)) {
                TextRow(stringResource(R.string.message), message, 1..6) { message = it }
            }
            val sent = shares?.sent.orEmpty().filter { food != null && it.food == food }
            if (sent.isNotEmpty()) Section(stringResource(R.string.shared_with)) {
                sent.forEach { share ->
                    TileRow {
                        TitleAndNote(share.person.name, listOfNotNull(shareStatus(share.status), if (share.changed == true) stringResource(R.string.changed_since_you_shared_it) else null).joinToString(" · "))
                        AsyncButton(stringResource(R.string.send_update)) { offer(share.person.login) }
                    }
                }
            }
        }
    }
}
