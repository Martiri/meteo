package it.franco.meteo

import android.app.Application
import it.franco.meteo.worker.WeatherSyncWorker

class MeteoApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        WeatherSyncWorker.schedulePeriodic(this)
    }
}
