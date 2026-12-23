package io.github.enerccio.nomd.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.AppModel
import io.github.enerccio.nomd.client.PairingLink
import kotlinx.coroutines.launch

/** Logs in: the server's address with the login and password, or the QR code of the server's settings (no typing), or an API key. */
@Composable
fun LoginScreen() {
    val model = LocalModel.current
    val focus = LocalFocusManager.current
    var server by rememberSaveable { mutableStateOf(model.server.orEmpty()) }
    var username by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    var withKey by rememberSaveable { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    val url = AppModel.serverUrl(server)

    suspend fun logIn() {
        if (url != null && username.isNotBlank()) model.logIn(url, username.trim(), password)
    }
    // a login of any kind (the password, a key, a scanned code) puts the keyboard away
    LaunchedEffect(model.loggingIn) { if (model.loggingIn) focus.clearFocus() }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).safeDrawingPadding().imePadding().widthIn(max = 520.dp).fillMaxWidth().padding(20.dp),
            Arrangement.spacedBy(20.dp),
        ) {
            Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(6.dp)) {
                Text("nomd", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.your_nutrition_diary_on_your_own_server), color = secondary)
            }
            Section(footer = stringResource(R.string.in_the_web_settings_api_keys_pair_a_device)) {
                ActionRow(stringResource(R.string.scan_the_servers_qr_code), Icons.Outlined.QrCodeScanner, !model.loggingIn) { scanning = true }
            }
            Section(stringResource(R.string.server)) {
                TextRow("nomd.example.com, 192.168.1.5:8080", server, keyboard = KeyboardType.Uri, imeAction = ImeAction.Next) { server = it }
                model.pendingPairing?.let { link -> AsyncRow(stringResource(R.string.pair_with_this_server), enabled = url != null) { model.pair(link, url) } }
            }
            if (withKey) {
                Section(stringResource(R.string.api_key), stringResource(R.string.a_key_made_in_the_web_settings_api_keys)) {
                    TextRow(stringResource(R.string.api_key), key, password = true) { key = it }
                    AsyncRow(stringResource(R.string.log_in_with_the_key), enabled = url != null && key.isNotBlank() && !model.loggingIn) { model.useKey(url!!, key.trim()) }
                }
            } else {
                Section(stringResource(R.string.account)) {
                    TextRow(stringResource(R.string.login), username, imeAction = ImeAction.Next, modifier = Modifier.semantics { contentType = ContentType.Username }) { username = it }
                    TextRow(stringResource(R.string.password), password, password = true, onDone = { model.scope.launch { logIn() } }, modifier = Modifier.semantics { contentType = ContentType.Password }) { password = it }
                    AsyncRow(stringResource(R.string.log_in), enabled = url != null && username.isNotBlank() && !model.loggingIn) { logIn() }
                }
            }
            TextButton({ withKey = !withKey }, Modifier.align(Alignment.CenterHorizontally)) {
                Text(if (withKey) stringResource(R.string.log_in_with_a_password) else stringResource(R.string.log_in_with_an_api_key))
            }
        }
        if (model.loggingIn) {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 6.dp) {
                Row(Modifier.padding(20.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.logging_in))
                }
            }
        }
    }
    if (scanning) {
        val wrong = stringResource(R.string.that_is_not_the_pairing_code_of_a_nomd_server)
        CodeScanner(true, { scanning = false }) { text ->
            val link = PairingLink.of(text)
            if (link == null) model.error = wrong else model.scope.launch { model.pair(link, url) }
        }
    }
}
