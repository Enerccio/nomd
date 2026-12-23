package io.github.enerccio.nomd.app.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.enerccio.nomd.app.ui.HealthRationale
import io.github.enerccio.nomd.app.ui.NomdTheme

/** Why the app asks for health data, opened from Health Connect's permission screens. */
class HealthRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { NomdTheme { HealthRationale(::finish) } }
    }
}
