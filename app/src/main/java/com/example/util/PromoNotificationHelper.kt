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
    const val CHANNEL_ID = "huequitas_nearby_promo_push"
    const val LEGACY_CHANNEL_ID = "huequitas_combo_promos"
    const val UPDATE_CHANNEL_ID = "huequitas_app_updates"
    const val EXTRA_HUECA_ID = "extra_hueca_id"
    const val EXTRA_OPEN_PROMOS_TAB = "extra_open_promos_tab"
    private const val PREFS_NAME = "huequitas_promo_prefs"
    private const val KEY_NOTIFIED_SET = "notified_promo_keys"
    private const val KEY_ALERTS_ENABLED = "promo_alerts_enabled"
    private const val KEY_LAST_LAT = "last_known_lat"
    private const val KEY_LAST_LNG = "last_known_lng"
    private const val UPDATE_NOTIFICATION_ID = 9001

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val pushChannel = NotificationChannel(
                CHANNEL_ID,
                "Promociones Push Cercanas",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alertas push de promociones disponibles cerca de ti y sus códigos promocionales."
                enableVibration(true)
            }
            val legacyChannel = NotificationChannel(
                LEGACY_CHANNEL_ID,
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
            manager?.createNotificationChannel(pushChannel)
            manager?.createNotificationChannel(legacyChannel)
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

    fun saveLastKnownLocation(context: Context, latitude: Double, longitude: Double) {
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_LAT, latitude.toString())
            .putString(KEY_LAST_LNG, longitude.toString())
            .apply()
    }

    fun getLastKnownLocation(context: Context): GeoPoint? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lat = prefs.getString(KEY_LAST_LAT, null)?.toDoubleOrNull() ?: return null
        val lng = prefs.getString(KEY_LAST_LNG, null)?.toDoubleOrNull() ?: return null
        return GeoPoint(lat, lng)
    }

    fun clearSavedData(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
    }

    fun formatNearbyPromoMessage(item: HuecaWithDistance): String {
        val hueca = item.hueca
        val discountPrefix = if (hueca.promoDiscountPercent > 0L) {
            "-${hueca.promoDiscountPercent}% "
        } else {
            ""
        }
        val title = "$discountPrefix${hueca.promoTitle.ifBlank { "Combo con descuento" }}"
        val distanceInfo = "A ${GeoUtils.formatDistance(item.distanceKm)} (${hueca.neighborhood})"
        val code = hueca.cleanPromoCode
        return if (code != null) {
            "$title • Código: $code • $distanceInfo"
        } else {
            "$title • $distanceInfo"
        }
    }

    fun formatExternalPromoMessage(promo: DetectedPromo): String {
        val base = if (promo.body.isNotBlank()) {
            "${promo.title} — ${promo.body}"
        } else {
            promo.title
        }
        val code = promo.promoCode?.trim()?.takeIf { it.isNotEmpty() }
        return if (code != null) {
            "Código promo: $code • $base"
        } else {
            base
        }
    }

    fun notifyNearbyPromosIfNeeded(context: Context, nearbyPromos: List<HuecaWithDistance>) {
        if (nearbyPromos.isEmpty()) return
        if (!isAlertsEnabled(context) || !hasNotificationPermission(context)) return

        ensureChannel(context)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val alreadyNotified = prefs.getStringSet(KEY_NOTIFIED_SET, emptySet())?.toMutableSet() ?: mutableSetOf()
        val manager = NotificationManagerCompat.from(context)
        var changed = false

        nearbyPromos.take(4).forEach { item ->
            val hueca = item.hueca
            val promoCode = hueca.cleanPromoCode
            val signature = "${hueca.id}|${hueca.promoDiscountPercent}|${hueca.promoTitle}|${promoCode.orEmpty()}"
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

                val body = formatNearbyPromoMessage(item)
                val titleText = if (promoCode != null) {
                    "Promo cerca en ${hueca.name} • Código $promoCode"
                } else {
                    "Promo cerca en ${hueca.name}"
                }

                val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(titleText)
                    .setContentText(body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
                    .setAutoCancel(true)
                    .setContentIntent(pendingIntent)

                if (promoCode != null) {
                    builder.addAction(
                        android.R.drawable.ic_menu_share,
                        "Copiar código $promoCode",
                        buildCopyCodePendingIntent(context, hueca.id.hashCode() + 31, promoCode)
                    )
                }

                try {
                    manager.notify(hueca.id.hashCode(), builder.build())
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

        val promoCode = promo.promoCode?.trim()?.takeIf { it.isNotEmpty() }
        val bodyText = formatExternalPromoMessage(promo)
        val titleText = if (promoCode != null) {
            "${promo.discountBadge} en ${promo.sourceAppName} • Código: $promoCode"
        } else {
            "${promo.discountBadge} en ${promo.sourceAppName}"
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(titleText)
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (promoCode != null) {
            builder.addAction(
                android.R.drawable.ic_menu_share,
                "Copiar código $promoCode",
                buildCopyCodePendingIntent(context, promo.id.hashCode() + 31, promoCode)
            )
        }

        try {
            NotificationManagerCompat.from(context).notify(promo.id.hashCode(), builder.build())
        } catch (_: SecurityException) {
            // Permission revoked concurrently
        }
    }

    private fun buildCopyCodePendingIntent(
        context: Context,
        requestCode: Int,
        promoCode: String
    ): PendingIntent {
        val copyIntent = Intent(context, PromoCodeCopyReceiver::class.java).apply {
            action = PromoCodeCopyReceiver.ACTION_COPY_PROMO_CODE
            putExtra(PromoCodeCopyReceiver.EXTRA_PROMO_CODE, promoCode)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            copyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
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
