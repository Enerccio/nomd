package io.github.enerccio.nomd.app.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.outlined.Kitchen
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.android.HealthConnect
import io.github.enerccio.nomd.app.android.StockNotifications
import io.github.enerccio.nomd.app.core.AppModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The app: the login, then the diary, the foods and the rest. */
@Composable
fun Root(model: AppModel, health: HealthConnect, reminders: StockNotifications) {
    NomdTheme {
        CompositionLocalProvider(LocalModel provides model, LocalHealth provides health, LocalReminders provides reminders) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                if (model.signedIn) Tabs() else LoginScreen()
                model.error?.let { text ->
                    AlertDialog({ model.error = null }, { TextButton({ model.error = null }) { Text(stringResource(R.string.ok)) } }, title = { Text("nomd") }, text = { Text(text) })
                }
            }
            val context = LocalContext.current
            LaunchedEffect(model.notice) {
                model.notice?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
                model.notice = null
            }
            // changes waiting: tried again every minute (the network may be there and the server not)
            val waits = model.pending.isNotEmpty()
            LaunchedEffect(waits, model.signedIn) {
                while (waits) {
                    delay(60_000)
                    model.sendWaiting()
                }
            }
            // scans, photos and receipts waiting: tried again every half a minute while the app is open
            val basketWaits = model.basketStatus.waiting > 0 || model.receiptStatus.waiting
            LaunchedEffect(basketWaits, model.signedIn) {
                while (basketWaits) {
                    delay(30_000)
                    model.sendBasket()
                    model.sendReceipts()
                }
            }
            LaunchedEffect(model.signedIn) {
                if (!model.signedIn) return@LaunchedEffect
                if (model.catalog == null) model.loadCatalog()
                model.countOffers()
                health.syncIfDue()
            }
            LifecycleResumeEffect(model.signedIn) {
                val back = if (!model.signedIn) null else model.scope.launch {
                    model.sendWaiting()
                    model.sendBasket()
                    model.sendReceipts()
                    model.lookAtInventory()
                    model.countOffers()
                    health.syncIfDue()
                }
                onPauseOrDispose { if (back?.isActive == true) Unit }
            }
        }
    }
}

private class Tab(val title: String, val icon: ImageVector, val badge: Int = 0, val screen: @Composable () -> Unit)

/**
 * The five parts of the app: a bar at the bottom of a phone, a rail at the side of a tablet (or of a phone lying down). Each keeps its
 * screens while another is shown.
 */
@Composable
private fun Tabs() {
    val model = LocalModel.current
    var picked by rememberSaveable { mutableIntStateOf(0) }
    var opened by remember { mutableStateOf(setOf(picked)) }
    val tabs = listOf(
        Tab(stringResource(R.string.diary), Icons.AutoMirrored.Outlined.MenuBook) { DiaryScreen() },
        Tab(stringResource(R.string.foods), Icons.Outlined.Restaurant) { FoodsScreen() },
        Tab(stringResource(R.string.inventory), Icons.Outlined.Kitchen, model.waitingFoods) { InventoryScreen() },
        Tab(stringResource(R.string.statistics), Icons.AutoMirrored.Outlined.ShowChart) { StatisticsScreen() },
        Tab(stringResource(R.string.more), Icons.Outlined.MoreHoriz, model.offersWaiting) { MoreScreen() },
    )

    fun pick(index: Int) {
        opened = opened + index
        picked = index
    }

    @Composable
    fun TabIcon(tab: Tab) = BadgedBox({ if (tab.badge > 0) Badge(Modifier.offset(x = 6.dp)) { Text(tab.badge.toString()) } }) { Icon(tab.icon, null) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val rail = maxWidth >= 600.dp
        val wide = maxWidth >= 840.dp
        val sides = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
        // one layout for both, so that turning the device keeps the screens as they are
        Layout(content = {
            Box {
                if (rail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainer, windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)) {
                        Column(Modifier.weight(1f), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
                            tabs.forEachIndexed { index, tab ->
                                NavigationRailItem(picked == index, { pick(index) }, { TabIcon(tab) }, label = { Text(tab.title) })
                            }
                        }
                    }
                } else {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                        tabs.forEachIndexed { index, tab -> NavigationBarItem(picked == index, { pick(index) }, { TabIcon(tab) }, label = { Text(tab.title, maxLines = 1) }) }
                    }
                }
            }
            Box(
                Modifier.fillMaxSize()
                    .windowInsetsPadding(if (rail) sides.only(WindowInsetsSides.End) else sides)
                    .then(if (rail) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)) else Modifier.consumeWindowInsets(WindowInsets(bottom = 80.dp)).imePadding()),
            ) {
                CompositionLocalProvider(LocalWide provides wide) {
                    tabs.forEachIndexed { index, tab ->
                        if (index in opened) Box(Modifier.fillMaxSize().shown(index == picked)) {
                            CompositionLocalProvider(LocalShown provides (index == picked)) { tab.screen() }
                        }
                    }
                }
            }
        }) { measurables, constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val bar = measurables[0].measure(if (rail) constraints.copy(minWidth = 0) else constraints.copy(minHeight = 0))
            val x = if (rail) bar.width else 0
            val screen = measurables[1].measure(loose.copy(maxWidth = constraints.maxWidth - x, maxHeight = constraints.maxHeight - if (rail) 0 else bar.height))
            layout(constraints.maxWidth, constraints.maxHeight) {
                screen.place(x, 0)
                bar.place(0, if (rail) 0 else constraints.maxHeight - bar.height)
            }
        }
    }
}
