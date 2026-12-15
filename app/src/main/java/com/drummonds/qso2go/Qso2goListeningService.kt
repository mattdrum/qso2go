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
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Keeps an already user-started receive session eligible to run off-screen. */
class Qso2goListeningService : Service() {
    private val wakeLock by lazy {
        getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "QSO2Go:receive")
            .apply { setReferenceCounted(false) }
    }
    private var wifiLock: WifiManager.WifiLock? = null

    @Suppress("DEPRECATION")
    private fun updateLocks(source: String, receiving: Boolean) {
        if (receiving && !wakeLock.isHeld) wakeLock.acquire()
        if (!receiving && wakeLock.isHeld) wakeLock.release()

        if (needsWifiLock(source, receiving)) {
            if (wifiLock == null) {
                wifiLock = applicationContext.getSystemService(WifiManager::class.java)
                    ?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "QSO2Go:onlineSdr")
                    ?.apply {
                        setReferenceCounted(false)
                        acquire()
                    }
            }
        } else {
            wifiLock?.release()
            wifiLock = null
        }
    }

    override fun onDestroy() {
        updateLocks("", receiving = false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            updateLocks("", receiving = false)
            ReceiveSession.stop()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val source = intent?.getStringExtra(EXTRA_SOURCE) ?: getString(R.string.listening_receiver)
        val dial = intent?.getStringExtra(EXTRA_DIAL) ?: ""
        val notification = notification(this, source, dial)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val type = if (source == SourcePolicy.MIC) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            else ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            startForeground(NOTIFICATION_ID, notification, type)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        updateLocks(source, receiving = true)
        return START_NOT_STICKY
    }

    companion object {
        private const val CHANNEL_ID = "qso2go_listening"
        private const val ALERT_CHANNEL_ID = "qso2go_alerts"
        private const val SILENT_ALERT_CHANNEL_ID = "qso2go_alerts_silent"
        private const val NOTIFICATION_ID = 74
        private const val DROP_NOTIFICATION_ID = 75
        private const val ACTION_STOP = "com.drummonds.qso2go.action.STOP_LISTENING"
        const val EXTRA_SOURCE = "source"
        const val EXTRA_DIAL = "dial"

        private fun openActivity(context: Context): PendingIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        private fun notification(context: Context, source: String, dial: String, text: String? = null): Notification {
            val title = context.getString(R.string.listening_title)
            val channel = NotificationChannel(CHANNEL_ID, title, NotificationManager.IMPORTANCE_LOW).apply {
                description = context.getString(R.string.listening_channel_description)
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
            val stop = PendingIntent.getService(
                context,
                0,
                Intent(context, Qso2goListeningService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE,
            )
            val sourceLabel = when (source) {
                SourcePolicy.MIC -> context.getString(R.string.settings_input_mic)
                SourcePolicy.ONLINE_SDR, SourcePolicy.USB_SDR -> context.getString(R.string.source_sdr)
                else -> source
            }
            val detail = listOf(sourceLabel, dial).filter { it.isNotBlank() }.joinToString(context.getString(R.string.log_separator))
            return Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_listening)
                .setContentTitle(title)
                .setContentText(text?.takeIf { it.isNotBlank() } ?: detail)
                .setContentIntent(openActivity(context))
                .setOngoing(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .addAction(Notification.Action.Builder(null, context.getString(R.string.listening_stop), stop).build())
                .build()
        }

        fun update(context: Context, source: String, dial: String, text: String) {
            try {
                context.getSystemService(NotificationManager::class.java)
                    .notify(NOTIFICATION_ID, notification(context, source, dial, text))
            } catch (_: SecurityException) {
                // Notification permission can be revoked during a session.
            }
        }

        fun alertDrop(context: Context, reason: String, sound: Boolean, vibrate: Boolean) {
            val manager = context.getSystemService(NotificationManager::class.java)
            val channelId = if (sound) ALERT_CHANNEL_ID else SILENT_ALERT_CHANNEL_ID
            val channelName = if (sound) R.string.receiver_alert_channel else R.string.receiver_silent_alert_channel
            val channel = NotificationChannel(channelId, context.getString(channelName), NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(false)
                if (sound) {
                    val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build()
                    setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), attributes)
                } else {
                    setSound(null, null)
                }
            }
            try {
                manager.createNotificationChannel(channel)
                manager.notify(
                    DROP_NOTIFICATION_ID,
                    Notification.Builder(context, channelId)
                        .setSmallIcon(R.drawable.ic_stat_listening)
                        .setContentTitle(context.getString(R.string.receiver_dropped))
                        .setContentText(reason)
                        .setContentIntent(openActivity(context))
                        .setAutoCancel(true)
                        .setOnlyAlertOnce(false)
                        .build(),
                )
            } catch (_: SecurityException) {
                // The app may still vibrate if notification permission was denied.
            }
            if (vibrate) {
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.getSystemService(VibratorManager::class.java).defaultVibrator
                } else {
                    context.getSystemService(Vibrator::class.java)
                }
                vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 120, 80, 120), -1))
            }
        }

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
