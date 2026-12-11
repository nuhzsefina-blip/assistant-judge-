package com.example.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object JudicialNotificationHelper {
    private const val CHANNEL_ID = "judicial_updates"
    private const val CHANNEL_NAME = "የዳኝነት ረዳት ማሳወቂያዎች"
    private const val CHANNEL_DESC = "የውሳኔ/ብይን ረቂቅ ዝግጅት እና የGoogle Drive ማመሳሰል ማሳወቂያዎች"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = CHANNEL_DESC
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun notifyJudgmentReady(context: Context, fileNumber: String, caseTypeLabel: String) {
        val title = "የ${caseTypeLabel} ረቂቅ ተዘጋጅቷል"
        val body = if (fileNumber.isNotBlank()) {
            "የመ/ቁ $fileNumber ጭብጥ እና ጥልቅ የሕግ ትንተና ዝግጁ ነው።"
        } else {
            "ጭብጥ እና ጥልቅ የሕግ ትንተና ረቂቅ ተጠናቋል።"
        }
        showNotification(context, id = 1001, title = title, body = body)
    }

    fun notifyDriveSyncComplete(context: Context, syncedCount: Int) {
        showNotification(
            context,
            id = 1002,
            title = "Google Drive ማመሳሰል ተጠናቋል",
            body = "$syncedCount የፍርድ ቤት መዝገቦች በGoogle Drive ላይ ተመሳስለዋል።"
        )
    }

    fun notifyPermissionEnabled(context: Context) {
        showNotification(
            context,
            id = 1003,
            title = "የኑህ ረዳት ዳኛና ወዳጅ",
            body = "ማሳወቂያዎች (Notifications) በተሳካ ሁኔታ ተከፍተዋል።"
        )
    }

    private fun showNotification(context: Context, id: Int, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        ensureChannel(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // Permission revoked concurrently by user
        }
    }
}
