package com.streamplus.tv.alerts

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.streamplus.tv.MainActivity
import com.streamplus.tv.R

private const val CHANNEL = "kickoff"
private const val PREFS = "kickoff_alerts"
private const val KEY_IDS = "ids"

/** Sets and clears the phone-style reminders for followed teams' games. */
class AlertScheduler(private val context: Context) {
    private val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun intentFor(id: Int, alert: Alert? = null, flags: Int): PendingIntent? {
        val intent = Intent(context, AlertReceiver::class.java).putExtra("id", id)
        if (alert != null) intent.putExtra("title", alert.title).putExtra("text", alert.text)
        return PendingIntent.getBroadcast(context, id, intent, flags or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Makes the set reminders match [plan]: new ones are set, ones no longer wanted are cancelled. */
    fun sync(plan: List<Alert>) {
        val old = prefs.getStringSet(KEY_IDS, emptySet()).orEmpty().mapNotNull { it.toIntOrNull() }
        val wanted = plan.map { it.id }.toSet()
        old.filter { it !in wanted }.forEach { id ->
            intentFor(id, flags = PendingIntent.FLAG_NO_CREATE)?.let {
                alarms.cancel(it)
                it.cancel()
            }
        }
        plan.forEach { alert ->
            val pending = intentFor(alert.id, alert, PendingIntent.FLAG_UPDATE_CURRENT) ?: return@forEach
            runCatching { alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alert.atMillis, pending) }
        }
        prefs.edit().putStringSet(KEY_IDS, wanted.map { it.toString() }.toSet()).apply()
    }

    companion object {
        fun canNotify(context: Context): Boolean =
            Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
}

/** Shows the reminder when its alarm fires, even if the app isn't running. */
class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra("title") ?: return
        val text = intent.getStringExtra("text").orEmpty()
        val id = intent.getIntExtra("id", 0)
        if (!AlertScheduler.canNotify(context)) return
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Kickoff reminders", NotificationManager.IMPORTANCE_HIGH))
        }
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
    }
}
