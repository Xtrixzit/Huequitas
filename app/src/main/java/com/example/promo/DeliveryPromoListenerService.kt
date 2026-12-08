package com.example.promo

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import com.example.util.NetworkMonitor
import com.example.util.PromoNotificationHelper
import java.util.UUID

class DeliveryPromoListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        if (!NetworkMonitor.isOnline(applicationContext)) return
        DetectedPromoStore.loadIfNeeded(applicationContext)
        // Scan active notifications already in the shade from delivery/store apps
        try {
            activeNotifications?.forEach { sbn -> processStatusBarNotification(sbn, notifyUser = false) }
        } catch (_: SecurityException) {
            // Listener permission revoked concurrently
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        processStatusBarNotification(sbn, notifyUser = true)
    }

    private fun processStatusBarNotification(sbn: StatusBarNotification, notifyUser: Boolean) {
        if (!NetworkMonitor.isOnline(applicationContext)) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return

        val appInfo = RecognizedPromoApps.resolveApp(pkg) ?: return
        val extras = sbn.notification?.extras ?: return

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
        val body = (bigText ?: text).orEmpty()

        if (!RecognizedPromoApps.isPromoNotification(title, body)) return

        val badge = RecognizedPromoApps.extractDiscountBadge(title, body)
        val promoCode = RecognizedPromoApps.extractPromoCode(title, body)
        val detectedPromo = DetectedPromo(
            id = "${pkg}_${sbn.postTime}_${UUID.randomUUID().toString().take(6)}",
            sourcePackage = pkg,
            sourceAppName = appInfo.displayName,
            category = appInfo.category,
            title = title.ifBlank { "Promoción de ${appInfo.displayName}" },
            body = body,
            discountBadge = badge,
            detectedAtMillis = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis(),
            promoCode = promoCode
        )

        DetectedPromoStore.addOrUpdate(applicationContext, detectedPromo)

        if (notifyUser) {
            PromoNotificationHelper.notifyDetectedExternalPromo(applicationContext, detectedPromo)
        }
    }

    companion object {
        fun isPermissionGranted(context: Context): Boolean {
            val enabledPackages = NotificationManagerCompat.getEnabledListenerPackages(context)
            return context.packageName in enabledPackages
        }

        fun ensureServiceBound(context: Context) {
            if (!isPermissionGranted(context)) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                try {
                    requestRebind(ComponentName(context, DeliveryPromoListenerService::class.java))
                } catch (_: Exception) {
                    // System will bind automatically if needed
                }
            }
        }

        fun openNotificationListenerSettings(context: Context) {
            val component = ComponentName(context, DeliveryPromoListenerService::class.java)
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(
                    ":settings:fragment_args_key",
                    component.flattenToString()
                )
            }
            try {
                context.startActivity(intent)
            } catch (_: Exception) {
                val fallback = Intent(Settings.ACTION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
            }
        }
    }
}
