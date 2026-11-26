package it.franco.meteo

import android.app.Application
import it.franco.meteo.worker.WeatherSyncWorker
import org.maplibre.android.MapLibre

class MeteoApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        MapLibre.getInstance(this)
        WeatherSyncWorker.schedulePeriodic(this)
    }
}
