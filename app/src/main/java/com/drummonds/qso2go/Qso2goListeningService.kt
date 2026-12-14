// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/** Keeps an already user-started receive session eligible to run off-screen. */
class Qso2goListeningService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val source = intent?.getStringExtra(EXTRA_SOURCE) ?: "receiver"
        val dial = intent?.getStringExtra(EXTRA_DIAL) ?: ""
        startForeground(NOTIFICATION_ID, notification(source, dial), foregroundType(source))
        return START_NOT_STICKY
    }

    private fun foregroundType(source: String): Int = when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> 0
        source == "Mic" -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        else -> ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
    }

    private fun notification(source: String, dial: String): Notification {
        createChannel()
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val detail = listOf(source, dial).filter { it.isNotBlank() }.joinToString(" · ")
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("QSO2Go listening")
            .setContentText(detail)
            .setContentIntent(open)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "QSO2Go listening",
                NotificationManager.IMPORTANCE_LOW,
            ).apply { description = "Keeps an active QSO2Go receive session running off-screen." }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    companion object {
        private const val CHANNEL_ID = "qso2go_listening"
        private const val NOTIFICATION_ID = 74
        const val EXTRA_SOURCE = "source"
        const val EXTRA_DIAL = "dial"

        fun start(context: Context, source: String, dial: String) {
            val intent = Intent(context, Qso2goListeningService::class.java)
                .putExtra(EXTRA_SOURCE, source)
                .putExtra(EXTRA_DIAL, dial)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, Qso2goListeningService::class.java))
        }
    }
}
