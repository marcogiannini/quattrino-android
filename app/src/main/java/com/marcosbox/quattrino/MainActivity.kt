package com.marcosbox.quattrino

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import com.marcosbox.quattrino.data.Storage
import com.marcosbox.quattrino.ui.App
import com.marcosbox.quattrino.ui.AppState
import com.marcosbox.quattrino.ui.QuattrinoTheme

private const val ACTION_NEW = "com.marcosbox.quattrino.NEW"
private const val AUTO_LOCK_MS = 5 * 60 * 1000L

class MainActivity : ComponentActivity() {
    private lateinit var app: AppState
    private var hiddenAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = AppState(Storage(applicationContext), applicationContext)
        app.sync.schedule(0)
        if (savedInstanceState == null) handle(intent)
        setContent {
            val dark = when (app.theme) {
                "light" -> false
                "auto" -> isSystemInDarkTheme()
                else -> true
            }
            LaunchedEffect(dark) {
                val t = android.graphics.Color.TRANSPARENT
                val bars = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            QuattrinoTheme(dark) { App(app) }
        }
    }

    override fun onDestroy() {
        app.sync.close()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** La scorciatoia sull'icona apre subito un nuovo movimento. */
    private fun handle(intent: Intent?) {
        if (intent?.action == ACTION_NEW) app.newRequested = true
    }

    override fun onStart() {
        super.onStart()
        // Con il blocco attivo, dopo 5 minuti in secondo piano la chiave viene dimenticata.
        if (app.storage.lockEnabled && hiddenAt != 0L && SystemClock.elapsedRealtime() - hiddenAt >= AUTO_LOCK_MS) app.lock()
        else app.recurring()
        hiddenAt = 0L
        app.sync.schedule(0)
    }

    override fun onStop() {
        super.onStop()
        // Ciò che è in attesa parte subito.
        if (app.sync.dirty) app.sync.schedule(0)
        hiddenAt = SystemClock.elapsedRealtime()
    }
}
