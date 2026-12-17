package com.brand.screenrec.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.brand.screenrec.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationChannelManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun createNotificationChannels() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val recordingChannel = NotificationChannel(
            CHANNEL_RECORDING,
            context.getString(R.string.channel_recording_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.channel_recording_desc)
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
        }

        val alertsChannel = NotificationChannel(
            CHANNEL_ALERTS,
            context.getString(R.string.channel_alerts_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.channel_alerts_desc)
        }

        val exportChannel = NotificationChannel(
            CHANNEL_EXPORT,
            context.getString(R.string.channel_export_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.channel_export_desc)
            setShowBadge(false)
        }

        manager.createNotificationChannels(
            listOf(recordingChannel, alertsChannel, exportChannel)
        )
    }

    companion object {
        const val CHANNEL_RECORDING = "captura_recording"
        const val CHANNEL_ALERTS = "captura_alerts"
        const val CHANNEL_EXPORT = "captura_export"
    }
}
