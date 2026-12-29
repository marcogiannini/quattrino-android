package com.marcosbox.quattrino

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import com.marcosbox.quattrino.notify.DueAlerts
import com.marcosbox.quattrino.ui.GuardScreen
import com.marcosbox.quattrino.ui.authenticate
import com.marcosbox.quattrino.ui.canGuard
import com.marcosbox.quattrino.data.Storage
import com.marcosbox.quattrino.ui.App
import com.marcosbox.quattrino.ui.AppState
import com.marcosbox.quattrino.ui.QuattrinoTheme

private const val ACTION_NEW = "com.marcosbox.quattrino.NEW"
private const val ACTION_SPLIT = "com.marcosbox.quattrino.SPLIT"
private const val AUTO_LOCK_MS = 5 * 60 * 1000L
/** Il tempo di scegliere una foto o un file senza doversi far riconoscere di nuovo. */
private const val GUARD_GRACE_MS = 60 * 1000L

class MainActivity : FragmentActivity() {
    private lateinit var app: AppState
    private var hiddenAt = 0L
    /** Vero finché non ci si fa riconoscere (blocco con impronta o volto). */
    private var guarded by mutableStateOf(false)
    private var asking = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = AppState(Storage(applicationContext), applicationContext)
        app.sync.schedule(0)
        guarded = needsGuard()
        DueAlerts.schedule(applicationContext)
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
            QuattrinoTheme(dark) {
                if (guarded) GuardScreen(app, ::unlockGuard) else App(app)
            }
        }
    }

    override fun onDestroy() {
        app.sync.close()
        app.scanner.close()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    // Se il blocco schermo è stato tolto dal telefono non si resta chiusi fuori.
    private fun needsGuard() = app.storage.prefs.getBoolean("biometric", false) && canGuard(this)

    private fun unlockGuard() {
        if (asking) return
        asking = true
        authenticate(this, app.t("bio.unlock"), onEnd = { asking = false }) { guarded = false }
    }

    /** La scorciatoia sull'icona apre subito un nuovo movimento. */
    private fun handle(intent: Intent?) {
        if (intent?.action == ACTION_NEW) app.newRequested = true
        if (intent?.action == ACTION_SPLIT) app.splitRequested = true
    }

    override fun onStart() {
        super.onStart()
        // Con il blocco attivo, dopo 5 minuti in secondo piano la chiave viene dimenticata.
        if (app.storage.lockEnabled && hiddenAt != 0L && SystemClock.elapsedRealtime() - hiddenAt >= AUTO_LOCK_MS) app.lock()
        else app.recurring()
        if (hiddenAt != 0L && SystemClock.elapsedRealtime() - hiddenAt >= GUARD_GRACE_MS && needsGuard()) guarded = true
        hiddenAt = 0L
        app.sync.schedule(0)
    }

    override fun onResume() {
        super.onResume()
        // Con il blocco attivo l'anteprima tra le app recenti resta vuota.
        if (android.os.Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!app.storage.prefs.getBoolean("biometric", false))
    }

    override fun onPause() {
        super.onPause()
        if (android.os.Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!app.storage.prefs.getBoolean("biometric", false))
    }

    override fun onStop() {
        super.onStop()
        // Ciò che è in attesa parte subito.
        if (app.sync.dirty) app.sync.schedule(0)
        hiddenAt = SystemClock.elapsedRealtime()
    }
}
