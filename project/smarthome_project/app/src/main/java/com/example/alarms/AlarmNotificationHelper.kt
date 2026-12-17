package com.example.alarms

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.domain.model.AlarmEvent
import com.example.domain.model.AlarmType

class AlarmNotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_ID_SAFETY_ALARMS = "smarthome_safety_alarms_v1"
    }

    init {
        ensureNotificationChannel()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID_SAFETY_ALARMS,
                context.getString(R.string.notification_channel_alarms_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notification_channel_alarms_desc)
                enableVibration(true)
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showAlarmNotification(alarm: AlarmEvent, enabled: Boolean) {
        if (!enabled || !hasNotificationPermission()) return
        val simPrefix = if (alarm.isSimulated) "[شبیه‌سازی] " else ""
        val title = "$simPrefix${alarm.type.persianTitle}"
        val body = when (alarm.type) {
            AlarmType.GAS_DANGER -> "سنسور ${alarm.sensorNameFa} وضعیت خطر نشت گاز (خروجی دیجیتال 0) را گزارش کرد."
            AlarmType.FLAME_DETECTED -> "سنسور ${alarm.sensorNameFa} وجود شعله (خروجی دیجیتال 0) را شناسایی کرد."
            AlarmType.THERMOSTAT_HIGH_TEMP -> "ترموستات W1209 هشدار دمای بالا صادر کرد."
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID_SAFETY_ALARMS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(alarm.id.hashCode(), notification)
        }
    }
}
