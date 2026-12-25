package com.example.iptvplayer

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val title = intent.getStringExtra("title") ?: AppLocalization.text(context, "Rappel programme")
        val time = intent.getStringExtra("time") ?: ""
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(
                    "rappels",
                    AppLocalization.text(context, "Rappels programmes"),
                    NotificationManager.IMPORTANCE_HIGH
                )
            )
        }
        val notif = NotificationCompat.Builder(context, "rappels")
            .setSmallIcon(R.drawable.nuvex_icon)
            .setContentTitle(AppLocalization.text(context, "Rappel : $title"))
            .setContentText(
                if (time.isEmpty()) {
                    AppLocalization.text(context, "L'émission commence bientôt")
                } else {
                    AppLocalization.text(context, "Commence à $time")
                }
            )
            .setAutoCancel(true)
            .build()
        nm.notify(title.hashCode(), notif)
    }
}
