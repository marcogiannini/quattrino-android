package com.marcosbox.quattrino.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.marcosbox.quattrino.notify.DueAlerts

private const val AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

/** Vero se il telefono ha un'impronta, un volto o un blocco schermo da usare. */
fun canGuard(activity: FragmentActivity): Boolean =
    BiometricManager.from(activity).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS

fun authenticate(activity: FragmentActivity, title: String, onEnd: () -> Unit = {}, onSuccess: () -> Unit) {
    val callback = object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            onEnd()
            onSuccess()
        }

        override fun onAuthenticationError(code: Int, text: CharSequence) = onEnd()
    }
    val info = BiometricPrompt.PromptInfo.Builder().setTitle(title).setAllowedAuthenticators(AUTHENTICATORS).build()
    BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(info)
}

/** Ciò che si vede finché non ci si è fatti riconoscere. */
@Composable
fun GuardScreen(app: AppState, onUnlock: () -> Unit) {
    LaunchedEffect(Unit) { onUnlock() }
    Column(
        Modifier.fillMaxSize().background(C.bg).safeDrawingPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        H1("Quattrino")
        Btn(app.t("bio.unlock"), primary = true) { onUnlock() }
    }
}

@Composable
fun GuardPanel(app: AppState) {
    val activity = LocalContext.current as FragmentActivity
    var on by remember { mutableStateOf(app.storage.prefs.getBoolean("biometric", false)) }
    var message by remember { mutableStateOf("") }
    fun set(value: Boolean) {
        app.storage.prefs.edit().putBoolean("biometric", value).apply()
        on = value
    }
    Card {
        H2(app.t("bio.title"))
        Muted(app.t("bio.help"))
        Segmented(listOf(false to app.t("toggle.off"), true to app.t("toggle.on")), on) { wanted ->
            if (wanted == on) return@Segmented
            message = ""
            if (!canGuard(activity)) {
                if (wanted) message = app.t("bio.unavailable") else set(false)
            } else {
                // Si conferma la propria identità sia per attivarlo sia per toglierlo.
                authenticate(activity, app.t("bio.unlock")) { set(wanted) }
            }
        }
        if (message.isNotEmpty()) Small(message, C.accentInk)
    }
}

@Composable
fun AlertsPanel(app: AppState) {
    val context = LocalContext.current
    var on by remember { mutableStateOf(DueAlerts.enabled(context)) }
    var message by remember { mutableStateOf("") }
    fun set(value: Boolean) {
        app.storage.prefs.edit().putBoolean("notify", value).remove("notifiedOn").apply()
        on = value
        app.book?.let { DueAlerts.remember(context, it) }
        DueAlerts.schedule(context)
        if (value) DueAlerts.check(context)
        message = if (value && !DueAlerts.allowed(context)) app.t("ntf.denied") else ""
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { set(true) }
    Card {
        H2(app.t("ntf.title"))
        Muted(app.t("ntf.help"))
        Segmented(listOf(false to app.t("toggle.off"), true to app.t("toggle.on")), on) { wanted ->
            if (wanted && android.os.Build.VERSION.SDK_INT >= 33 && !DueAlerts.allowed(context)) {
                permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            } else set(wanted)
        }
        if (message.isNotEmpty()) Small(message, C.accentInk)
    }
}
