package it.franco.meteo.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class SavedLocation(
    val id: Long = 0L,
    val name: String,
    val region: String = "",
    val country: String = "Italia",
    val latitude: Double,
    val longitude: Double,
    val elevationM: Int? = null,
    val isCurrentGps: Boolean = false,
    val isDefault: Boolean = false,
    val sortOrder: Int = 0
)

@Immutable
data class CurrentWeather(
    val temperatureC: Double,
    val apparentTemperatureC: Double,
    val weatherCode: Int,
    val isDay: Boolean,
    val precipitationProbability: Int,
    val precipitationMm: Double,
    val snowfallCm: Double = 0.0,
    val windSpeedKmh: Double,
    val windGustsKmh: Double,
    val windDirectionDeg: Int,
    val windSpeed80mKmh: Double? = null,
    val windDirection80mDeg: Int? = null,
    val humidityPercent: Int,
    val dewPointC: Double,
    val pressureHpa: Double,
    val pressureTrend: PressureTrend = PressureTrend.STEADY,
    val uvIndex: Double,
    val cloudCoverPercent: Int,
    val updatedAtEpochMs: Long,
    val activeModelCount: Int = 0,
    val tempSpreadC: Double? = null
)

enum class PressureTrend {
    RISING,
    STEADY,
    FALLING
}

@Immutable
data class HourlyForecast(
    val timeIso: String,
    val epochMs: Long,
    val temperatureC: Double,
    val apparentTemperatureC: Double,
    val weatherCode: Int,
    val isDay: Boolean,
    val precipitationProbability: Int,
    val precipitationMm: Double,
    val snowfallCm: Double = 0.0,
    val windSpeedKmh: Double,
    val windGustsKmh: Double,
    val windDirectionDeg: Int,
    val windSpeed80mKmh: Double? = null,
    val windDirection80mDeg: Int? = null,
    val humidityPercent: Int,
    val pressureHpa: Double,
    val uvIndex: Double,
    val dewPointC: Double? = null,
    val cloudCoverPercent: Int = 0,
    val activeModelCount: Int = 0,
    val tempSpreadC: Double? = null
)

@Immutable
data class DailyForecast(
    val dateIso: String,
    val weatherCode: Int,
    val tempMinC: Double,
    val tempMaxC: Double,
    val precipitationProbabilityMax: Int,
    val precipitationSumMm: Double,
    val snowfallCm: Double = 0.0,
    val windSpeedMaxKmh: Double,
    val windGustsMaxKmh: Double,
    val windDirectionDominantDeg: Int,
    val uvIndexMax: Double,
    val sunriseIso: String,
    val sunsetIso: String
)

@Immutable
data class HourlyUvPoint(
    val timeIso: String,
    val hourLabel: String,
    val uvIndex: Double
)

@Immutable
data class PollenLevel(
    val name: String,
    val value: Double
)

@Immutable
data class AirQualityData(
    val europeanAqi: Int,
    val pm25: Double,
    val pm10: Double,
    val no2: Double,
    val ozone: Double,
    val uvIndexCurrent: Double,
    val hourlyUv: List<HourlyUvPoint>,
    val pollens: List<PollenLevel>
)

enum class AlertSeverity {
    YELLOW,
    ORANGE,
    RED,
    UNKNOWN
}

@Immutable
data class WeatherAlert(
    val id: String,
    val title: String,
    val event: String,
    val severity: AlertSeverity,
    val areaDesc: String,
    val onsetIso: String,
    val expiresIso: String,
    val description: String
)

@Immutable
data class ObservedStationReading(
    val stationName: String,
    val source: String,
    val distanceKm: Double,
    val temperatureC: Double? = null,
    val humidityPercent: Int? = null,
    val windSpeedKmh: Double? = null,
    val rain1hMm: Double? = null,
    val observedAtEpochMs: Long = 0L
)

@Immutable
data class WeatherBundle(
    val location: SavedLocation,
    val current: CurrentWeather,
    val hourly: List<HourlyForecast>,
    val daily: List<DailyForecast>,
    val airQuality: AirQualityData?,
    val alerts: List<WeatherAlert>,
    val fetchedAtEpochMs: Long,
    val isFromCache: Boolean = false,
    val observedStation: ObservedStationReading? = null
)

enum class ThemeMode {
    ATMOSPHERIC,
    AMOLED_DARK
}

enum class TempUnit {
    CELSIUS,
    FAHRENHEIT
}

enum class WindUnit {
    KMH,
    KNOTS,
    MS
}

@Immutable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.ATMOSPHERIC,
    val tempUnit: TempUnit = TempUnit.CELSIUS,
    val windUnit: WindUnit = WindUnit.KMH,
    val notifyAlerts: Boolean = true,
    val notifyRain: Boolean = true,
    val rainThresholdPercent: Int = 60
)
