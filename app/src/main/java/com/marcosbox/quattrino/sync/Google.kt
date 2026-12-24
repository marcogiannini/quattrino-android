package com.marcosbox.quattrino.sync

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import java.util.concurrent.TimeUnit

/** Permesso limitato alla cartella nascosta dell'app: gli altri file di Drive non si vedono. */
object GoogleDrive {
    private val request = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope("https://www.googleapis.com/auth/drive.appdata"))).build()

    class Access(val token: String?, val consent: PendingIntent?)

    /** Da chiamare fuori dal thread principale. Senza consenso restituisce la finestra da mostrare. */
    fun authorize(context: Context): Access {
        val result = try {
            Tasks.await(Identity.getAuthorizationClient(context).authorize(request), 30, TimeUnit.SECONDS)
        } catch (e: Exception) {
            throw SyncError("auth", (e.cause ?: e).message ?: "Google")
        }
        return if (result.hasResolution()) Access(null, result.pendingIntent) else Access(result.accessToken, null)
    }

    fun token(context: Context): String = authorize(context).token ?: throw SyncError("auth", "Serve di nuovo il consenso di Google.")

    fun tokenFromConsent(context: Context, data: Intent?): String? =
        runCatching { Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data).accessToken }.getOrNull()
}
