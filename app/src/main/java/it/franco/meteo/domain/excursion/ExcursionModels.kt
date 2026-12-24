package it.franco.meteo.domain.excursion

import androidx.compose.runtime.Immutable
import it.franco.meteo.domain.model.RiskLevel

enum class ExcursionActivity(val label: String, val shortDesc: String) {
    TREKKING("Trekking", "Escursionismo su sentiero"),
    SKI_TOURING("Scialpinismo", "Fuoripista e pelli"),
    PISTE_SKI("Sci su pista", "Comprensori e impianti"),
    SNOWSHOEING("Ciaspole", "Itinerari innevati"),
    ALPINISM("Alpinismo", "Ferrate e creste esposte"),
    TRAIL_RUNNING("Trail Running", "Corsa in montagna"),
    RUNNING("Corsa", "Strada e parco"),
    MTB("MTB", "Mountain bike e discese")
}

@Immutable
data class GpxPoint(
    val latitude: Double,
    val longitude: Double,
    val elevationM: Int
)

@Immutable
data class GpxSummary(
    val name: String,
    val distanceKm: Double,
    val elevationGainM: Int,
    val startPoint: GpxPoint,
    val peakPoint: GpxPoint,
    val endPoint: GpxPoint
)

@Immutable
data class ExcursionTarget(
    val name: String,
    val region: String = "",
    val latitude: Double,
    val longitude: Double,
    val startElevationM: Int,
    val peakElevationM: Int,
    val gpxTrack: GpxSummary? = null
)

@Immutable
data class AvalancheBulletin(
    val isOfficial: Boolean,
    val sourceName: String,
    val regionName: String,
    val validUntil: String? = null,
    val dangerLevel: Int? = null,
    val dangerLabel: String,
    val elevationBound: String? = null,
    val problems: List<String> = emptyList(),
    val summary: String,
    val attribution: String = "",
    val estimatedNotice: String? = null
)

@Immutable
data class MountainModelSample(
    val modelId: String,
    val timeIso: String,
    val epochMs: Long,
    val temperatureC: Double? = null,
    val apparentTemperatureC: Double? = null,
    val humidityPercent: Int? = null,
    val cloudCoverPercent: Int? = null,
    val precipitationMm: Double? = null,
    val rainMm: Double? = null,
    val showersMm: Double? = null,
    val snowfallCm: Double? = null,
    val snowDepthM: Double? = null,
    val freezingLevelM: Double? = null,
    val visibilityM: Double? = null,
    val capeJkg: Double? = null,
    val windSpeed10mKmh: Double? = null,
    val windGusts10mKmh: Double? = null,
    val windDirection10mDeg: Int? = null,
    val windSpeed80mKmh: Double? = null,
    val windDirection80mDeg: Int? = null,
    val weatherCode: Int? = null
)

@Immutable
data class MountainHourlyConsensus(
    val timeIso: String,
    val epochMs: Long,
    val tempC: Double,
    val apparentTempC: Double,
    val precipMm: Double,
    val rainMm: Double,
    val snowfallCm: Double,
    val snowDepthM: Double?,
    val freezingLevelM: Double?,
    val freezingLevelMinM: Double?,
    val freezingLevelMaxM: Double?,
    val snowlineM: Int?,
    val visibilityM: Double?,
    val capeJkg: Double?,
    val windSpeed10mKmh: Double,
    val windGusts10mKmh: Double,
    val windSpeed80mKmh: Double?,
    val windDirDeg: Int,
    val humidityPercent: Int,
    val cloudCoverPercent: Int,
    val modelsUsed: List<String>,
    val weatherCode: Int = 0
)

enum class ExcursionMacroSlot(
    val labelIt: String,
    val rangeLabel: String,
    val startHour: Int,
    val endHourInclusive: Int,
    val isDay: Boolean
) {
    NIGHT("Notte", "00–06", 0, 5, false),
    MORNING("Mattina", "06–12", 6, 11, true),
    AFTERNOON("Pomeriggio", "12–18", 12, 17, true),
    EVENING("Sera", "18–24", 18, 23, false)
}

@Immutable
data class ExcursionTimeBandForecast(
    val slot: ExcursionMacroSlot,
    val weatherCode: Int,
    val conditionLabel: String,
    val tempMinC: Double,
    val tempMaxC: Double,
    val apparentMinC: Double,
    val precipMm: Double,
    val snowfallCm: Double,
    val windMaxKmh: Double,
    val gustMaxKmh: Double,
    val wind80mMaxKmh: Double?,
    val freezingLevelM: Int?,
    val snowlineM: Int?,
    val cloudCoverPercent: Int,
    val riskLevel: RiskLevel,
    val riskHighlight: String? = null,
    val hours: List<MountainHourlyConsensus> = emptyList()
)

@Immutable
data class ExcursionTomorrowForecast(
    val dateIso: String,
    val dateLabelIt: String,
    val overallLevel: RiskLevel,
    val tempMinC: Double,
    val tempMaxC: Double,
    val totalPrecipMm: Double,
    val totalSnowfallCm: Double,
    val maxGustKmh: Double,
    val bands: List<ExcursionTimeBandForecast>
)

@Immutable
data class RiskItem(
    val id: String,
    val scaleId: ExpertScaleId,
    val title: String,
    val level: RiskLevel,
    val primaryValue: String,
    val detail: String,
    val modelNote: String = ""
)

@Immutable
data class ExcursionReport(
    val target: ExcursionTarget,
    val activity: ExcursionActivity,
    val overallLevel: RiskLevel,
    val overallSummary: String,
    val risks: List<RiskItem>,
    val avalanche: AvalancheBulletin,
    val hourly: List<MountainHourlyConsensus>,
    val snowlineRangeM: IntRange?,
    val freezingLevelRangeM: IntRange?,
    val modelsContributing: List<String>,
    val fetchedAtEpochMs: Long,
    val tomorrow: ExcursionTomorrowForecast? = null,
    val today: ExcursionTomorrowForecast? = null
)
