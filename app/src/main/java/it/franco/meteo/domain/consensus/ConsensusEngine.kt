package it.franco.meteo.domain.consensus

import it.franco.meteo.domain.model.DailyForecast
import it.franco.meteo.domain.model.HourlyForecast
import it.franco.meteo.domain.model.WmoCodeMapper
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Raw hourly sample from a single weather model (Open-Meteo model or MET Norway).
 */
data class ModelHourlySample(
    val modelId: String,
    val timeIso: String,
    val epochMs: Long,
    val temperatureC: Double? = null,
    val apparentTemperatureC: Double? = null,
    val weatherCode: Int? = null,
    val isDay: Boolean? = null,
    val precipitationProbability: Int? = null,
    val precipitationMm: Double? = null,
    val windSpeedKmh: Double? = null,
    val windGustsKmh: Double? = null,
    val windDirectionDeg: Int? = null,
    val humidityPercent: Int? = null,
    val dewPointC: Double? = null,
    val pressureHpa: Double? = null,
    val uvIndex: Double? = null,
    val cloudCoverPercent: Int? = null
)

/**
 * Raw daily sample from a single weather model.
 */
data class ModelDailySample(
    val modelId: String,
    val dateIso: String,
    val weatherCode: Int? = null,
    val tempMinC: Double? = null,
    val tempMaxC: Double? = null,
    val precipitationProbabilityMax: Int? = null,
    val precipitationSumMm: Double? = null,
    val windSpeedMaxKmh: Double? = null,
    val windGustsMaxKmh: Double? = null,
    val windDirectionDominantDeg: Int? = null,
    val uvIndexMax: Double? = null,
    val sunriseIso: String? = null,
    val sunsetIso: String? = null
)

/**
 * Pure multi-source consensus engine.
 * Combines Open-Meteo numerical models (ECMWF, ICON-EU, AROME, GFS) and MET Norway
 * into a single reliable forecast where model agreement drives precipitation probability.
 */
object ConsensusEngine {

    private const val RAIN_THRESHOLD_MM = 0.1

    fun mergeHourly(
        samplesByTime: Map<String, List<ModelHourlySample>>
    ): List<HourlyForecast> {
        return samplesByTime.entries
            .sortedBy { it.key }
            .mapNotNull { (timeIso, samples) ->
                if (samples.isEmpty()) return@mapNotNull null
                val epochMs = samples.first().epochMs
                val temps = samples.mapNotNull { it.temperatureC }
                if (temps.isEmpty()) return@mapNotNull null

                val apparentTemps = samples.mapNotNull { it.apparentTemperatureC }
                val winds = samples.mapNotNull { it.windSpeedKmh }
                val gusts = samples.mapNotNull { it.windGustsKmh }
                val dirs = samples.mapNotNull { it.windDirectionDeg }
                val humidities = samples.mapNotNull { it.humidityPercent?.toDouble() }
                val pressures = samples.mapNotNull { it.pressureHpa }
                val uvs = samples.mapNotNull { it.uvIndex }
                val precips = samples.mapNotNull { it.precipitationMm }
                val declaredProbs = samples.mapNotNull { it.precipitationProbability }
                val codes = samples.mapNotNull { it.weatherCode }
                val isDay = samples.firstOrNull { it.isDay != null }?.isDay ?: true

                val consensusProb = computeIntegratedRainProbability(declaredProbs, precips)
                val consensusPrecip = medianOrZero(precips)
                val consensusCode = voteWeatherCode(codes, consensusProb)

                HourlyForecast(
                    timeIso = timeIso,
                    epochMs = epochMs,
                    temperatureC = medianOrZero(temps),
                    apparentTemperatureC = if (apparentTemps.isNotEmpty()) medianOrZero(apparentTemps) else medianOrZero(temps),
                    weatherCode = consensusCode,
                    isDay = isDay,
                    precipitationProbability = consensusProb,
                    precipitationMm = consensusPrecip,
                    windSpeedKmh = medianOrZero(winds),
                    windGustsKmh = if (gusts.isNotEmpty()) medianOrZero(gusts) else medianOrZero(winds),
                    windDirectionDeg = circularMeanDeg(dirs),
                    humidityPercent = medianOrZero(humidities).roundToInt().coerceIn(0, 100),
                    pressureHpa = if (pressures.isNotEmpty()) medianOrZero(pressures) else 1013.0,
                    uvIndex = if (uvs.isNotEmpty()) medianOrZero(uvs) else 0.0
                )
            }
    }

    fun mergeDaily(
        samplesByDate: Map<String, List<ModelDailySample>>
    ): List<DailyForecast> {
        return samplesByDate.entries
            .sortedBy { it.key }
            .mapNotNull { (dateIso, samples) ->
                if (samples.isEmpty()) return@mapNotNull null
                val mins = samples.mapNotNull { it.tempMinC }
                val maxs = samples.mapNotNull { it.tempMaxC }
                if (mins.isEmpty() || maxs.isEmpty()) return@mapNotNull null

                val declaredProbs = samples.mapNotNull { it.precipitationProbabilityMax }
                val precipSums = samples.mapNotNull { it.precipitationSumMm }
                val winds = samples.mapNotNull { it.windSpeedMaxKmh }
                val gusts = samples.mapNotNull { it.windGustsMaxKmh }
                val dirs = samples.mapNotNull { it.windDirectionDominantDeg }
                val uvs = samples.mapNotNull { it.uvIndexMax }
                val codes = samples.mapNotNull { it.weatherCode }

                val consensusProb = computeIntegratedRainProbability(declaredProbs, precipSums)
                val sunrise = samples.firstNotNullOfOrNull { it.sunriseIso?.takeIf { s -> s.isNotBlank() } } ?: ""
                val sunset = samples.firstNotNullOfOrNull { it.sunsetIso?.takeIf { s -> s.isNotBlank() } } ?: ""

                DailyForecast(
                    dateIso = dateIso,
                    weatherCode = voteWeatherCode(codes, consensusProb),
                    tempMinC = medianOrZero(mins),
                    tempMaxC = medianOrZero(maxs),
                    precipitationProbabilityMax = consensusProb,
                    precipitationSumMm = medianOrZero(precipSums),
                    windSpeedMaxKmh = medianOrZero(winds),
                    windGustsMaxKmh = if (gusts.isNotEmpty()) medianOrZero(gusts) else medianOrZero(winds),
                    windDirectionDominantDeg = circularMeanDeg(dirs),
                    uvIndexMax = if (uvs.isNotEmpty()) medianOrZero(uvs) else 0.0,
                    sunriseIso = sunrise,
                    sunsetIso = sunset
                )
            }
    }

    /**
     * Integrates declared precipitation probability with multi-model agreement ratio
     * (fraction of models predicting >= 0.1 mm).
     */
    fun computeIntegratedRainProbability(
        declaredProbs: List<Int>,
        precipAmountsMm: List<Double>
    ): Int {
        val agreementPct = if (precipAmountsMm.isNotEmpty()) {
            val rainyModels = precipAmountsMm.count { it >= RAIN_THRESHOLD_MM }
            (rainyModels.toDouble() / precipAmountsMm.size) * 100.0
        } else {
            null
        }

        val meanDeclared = if (declaredProbs.isNotEmpty()) {
            declaredProbs.average()
        } else {
            null
        }

        val blended = when {
            meanDeclared != null && agreementPct != null -> 0.5 * meanDeclared + 0.5 * agreementPct
            meanDeclared != null -> meanDeclared
            agreementPct != null -> agreementPct
            else -> 0.0
        }
        return blended.roundToInt().coerceIn(0, 100)
    }

    fun medianOrZero(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[mid - 1] + sorted[mid]) / 2.0
        } else {
            sorted[mid]
        }
    }

    fun circularMeanDeg(anglesDeg: List<Int>): Int {
        if (anglesDeg.isEmpty()) return 0
        var sumSin = 0.0
        var sumCos = 0.0
        for (deg in anglesDeg) {
            val rad = deg * PI / 180.0
            sumSin += sin(rad)
            sumCos += cos(rad)
        }
        val meanRad = atan2(sumSin / anglesDeg.size, sumCos / anglesDeg.size)
        val meanDeg = (meanRad * 180.0 / PI).roundToInt()
        return ((meanDeg % 360) + 360) % 360
    }

    private fun voteWeatherCode(codes: List<Int>, consensusRainProb: Int): Int {
        if (codes.isEmpty()) return 0
        val filtered = if (consensusRainProb >= 50) {
            codes.filter { WmoCodeMapper.isPrecipitation(it) }.ifEmpty { codes }
        } else {
            codes
        }
        return filtered.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: codes.first()
    }
}
