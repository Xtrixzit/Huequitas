package com.example.promo

import android.annotation.SuppressLint
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import com.example.data.HuequitasRepository
import com.example.ui.HuecaWithDistance
import com.example.util.GeoUtils
import com.example.util.NetworkMonitor
import com.example.util.PromoNotificationHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

@SuppressLint("SpecifyJobSchedulerIdRange")
class NearbyPromoSyncJobService : JobService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        val appContext = applicationContext
        if (!NetworkMonitor.isOnline(appContext) ||
            !PromoNotificationHelper.isAlertsEnabled(appContext) ||
            !PromoNotificationHelper.hasNotificationPermission(appContext)
        ) {
            return false
        }

        val currentUser = try {
            Firebase.auth.currentUser
        } catch (e: Exception) {
            Log.w(TAG, "FirebaseAuth unavailable in background promo check", e)
            null
        } ?: return false

        val origin = PromoNotificationHelper.getLastKnownLocation(appContext) ?: return false

        activeJob?.cancel()
        activeJob = serviceScope.launch {
            try {
                val repo = HuequitasRepository(appContext)
                val promoHuecas = repo.fetchActivePromoHuecasOnce().getOrElse { emptyList() }
                val nearby = promoHuecas
                    .filter { it.promoActive }
                    .map { hueca ->
                        val distanceKm = GeoUtils.haversineDistanceKm(
                            origin.latitude,
                            origin.longitude,
                            hueca.latitude,
                            hueca.longitude
                        )
                        HuecaWithDistance(
                            hueca = hueca,
                            distanceKm = distanceKm,
                            isFavorite = false
                        )
                    }
                    .filter { it.distanceKm <= NEARBY_RADIUS_KM }
                    .sortedBy { it.distanceKm }

                if (nearby.isNotEmpty() && Firebase.auth.currentUser?.uid == currentUser.uid) {
                    PromoNotificationHelper.notifyNearbyPromosIfNeeded(appContext, nearby)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Background promo sync failed", e)
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        activeJob?.cancel()
        return true
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "NearbyPromoSyncJob"
        const val JOB_ID = 4207
        private const val PERIODIC_INTERVAL_MS = 15L * 60L * 1000L
        private const val NEARBY_RADIUS_KM = 5.0

        fun schedulePeriodicSync(context: Context) {
            val appContext = context.applicationContext
            val scheduler = appContext.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
                ?: return
            val existing = scheduler.allPendingJobs.any { it.id == JOB_ID }
            if (existing) return

            val component = ComponentName(appContext, NearbyPromoSyncJobService::class.java)
            val jobInfo = JobInfo.Builder(JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(PERIODIC_INTERVAL_MS)
                .setPersisted(false)
                .build()
            try {
                scheduler.schedule(jobInfo)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to schedule nearby promo background sync", e)
            }
        }

        fun cancelSync(context: Context) {
            val scheduler = context.applicationContext
                .getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
                ?: return
            scheduler.cancel(JOB_ID)
        }
    }
}
