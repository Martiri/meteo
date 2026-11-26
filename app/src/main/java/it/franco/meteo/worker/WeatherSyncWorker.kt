package it.franco.meteo.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import it.franco.meteo.R
import it.franco.meteo.data.local.SettingsDataStore
import it.franco.meteo.domain.WeatherRepository
import it.franco.meteo.widget.MeteoGlanceWidget
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class WeatherSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repo = WeatherRepository(applicationContext)
        val settingsStore = SettingsDataStore(applicationContext)
        val settings = settingsStore.settingsFlow.first()

        val location = repo.ensureDefaultLocation()
        val bundle = repo.getWeather(location, forceRefresh = true).getOrNull()
            ?: return Result.retry()

        runCatching { MeteoGlanceWidget().updateAll(applicationContext) }

        if (!hasNotificationPermission()) return Result.success()
        ensureChannels()

        if (settings.notifyAlerts && bundle.alerts.isNotEmpty()) {
            val notifiedIds = settingsStore.getNotifiedAlertIds()
            val newAlerts = bundle.alerts.filter { it.id !in notifiedIds }
            if (newAlerts.isNotEmpty()) {
                val top = newAlerts.first()
                postNotification(
                    channelId = CHANNEL_ALERTS,
                    notificationId = top.id.hashCode(),
                    title = "Allerta Meteo · ${location.name}",
                    body = top.title
                )
                settingsStore.addNotifiedAlertIds(newAlerts.map { it.id }.toSet())
            }
        }

        if (settings.notifyRain) {
            val nowMs = System.currentTimeMillis()
            val lastNotifMs = settingsStore.getLastRainNotificationMs()
            val cooldownMs = 4 * 60 * 60 * 1000L
            if (nowMs - lastNotifMs > cooldownMs) {
                val imminent = bundle.hourly.take(2).firstOrNull {
                    it.precipitationProbability >= settings.rainThresholdPercent
                }
                if (imminent != null) {
                    postNotification(
                        channelId = CHANNEL_RAIN,
                        notificationId = 2001,
                        title = "Pioggia in arrivo · ${location.name}",
                        body = "Probabilità ${imminent.precipitationProbability}% nelle prossime 2 ore."
                    )
                    settingsStore.setLastRainNotificationMs(nowMs)
                }
            }
        }

        return Result.success()
    }

    private fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun ensureChannels() {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val alertsChannel = NotificationChannel(
            CHANNEL_ALERTS,
            "Allerte Meteo Ufficiali",
            NotificationManager.IMPORTANCE_HIGH
        )
        val rainChannel = NotificationChannel(
            CHANNEL_RAIN,
            "Avvisi Pioggia Imminente",
            NotificationManager.IMPORTANCE_DEFAULT
        )
        manager.createNotificationChannel(alertsChannel)
        manager.createNotificationChannel(rainChannel)
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun postNotification(channelId: String, notificationId: Int, title: String, body: String) {
        val notif = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(notificationId, notif)
    }

    companion object {
        private const val WORK_NAME = "meteo_periodic_sync"
        private const val CHANNEL_ALERTS = "alerts_channel"
        private const val CHANNEL_RAIN = "rain_channel"

        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<WeatherSyncWorker>(1, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
