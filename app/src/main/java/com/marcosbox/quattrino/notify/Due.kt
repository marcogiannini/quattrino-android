package com.marcosbox.quattrino.notify

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.marcosbox.quattrino.MainActivity
import com.marcosbox.quattrino.R
import com.marcosbox.quattrino.data.Book
import com.marcosbox.quattrino.data.Storage
import com.marcosbox.quattrino.data.dueDays
import com.marcosbox.quattrino.data.dueSoon
import com.marcosbox.quattrino.data.formatCents
import com.marcosbox.quattrino.ui.TEXTS
import com.marcosbox.quattrino.ui.langOf
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

private const val ACTION_CHECK = "com.marcosbox.quattrino.DUE"
private const val CHANNEL = "due"
private const val HOUR = 9

/** Avvisi delle scadenze: una sveglia al giorno, senza servizi in esecuzione. */
object DueAlerts {
    fun enabled(context: Context) = context.getSharedPreferences("app", Context.MODE_PRIVATE).getBoolean("notify", false)

    fun allowed(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    /** Ricorda i giorni delle scadenze e la lingua: servono quando i dati sono cifrati. */
    fun remember(context: Context, book: Book) {
        context.getSharedPreferences("app", Context.MODE_PRIVATE).edit()
            .putStringSet("dueDays", if (enabled(context)) dueDays(book.rules(), LocalDate.now()) else emptySet())
            .putString("lang", langOf(book.locale))
            .apply()
    }

    /** Programma il prossimo controllo, o lo annulla se gli avvisi sono spenti. */
    fun schedule(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val pending = PendingIntent.getBroadcast(
            context, 0, Intent(context, DueReceiver::class.java).setAction(ACTION_CHECK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (!enabled(context)) {
            alarms.cancel(pending)
            return
        }
        var day = LocalDate.now()
        if (LocalTime.now().hour >= HOUR) day = day.plusDays(1)
        val at = day.atTime(HOUR, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
    }

    fun check(context: Context) {
        if (!enabled(context) || !allowed(context)) return
        val prefs = context.getSharedPreferences("app", Context.MODE_PRIVATE)
        val today = LocalDate.now()
        if (prefs.getString("notifiedOn", null) == today.toString()) return
        val storage = Storage(context)
        var lang = prefs.getString("lang", null) ?: "it"
        val lines = mutableListOf<String>()
        if (storage.isLocked()) {
            val days = prefs.getStringSet("dueDays", emptySet()).orEmpty()
            if (today.toString() in days || today.plusDays(1).toString() in days) lines += TEXTS.getValue(lang).getValue("ntf.generic")
        } else {
            val book = storage.load()
            lang = langOf(book.locale)
            val texts = TEXTS.getValue(lang)
            val categories = book.categories().associateBy { it.id }
            dueSoon(book.rules().filter { it.categoryId in categories }, today).groupBy { it.date }.forEach { (date, list) ->
                val items = list.joinToString(", ") {
                    (it.rule.note.ifEmpty { categories.getValue(it.rule.categoryId).name }) + " " + formatCents(it.rule.cents, book.currency, book.locale)
                }
                lines += texts.getValue(if (date == today) "ntf.today" else "ntf.tomorrow").replace("{items}", items)
            }
        }
        if (lines.isEmpty()) return
        val texts = TEXTS.getValue(lang)
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, texts.getValue("ntf.channel"), NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        fun builder(text: String) = Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notify)
            .setContentTitle("Quattrino").setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(open).setAutoCancel(true)
        manager.notify(
            1,
            // Sulla schermata di blocco niente nomi né importi.
            builder(lines.joinToString("\n")).setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(builder(texts.getValue("ntf.generic")).build()).build(),
        )
        prefs.edit().putString("notifiedOn", today.toString()).apply()
    }
}

/** La sveglia del mattino, e la riprogrammazione dopo riavvio, aggiornamento o cambio d'ora. */
class DueReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_CHECK) runCatching { DueAlerts.check(context) }
        DueAlerts.schedule(context)
    }
}
