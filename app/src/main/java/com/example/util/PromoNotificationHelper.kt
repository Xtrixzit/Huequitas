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
import com.example.promo.DetectedPromo
import com.example.ui.HuecaWithDistance
import com.example.update.AppUpdateInfo

object PromoNotificationHelper {
    const val CHANNEL_ID = "huequitas_combo_promos"
    const val UPDATE_CHANNEL_ID = "huequitas_app_updates"
    const val EXTRA_HUECA_ID = "extra_hueca_id"
    const val EXTRA_OPEN_PROMOS_TAB = "extra_open_promos_tab"
    private const val PREFS_NAME = "huequitas_promo_prefs"
    private const val KEY_NOTIFIED_SET = "notified_promo_keys"
    private const val KEY_ALERTS_ENABLED = "promo_alerts_enabled"
    private const val UPDATE_NOTIFICATION_ID = 9001

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Promociones y Combos Cercanos",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Te avisa cuando una huequita cercana tiene descuentos o combos activos."
            }
            val updateChannel = NotificationChannel(
                UPDATE_CHANNEL_ID,
                "Actualizaciones Obligatorias",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifica cuando hay una nueva versión publicada en GitHub."
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.createNotificationChannel(channel)
            manager?.createNotificationChannel(updateChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isAlertsEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_ALERTS_ENABLED, true)
    }

    fun setAlertsEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ALERTS_ENABLED, enabled)
            .apply()
    }

    fun notifyNearbyPromosIfNeeded(context: Context, nearbyPromos: List<HuecaWithDistance>) {
        if (nearbyPromos.isEmpty()) return
        if (!isAlertsEnabled(context) || !hasNotificationPermission(context)) return

        ensureChannel(context)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val alreadyNotified = prefs.getStringSet(KEY_NOTIFIED_SET, emptySet())?.toMutableSet() ?: mutableSetOf()
        val manager = NotificationManagerCompat.from(context)
        var changed = false

        nearbyPromos.take(3).forEach { item ->
            val hueca = item.hueca
            val signature = "${hueca.id}|${hueca.promoDiscountPercent}|${hueca.promoTitle}"
            if (signature !in alreadyNotified) {
                val intent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_HUECA_ID, hueca.id)
                }
                val pendingIntent = PendingIntent.getActivity(
                    context,
                    hueca.id.hashCode(),
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val discountPrefix = if (hueca.promoDiscountPercent > 0L) {
                    "-${hueca.promoDiscountPercent}% "
                } else {
                    ""
                }
                val body = "$discountPrefix${hueca.promoTitle.ifBlank { "Combo con descuento" }} • A ${GeoUtils.formatDistance(item.distanceKm)} (${hueca.neighborhood})"

                val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle("Combo cerca en ${hueca.name}")
                    .setContentText(body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setAutoCancel(true)
                    .setContentIntent(pendingIntent)
                    .build()

                try {
                    manager.notify(hueca.id.hashCode(), notification)
                    alreadyNotified.add(signature)
                    changed = true
                } catch (_: SecurityException) {
                    // Permission revoked concurrently
                }
            }
        }

        if (changed) {
            prefs.edit().putStringSet(KEY_NOTIFIED_SET, alreadyNotified).apply()
        }
    }

    fun notifyDetectedExternalPromo(context: Context, promo: DetectedPromo) {
        if (!isAlertsEnabled(context) || !hasNotificationPermission(context)) return

        ensureChannel(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_PROMOS_TAB, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            promo.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val bodyText = if (promo.body.isNotBlank()) {
            "${promo.title} — ${promo.body}"
        } else {
            promo.title
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("${promo.discountBadge} en ${promo.sourceAppName}")
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(promo.id.hashCode(), notification)
        } catch (_: SecurityException) {
            // Permission revoked concurrently
        }
    }

    fun notifyAppUpdateRequired(context: Context, update: AppUpdateInfo) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            UPDATE_NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val bodyText = "Versión ${update.versionName} disponible en ${update.sourceLabel}. Toca para actualizar ahora."
        val notification = NotificationCompat.Builder(context, UPDATE_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Actualización obligatoria de Huequitas")
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$bodyText\n${update.releaseNotes}"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(false)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(UPDATE_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked concurrently
        }
    }
}
