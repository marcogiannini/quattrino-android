package com.marcosbox.quattrino.sync

import android.accounts.Account
import android.accounts.AccountManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import java.util.concurrent.TimeUnit

/** Permesso limitato alla cartella nascosta dell'app: gli altri file di Drive non si vedono. */
object GoogleDrive {
    /** La finestra di Android per scegliere con quale account Google sincronizzare. */
    fun chooseAccount(): Intent = AccountManager.newChooseAccountIntent(null, null, arrayOf("com.google"), null, null, null, null)

    fun chosenAccount(data: Intent?): String = data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME).orEmpty()

    private fun request(account: String) = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope("https://www.googleapis.com/auth/drive.appdata")))
        .setAccount(Account(account, "com.google")).build()

    class Access(val token: String?, val consent: PendingIntent?)

    /** Da chiamare fuori dal thread principale. Senza consenso restituisce la finestra da mostrare. */
    fun authorize(context: Context, account: String): Access {
        if (account.isEmpty()) throw SyncError("auth", "Scegli di nuovo l’account Google.")
        val result = try {
            Tasks.await(Identity.getAuthorizationClient(context).authorize(request(account)), 30, TimeUnit.SECONDS)
        } catch (e: Exception) {
            throw SyncError("auth", (e.cause ?: e).message ?: "Google")
        }
        return if (result.hasResolution()) Access(null, result.pendingIntent) else Access(result.accessToken, null)
    }

    fun token(context: Context, account: String): String = authorize(context, account).token ?: throw SyncError("auth", "Serve di nuovo il consenso di Google.")

    /** Null se il consenso è riuscito, altrimenti il codice di Google da mostrare con l'errore. */
    fun consentError(context: Context, resultCode: Int, data: Intent?): String? = try {
        val token = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data).accessToken
        if (token != null) null else "NO_TOKEN/$resultCode"
    } catch (e: ApiException) {
        "${e.statusCode} ${CommonStatusCodes.getStatusCodeString(e.statusCode)}/$resultCode"
    } catch (e: Exception) {
        "${e.javaClass.simpleName}/$resultCode"
    }
}
