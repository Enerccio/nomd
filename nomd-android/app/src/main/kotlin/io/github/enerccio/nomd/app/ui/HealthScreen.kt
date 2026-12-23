package io.github.enerccio.nomd.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.health.connect.client.PermissionController
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.android.HealthConnect
import io.github.enerccio.nomd.app.core.Days
import kotlinx.coroutines.launch

val LocalHealth = staticCompositionLocalOf<HealthConnect> { error("no health sync") }

/** The sync with Health Connect: on or off, the first day read, writing the nutrition, the last sync. */
@Composable
fun HealthScreen() {
    val model = LocalModel.current
    val health = LocalHealth.current
    val context = LocalContext.current
    var after by remember { mutableStateOf<(suspend () -> Unit)?>(null) }
    // whatever was allowed is synced: the user may allow only some
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        val next = after
        after = null
        if (next != null) model.scope.launch { next() }
    }

    /** Asks for the access still missing, then goes on. */
    fun allowed(writing: Boolean, next: suspend () -> Unit) = model.scope.launch {
        if (model.quiet { health.lacksPermissions(writing) } == true) {
            after = next
            ask.launch(health.permissions(writing))
        } else {
            next()
        }
    }
    Screen("Health Connect") {
        Form {
            if (health.needsInstall) {
                Section(footer = stringResource(R.string.health_connect_must_be_installed_or_updated)) {
                    ActionRow(stringResource(R.string.get_health_connect), Icons.Outlined.Download) { runCatching { context.startActivity(health.installPage) } }
                }
                return@Form
            }
            Section(footer = stringResource(R.string.weight_body_fat_blood_pressure_heart_rate_hrv)) {
                ToggleRow(stringResource(R.string.sync_with_health_connect), health.enabled) { on ->
                    if (on) allowed(health.writesNutrition) { health.enable(true) } else model.scope.launch { health.enable(false) }
                }
            }
            if (!health.enabled) return@Form
            Section(footer = stringResource(R.string.data_before_this_day_is_not_read_keep_it)) {
                DayRow(stringResource(R.string.read_from), health.since.toString(), last = Days.today()) { health.readFrom(it) }
            }
            Section(footer = stringResource(R.string.each_days_energy_macronutrients_vitamins_and)) {
                ToggleRow(stringResource(R.string.write_nutrition_to_health_connect), health.writesNutrition) { on ->
                    if (on) allowed(true) { health.writeNutrition(true) } else model.scope.launch { health.writeNutrition(false) }
                }
            }
            Section {
                ActionRow(stringResource(R.string.sync_now), Icons.Outlined.Sync, busy = health.syncing) { allowed(health.writesNutrition) { health.sync(interactive = true) } }
                health.lastSync?.let { ValueRow(stringResource(R.string.last_sync), Days.moment(it)) }
                health.lastResult?.let { TextLine(it, secondary, MaterialTheme.typography.bodySmall) }
                health.lastError?.let { TextLine(it, MaterialTheme.colorScheme.error, MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

/** What Health Connect shows when the user asks why the app wants the data. */
@Composable
fun HealthRationale(onClose: () -> Unit) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
        Form {
            Section("nomd") {
                TextLine(stringResource(R.string.nomd_reads_your_weight_body_measurements))
                ActionRow(stringResource(R.string.close), onClick = onClose)
            }
        }
    }
}
