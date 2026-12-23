package io.github.enerccio.nomd.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.Drafts
import kotlinx.serialization.KSerializer
import kotlinx.serialization.serializer

/**
 * Keeps an editor's [value] (its fields) as the draft [key] while it differs from where the editor started, and brings a kept draft back
 * with [restore] when the editor opens, saying so with a way to throw it away. The editor calls `Drafts.remove(key)` when it saves or
 * cancels.
 */
@Composable
inline fun <reified V> KeepsDraft(key: String, title: String, value: V, noinline restore: (V) -> Unit) =
    KeepsDraft(serializer<V>(), key, title, value, restore)

@Composable
fun <V> KeepsDraft(type: KSerializer<V>, key: String, title: String, value: V, restore: (V) -> Unit) {
    val base = remember(key) { value }
    var restored by remember(key) { mutableStateOf(false) }
    var ready by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) {
        Drafts.load(type, key, base)?.takeIf { it != value }?.let {
            restore(it)
            restored = true
        }
        ready = true
    }
    LaunchedEffect(value, ready) {
        if (!ready) return@LaunchedEffect
        if (value != base) {
            Drafts.save(type, key, title, base, value)
        } else if (!restored) {
            Drafts.remove(key)
        }
    }
    if (restored) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.tertiaryContainer).padding(start = 14.dp, end = 4.dp),
            Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Restore, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
            Text(stringResource(R.string.restored_where_you_left_off), Modifier.weight(1f), color = MaterialTheme.colorScheme.onTertiaryContainer)
            TextButton({
                restored = false
                restore(base)
                Drafts.remove(key)
            }) { Text(stringResource(R.string.discard)) }
        }
    }
}
