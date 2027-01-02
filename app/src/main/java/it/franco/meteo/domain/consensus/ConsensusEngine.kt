package it.franco.meteo.domain.consensus

import it.franco.meteo.domain.model.DailyForecast
import it.franco.meteo.domain.model.HourlyForecast
import it.franco.meteo.domain.model.WmoCodeMapper
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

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
    val snowfallCm: Double? = null,
    val windSpeedKmh: Double? = null,
    val windGustsKmh: Double? = null,
    val windDirectionDeg: Int? = null,
    val windSpeed80mKmh: Double? = null,
    val windDirection80mDeg: Int? = null,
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
    val snowfallSumCm: Double? = null,
    val windSpeedMaxKmh: Double? = null,
    val windGustsMaxKmh: Double? = null,
    val windDirectionDominantDeg: Int? = null,
    val uvIndexMax: Double? = null,
    val sunriseIso: String? = null,
    val sunsetIso: String? = null
)

data class PrecipModelInput(
    val modelId: String,
    val declaredProb: Int?,
    val precipMm: Double?,
    val snowfallCm: Double? = null
)

/**
 * Pure multi-source consensus engine.
 * Combines Open-Meteo numerical models (ECMWF, ICON-EU, AROME, GFS) and MET Norway
 * using European-weighted averages and family-based weather code voting.
 */
@Suppress("TooManyFunctions")
object ConsensusEngine {

    private const val RAIN_THRESHOLD_MM = 0.1
    private const val DAILY_RAIN_THRESHOLD_MM = 0.5
    private const val SNOW_THRESHOLD_CM = 0.1
    private const val DAILY_SNOW_THRESHOLD_CM = 0.5
    private const val LOW_PRECIP_PROB_THRESHOLD = 35
    private const val HIGH_PRECIP_PROB_THRESHOLD = 55
    const val SPREAD_LOW_MAX_C = 0.8
    const val SPREAD_MODERATE_MAX_C = 1.6

    fun modelWeight(modelId: String): Double = when (modelId) {
        "meteoswiss_icon_ch1" -> 0.45
        "italia_meteo_arpae_icon_2i" -> 0.45
        "icon_d2" -> 0.40
        "ecmwf_ifs025" -> 0.40
        "icon_eu" -> 0.40
        "meteofrance_arome_france_hd" -> 0.35
        "met_norway" -> 0.30
        "gfs_seamless" -> 0.20
        else -> 0.25
    }

    fun mergeHourly(
        samplesByTime: Map<String, List<ModelHourlySample>>
    ): List<HourlyForecast> {
        return samplesByTime.entries
            .sortedBy { it.key }
            .mapNotNull { (timeIso, samples) -> mergeSingleHourly(timeIso, samples) }
    }

    fun mergeDaily(
        samplesByDate: Map<String, List<ModelDailySample>>,
        hourlyConsensus: List<HourlyForecast> = emptyList()
    ): List<DailyForecast> {
        return samplesByDate.entries
            .sortedBy { it.key }
            .mapNotNull { (dateIso, samples) ->
                if (samples.isEmpty()) return@mapNotNull null
                val mins = samples.mapNotNull { s -> s.tempMinC?.let { s.modelId to it } }
                val maxs = samples.mapNotNull { s -> s.tempMaxC?.let { s.modelId to it } }
                if (mins.isEmpty() || maxs.isEmpty()) return@mapNotNull null

                val winds = samples.mapNotNull { s -> s.windSpeedMaxKmh?.let { s.modelId to it } }
                val gusts = samples.mapNotNull { s -> s.windGustsMaxKmh?.let { s.modelId to it } }
                val dirs = samples.mapNotNull { s -> s.windDirectionDominantDeg?.let { s.modelId to it } }
                val uvs = samples.mapNotNull { s -> s.uvIndexMax?.let { s.modelId to it } }

                val tempMin = weightedAverageOrZero(mins)
                val tempMax = weightedAverageOrZero(maxs)
                val daytimeHours = hourlyConsensus.filter {
                    it.timeIso.startsWith(dateIso) && extractHour(it.timeIso) in 7..21
                }

                val consensusProb: Int
                val consensusPrecipSum: Double
                val consensusSnowSum: Double
                val consensusCode: Int

                if (daytimeHours.size >= 6) {
                    consensusProb = daytimeHours.maxOf { it.precipitationProbability }
                    consensusPrecipSum = daytimeHours.sumOf { it.precipitationMm }
                    consensusSnowSum = daytimeHours.sumOf { it.snowfallCm }
                    consensusCode = summarizeDaytimeCodeTop(daytimeHours, consensusProb, consensusSnowSum)
                } else {
                    val precipInputs = samples.map {
                        PrecipModelInput(
                            modelId = it.modelId,
                            declaredProb = it.precipitationProbabilityMax,
                            precipMm = it.precipitationSumMm,
                            snowfallCm = it.snowfallSumCm
                        )
                    }
                    val precipSums = samples.mapNotNull { s -> s.precipitationSumMm?.let { s.modelId to it } }
                    val snowSums = samples.mapNotNull { s -> s.snowfallSumCm?.let { s.modelId to it } }
                    val codes = samples.mapNotNull { s -> s.weatherCode?.let { s.modelId to it } }

                    consensusProb = computeWeightedPrecipProbability(
                        inputs = precipInputs,
                        rainThresholdMm = DAILY_RAIN_THRESHOLD_MM,
                        snowThresholdCm = DAILY_SNOW_THRESHOLD_CM
                    )
                    consensusPrecipSum = weightedAverageOrZero(precipSums)
                    consensusSnowSum = weightedAverageOrZero(snowSums)
                    consensusCode = voteWeatherCode(
                        weightedCodes = codes,
                        consensusPrecipProb = consensusProb,
                        temperatureC = tempMax,
                        snowfallCm = consensusSnowSum
                    )
                }

                val sunrise = samples.firstNotNullOfOrNull { it.sunriseIso?.takeIf { s -> s.isNotBlank() } } ?: ""
                val sunset = samples.firstNotNullOfOrNull { it.sunsetIso?.takeIf { s -> s.isNotBlank() } } ?: ""

                DailyForecast(
                    dateIso = dateIso,
                    weatherCode = consensusCode,
                    tempMinC = tempMin,
                    tempMaxC = tempMax,
                    precipitationProbabilityMax = consensusProb,
                    precipitationSumMm = consensusPrecipSum,
                    snowfallCm = consensusSnowSum,
                    windSpeedMaxKmh = weightedAverageOrZero(winds),
                    windGustsMaxKmh = if (gusts.isNotEmpty()) weightedAverageOrZero(gusts) else weightedAverageOrZero(winds),
                    windDirectionDominantDeg = weightedCircularMeanDeg(dirs),
                    uvIndexMax = if (uvs.isNotEmpty()) weightedAverageOrZero(uvs) else 0.0,
                    sunriseIso = sunrise,
                    sunsetIso = sunset
                )
            }
    }

    fun computeWeightedPrecipProbability(
        inputs: List<PrecipModelInput>,
        rainThresholdMm: Double = RAIN_THRESHOLD_MM,
        snowThresholdCm: Double = SNOW_THRESHOLD_CM
    ): Int {
        val declared = inputs.filter { it.declaredProb != null }
        val extra = inputs.filter { it.declaredProb == null && (it.precipMm != null || it.snowfallCm != null) }

        fun isWet(input: PrecipModelInput): Boolean =
            (input.precipMm ?: 0.0) >= rainThresholdMm || (input.snowfallCm ?: 0.0) >= snowThresholdCm

        if (declared.isNotEmpty()) {
            val baseProb = weightedAverageOrZero(declared.map { it.modelId to it.declaredProb!!.toDouble() })
            if (extra.isNotEmpty()) {
                val extraTotalW = extra.sumOf { modelWeight(it.modelId) }
                val extraWetW = extra.filter(::isWet).sumOf { modelWeight(it.modelId) }
                val extraPct = if (extraTotalW > 0.0) (extraWetW / extraTotalW) * 100.0 else 0.0
                return (baseProb * 0.85 + extraPct * 0.15).roundToInt().coerceIn(0, 100)
            }
            return baseProb.roundToInt().coerceIn(0, 100)
        }

        if (extra.isNotEmpty()) {
            val extraTotalW = extra.sumOf { modelWeight(it.modelId) }
            val extraWetW = extra.filter(::isWet).sumOf { modelWeight(it.modelId) }
            val extraPct = if (extraTotalW > 0.0) (extraWetW / extraTotalW) * 100.0 else 0.0
            return extraPct.roundToInt().coerceIn(0, 100)
        }
        return 0
    }

    /**
     * Backward-compatible helper retained for existing unit tests.
     */
    fun computeIntegratedRainProbability(
        declaredProbs: List<Int>,
        precipAmountsMm: List<Double>,
        rainThresholdMm: Double = RAIN_THRESHOLD_MM
    ): Int {
        if (declaredProbs.isNotEmpty()) {
            return medianOrZero(declaredProbs.map { it.toDouble() })
                .roundToInt()
                .coerceIn(0, 100)
        }
        if (precipAmountsMm.isNotEmpty()) {
            val rainyModels = precipAmountsMm.count { it >= rainThresholdMm }
            val agreementPct = (rainyModels.toDouble() / precipAmountsMm.size) * 100.0
            return agreementPct.roundToInt().coerceIn(0, 100)
        }
        return 0
    }

    fun weightedAverageOrZero(weightedValues: List<Pair<String, Double>>): Double {
        if (weightedValues.isEmpty()) return 0.0
        var sumWeighted = 0.0
        var sumWeights = 0.0
        for ((modelId, value) in weightedValues) {
            val w = modelWeight(modelId)
            sumWeighted += value * w
            sumWeights += w
        }
        return if (sumWeights > 0.0) sumWeighted / sumWeights else 0.0
    }

    fun weightedStdDevOrNull(
        weightedValues: List<Pair<String, Double>>,
        weightFn: (String) -> Double = ::modelWeight
    ): Double? {
        if (weightedValues.size < 2) return null
        var sumWeighted = 0.0
        var sumWeights = 0.0
        for ((modelId, value) in weightedValues) {
            val w = weightFn(modelId)
            if (w <= 0.0) continue
            sumWeighted += value * w
            sumWeights += w
        }
        if (sumWeights <= 0.0) return null
        val mean = sumWeighted / sumWeights
        var weightedSqDiff = 0.0
        for ((modelId, value) in weightedValues) {
            val w = weightFn(modelId)
            if (w <= 0.0) continue
            val diff = value - mean
            weightedSqDiff += w * diff * diff
        }
        return sqrt((weightedSqDiff / sumWeights).coerceAtLeast(0.0))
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

    fun weightedCircularMeanDeg(weightedAngles: List<Pair<String, Int>>): Int {
        if (weightedAngles.isEmpty()) return 0
        var sumSin = 0.0
        var sumCos = 0.0
        for ((modelId, deg) in weightedAngles) {
            val w = modelWeight(modelId)
            val rad = deg * PI / 180.0
            sumSin += sin(rad) * w
            sumCos += cos(rad) * w
        }
        val meanRad = atan2(sumSin, sumCos)
        val meanDeg = (meanRad * 180.0 / PI).roundToInt()
        return ((meanDeg % 360) + 360) % 360
    }

    fun circularMeanDeg(anglesDeg: List<Int>): Int =
        weightedCircularMeanDeg(anglesDeg.map { "default" to it })

    internal fun voteWeatherCode(
        weightedCodes: List<Pair<String, Int>>,
        consensusPrecipProb: Int,
        cloudCoverPercent: Int? = null,
        temperatureC: Double? = null,
        snowfallCm: Double = 0.0
    ): Int {
        if (weightedCodes.isEmpty()) return 0
        val (precipCodes, dryCodes) = weightedCodes.partition { WmoCodeMapper.isPrecipitation(it.second) }

        return when {
            consensusPrecipProb <= LOW_PRECIP_PROB_THRESHOLD -> {
                if (dryCodes.isNotEmpty()) {
                    pickBestCode(dryCodes)
                } else {
                    when {
                        cloudCoverPercent == null -> 2
                        cloudCoverPercent >= 75 -> 3
                        cloudCoverPercent >= 30 -> 2
                        else -> 1
                    }
                }
            }
            consensusPrecipProb >= HIGH_PRECIP_PROB_THRESHOLD -> {
                if (precipCodes.isNotEmpty()) {
                    pickBestPrecipCode(precipCodes)
                } else if (snowfallCm >= SNOW_THRESHOLD_CM || (temperatureC != null && temperatureC <= 1.0)) {
                    71
                } else {
                    61
                }
            }
            else -> {
                val precipWeight = precipCodes.sumOf { modelWeight(it.first) }
                val dryWeight = dryCodes.sumOf { modelWeight(it.first) }
                when {
                    precipCodes.isNotEmpty() && precipWeight > dryWeight -> pickBestPrecipCode(precipCodes)
                    dryCodes.isNotEmpty() -> pickBestCode(dryCodes)
                    else -> pickBestPrecipCode(precipCodes)
                }
            }
        }
    }
}

private enum class TopPrecipFamily(val priority: Int) {
    STORM(4),
    SNOW(3),
    FREEZING(2),
    RAIN(1)
}

private fun summarizeDaytimeCodeTop(
    daytimeHours: List<HourlyForecast>,
    dayProbMax: Int,
    daySnowSum: Double
): Int {
    val weighted = daytimeHours.map { "hourly" to it.weatherCode }
    val (precipCodes, dryCodes) = weighted.partition { WmoCodeMapper.isPrecipitation(it.second) }
    return when {
        dayProbMax <= 35 ->
            if (dryCodes.isNotEmpty()) pickBestCode(dryCodes) else 2
        dayProbMax >= 55 ->
            if (precipCodes.isNotEmpty()) {
                pickBestPrecipCode(precipCodes)
            } else if (daySnowSum >= 0.1 || daytimeHours.minOf { it.temperatureC } <= 1.0) {
                71
            } else {
                61
            }
        else -> {
            val wetHours = daytimeHours.count {
                WmoCodeMapper.isPrecipitation(it.weatherCode) || it.precipitationProbability >= 45
            }
            when {
                wetHours >= 3 && precipCodes.isNotEmpty() -> pickBestPrecipCode(precipCodes)
                dryCodes.isNotEmpty() -> pickBestCode(dryCodes)
                else -> pickBestPrecipCode(precipCodes)
            }
        }
    }
}

private fun pickBestCode(candidates: List<Pair<String, Int>>): Int {
    val weightsByCode = linkedMapOf<Int, Double>()
    for ((modelId, code) in candidates) {
        weightsByCode[code] = (weightsByCode[code] ?: 0.0) + ConsensusEngine.modelWeight(modelId)
    }
    return weightsByCode.entries
        .maxWithOrNull(compareBy<Map.Entry<Int, Double>> { it.value }.thenByDescending { -it.key })
        ?.key ?: candidates.first().second
}

private fun pickBestPrecipCode(candidates: List<Pair<String, Int>>): Int {
    val byFamily = candidates.groupBy { (_, code) ->
        when {
            WmoCodeMapper.isStorm(code) -> TopPrecipFamily.STORM
            WmoCodeMapper.isSnow(code) -> TopPrecipFamily.SNOW
            WmoCodeMapper.isFreezingPrecip(code) -> TopPrecipFamily.FREEZING
            else -> TopPrecipFamily.RAIN
        }
    }
    val winningFamily = byFamily.entries
        .maxWithOrNull(
            compareBy<Map.Entry<TopPrecipFamily, List<Pair<String, Int>>>> { entry ->
                entry.value.sumOf { ConsensusEngine.modelWeight(it.first) }
            }.thenBy { it.key.priority }
        )
        ?.value ?: candidates
    return pickBestCode(winningFamily)
}

private fun extractHour(timeIso: String): Int =
    timeIso.substringAfter("T", "").take(2).toIntOrNull() ?: 12

private fun hourlyField(
    samples: List<ModelHourlySample>,
    selector: (ModelHourlySample) -> Double?
): List<Pair<String, Double>> =
    samples.mapNotNull { s -> selector(s)?.let { s.modelId to it } }

private fun mergeSingleHourly(
    timeIso: String,
    samples: List<ModelHourlySample>
): HourlyForecast? {
    if (samples.isEmpty()) return null
    val temps = hourlyField(samples) { it.temperatureC }
    if (temps.isEmpty()) return null
    val apparentTemps = hourlyField(samples) { it.apparentTemperatureC }
    val winds = hourlyField(samples) { it.windSpeedKmh }
    val gusts = hourlyField(samples) { it.windGustsKmh }
    val dirs = samples.mapNotNull { s -> s.windDirectionDeg?.let { s.modelId to it } }
    val winds80m = hourlyField(samples) { it.windSpeed80mKmh }
    val dirs80m = samples.mapNotNull { s -> s.windDirection80mDeg?.let { s.modelId to it } }
    val pressures = hourlyField(samples) { it.pressureHpa }
    val cloudCovers = hourlyField(samples) { it.cloudCoverPercent?.toDouble() }
    val dewPoints = hourlyField(samples) { it.dewPointC }
    val codes = samples.mapNotNull { s -> s.weatherCode?.let { s.modelId to it } }
    val precipInputs = samples.map {
        PrecipModelInput(it.modelId, it.precipitationProbability, it.precipitationMm, it.snowfallCm)
    }
    val prob = ConsensusEngine.computeWeightedPrecipProbability(precipInputs)
    val temp = ConsensusEngine.weightedAverageOrZero(temps)
    val snow = ConsensusEngine.weightedAverageOrZero(hourlyField(samples) { it.snowfallCm })
    val cloud = if (cloudCovers.isNotEmpty()) ConsensusEngine.weightedAverageOrZero(cloudCovers).roundToInt() else null
    val dewPoint = if (dewPoints.isNotEmpty()) ConsensusEngine.weightedAverageOrZero(dewPoints) else null
    val wind = ConsensusEngine.weightedAverageOrZero(winds)
    val modelCount = samples.map { it.modelId }.distinct().size
    val tempSpread = ConsensusEngine.weightedStdDevOrNull(temps)

    return HourlyForecast(
        timeIso = timeIso,
        epochMs = samples.first().epochMs,
        temperatureC = temp,
        apparentTemperatureC = if (apparentTemps.isNotEmpty()) ConsensusEngine.weightedAverageOrZero(apparentTemps) else temp,
        weatherCode = ConsensusEngine.voteWeatherCode(codes, prob, cloud, temp, snow),
        isDay = samples.firstOrNull { it.isDay != null }?.isDay ?: true,
        precipitationProbability = prob,
        precipitationMm = ConsensusEngine.weightedAverageOrZero(hourlyField(samples) { it.precipitationMm }),
        snowfallCm = snow,
        windSpeedKmh = wind,
        windGustsKmh = if (gusts.isNotEmpty()) ConsensusEngine.weightedAverageOrZero(gusts) else wind,
        windDirectionDeg = ConsensusEngine.weightedCircularMeanDeg(dirs),
        windSpeed80mKmh = if (winds80m.isNotEmpty()) ConsensusEngine.weightedAverageOrZero(winds80m) else null,
        windDirection80mDeg = if (dirs80m.isNotEmpty()) ConsensusEngine.weightedCircularMeanDeg(dirs80m) else null,
        humidityPercent = ConsensusEngine.weightedAverageOrZero(hourlyField(samples) { it.humidityPercent?.toDouble() })
            .roundToInt().coerceIn(0, 100),
        pressureHpa = if (pressures.isNotEmpty()) ConsensusEngine.weightedAverageOrZero(pressures) else 1013.0,
        uvIndex = ConsensusEngine.weightedAverageOrZero(hourlyField(samples) { it.uvIndex }),
        dewPointC = dewPoint,
        cloudCoverPercent = (cloud ?: 0).coerceIn(0, 100),
        activeModelCount = modelCount,
        tempSpreadC = tempSpread
    )
}
