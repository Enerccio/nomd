package io.github.enerccio.nomd.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.AppModel
import io.github.enerccio.nomd.protocol.Stack

val LocalModel = staticCompositionLocalOf<AppModel> { error("no session") }

/** The screens opened from a tab or a dialog, the topmost last. They stay composed while covered, so each keeps what was typed and scrolled. */
class Nav {
    class Entry(val key: Any?, val content: @Composable () -> Unit)

    val entries = mutableStateListOf<Entry>()

    /** The key of the screen opened first: in two panes its row in the list is marked. */
    val selected: Any? get() = entries.firstOrNull()?.key

    fun pop() {
        entries.removeLastOrNull()
    }
}

/** Opens screens; from the list of two panes a screen takes the place of the one beside it. */
class Navigator(val nav: Nav, private val replaces: Boolean) {
    fun open(key: Any? = null, content: @Composable () -> Unit) {
        if (replaces) nav.entries.clear()
        nav.entries.add(Nav.Entry(key, content))
    }

    fun close() = nav.pop()

    /** Whether the row of a key is the one shown beside the list. */
    fun marks(key: Any?): Boolean = replaces && key != null && nav.selected == key
}

val LocalNavigator = compositionLocalOf { Navigator(Nav(), false) }

/** Whether the screen is shown (not covered by another, its tab picked). */
val LocalShown = compositionLocalOf { true }

/** What the screen's bar shows at its start: a way back, a way to close the dialog, or nothing. */
private enum class Lead { NONE, BACK, CLOSE }

private val LocalLead = compositionLocalOf { Lead.NONE }
private val LocalCloseSheet = compositionLocalOf<() -> Unit> { {} }

/** The insets above a screen's bar: the status bar, or none in a dialog that floats. */
val LocalBarInsets = compositionLocalOf<WindowInsets?> { null }

/** Whether the place shown in is as wide as a tablet's two panes. */
val LocalWide = compositionLocalOf { false }

/** Shows the content or keeps it composed without showing it. */
fun Modifier.shown(shown: Boolean): Modifier = if (shown) this else layout { measurable, constraints ->
    measurable.measure(constraints)
    layout(0, 0) {}
}

@Composable
private fun Layer(shown: Boolean, lead: Lead, navigator: Navigator, back: (() -> Unit)?, content: @Composable () -> Unit) {
    val visible = LocalShown.current && shown
    val focus = LocalFocusManager.current
    // the field of a covered screen lets the keyboard go
    LaunchedEffect(shown) { if (!shown) focus.clearFocus() }
    Box(Modifier.fillMaxSize().shown(shown).background(MaterialTheme.colorScheme.background)) {
        CompositionLocalProvider(LocalShown provides visible, LocalLead provides lead, LocalNavigator provides navigator) {
            if (back != null) BackHandler(visible, back)
            content()
        }
    }
}

@Composable
private fun Stack(nav: Nav, leadOfFirst: Lead) {
    val navigator = remember(nav) { Navigator(nav, false) }
    nav.entries.forEachIndexed { index, entry ->
        key(entry) {
            Layer(index == nav.entries.lastIndex, if (index == 0) leadOfFirst else Lead.BACK, navigator, { nav.pop() }, entry.content)
        }
    }
}

/**
 * A list and the screens opened from it: over the list on a phone, beside it on a wide tablet ([placeholder] shows there while none is
 * open). Turning the device keeps everything as it is.
 */
@Composable
fun ListAndDetail(nav: Nav, listWidth: Dp = 400.dp, placeholder: @Composable () -> Unit = {}, list: @Composable () -> Unit) {
    val wide = LocalWide.current
    val fromList = remember(nav, wide) { Navigator(nav, wide) }
    val line = MaterialTheme.colorScheme.outlineVariant
    Layout(content = {
        Layer(wide || nav.entries.isEmpty(), Lead.NONE, fromList, null, list)
        Box {
            if (wide && nav.entries.isEmpty()) Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { placeholder() }
            Stack(nav, if (wide) Lead.CLOSE else Lead.BACK)
        }
    }, modifier = Modifier.fillMaxSize()) { measurables, constraints ->
        val split = if (wide) minOf(listWidth.roundToPx(), constraints.maxWidth / 2) else 0
        val left = measurables[0].measure(if (wide) constraints.copy(minWidth = split, maxWidth = split) else constraints)
        val right = measurables[1].measure(constraints.copy(minWidth = constraints.maxWidth - split, maxWidth = constraints.maxWidth - split))
        layout(constraints.maxWidth, constraints.maxHeight) {
            left.place(0, 0)
            if (wide || nav.entries.isNotEmpty()) right.placeWithLayer(split, 0) {
                clip = true
            }
        }
    }
    if (wide) Box(Modifier.fillMaxSize().drawBehind {
        val x = minOf(listWidth.toPx(), size.width / 2)
        drawLine(line, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
    })
}

/** A screen of its own over everything: whole on a phone, a dialog of a form's width on a tablet. Its first screen closes it. */
@Composable
fun Sheet(onClose: () -> Unit, width: Dp = 640.dp, content: @Composable () -> Unit) {
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false)) {
        val view = LocalView.current
        val lightBars = MaterialTheme.colorScheme.background.let { it.red + it.green + it.blue > 1.5f }
        val floats = isTablet()
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let {
                WindowCompat.getInsetsController(it, view).isAppearanceLightStatusBars = lightBars && !floats
            }
        }
        val nav = remember { Nav() }
        Box(if (floats) Modifier.fillMaxSize().imePadding() else Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Surface(
                modifier = if (floats) Modifier.padding(horizontal = 16.dp).widthIn(max = width).fillMaxHeight(0.92f) else Modifier.fillMaxSize(),
                shape = if (floats) RoundedCornerShape(28.dp) else RoundedCornerShape(0.dp),
                color = MaterialTheme.colorScheme.background,
            ) {
                CompositionLocalProvider(
                    LocalWide provides false, LocalShown provides true, LocalCloseSheet provides onClose,
                    LocalBarInsets provides if (floats) WindowInsets(0, 0, 0, 0) else null,
                ) {
                    Box(if (floats) Modifier.fillMaxSize() else Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
                        Layer(nav.entries.isEmpty(), Lead.CLOSE, remember { Navigator(nav, false) }, null, content)
                        Stack(nav, Lead.BACK)
                    }
                }
            }
        }
    }
}

/** A screen: its bar with the title and the actions, and the content under it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Screen(
    title: String,
    actions: @Composable RowScope.() -> Unit = {},
    /** What the cross of a dialog's first screen does; none: closes it. */
    onClose: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    /** What a tap on the title opens, with what it says it does. */
    onTitle: Pair<String, () -> Unit>? = null,
    content: @Composable () -> Unit,
) {
    val navigator = LocalNavigator.current
    val closeSheet = LocalCloseSheet.current
    val lead = LocalLead.current
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Row(
                    if (onTitle == null) Modifier else Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = onTitle.first, onClick = onTitle.second).padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        title, Modifier.weight(1f, false), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge,
                        autoSize = TextAutoSize.StepBased(15.sp, 22.sp),
                    )
                    if (onTitle != null) Icon(Icons.Filled.ArrowDropDown, onTitle.first, tint = secondary)
                }
            },
            navigationIcon = {
                when {
                    leading != null -> leading()
                    lead == Lead.BACK -> IconButton({ navigator.close() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                    lead == Lead.CLOSE -> IconButton(onClose ?: if (LocalWide.current) navigator::close else closeSheet) {
                        Icon(Icons.Filled.Close, stringResource(R.string.close))
                    }
                }
            },
            actions = actions,
            windowInsets = LocalBarInsets.current ?: WindowInsets.statusBars,
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
        Box(Modifier.weight(1f).clip(RoundedCornerShape(0.dp))) { content() }
    }
}
