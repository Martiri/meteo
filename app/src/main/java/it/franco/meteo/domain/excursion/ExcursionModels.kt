package it.franco.meteo.domain.excursion

import androidx.compose.runtime.Immutable
import it.franco.meteo.domain.model.ObservedStationReading
import it.franco.meteo.domain.model.RiskLevel

enum class ExcursionMode {
    PLACE,
    GPX
}

enum class ExcursionActivity(val label: String, val shortDesc: String) {
    TREKKING("Trekking", "Escursionismo su sentiero"),
    VIA_FERRATA_CLIMBING("Ferrata / Arramp.", "Vie ferrate e roccia esposta"),
    ALPINISM("Alpinismo", "Creste, ghiacciai e quota"),
    SKI_TOURING("Scialpinismo", "Fuoripista e pelli"),
    SNOWSHOEING("Ciaspole", "Itinerari innevati"),
    TRAIL_RUNNING("Trail Running", "Corsa in montagna"),
    ROAD_GRAVEL_CYCLING("Bici / Gravel", "Strada, colli e sterrato"),
    MTB("MTB", "Mountain bike e discese"),
    RUNNING("Corsa", "Strada e parco"),
    PISTE_SKI("Sci su pista", "Comprensori e impianti")
}

@Immutable
data class GpxPoint(
    val latitude: Double,
    val longitude: Double,
    val elevationM: Int,
    val distanceKm: Double = 0.0,
    val slopePercent: Int = 0
)

@Immutable
data class RoutePin(
    val id: String,
    val name: String,
    val distanceKm: Double,
    val elevationM: Int = 0,
    val note: String = ""
)

@Immutable
data class RouteStage(
    val id: String,
    val name: String,
    val startKm: Double,
    val endKm: Double,
    val dateIso: String,
    val departureHour: Int = 8,
    val customAvgSpeedKmh: Double? = null,
    val departureMinutes: Int? = null
) {
    val effectiveDepartureMinutes: Int
        get() = (departureMinutes ?: (departureHour * 60)).coerceIn(0, 1439)
}

@Immutable
data class StageEvaluationSummary(
    val stage: RouteStage,
    val stageIndex: Int,
    val distanceKm: Double,
    val elevationGainM: Int,
    val elevationLossM: Int,
    val estimatedDurationMin: Int,
    val startEtaLabel: String,
    val endEtaLabel: String,
    val sunsetLabel: String?,
    val daylightMarginMin: Int?,
    val tempMinC: Double,
    val tempMaxC: Double,
    val maxGustKmh: Double,
    val totalPrecipMm: Double,
    val overallLevel: RiskLevel,
    val highlightReason: String
)

@Immutable
data class GpxSummary(
    val name: String,
    val distanceKm: Double,
    val elevationGainM: Int,
    val startPoint: GpxPoint,
    val peakPoint: GpxPoint,
    val endPoint: GpxPoint,
    val profilePoints: List<GpxPoint> = emptyList(),
    val waypoints: List<RoutePin> = emptyList(),
    val stages: List<RouteStage> = emptyList()
)

@Immutable
data class ExcursionTarget(
    val name: String,
    val region: String = "",
    val latitude: Double,
    val longitude: Double,
    val startElevationM: Int,
    val peakElevationM: Int,
    val gpxTrack: GpxSummary? = null,
    val isPreset: Boolean = false,
    val savedRouteId: Long? = null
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
    val estimatedNotice: String? = null,
    val snowElevationNorth: String? = null,
    val snowElevationSouth: String? = null
)

@Immutable
data class NearestSnowStation(
    val name: String,
    val municipality: String,
    val elevationM: Int,
    val distanceKm: Double,
    val aspect: String = "",
    val snowDepthCm: String = "N/D",
    val freshSnow24hCm: String = "N/D",
    val tempMinC: String = "N/D",
    val tempMaxC: String = "N/D",
    val windNote: String = "",
    val observedAt: String = ""
)

@Immutable
data class EmiliaRomagnaAlertSummary(
    val zoneCode: String,
    val zoneLabel: String,
    val title: String,
    val description: String = "",
    val validFrom: String = "",
    val validTo: String = "",
    val hazards: Map<String, String> = emptyMap(),
    val avalancheLevel: String? = null
) {
    val maxSeverity: String
        get() {
            val all = hazards.values + listOfNotNull(avalancheLevel)
            return when {
                all.any { it.equals("red", true) } -> "red"
                all.any { it.equals("orange", true) } -> "orange"
                all.any { it.equals("yellow", true) } -> "yellow"
                else -> "green"
            }
        }
}

@Immutable
data class MountainDailyMeta(
    val dateIso: String,
    val sunriseIso: String? = null,
    val sunsetIso: String? = null,
    val uvIndexMax: Double? = null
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
    val weatherCode: Int = 0,
    val tempSpreadC: Double? = null,
    val highResModelCount: Int = 0
)

@Immutable
data class ModelSpreadSummary(
    val activeModelCount: Int,
    val highResModelCount: Int,
    val tempSpreadC: Double?,
    val reliabilityLabel: String,
    val level: RiskLevel
)

@Immutable
data class GpxPointEvaluation(
    val index: Int,
    val point: GpxPoint,
    val etaMinutesFromMidnight: Int,
    val etaLabel: String,
    val tempC: Double,
    val apparentTempC: Double,
    val wind10mKmh: Double,
    val gustKmh: Double,
    val wind80mKmh: Double?,
    val precipMm: Double,
    val snowfallCm: Double,
    val freezingLevelM: Int?,
    val snowlineM: Int?,
    val visibilityM: Double?,
    val capeJkg: Double?,
    val level: RiskLevel,
    val reason: String,
    val dateIso: String = "",
    val stageIndex: Int? = null
)

@Immutable
data class GpxCriticalPoint(
    val index: Int,
    val distanceKm: Double,
    val elevationM: Int,
    val kind: String,
    val shortLabel: String,
    val level: RiskLevel
)

@Immutable
data class DayOutlookSummary(
    val dateIso: String,
    val shortLabel: String,
    val subLabel: String,
    val dateLabelIt: String,
    val overallLevel: RiskLevel,
    val score: Int,
    val tempMinC: Double,
    val tempMaxC: Double,
    val maxGustKmh: Double,
    val totalPrecipMm: Double,
    val totalSnowfallCm: Double,
    val highResCovered: Boolean,
    val isBestDay: Boolean = false,
    val summaryNote: String = ""
)

@Immutable
data class ExcursionAnalysisContext(
    val selectedDateIso: String? = null,
    val departureHour: Int = 8,
    val departureMinutes: Int? = null,
    val paceMultiplier: Double = 1.0,
    val customAvgSpeedKmh: Double? = null,
    val stages: List<RouteStage> = emptyList(),
    val stageSummaries: List<StageEvaluationSummary> = emptyList(),
    val dailyMetaByDate: Map<String, MountainDailyMeta> = emptyMap(),
    val regionalAlert: EmiliaRomagnaAlertSummary? = null,
    val nearestSnowStation: NearestSnowStation? = null,
    val gpxEvaluations: List<GpxPointEvaluation> = emptyList(),
    val gpxCriticalPoints: List<GpxCriticalPoint> = emptyList(),
    val estimatedDurationMin: Int = 0,
    val observedStation: ObservedStationReading? = null
) {
    val effectiveDepartureMinutes: Int
        get() = (departureMinutes ?: (departureHour * 60)).coerceIn(0, 1439)
}

@Immutable
data class SavedExcursionRoute(
    val id: Long = 0L,
    val name: String,
    val region: String,
    val activity: ExcursionActivity,
    val gpxTrack: GpxSummary,
    val createdAtEpochMs: Long = System.currentTimeMillis()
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
    val today: ExcursionTomorrowForecast? = null,
    val selectedDateIso: String? = null,
    val departureHour: Int = 8,
    val departureMinutes: Int? = null,
    val paceMultiplier: Double = 1.0,
    val customAvgSpeedKmh: Double? = null,
    val stageSummaries: List<StageEvaluationSummary> = emptyList(),
    val dayOutlooks: List<DayOutlookSummary> = emptyList(),
    val selectedDayForecast: ExcursionTomorrowForecast? = null,
    val gpxEvaluations: List<GpxPointEvaluation> = emptyList(),
    val gpxCriticalPoints: List<GpxCriticalPoint> = emptyList(),
    val estimatedDurationMin: Int = 0,
    val sunriseIso: String? = null,
    val sunsetIso: String? = null,
    val pastRain24hMm: Double = 0.0,
    val pastRain72hMm: Double = 0.0,
    val modelSpread: ModelSpreadSummary? = null,
    val regionalAlert: EmiliaRomagnaAlertSummary? = null,
    val nearestSnowStation: NearestSnowStation? = null,
    val observedStation: ObservedStationReading? = null
) {
    val effectiveDepartureMinutes: Int
        get() = (departureMinutes ?: (departureHour * 60)).coerceIn(0, 1439)
}
