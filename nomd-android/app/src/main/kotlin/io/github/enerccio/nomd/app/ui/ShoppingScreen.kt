package io.github.enerccio.nomd.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.ShoppingBasket
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.PhotoSource
import io.github.enerccio.nomd.app.core.SeenCodes
import io.github.enerccio.nomd.app.core.StockText
import io.github.enerccio.nomd.client.BasketLine
import io.github.enerccio.nomd.client.ShoppingBasket
import io.github.enerccio.nomd.protocol.FoodSummary
import io.github.enerccio.nomd.protocol.ShoppingItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The shopping: the camera scans one barcode after another, what is scanned goes into the basket, and a product nobody knows is photographed
 * with the same camera. Everything is kept on the device first ([ShoppingBasket]), so nothing waits for the network. At the end it all waits
 * at home to be put away.
 */
@Composable
fun ShoppingScreen(close: () -> Unit) {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    val haptics = LocalHapticFeedback.current
    val status = model.basketStatus
    val shutter = remember { Shutter() }
    // the camera's picture turns white for a moment when a photo is taken
    val flash = remember { Animatable(0f) }
    val animations = rememberCoroutineScope()
    val seen = remember { SeenCodes() }
    val tone = remember { runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60) }.getOrNull() }
    DisposableEffect(Unit) { onDispose { tone?.release() } }

    // the line scanned last, shown under the camera with its count and Undo
    var last by rememberSaveable { mutableStateOf<String?>(null) }
    // the unknown product photographed now; its own code is not counted again meanwhile
    var photographing by rememberSaveable { mutableStateOf<String?>(null) }
    // unknown products the user did not want to photograph
    var skipped by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var finishing by remember { mutableStateOf(false) }
    var dropping by remember { mutableStateOf(false) }
    // the row of the list whose brand is asked for
    var another by remember { mutableStateOf<ShoppingItem?>(null) }
    // what is in the basket for nothing on the list
    val free = status.lines.filter { line -> line.item == null || status.ticked.none { it.item == line.item } }

    /** Changes the basket, then sends what waits. */
    fun run(work: suspend (ShoppingBasket) -> Unit) {
        val basket = model.basket ?: return
        model.scope.launch {
            work(basket)
            model.sendBasket()
        }
    }

    fun scanned(code: String) {
        if (code.isEmpty() || finishing || dropping) return
        // the package turned around for its photos shows its code again
        if (photographing != null && status.lines.firstOrNull { it.id == photographing }?.isOf(code) == true) return
        photographing = null
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 90)
        run { last = it.scan(code).id }
    }
    LaunchedEffect(Unit) {
        model.basket?.refresh()
        model.sendBasket()
    }
    LaunchedEffect(status.lines, last) {
        // the server's answer: nobody knows the product scanned last, so its photos are asked for
        val line = status.lines.firstOrNull { it.id == last } ?: return@LaunchedEffect
        if (line.wantsPhotos && photographing != line.id && line.photos.isEmpty() && line.id !in skipped) {
            photographing = line.id
            haptics.performHapticFeedback(HapticFeedbackType.Reject)
        }
    }
    val camera = @Composable { modifier: Modifier -> ScanArea(modifier, shutter, flash.value, photographing != null, { if (seen.isNew(it, SystemClock.elapsedRealtime()) && it != null) scanned(it) }, ::scanned) }
    val panel = @Composable {
        LastScan(status.lines.firstOrNull { it.id == (photographing ?: last) }, photographing != null, shutter, {
            animations.launch {
                flash.snapTo(0.8f)
                flash.animateTo(0f, tween(300))
            }
        }, { line ->
            run { it.count(line.id, -1.0) }
            photographing = null
        }, { line ->
            skipped = skipped + line.id
            photographing = null
        }, ::run)
    }
    val basket = @Composable {
        Basket({ row: ShoppingItem -> another = row }.takeIf { free.isNotEmpty() }, { photographing = it.id }, ::run, {
            navigator.open {
                LooseGoodsScreen { food, name ->
                    navigator.close()
                    run {
                        last = it.loose(food, name).id
                        photographing = null
                    }
                }
            }
        }) { dropping = true }
    }
    Screen(stringResource(R.string.shopping), { BarButton(stringResource(R.string.shopping_done), status.lines.isNotEmpty()) { finishing = true } }) {
        // held sideways: the camera beside the basket
        if (LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp } && !isTablet()) Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f)) {
                camera(Modifier.weight(1f))
                panel()
            }
            Box(Modifier.weight(1f)) { basket() }
        } else Column {
            camera(Modifier.height(if (isTablet()) 320.dp else 260.dp))
            panel()
            HorizontalDivider()
            Box(Modifier.weight(1f)) { basket() }
        }
    }
    if (finishing) Confirm(stringResource(R.string.the_in_the_basket_then_wait_to_be, status.count), stringResource(R.string.shopping_done), destructive = false, onClose = { finishing = false }) {
        run { it.done() }
        close()
    }
    another?.let { row -> Sheet({ another = null }) { WhichInBasketScreen(row, free) { another = null } } }
    if (dropping) Confirm(stringResource(R.string.drop_this_shopping_trip_with_everything_in_its), stringResource(R.string.drop_the_trip), onClose = { dropping = false }) {
        run { it.drop() }
        close()
    }
}

/** The camera that scans on and on; without one (or its permission) the code is typed. */
@Composable
private fun ScanArea(modifier: Modifier, shutter: Shutter, flash: Float, photographs: Boolean, seen: (String?) -> Unit, typedCode: (String) -> Unit) {
    val context = LocalContext.current
    val hasCamera = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    var allowed by remember { mutableStateOf(mayUseCamera(context)) }
    var refused by remember { mutableStateOf(false) }
    var typed by rememberSaveable { mutableStateOf("") }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = it
        refused = !it
    }
    LaunchedEffect(Unit) { if (hasCamera && !allowed) ask.launch(Manifest.permission.CAMERA) }
    if (hasCamera && allowed) {
        Box(modifier.fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.TopCenter) {
            // not behind another screen of the dialog: what is searched for there is not scanned
            if (LocalShown.current) CameraPreview(remember { CodeReader(qr = false, productsOnly = true) }, Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)), shutter, seen)
            if (flash > 0) Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = flash)))
            if (photographs) Text(
                stringResource(R.string.photograph_the_package), Modifier.padding(8.dp).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f), CircleShape).padding(horizontal = 14.dp, vertical = 6.dp),
                fontWeight = FontWeight.SemiBold,
            )
        }
        return
    }

    fun add() {
        if (typed.isBlank()) return
        typedCode(typed.trim())
        typed = ""
    }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
        if (refused || !hasCamera) Text(stringResource(if (refused) R.string.nomd_may_not_use_the_camera_allow_it_in_the else R.string.no_camera_scanner), color = secondary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                typed, { typed = it }, Modifier.weight(1f), singleLine = true, shape = RoundedCornerShape(12.dp), label = { Text(stringResource(R.string.barcode)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done), keyboardActions = KeyboardActions { add() },
            )
            Button(::add, enabled = typed.isNotBlank()) { Text(stringResource(R.string.add)) }
        }
    }
}

/** What was scanned last with its count and Undo; an unknown product with a button for each photo of its package. */
@Composable
private fun LastScan(
    line: BasketLine?, photographs: Boolean, shutter: Shutter, taken: () -> Unit, undo: (BasketLine) -> Unit, skip: (BasketLine) -> Unit, run: (suspend (ShoppingBasket) -> Unit) -> Unit,
) {
    if (line == null) return Text(
        stringResource(R.string.scan_one_product_after_another_a_code_scanned), Modifier.padding(horizontal = 16.dp, vertical = 10.dp), style = MaterialTheme.typography.bodySmall, color = secondary,
    )
    val context = LocalContext.current
    val tint = if (line.wantsPhotos) LocalMeaning.current.warning else LocalMeaning.current.good
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(16.dp)).background(tint.copy(alpha = 0.14f)).padding(12.dp),
        Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(StockText.name(line), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(StockText.state(line), style = MaterialTheme.typography.bodySmall, color = secondary)
            }
            Text(StockText.amount(line), style = MaterialTheme.typography.titleLarge.digits, fontWeight = FontWeight.Bold)
            FilledTonalButton({ undo(line) }) { Text(stringResource(R.string.undo)) }
        }
        if (!photographs) return@Column
        if (shutter.ready) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PRODUCT_PHOTOS.forEach { kind ->
                val (busy, take) = rememberBusy()
                Button({
                    take {
                        val photo = shutter.photo(context) ?: return@take
                        taken()
                        run { it.photo(line.id, kind, photo) }
                    }
                }, Modifier.weight(1f), enabled = !busy, contentPadding = PaddingValues(8.dp)) { PhotoLabel(kind, kind in line.photos) }
            }
        } else ProductPhotoRow({ it in line.photos }) { kind, photo -> run { it.photo(line.id, kind, photo) } }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.the_date_can_wait_until_you_put_it), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = secondary)
            TextButton({ skip(line) }) { Text(stringResource(if (line.photos.isEmpty()) R.string.without_photos else R.string.go_on)) }
        }
    }
}

/** The basket with its counts, and what waits to be sent. */
@Composable
private fun Basket(another: ((ShoppingItem) -> Unit)?, photograph: (BasketLine) -> Unit, run: (suspend (ShoppingBasket) -> Unit) -> Unit, loose: () -> Unit, drop: () -> Unit) {
    val status = LocalModel.current.basketStatus
    Page {
        if (status.waiting > 0) {
            item { if (status.offline) Notice(stringResource(R.string.no_connection_kept_on_this_phone_sent_later, status.waiting)) else Footnote(stringResource(R.string.sending, status.waiting)) }
            gap()
        }
        if (status.toBuy.isNotEmpty()) {
            item { SectionHeader(stringResource(R.string.to_buy)) }
            rows(status.toBuy, null, another)
            gap()
        }
        item { SectionHeader(stringResource(R.string.in_the_basket, status.count)) }
        tiles(status.lines, { it.id }) { line ->
            TileRow {
                line.food?.takeIf { it.hasPhoto }?.let { ServerPhoto(PhotoSource.FoodSmall(it.id), 36.dp) }
                TitleAndNote(StockText.name(line), StockText.state(line), noteColor = if (line.wantsPhotos && line.photos.isEmpty()) LocalMeaning.current.warning else secondary)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (line.wantsPhotos) IconAction(Icons.Outlined.PhotoCamera, stringResource(R.string.photograph_the_package), tint = MaterialTheme.colorScheme.primary) { photograph(line) }
                    IconAction(Icons.Filled.Remove, stringResource(R.string.one_fewer), tint = MaterialTheme.colorScheme.primary) { run { it.count(line.id, if (line.byWeight) -line.amount else -1.0) } }
                    Text(StockText.amount(line), Modifier.widthIn(min = 20.dp), style = LocalTextStyle.current.digits)
                    if (!line.byWeight) IconAction(Icons.Filled.Add, stringResource(R.string.one_more), tint = MaterialTheme.colorScheme.primary) { run { it.count(line.id, 1.0) } }
                }
            }
        }
        if (status.lines.isNotEmpty()) gap()
        // ticked: what is taken by mistake goes back to the list
        if (status.ticked.isNotEmpty()) {
            item { SectionHeader(stringResource(R.string.shopping_list)) }
            rows(status.ticked, null, null)
            gap()
        }
        item {
            Tiles {
                ActionRow(stringResource(R.string.loose_goods), Icons.Outlined.ShoppingBasket, onClick = loose)
                if (status.open) ActionRow(stringResource(R.string.drop_the_trip), destructive = true, onClick = drop)
            }
        }
    }
}

/** Goods without a barcode (fruit, bread, meat of the counter): one bought before, or a name; they are weighed at home. */
@Composable
private fun LooseGoodsScreen(picked: (FoodSummary?, String?) -> Unit) {
    val model = LocalModel.current
    var query by rememberSaveable { mutableStateOf("") }
    var before by remember { mutableStateOf(emptyList<FoodSummary>()) }
    var found by remember { mutableStateOf(emptyList<FoodSummary>()) }
    val words = query.trim()
    LaunchedEffect(Unit) { before = model.quiet { model.api.looseFoods() }.orEmpty() }
    LaunchedEffect(words) {
        if (words.isEmpty()) return@LaunchedEffect
        // at once what was bought before, then the search of the server
        found = before.filter { it.name.contains(words, ignoreCase = true) }
        delay(350)
        model.quiet { model.api.search(words, limit = 30) }?.let { found = it }
    }
    Screen(stringResource(R.string.loose_goods)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            SearchField(query, stringResource(R.string.what_is_it)) { query = it }
            Box(Modifier.weight(1f)) {
                Page {
                    if (words.isNotEmpty()) {
                        item { Tiles { ActionRow(stringResource(R.string.only_as, words), Icons.Outlined.TextFields) { picked(null, words) } } }
                        gap()
                    } else if (before.isNotEmpty()) item { SectionHeader(stringResource(R.string.bought_before)) }
                    tiles(if (words.isEmpty()) before else found, { it.id }) { food -> FoodRow(food) { picked(food, null) } }
                }
            }
        }
    }
}
