package io.github.enerccio.nomd.app.android

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.enerccio.nomd.app.ui.Root

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = application as NomdApplication
        if (savedInstanceState == null) open(intent)
        setContent { Root(app.model, app.health, app.reminders) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        open(intent)
    }

    /** A pairing link: the camera app read the server's QR code. */
    private fun open(intent: Intent) {
        if (intent.action == Intent.ACTION_VIEW) intent.dataString?.let { (application as NomdApplication).model.handle(it) }
    }
}
