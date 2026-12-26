package io.github.enerccio.nomd.app.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Kitchen
import androidx.compose.material.icons.outlined.MoveToInbox
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.RemoveShoppingCart
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.SoupKitchen
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.android.StockNotifications
import io.github.enerccio.nomd.app.core.Days
import io.github.enerccio.nomd.app.core.PhotoSource
import io.github.enerccio.nomd.app.core.StockText
import io.github.enerccio.nomd.app.core.Texts
import io.github.enerccio.nomd.app.core.baseUnit
import io.github.enerccio.nomd.app.core.partOf
import io.github.enerccio.nomd.app.core.portion
import io.github.enerccio.nomd.app.core.usedUp
import io.github.enerccio.nomd.app.core.waiting
import io.github.enerccio.nomd.app.core.warnDays
import io.github.enerccio.nomd.client.NomdClient.StockAction
import io.github.enerccio.nomd.client.ServerError
import io.github.enerccio.nomd.protocol.Bytes
import io.github.enerccio.nomd.protocol.DateRead
import io.github.enerccio.nomd.protocol.DatesRequest
import io.github.enerccio.nomd.protocol.FoodSummary
import io.github.enerccio.nomd.protocol.Inventory
import io.github.enerccio.nomd.protocol.ProductConfirm
import io.github.enerccio.nomd.protocol.ProductPhoto
import io.github.enerccio.nomd.protocol.ProductReading
import io.github.enerccio.nomd.protocol.StapleLevel
import io.github.enerccio.nomd.protocol.StockChange
import io.github.enerccio.nomd.protocol.StockDateKind
import io.github.enerccio.nomd.protocol.StockInput
import io.github.enerccio.nomd.protocol.StockItem
import io.github.enerccio.nomd.protocol.StockMove
import io.github.enerccio.nomd.protocol.StockPlace
import io.github.enerccio.nomd.protocol.StockPlaceInput
import io.github.enerccio.nomd.protocol.StockPut
import io.github.enerccio.nomd.protocol.StockSettings
import io.github.enerccio.nomd.protocol.StockUnit
import io.github.enerccio.nomd.protocol.Storage
import io.github.enerccio.nomd.protocol.StoragePlace
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val LocalReminders = staticCompositionLocalOf<StockNotifications> { error("no reminders") }

// ---- the diary's part

/** What is at home of a food being logged, its packages to pick the amount by, and whether it is taken off. */
@Composable
fun StockPortions(food: FoodSummary, stock: List<StockItem>, fromStock: Boolean, onFromStock: (Boolean) -> Unit, pick: (Double) -> Unit) {
    Section {
        TextLine(stringResource(R.string.at_home, stock.joinToString(", ") { StockText.amount(it) }), secondary)
        val lot = stock.firstOrNull { it.unit == StockUnit.PACKAGE && it.size != null }
        val size = lot?.size
        if (size != null) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            val chip = @Composable { text: Int, grams: Double ->
                AssistChip({ pick((grams * 100).roundToLong() / 100.0) }, { Text(stringResource(text, StockText.measure(grams, food))) })
            }
            if (lot.openedOn != null && lot.left < 1) chip(R.string.the_rest, lot.left * size)
            chip(R.string.half_package, size / 2)
            chip(R.string.text_1_package, size)
        }
        ToggleRow(stringResource(R.string.take_from_the_inventory), fromStock, onChange = onFromStock)
    }
}

// ---- the inventory

/** What is at home: the shopping, what waits to be put away, and the food by place or by date. */
@Composable
fun InventoryScreen() {
    val nav = remember { Nav() }
    ListAndDetail(nav, placeholder = { Hint(stringResource(R.string.pick_a_food_to_see_it_here)) }) { InventoryList() }
}

private enum class StockFilter(val title: Int) {
    ALL(R.string.all_food), EXPIRING(R.string.ending_soon), OPENED(R.string.opened), STAPLES(R.string.staples), USED_UP(R.string.used_up)
}

private enum class InventorySheet { ADD, PLACES, SETTINGS, LIST, SHOPPING, EAT, COOK, PLANNER }

private class StockGroup(val id: String, val title: String, val items: MutableList<StockItem> = mutableListOf(), val stored: MutableList<Storage> = mutableListOf())

/** The food of the inventory in its groups: by place, or by how near its date is. */
private fun groups(inventory: Inventory, usedUp: List<StockItem>, query: String, filter: StockFilter, byDate: Boolean): List<StockGroup> {
    val words = query.lowercase().split(' ').filter { it.isNotEmpty() }
    val soon = Days.adding(inventory.warnDays, inventory.today)
    val items = (if (filter == StockFilter.USED_UP) usedUp else inventory.items).filter { item ->
        val text = listOfNotNull(StockText.name(item), item.food?.brand, item.barcode).joinToString(" ").lowercase()
        (!item.waiting || filter == StockFilter.USED_UP) && words.all { it in text } && when (filter) {
            StockFilter.ALL, StockFilter.USED_UP -> true
            StockFilter.EXPIRING -> item.expiring == true || item.past == true
            StockFilter.OPENED -> item.openedOn != null
            StockFilter.STAPLES -> item.unit == StockUnit.STAPLE
        }
    }
    if (filter == StockFilter.USED_UP) return if (items.isEmpty()) emptyList() else listOf(StockGroup("used-up", Texts.get(R.string.used_up), items.toMutableList()))
    val stored = inventory.stored.filter { storage ->
        words.all { it in storage.name.lowercase() } && when (filter) {
            StockFilter.ALL -> true
            StockFilter.EXPIRING -> storage.expired || storage.useBy?.let { it <= soon } == true
            else -> false
        }
    }
    val groups: List<StockGroup>
    if (byDate) {
        groups = listOf(
            StockGroup("past", Texts.get(R.string.past_their_date)), StockGroup("soon", Texts.get(R.string.in_the_next_days, inventory.warnDays)),
            StockGroup("later", Texts.get(R.string.later)), StockGroup("none", Texts.get(R.string.without_a_date)),
        )
        val key = { until: String? -> if (until == null) 3 else if (until < inventory.today) 0 else if (until <= soon) 1 else 2 }
        items.sortedBy { it.until ?: "9" }.forEach { groups[key(it.until)].items += it }
        stored.forEach { groups[key(it.useBy)].stored += it }
    } else {
        val places = inventory.places.filter { !it.waiting }
        val byPlace = places.map { place -> StockGroup(place.id, StockText.place(place), items.filterTo(mutableListOf()) { it.place == place.id }) }.toMutableList()
        // a stored recipe is in the first place of its kind
        stored.forEach { storage ->
            val index = places.indexOfFirst { it.kind == storage.place }
            val kind = "kind-" + storage.place.value
            val group = if (index >= 0) byPlace[index] else byPlace.firstOrNull { it.id == kind } ?: StockGroup(kind, StockText.kind(storage.place)).also { byPlace += it }
            group.stored += storage
        }
        groups = byPlace
    }
    return groups.filter { it.items.isNotEmpty() || it.stored.isNotEmpty() }
}

@Composable
private fun InventoryList() {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    val reminders = LocalReminders.current
    var inventory by remember { mutableStateOf<Inventory?>(null) }
    var usedUp by remember { mutableStateOf(emptyList<StockItem>()) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(StockFilter.ALL) }
    var byDate by remember { mutableStateOf(model.settings["inventory.byDate"] == "true") }
    var sheet by rememberSaveable { mutableStateOf<InventorySheet?>(null) }

    suspend fun load() {
        model.load { model.api.inventory() }?.let {
            inventory = it
            model.inventoryRead(it)
            // a plan changed what is to be bought
            model.basket?.refresh()
        }
        if (filter == StockFilter.USED_UP) model.quiet { model.api.usedUpStock() }?.let { usedUp = it }
    }
    LaunchedEffect(LocalShown.current, model.inventoryVersion, filter) { if (model.signedIn) load() }

    fun group(date: Boolean) {
        byDate = date
        model.settings["inventory.byDate"] = date.toString()
    }
    val byPlaceText = stringResource(R.string.by_place)
    val byDateText = stringResource(R.string.by_date)
    val filters = StockFilter.entries.map { it to stringResource(it.title) }
    val ranOut = stringResource(R.string.ran_out)
    val places = stringResource(R.string.places)
    val settings = stringResource(R.string.inventory_settings)
    Screen(stringResource(R.string.inventory), {
        MenuButton({
            listOf(MenuItem(byPlaceText, checked = !byDate) { group(false) }, MenuItem(byDateText, checked = byDate) { group(true) }, MenuItem("")) +
                filters.map { (one, title) -> MenuItem(title, checked = filter == one) { filter = one } }
        }, stringResource(R.string.filter), if (filter == StockFilter.ALL) Icons.Outlined.FilterAlt else Icons.Filled.FilterAlt)
        IconAction(Icons.Filled.Add, stringResource(R.string.add_to_the_inventory)) { sheet = InventorySheet.ADD }
        MenuButton({
            listOf(
                MenuItem(places, Icons.Outlined.Inventory2) { sheet = InventorySheet.PLACES },
                MenuItem(settings, Icons.Outlined.Settings) { sheet = InventorySheet.SETTINGS },
            )
        }, stringResource(R.string.more))
    }) {
        val shown = inventory ?: return@Screen Loading()
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            SearchField(query, stringResource(R.string.name_or_barcode)) { query = it }
            Box(Modifier.weight(1f)) {
                val groups = groups(shown, usedUp, query, filter, byDate)
                Page(::load) {
                    if (model.offline) {
                        item { Notice(stringResource(R.string.no_connection_this_is_how_it_was_the)) }
                        gap()
                    }
                    item {
                        Tiles {
                            val basket = model.basketStatus
                            LinkRow(stringResource(R.string.shopping), icon = Icons.Outlined.ShoppingCart, value = if (basket.open) stringResource(R.string.in_the_basket, basket.count) else null) { sheet = InventorySheet.SHOPPING }
                            LinkRow(stringResource(R.string.shopping_list), icon = Icons.Outlined.Checklist, value = basket.toBuy.size.takeIf { it > 0 }?.toString()) { sheet = InventorySheet.LIST }
                            LinkRow(
                                stringResource(R.string.receipts), icon = Icons.AutoMirrored.Outlined.ReceiptLong, badge = shown.receipts.orEmpty().count { !it.isRead }, marked = navigator.marks("receipts"),
                            ) { navigator.open("receipts") { ReceiptsScreen() } }
                            if (shown.waiting.isNotEmpty()) LinkRow(
                                stringResource(R.string.to_put_away), icon = Icons.Outlined.MoveToInbox, badge = shown.waiting.size, marked = navigator.marks("waiting"),
                            ) { navigator.open("waiting") { PutAwayScreen() } }
                        }
                    }
                    gap()
                    item {
                        Tiles {
                            LinkRow(stringResource(R.string.what_to_eat), icon = Icons.Outlined.Restaurant) { sheet = InventorySheet.EAT }
                            LinkRow(stringResource(R.string.what_to_cook), icon = Icons.Outlined.SoupKitchen) { sheet = InventorySheet.COOK }
                            LinkRow(stringResource(R.string.cooking_planner), icon = Icons.Outlined.AutoAwesome) { sheet = InventorySheet.PLANNER }
                        }
                    }
                    gap()
                    if (reminders.offer(shown)) {
                        item { ReminderOffer(reminders) }
                        gap()
                    }
                    if (groups.isEmpty()) item {
                        Tiles { TextLine(stringResource(if (shown.items.isEmpty() && shown.stored.isEmpty()) R.string.nothing_is_here_yet_add_food_or_scan_2 else R.string.nothing_matches), secondary) }
                    }
                    groups.forEach { group ->
                        item(group.id) { SectionHeader(group.title) }
                        tiles(group.items + group.stored, { if (it is StockItem) it.id else "stored-" + (it as Storage).id }) { one ->
                            if (one is StockItem) TileRow({ navigator.open(one.id) { StockItemScreen(one.id, shown.places) } }, marked = navigator.marks(one.id)) {
                                StockParts(one)
                                if (!one.usedUp && one.level != StapleLevel.OUT) MenuButton({
                                    listOf(MenuItem(ranOut, Icons.Outlined.RemoveShoppingCart) {
                                        model.scope.launch {
                                            model.load { model.api.stock(one.id, StockAction.RANOUT) }?.let {
                                                model.notice = StockText.name(one) + " · " + ranOut
                                                model.inventoryChanged()
                                            }
                                        }
                                    })
                                }, stringResource(R.string.more))
                            }
                            else if (one is Storage) TileRow({ navigator.open(one.id) { FoodDetailScreen(one.food) } }, marked = navigator.marks(one.id)) { StoredParts(one) }
                        }
                        gap()
                    }
                }
            }
        }
    }
    val close = {
        sheet = null
        model.inventoryChanged()
    }
    when (sheet) {
        InventorySheet.ADD -> Sheet(close) { StockAddScreen(inventory?.places.orEmpty(), close) }
        InventorySheet.PLACES -> Sheet(close) { StockPlacesScreen() }
        InventorySheet.SETTINGS -> Sheet(close) { StockSettingsScreen() }
        InventorySheet.LIST -> Sheet(close) { ShoppingListScreen(close) }
        InventorySheet.SHOPPING -> Sheet(close) { ShoppingScreen(close) }
        InventorySheet.EAT -> Sheet(close) { EatScreen(inventory?.today ?: Days.today(), inventory?.today, null, close) }
        InventorySheet.COOK -> Sheet(close) { CookScreen(close) }
        InventorySheet.PLANNER -> Sheet(close) { PlannerScreen(close) }
        null -> Unit
    }
}

/** A line about the connection, over what it is about. */
@Composable
internal fun Notice(text: String) {
    Tiles {
        TileRow {
            Icon(Icons.Outlined.CloudOff, null, Modifier.size(18.dp), tint = secondary)
            Text(text, style = MaterialTheme.typography.bodySmall, color = secondary)
        }
    }
}

/** Turns the reminders on or off; the system is asked when it must be. */
@Composable
private fun turnReminders(reminders: StockNotifications): (Boolean) -> Unit {
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { reminders.turn(true) }
    return { on -> if (on && reminders.needsPermission) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else reminders.turn(on) }
}

/** Asks once whether to remind of food whose date comes. */
@Composable
private fun ReminderOffer(reminders: StockNotifications) {
    val turn = turnReminders(reminders)
    Tiles {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.NotificationsNone, null, tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.be_reminded_of_food), style = MaterialTheme.typography.titleMedium)
            }
            Text(stringResource(R.string.a_notification_when_a_date_comes_near_and), style = MaterialTheme.typography.bodySmall, color = secondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ turn(true) }) { Text(stringResource(R.string.remind_me)) }
                TextButton(reminders::notNow) { Text(stringResource(R.string.not_now)) }
            }
        }
    }
}

/** The date of a lot, coloured by how near it is. */
@Composable
private fun StockDate(item: StockItem) {
    val text = StockText.until(item) ?: return
    Text(
        text, style = MaterialTheme.typography.bodySmall, fontWeight = if (item.expiring == true || item.spoiled == true) FontWeight.SemiBold else null,
        color = if (item.spoiled == true) MaterialTheme.colorScheme.error else if (item.expiring == true || item.past == true) LocalMeaning.current.warning else secondary,
    )
}

/** A lot in a list: its photo, name, date and what is left. */
@Composable
fun RowScope.StockParts(item: StockItem, note: (@Composable () -> Unit)? = null) {
    StockThumbnail(item)
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Text(StockText.name(item), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (!item.usedUp) StockDate(item)
        if (!item.usedUp) item.openedOn?.let { Text(stringResource(R.string.opened_2, Days.medium(it)), style = MaterialTheme.typography.bodySmall, color = secondary) }
        if (!item.usedUp) item.reserved.orEmpty().forEach { Text(it.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
        note?.invoke()
    }
    val low = item.level == StapleLevel.LOW || item.level == StapleLevel.OUT
    if (!item.usedUp) Text(StockText.amount(item), style = LocalTextStyle.current.digits, color = if (low) LocalMeaning.current.warning else MaterialTheme.colorScheme.onSurface)
}

/** The food's photo, or the front of the unknown product. */
@Composable
private fun StockThumbnail(item: StockItem, size: Dp = 44.dp) {
    val food = item.food
    val photo = item.photos?.firstOrNull()
    if (food != null) {
        if (food.hasPhoto) ServerPhoto(PhotoSource.FoodSmall(food.id), size)
    } else if (photo != null) {
        ServerPhoto(PhotoSource.Stock(item.id, photo), size)
    }
}

@Composable
private fun RowScope.StoredParts(storage: Storage) {
    val small = MaterialTheme.typography.bodySmall
    if (storage.hasPhoto) ServerPhoto(PhotoSource.Food(storage.food))
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Text(storage.name)
        Text(storageStatus(storage), style = small, color = if (storage.expired) MaterialTheme.colorScheme.error else secondary)
    }
    Text(stringResource(R.string.stored_recipe), style = small, color = secondary)
}

// ---- fields

/** A date with its kind, or none. */
@Composable
private fun StockDateRows(until: String?, kind: StockDateKind, onUntil: (String?) -> Unit, onKind: (StockDateKind) -> Unit) {
    OptionalDayRows(stringResource(R.string.date), until, stringResource(R.string.day), onUntil)
    if (until != null) PickerRow(
        stringResource(R.string.kind_of_date), listOf(StockDateKind.BEST_BEFORE to stringResource(R.string.best_before), StockDateKind.USE_BY to stringResource(R.string.use_by_2)), kind, onPick = onKind,
    )
}

/** Where it goes; with [waiting] the place of new food (null) can be picked. */
@Composable
private fun PlaceRow(places: List<StockPlace>, place: String?, waiting: Boolean = false, onPick: (String?) -> Unit) {
    val options = places.filter { !it.waiting }.map { it.id as String? to StockText.place(it) }
    PickerRow(stringResource(R.string.place), if (waiting) listOf(null to stringResource(R.string.to_put_away)) + options else options, place, onPick = onPick)
}

@Composable
private fun UnitRow(unit: StockUnit, onPick: (StockUnit) -> Unit) = PickerRow(
    stringResource(R.string.amount), listOf(
        StockUnit.PACKAGE to stringResource(R.string.packages), StockUnit.GRAMS to stringResource(R.string.by_weight), StockUnit.PIECE to stringResource(R.string.pieces),
        StockUnit.STAPLE to stringResource(R.string.staple_without_an_amount),
    ), unit, onPick = onPick,
)

@Composable
private fun LevelRow(level: StapleLevel, onPick: (StapleLevel) -> Unit) = Segments(
    listOf(StapleLevel.HAVE, StapleLevel.LOW, StapleLevel.OUT).map { it to StockText.level(it) }, level, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), onPick,
)

/** Photos of an unknown product, one of each kind: its front, the nutrition table, the date. */
@Composable
internal fun ProductPhotoRow(has: (ProductPhoto) -> Boolean, take: (ProductPhoto, Bytes) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
        PRODUCT_PHOTOS.forEach { kind ->
            var open by remember { mutableStateOf(false) }
            val items = photoMenu(multiple = false) { photos -> photos.firstOrNull()?.let { take(kind, it) } }
            Box(Modifier.weight(1f)) {
                FilledTonalButton({ open = true }, Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp)) { PhotoLabel(kind, has(kind)) }
                Menu(open, { open = false }, items)
            }
        }
    }
}

internal val PRODUCT_PHOTOS = listOf(ProductPhoto.FRONT, ProductPhoto.LABEL, ProductPhoto.DATE)

@Composable
internal fun PhotoLabel(kind: ProductPhoto, taken: Boolean) {
    Icon(if (taken) Icons.Outlined.CheckCircle else Icons.Outlined.PhotoCamera, null, Modifier.padding(end = 4.dp).size(18.dp))
    Text(StockText.photo(kind), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
}

// ---- adding

/** Adds food: found by its words or barcode, or an unknown product by photos of its package. */
@Composable
private fun StockAddScreen(places: List<StockPlace>, close: () -> Unit) {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    var food by remember { mutableStateOf<FoodSummary?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    val photos = remember { mutableStateMapOf<ProductPhoto, Bytes>() }
    var unit by remember { mutableStateOf(StockUnit.PACKAGE) }
    var amount by remember { mutableStateOf<Double?>(1.0) }
    var size by remember { mutableStateOf<Double?>(null) }
    var level by remember { mutableStateOf(StapleLevel.HAVE) }
    var place by remember { mutableStateOf<String?>(null) }
    var until by remember { mutableStateOf<String?>(null) }
    var kind by remember { mutableStateOf(StockDateKind.BEST_BEFORE) }
    val staple = unit == StockUnit.STAPLE

    /** As it was kept the last time: its place, its unit and the size of its package. */
    fun pick(picked: FoodSummary) {
        food = picked
        model.scope.launch {
            val remembered = model.quiet { model.api.foodStock(picked.id) }?.remembered ?: return@launch
            remembered.unit?.let { unit = it }
            size = remembered.size ?: picked.portion(picked.defaultPortion)?.grams
            remembered.place?.takeIf { id -> places.any { it.id == id && !it.waiting } }?.let { place = it }
        }
    }

    suspend fun save() {
        val input = StockInput(
            food = food?.id, name = name.trim().takeIf { food == null && it.isNotEmpty() }, unit = unit, amount = amount.takeIf { !staple },
            size = size.takeIf { !staple && unit != StockUnit.GRAMS }, level = level.takeIf { staple }, place = place, until = until, dateKind = kind.takeIf { until != null },
        )
        val saved = model.attempt {
            val item = model.api.addStock(input)
            if (food == null) PRODUCT_PHOTOS.forEach { one -> photos[one]?.let { model.api.setStockPhoto(item.id, one, it) } }
        }
        if (saved) close()
    }
    val pickText = stringResource(R.string.pick_the_food)
    Screen(stringResource(R.string.add_to_the_inventory), {
        BarButton(stringResource(R.string.save), (food != null || name.isNotBlank() || photos.isNotEmpty()) && (staple || (amount ?: 0.0) > 0)) { save() }
    }) {
        Form {
            Section(footer = if (food == null) stringResource(R.string.not_in_any_database_photos_of_its_front) else null) {
                val search = { navigator.open { FoodSearchScreen(SearchMode.Choose(pickText) { pick(it) }, navigator::close) } }
                food?.let { FoodRow(it, onClick = search) } ?: ActionRow(pickText, Icons.Filled.Search, onClick = search)
                if (food == null) {
                    TextRow(stringResource(R.string.or_only_a_name), name, capitalize = true) { name = it }
                    ProductPhotoRow({ it in photos }) { one, photo -> photos[one] = photo }
                }
            }
            Section {
                UnitRow(unit) { unit = it }
                if (staple) LevelRow(level) { level = it } else {
                    NumberRow(stringResource(R.string.how_many), amount, "g".takeIf { unit == StockUnit.GRAMS }) { amount = it }
                    if (unit != StockUnit.GRAMS) NumberRow(stringResource(R.string.size_of_one), size, food?.baseUnit ?: "g") { size = it }
                }
            }
            Section {
                PlaceRow(places, place, waiting = true) { place = it }
                StockDateRows(until, kind, { until = it }) { kind = it }
            }
        }
    }
}

// ---- one lot

private enum class LotSheet { TAKE, DISCARD, MOVE, ESTIMATE, EDIT, CONFIRM, PICK, REMOVE }

/** A lot of food: what is left, its date and place, what can be done with it, and what happened to it. */
@Composable
fun StockItemScreen(id: String, places: List<StockPlace>) {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    var item by remember { mutableStateOf<StockItem?>(null) }
    var moves by remember { mutableStateOf(emptyList<StockMove>()) }
    var sheet by remember { mutableStateOf<LotSheet?>(null) }

    suspend fun load() {
        try {
            item = model.api.stockItem(id)
            moves = model.quiet { model.api.stockMoves(id) }.orEmpty()
        } catch (e: ServerError) {
            if (e.status == 404) navigator.close() else model.report(e)
        } catch (e: Exception) {
            model.report(e)
        }
    }

    fun changed(now: StockItem) {
        model.inventoryChanged()
        // a part of it moved, or a package of several was opened: the answer is a lot of its own, this one has the rest
        if (now.id == id) item = now
        model.scope.launch { load() }
    }

    suspend fun change(work: suspend () -> StockItem) {
        model.load(work)?.let(::changed)
    }
    LaunchedEffect(Unit) { load() }
    LaunchedEffect(item?.reading) {
        // the photos are being read: looked at again until the draft is there
        while (item?.isRead == true) {
            delay(2000)
            item = model.quiet { model.api.stockItem(id) } ?: item
        }
    }
    Screen(item?.let(StockText::name).orEmpty()) {
        val lot = item ?: return@Screen Loading()
        Form {
            Section {
                LotParts(lot, places)
                StockText.price(lot)?.let { TextLine(it, secondary, MaterialTheme.typography.bodySmall) }
                lot.estimateNote?.takeIf { lot.dateKind == StockDateKind.ESTIMATED }?.let { TextLine(it, secondary, MaterialTheme.typography.bodySmall) }
                lot.note?.takeIf { it.isNotEmpty() }?.let { TextLine(it, style = MaterialTheme.typography.bodySmall) }
                if (lot.unit == StockUnit.STAPLE) LevelRow(lot.level ?: StapleLevel.HAVE) { level -> model.scope.launch { change { model.api.changeStock(id, StockChange(level = level)) } } }
                lot.food?.let { food -> LinkRow(stringResource(R.string.the_food)) { navigator.open { FoodDetailScreen(food.id) } } }
            }
            if (lot.food == null) Section(stringResource(R.string.unknown_product)) {
                val photos = lot.photos.orEmpty()
                if (photos.isNotEmpty()) TileRow { photos.forEach { ZoomablePhoto(PhotoSource.Stock(id, it), 72.dp) } }
                ProductPhotoRow({ it in photos }) { kind, photo ->
                    model.forgetPhoto(PhotoSource.Stock(id, kind))
                    model.scope.launch { change { model.api.setStockPhoto(id, kind, photo) } }
                }
                ReadingRow(lot, { sheet = LotSheet.CONFIRM }, ::changed)
                ActionRow(stringResource(R.string.pick_the_food), Icons.Filled.Search) { sheet = LotSheet.PICK }
                if (lot.barcode != null) AsyncRow(stringResource(R.string.look_up_again), Icons.Outlined.QrCodeScanner) { change { model.api.stock(id, StockAction.LOOKUP) } }
            }
            Section {
                if (lot.thrownAway == true || lot.usedUp && moves.firstOrNull()?.ranOut == true) AsyncRow(stringResource(R.string.undo), Icons.AutoMirrored.Outlined.Undo) { change { model.api.stock(id, StockAction.RESTORE) } }
                if (lot.usedUp) {
                    if (lot.thrownAway != true) ActionRow(stringResource(R.string.change), Icons.Outlined.Edit) { sheet = LotSheet.EDIT }
                } else {
                    val staple = lot.unit == StockUnit.STAPLE
                    if (lot.unit == StockUnit.PACKAGE) {
                        if (lot.openedOn == null) AsyncRow(stringResource(R.string.open_a_package), Icons.Outlined.Inventory2) { change { model.api.openStock(id) } }
                        else AsyncRow(stringResource(R.string.not_opened_after_all), Icons.AutoMirrored.Outlined.Undo) { change { model.api.stock(id, StockAction.CLOSE) } }
                    }
                    if (!staple) ActionRow(stringResource(R.string.take_some), Icons.Outlined.RemoveCircleOutline) { sheet = LotSheet.TAKE }
                    ActionRow(stringResource(R.string.move), Icons.AutoMirrored.Outlined.DriveFileMove) { sheet = LotSheet.MOVE }
                    if (lot.food != null || lot.name != null) ActionRow(stringResource(R.string.estimate_with_ai), Icons.Outlined.AutoAwesome) { sheet = LotSheet.ESTIMATE }
                    ActionRow(stringResource(R.string.change), Icons.Outlined.Edit) { sheet = LotSheet.EDIT }
                    if (!staple) AsyncRow(stringResource(R.string.ran_out), Icons.Outlined.RemoveShoppingCart) { change { model.api.stock(id, StockAction.RANOUT) } }
                    if (!staple) ActionRow(stringResource(R.string.throw_away), Icons.Outlined.Delete, destructive = true) { sheet = LotSheet.DISCARD }
                }
            }
            if (moves.isNotEmpty()) Section(stringResource(R.string.what_happened_to_it)) {
                moves.forEach { move ->
                    TileRow {
                        TitleAndNote(if (move.ranOut == true) stringResource(R.string.ran_out) else StockText.move(move.kind), listOfNotNull(Days.medium(move.day), move.recipe).joinToString(" · "))
                        if (move.amount != 0.0) Text((if (move.amount > 0) "+" else "−") + StockText.count(abs(move.amount), lot.unit), style = LocalTextStyle.current.digits, color = secondary)
                    }
                }
            }
            Tiles { ActionRow(stringResource(R.string.delete), destructive = true) { sheet = LotSheet.REMOVE } }
        }
    }
    val lot = item ?: return
    val close = { sheet = null }
    when (val open = sheet) {
        LotSheet.TAKE, LotSheet.DISCARD, LotSheet.MOVE -> Sheet(close) { LotActionScreen(lot, open, places, close, ::changed) }
        LotSheet.ESTIMATE -> Sheet(close) { KeepingScreen(id, ::changed) }
        LotSheet.EDIT -> Sheet(close) { StockEditScreen(lot, close, ::changed) }
        LotSheet.CONFIRM -> Sheet(close) { ProductConfirmScreen(lot, close, ::changed) }
        LotSheet.PICK -> Sheet(close) {
            FoodSearchScreen(SearchMode.Choose(stringResource(R.string.pick_the_food)) { food -> model.scope.launch { change { model.api.changeStock(id, StockChange(food = food.id)) } } }, close)
        }
        LotSheet.REMOVE -> Confirm(stringResource(R.string.remove_it_from_the_inventory_this_is_for), stringResource(R.string.delete), onClose = close) {
            model.scope.launch {
                if (model.attempt { model.api.removeStock(id) }) {
                    model.inventoryChanged()
                    navigator.close()
                }
            }
        }
        null -> Unit
    }
}

@Composable
private fun LotParts(lot: StockItem, places: List<StockPlace>) = TileRow {
    val small = MaterialTheme.typography.bodySmall
    StockThumbnail(lot, 72.dp)
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Text(StockText.name(lot), style = MaterialTheme.typography.titleMedium)
        lot.food?.brand?.let { Text(it, style = small, color = secondary) }
        Text(StockText.amount(lot) + " · " + StockText.place(places.firstOrNull { it.id == lot.place }))
        StockDate(lot)
        lot.openedOn?.let { Text(stringResource(R.string.opened_2, Days.medium(it)), style = small, color = secondary) }
        lot.frozenOn?.let { Text(stringResource(R.string.frozen, Days.medium(it)), style = small, color = secondary) }
        lot.reserved.orEmpty().forEach { Text(it.text, style = small, color = MaterialTheme.colorScheme.primary) }
    }
}

/** Whether its photos are being read. */
private val StockItem.isRead: Boolean get() = reading == ProductReading.WAITING || reading == ProductReading.RUNNING

/** What came of the photos of an unknown product: read now, being read, a draft to confirm, or an error. */
@Composable
private fun ReadingRow(item: StockItem, confirm: () -> Unit, changed: (StockItem) -> Unit) {
    val model = LocalModel.current
    if (item.draft != null) {
        ActionRow(stringResource(R.string.check_and_confirm), Icons.Outlined.Verified, onClick = confirm)
    } else if (item.isRead) {
        BusyRow(stringResource(R.string.the_photos_are_being_read))
    } else if (!item.photos.isNullOrEmpty()) {
        item.readingError?.let { TextLine(it, MaterialTheme.colorScheme.error, MaterialTheme.typography.bodySmall) }
        AsyncRow(stringResource(R.string.read_the_photos), Icons.Outlined.AutoAwesome) { model.load { model.api.stock(item.id, StockAction.READ) }?.let(changed) }
    }
}

@Composable
internal fun BusyRow(text: String) = TileRow {
    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
    Text(text, color = secondary)
}

/** How much of a lot is taken or thrown away, or where it goes. */
@Composable
private fun LotActionScreen(item: StockItem, action: LotSheet, places: List<StockPlace>, close: () -> Unit, done: (StockItem) -> Unit) {
    val model = LocalModel.current
    var amount by remember { mutableStateOf<Double?>(if (action == LotSheet.TAKE) minOf(1.0, item.left) else item.left) }
    var place by remember { mutableStateOf<String?>(null) }
    var frozen by remember { mutableStateOf(false) }
    val title = stringResource(when (action) {
        LotSheet.TAKE -> R.string.take_some
        LotSheet.DISCARD -> R.string.throw_away
        else -> R.string.move
    })

    suspend fun run(): StockItem = when (action) {
        LotSheet.TAKE -> model.api.stock(item.id, StockAction.TAKE, amount)
        LotSheet.DISCARD -> model.api.stock(item.id, StockAction.DISCARD, item.partOf(amount))
        else -> model.api.moveStock(item.id, StockPut(place.orEmpty(), item.partOf(amount), frozen = true.takeIf { frozen }))
    }
    Screen(title, {
        BarButton(title, if (action == LotSheet.MOVE) place != null else (amount ?: 0.0) > 0) {
            model.load { run() }?.let {
                close()
                done(it)
            }
        }
    }) {
        Form {
            Section {
                if (action == LotSheet.MOVE) {
                    PlaceRow(places.filter { it.id != item.place }, place) { place = it }
                    if (places.isFreezer(place)) ToggleRow(stringResource(R.string.i_am_freezing_it), frozen) { frozen = it }
                }
                if (item.unit != StockUnit.STAPLE) {
                    NumberRow(stringResource(R.string.how_many), amount, "g".takeIf { item.unit == StockUnit.GRAMS }) { amount = it }
                    val size = item.size
                    if (size != null && item.unit == StockUnit.PACKAGE) amount?.let { ValueRow(stringResource(R.string.together_2), StockText.measure(it * size, item.food)) }
                }
            }
        }
    }
}

private fun List<StockPlace>.isFreezer(place: String?): Boolean = firstOrNull { it.id == place }?.kind == StoragePlace.FREEZER

/** Corrects a lot: what is left, its package, its date, a note. */
@Composable
private fun StockEditScreen(item: StockItem, close: () -> Unit, done: (StockItem) -> Unit) {
    val model = LocalModel.current
    var unit by remember { mutableStateOf(item.unit) }
    var left by remember { mutableStateOf<Double?>(if (item.unit == StockUnit.STAPLE) 1.0 else item.left) }
    var size by remember { mutableStateOf(item.size) }
    var until by remember { mutableStateOf(item.printed) }
    var kind by remember { mutableStateOf(if (item.printedKind == StockDateKind.USE_BY) StockDateKind.USE_BY else StockDateKind.BEST_BEFORE) }
    var openDays by remember { mutableStateOf(item.openDays?.toDouble()) }
    var note by remember { mutableStateOf(item.note.orEmpty()) }
    val counted = unit != StockUnit.STAPLE

    /** Only what was changed: an estimate stays one while its day is left alone. */
    fun change(): StockChange {
        val dated = until != null && (until != item.printed || item.printedKind != StockDateKind.ESTIMATED && kind != item.printedKind)
        return StockChange(
            unit = unit.takeIf { it != item.unit }, left = left.takeIf { counted && (it != item.left || unit != item.unit) }, size = size.takeIf { counted && unit != StockUnit.GRAMS && it != item.size },
            until = until.takeIf { dated }, dateKind = kind.takeIf { dated }, noDate = true.takeIf { until == null && item.printed != null },
            openDays = openDays?.roundToInt()?.takeIf { it != item.openDays }, note = note,
        )
    }
    Screen(stringResource(R.string.change), {
        BarButton(stringResource(R.string.save)) {
            model.load { model.api.changeStock(item.id, change()) }?.let {
                close()
                done(it)
            }
        }
    }) {
        Form {
            Section {
                UnitRow(unit) { unit = it }
                if (counted) {
                    NumberRow(stringResource(R.string.how_much_is_left), left, "g".takeIf { unit == StockUnit.GRAMS }) { left = it }
                    if (unit != StockUnit.GRAMS) NumberRow(stringResource(R.string.size_of_one), size, item.food?.baseUnit ?: "g") { size = it }
                }
            }
            Section {
                StockDateRows(until, kind, { until = it }) { kind = it }
                NumberRow(stringResource(R.string.days_it_keeps_once_opened), openDays) { openDays = it }
            }
            Tiles { TextRow(stringResource(R.string.note), note, 1..5) { note = it } }
        }
    }
}

/** How long a lot keeps where it is, estimated by the language model; the user may add what it can't know. */
@Composable
private fun KeepingScreen(id: String, changed: (StockItem) -> Unit) {
    val model = LocalModel.current
    var conversation by remember { mutableStateOf(Conversation()) }
    // the first question, asked on opening, is waiting for its answer
    var opening by remember { mutableStateOf(true) }

    suspend fun send(said: Said) = model.turn(said, { conversation }, { conversation = it }) { messages ->
        val answer = model.api.estimateStock(id, messages)
        changed(answer.item)
        answer.text
    }
    val question = stringResource(R.string.how_long_does_it_keep)
    LaunchedEffect(Unit) {
        model.scope.launch {
            send(Said(question, emptyList(), emptyList()))
            opening = false
        }
    }
    Screen(stringResource(R.string.estimate_with_ai)) {
        ChatPanel(conversation, stringResource(R.string.what_it_is_and_how_it_is_kept), photos = false, send = ::send) { if (opening) item { Loading() } }
    }
}

/** What was read from the photos of an unknown product: checked, corrected and confirmed by the user. */
@Composable
private fun ProductConfirmScreen(item: StockItem, close: () -> Unit, done: (StockItem) -> Unit) {
    val model = LocalModel.current
    val draft = item.draft
    var name by remember { mutableStateOf(draft?.food?.name ?: draft?.name ?: item.name.orEmpty()) }
    var brand by remember { mutableStateOf(draft?.food?.brand ?: draft?.brand.orEmpty()) }
    var size by remember { mutableStateOf(draft?.size ?: item.size) }
    var until by remember { mutableStateOf(draft?.until ?: item.until) }

    suspend fun run(work: suspend () -> StockItem) {
        model.load(work)?.let {
            close()
            done(it)
        }
    }
    Screen(stringResource(R.string.check_and_confirm), {
        BarButton(stringResource(R.string.confirm), name.isNotBlank()) { run { model.api.confirmStock(item.id, ProductConfirm(name.trim(), brand.trim().ifEmpty { null }, size, until)) } }
    }) {
        Form {
            Section(footer = stringResource(if (draft?.hasFood == false) R.string.only_a_name_could_be_read_a_photo else R.string.read_from_the_photos_check_it_the_food)) {
                TileRow { item.photos.orEmpty().forEach { ZoomablePhoto(PhotoSource.Stock(item.id, it), 72.dp) } }
                if (draft?.food != null) TextLine(name, style = MaterialTheme.typography.titleMedium) else {
                    TextRow(stringResource(R.string.name), name, capitalize = true) { name = it }
                    TextRow(stringResource(R.string.brand), brand, capitalize = true) { brand = it }
                }
                NumberRow(stringResource(R.string.size_of_one), size, "g") { size = it }
                OptionalDayRows(stringResource(R.string.date), until, StockText.kind(draft?.dateKind)) { until = it }
            }
            val values = draft?.values.orEmpty()
            if (values.isNotEmpty()) Section(stringResource(R.string.per_100_g)) { values.forEach { ValueRow(model.nutrientName(it.code), model.nutrientValue(it.code, it.value)) } }
            draft?.text?.let { Tiles { TextLine(it, secondary, MaterialTheme.typography.bodySmall) } }
            Tiles { AsyncRow(stringResource(R.string.discard_what_was_read), destructive = true) { run { model.api.stock(item.id, StockAction.DROP) } } }
        }
    }
}

// ---- putting away

/** What the user chose for a waiting lot; [more]: dates read for further packages of it, taken one after the other. */
private data class PutChoice(
    val place: String? = null,
    val until: String? = null,
    val kind: StockDateKind = StockDateKind.BEST_BEFORE,
    val amount: Double? = null,
    val frozen: Boolean = false,
    val more: List<DateRead> = emptyList(),
) {
    fun with(read: DateRead) = copy(until = read.until, kind = if (read.kind == StockDateKind.USE_BY) StockDateKind.USE_BY else StockDateKind.BEST_BEFORE, amount = read.packages?.toDouble())
}

/** What was bought and waits: each food gets its place and its date, typed or read from photos of the packages. */
@Composable
private fun PutAwayScreen() {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    var inventory by remember { mutableStateOf<Inventory?>(null) }
    val choices = remember { mutableStateMapOf<String, PutChoice>() }
    var reading by remember { mutableStateOf(false) }
    var told by remember { mutableStateOf<String?>(null) }
    var confirming by remember { mutableStateOf<StockItem?>(null) }

    suspend fun load() {
        val read = model.load { model.api.inventory() } ?: return
        read.waiting.forEach { item ->
            var choice = choices[item.id] ?: PutChoice(item.proposedPlace)
            // dated since: a product confirmed
            if (choice.until == null && item.printed != null) choice = choice.copy(until = item.printed, kind = if (item.printedKind == StockDateKind.USE_BY) StockDateKind.USE_BY else StockDateKind.BEST_BEFORE)
            choices[item.id] = choice
        }
        inventory = read
        model.inventoryRead(read)
    }

    suspend fun put(item: StockItem) {
        val choice = choices[item.id] ?: return
        val place = choice.place ?: return
        val part = item.partOf(choice.amount)
        model.api.putAway(item.id, StockPut(place, part, choice.until, choice.kind.takeIf { choice.until != null }, true.takeIf { choice.frozen }))
        if (part == null) choices.remove(item.id) else {
            // the rest of it, with the next date read
            val rest = choice.copy(amount = null, until = null, more = choice.more.drop(1))
            choices[item.id] = choice.more.firstOrNull()?.let(rest::with) ?: rest
        }
    }

    fun read(photos: List<Bytes>) = model.scope.launch {
        reading = true
        try {
            val answer = model.load { model.api.readDates(DatesRequest(photos)) } ?: return@launch
            told = if (answer.dates.isEmpty()) answer.text else Texts.get(R.string.dates_read_check_them_then_put_the_food, answer.dates.size)
            answer.dates.groupBy { it.item }.forEach { (id, dates) ->
                choices[id] = (choices[id] ?: PutChoice()).copy(more = dates.drop(1)).with(dates.first())
                dates.firstNotNullOfOrNull { it.openDays }?.let { days -> model.attempt { model.api.changeStock(id, StockChange(openDays = days)) } }
            }
        } finally {
            reading = false
        }
    }
    LaunchedEffect(model.inventoryVersion) { load() }
    val busy = inventory?.waiting?.any { it.isRead } == true
    LaunchedEffect(busy) {
        // photos of unknown products are being read
        while (busy) {
            delay(3000)
            load()
        }
    }
    Screen(stringResource(R.string.to_put_away)) {
        val shown = inventory ?: return@Screen Loading()
        val waiting = shown.waiting
        Page(::load) {
            item {
                Tiles {
                    if (waiting.isEmpty()) TextLine(stringResource(R.string.everything_is_put_away), secondary)
                    else if (reading) BusyRow(stringResource(R.string.reading_the_dates)) else PhotoRow(stringResource(R.string.read_dates_from_photos)) { read(it) }
                    told?.let { TextLine(it, secondary, MaterialTheme.typography.bodySmall) }
                    if (waiting.any { choices[it.id]?.place != null }) AsyncRow(stringResource(R.string.put_away_all_with_a_place), Icons.Outlined.Kitchen) {
                        model.attempt { waiting.filter { item -> choices[item.id]?.let { it.place != null && it.more.isEmpty() } == true }.forEach { put(it) } }
                        model.inventoryChanged()
                    }
                }
            }
            waiting.forEach { item ->
                gap()
                item(item.id) {
                    PutAwayTiles(item, shown.places, choices[item.id] ?: PutChoice(), { choices[item.id] = it }, { confirming = item }, { navigator.open { StockItemScreen(item.id, shown.places) } }) {
                        model.attempt { put(item) }
                        model.inventoryChanged()
                    }
                }
            }
        }
    }
    confirming?.let { item -> Sheet({ confirming = null }) { ProductConfirmScreen(item, { confirming = null }) { model.inventoryChanged() } } }
}

@Composable
private fun PutAwayTiles(item: StockItem, places: List<StockPlace>, choice: PutChoice, change: (PutChoice) -> Unit, confirm: () -> Unit, open: () -> Unit, put: suspend () -> Unit) = Tiles {
    val model = LocalModel.current
    TileRow(open) { StockParts(item) { Belongs(item.coldPlace) } }
    if (item.food == null) ReadingRow(item, confirm) { model.inventoryChanged() }
    PlaceRow(places, choice.place) { change(choice.copy(place = it)) }
    if (places.isFreezer(choice.place)) ToggleRow(stringResource(R.string.i_am_freezing_it), choice.frozen) { change(choice.copy(frozen = it)) }
    StockDateRows(choice.until, choice.kind, { change(choice.copy(until = it)) }) { change(choice.copy(kind = it)) }
    if (item.unit != StockUnit.STAPLE && item.left > 1) NumberRow(stringResource(R.string.how_many), choice.amount ?: item.left, "g".takeIf { item.unit == StockUnit.GRAMS }) { change(choice.copy(amount = it)) }
    AsyncRow(stringResource(R.string.put_away), Icons.Outlined.CheckCircle, choice.place != null, action = put)
}

/** That it must not stay out for long. */
@Composable
private fun Belongs(place: StoragePlace?) {
    if (place != StoragePlace.FRIDGE && place != StoragePlace.FREEZER) return
    val freezer = place == StoragePlace.FREEZER
    val color = LocalMeaning.current.water
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (freezer) Icons.Outlined.AcUnit else Icons.Outlined.Kitchen, null, Modifier.size(15.dp), tint = color)
        Text(stringResource(if (freezer) R.string.belongs_in_the_freezer else R.string.belongs_in_the_fridge), style = MaterialTheme.typography.bodySmall, color = color)
    }
}

// ---- places and settings

/** The places at home: named, of a kind, in the user's order. */
@Composable
private fun StockPlacesScreen() {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    var places by remember { mutableStateOf<List<StockPlace>?>(null) }
    var removing by remember { mutableStateOf<StockPlace?>(null) }

    suspend fun load() {
        model.load { model.api.inventory() }?.let { inventory -> places = inventory.places.filter { !it.waiting } }
    }

    fun move(place: StockPlace, by: Int) {
        val list = places.orEmpty().toMutableList()
        val index = list.indexOf(place)
        list.add((index + by).coerceIn(0, list.lastIndex), list.removeAt(index))
        places = list
        model.scope.launch { model.attempt { model.api.arrangePlaces(list.map { it.id }) } }
    }
    LaunchedEffect(Unit) { load() }
    val up = stringResource(R.string.move_up)
    val down = stringResource(R.string.move_down)
    val delete = stringResource(R.string.delete)
    Screen(stringResource(R.string.places)) {
        val shown = places ?: return@Screen Loading()

        fun edit(place: StockPlace?) = navigator.open {
            PlaceEditScreen(place) {
                navigator.close()
                load()
            }
        }
        Form {
            Section(footer = stringResource(R.string.removing_a_place_puts_what_is_there_back)) {
                shown.forEachIndexed { index, place ->
                    TileRow({ edit(place) }) {
                        TitleAndNote(StockText.place(place), StockText.kind(place.kind))
                        MenuButton({
                            listOf(
                                MenuItem(up, Icons.Outlined.ArrowUpward, enabled = index > 0) { move(place, -1) },
                                MenuItem(down, Icons.Outlined.ArrowDownward, enabled = index < shown.lastIndex) { move(place, 1) },
                                MenuItem(delete, Icons.Outlined.Delete, destructive = true) { removing = place },
                            )
                        }, StockText.place(place))
                    }
                }
                ActionRow(stringResource(R.string.new_place), Icons.Filled.Add) { edit(null) }
            }
        }
    }
    removing?.let { place ->
        Confirm(stringResource(R.string.remove_what_is_there_waits_to_be_put, StockText.place(place)), delete, onClose = { removing = null }) {
            model.scope.launch {
                model.attempt { model.api.removePlace(place.id) }
                load()
            }
        }
    }
}

@Composable
private fun PlaceEditScreen(place: StockPlace?, saved: suspend () -> Unit) {
    val model = LocalModel.current
    var name by remember { mutableStateOf(place?.name.orEmpty()) }
    var kind by remember { mutableStateOf(place?.kind ?: StoragePlace.ROOM) }
    Screen(stringResource(if (place == null) R.string.new_place else R.string.place), {
        BarButton(stringResource(R.string.save), name.isNotBlank()) { if (model.attempt { model.api.savePlace(place?.id, StockPlaceInput(name.trim(), kind)) }) saved() }
    }) {
        Form {
            Section {
                TextRow(stringResource(R.string.name), name, capitalize = true) { name = it }
                PickerRow(stringResource(R.string.kept_in), listOf(StoragePlace.FRIDGE, StoragePlace.FREEZER, StoragePlace.ROOM).map { it to StockText.kind(it) }, kind) { kind = it }
            }
        }
    }
}

/** How early the inventory warns, whether photos are read by themselves, and the reminders on this device. */
@Composable
private fun StockSettingsScreen() {
    val model = LocalModel.current
    val reminders = LocalReminders.current
    val turn = turnReminders(reminders)
    var settings by remember { mutableStateOf<StockSettings?>(null) }
    LaunchedEffect(Unit) { settings = model.load { model.api.inventory() }?.settings }

    fun save(change: StockSettings) {
        settings = StockSettings(change.warnDays ?: settings?.warnDays, change.readPhotos ?: settings?.readPhotos)
        model.scope.launch { model.load { model.api.saveStockSettings(change) }?.let { settings = it } }
    }
    Screen(stringResource(R.string.inventory_settings)) {
        val shown = settings ?: return@Screen Loading()
        Form {
            Tiles {
                TileRow {
                    val days = shown.warnDays ?: 3
                    Text(stringResource(R.string.warn_so_many_days_ahead), Modifier.weight(1f))
                    IconAction(Icons.Filled.Remove, stringResource(R.string.a_day_less), days > 0) { save(StockSettings(warnDays = days - 1)) }
                    Text(days.toString(), color = MaterialTheme.colorScheme.primary, style = LocalTextStyle.current.digits)
                    IconAction(Icons.Filled.Add, stringResource(R.string.a_day_more), days < 60) { save(StockSettings(warnDays = days + 1)) }
                }
            }
            Section(footer = stringResource(R.string.the_language_model_reads_the_photos_as_they)) {
                ToggleRow(stringResource(R.string.read_photos_of_unknown_products_by_itself), shown.readPhotos != false) { save(StockSettings(readPhotos = it)) }
            }
            Section(footer = stringResource(R.string.a_notification_when_a_date_comes_near_and)) {
                ToggleRow(stringResource(R.string.reminders_on_this_phone), reminders.on, onChange = turn)
                if (reminders.denied) TextLine(stringResource(R.string.notifications_of_nomd_are_off_in_the_systems), MaterialTheme.colorScheme.error, MaterialTheme.typography.bodySmall)
            }
        }
    }
}
