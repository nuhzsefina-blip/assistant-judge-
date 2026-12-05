package com.example.util

import android.Manifest
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R

object DeviceIntegrationHelper {

    private const val NOTIFICATION_CHANNEL_ID = "harari_court_decisions_channel"

    /**
     * Creates system notification channel for background decision processing & Drive sync notifications.
     */
    fun setupNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notification_channel_desc)
                enableVibration(true)
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.createNotificationChannel(channel)
        }
    }

    /**
     * Shows a system notification when a legal draft decision completes or sync finishes.
     */
    @SuppressLint("MissingPermission", "NotificationPermission")
    fun showLegalNotification(context: Context, title: String, message: String, notificationId: Int = 101) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()

            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS runtime permission not yet granted by user; fail gracefully
        }
    }

    /**
     * Tactile haptic feedback for button taps, start/stop recording, and grading.
     */
    fun performHapticClick(context: Context) {
        try {
            val vibrator = getVibrator(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(35)
            }
        } catch (_: Exception) {
            // Ignore if vibration unavailable
        }
    }

    /**
     * Double-pulse tactile haptic feedback for successful PDF export or archiving.
     */
    fun performHapticSuccess(context: Context) {
        try {
            val vibrator = getVibrator(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val timings = longArrayOf(0, 40, 60, 50)
                val amplitudes = intArrayOf(0, 180, 0, 220)
                vibrator?.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(longArrayOf(0, 40, 60, 50), -1)
            }
        } catch (_: Exception) {
            // Ignore if vibration unavailable
        }
    }

    private fun getVibrator(context: Context): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vibratorManager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    /**
     * Configures Android App Launcher Shortcuts (long-press on app icon).
     */
    fun setupDynamicShortcuts(context: Context) {
        try {
            if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return

            val shortcutNewDraft = ShortcutInfoCompat.Builder(context, "shortcut_new_draft")
                .setShortLabel(context.getString(R.string.shortcut_new_draft))
                .setLongLabel("አዲስ የውሳኔ ረቂቅ ማዘጋጃ")
                .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
                .setIntent(Intent(context, MainActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    putExtra("target_tab", 0)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                })
                .build()

            val shortcutSearch = ShortcutInfoCompat.Builder(context, "shortcut_search")
                .setShortLabel(context.getString(R.string.shortcut_search))
                .setLongLabel("የሰበር ችሎት ውሳኔዎችና ሕጎች ፍለጋ")
                .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
                .setIntent(Intent(context, MainActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    putExtra("target_tab", 1)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                })
                .build()

            val shortcutArchives = ShortcutInfoCompat.Builder(context, "shortcut_archives")
                .setShortLabel(context.getString(R.string.shortcut_archives))
                .setLongLabel("የተጠናቀቁ የፍርድ ቤት መዝገቦች")
                .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
                .setIntent(Intent(context, MainActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    putExtra("target_tab", 2)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                })
                .build()

            ShortcutManagerCompat.setDynamicShortcuts(
                context,
                listOf(shortcutNewDraft, shortcutSearch, shortcutArchives)
            )
        } catch (_: Exception) {
            // Gracefully ignore if shortcuts not supported on this launcher
        }
    }

    /**
     * Reports dynamic shortcut usage for OS ranking.
     */
    fun reportShortcutUsed(context: Context, shortcutId: String) {
        try {
            ShortcutManagerCompat.reportShortcutUsed(context, shortcutId)
        } catch (_: Exception) {
            // Ignore if reporting not supported
        }
    }

    /**
     * Extracts incoming shared URIs from external apps (Telegram, WhatsApp, Gmail, File Manager).
     */
    fun extractUrisFromIntent(intent: Intent): List<Uri> {
        val result = mutableListOf<Uri>()
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
                }
                streamUri?.let { result.add(it) }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val streamUris = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                }
                streamUris?.let { result.addAll(it) }
            }
        }
        return result
    }

    /**
     * Checks if the user's phone has device security (PIN, Pattern, Password, Fingerprint/Face).
     */
    fun isDeviceSecured(context: Context): Boolean {
        val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return keyguardManager?.isDeviceSecure == true
    }

    /**
     * Creates standard native Android intent to authenticate user using Fingerprint, Face or PIN.
     */
    @Suppress("DEPRECATION")
    fun createLockIntent(context: Context): Intent? {
        val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return keyguardManager?.createConfirmDeviceCredentialIntent(
            "የፍርድ ቤት መዝገቦች ደህንነት",
            "ወደ Archives ለመግባት እባክዎ የጣት አሻራዎን ወይም የስልክዎን ፒን ያስገቡ"
        )
    }
}
