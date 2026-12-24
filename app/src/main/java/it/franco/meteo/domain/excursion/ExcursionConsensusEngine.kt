package it.franco.meteo.domain.excursion

import it.franco.meteo.domain.consensus.ConsensusEngine
import kotlin.math.roundToInt

object ExcursionConsensusEngine {

    private val HIGH_RES_MODELS = setOf(
        "meteoswiss_icon_ch1",
        "italia_meteo_arpae_icon_2i",
        "icon_d2",
        "meteofrance_arome_france_hd"
    )

    private fun snowWeight(modelId: String): Double = when (modelId) {
        "meteoswiss_icon_ch1" -> 0.45
        "italia_meteo_arpae_icon_2i" -> 0.40
        "icon_d2" -> 0.35
        "ecmwf_ifs025" -> 0.30
        "gfs_seamless" -> 0.20
        else -> 0.25
    }

    private fun precipWeight(modelId: String): Double = when (modelId) {
        "italia_meteo_arpae_icon_2i" -> 0.40
        "meteoswiss_icon_ch1" -> 0.40
        "meteofrance_arome_france_hd" -> 0.40
        "icon_d2" -> 0.35
        "ecmwf_ifs025" -> 0.30
        "gfs_seamless" -> 0.20
        else -> 0.25
    }

    fun merge(samplesByTime: Map<String, List<MountainModelSample>>): List<MountainHourlyConsensus> {
        return samplesByTime.entries
            .sortedBy { it.key }
            .mapNotNull { (timeIso, samples) -> mergeSingleHour(timeIso, samples) }
    }

    private fun mergeSingleHour(
        timeIso: String,
        samples: List<MountainModelSample>
    ): MountainHourlyConsensus? {
        if (samples.isEmpty()) return null
        val epochMs = samples.first().epochMs
        val tempVal = weightedField(samples, { it.temperatureC }, ::precipWeight) ?: 0.0
        val apparentVal = weightedField(samples, { it.apparentTemperatureC }, ::precipWeight) ?: tempVal
        val precipVal = (weightedField(samples, { it.precipitationMm }, ::precipWeight) ?: 0.0).coerceAtLeast(0.0)
        val rainVal = (weightedField(samples, { it.rainMm }, ::precipWeight) ?: precipVal).coerceAtLeast(0.0)
        val snowVal = (weightedField(samples, { it.snowfallCm }, ::snowWeight) ?: 0.0).coerceAtLeast(0.0)
        val snowDepthVal = weightedField(samples, { it.snowDepthM }, ::snowWeight)
        val freezingLevels = preferHighRes(samples.mapNotNull { s -> s.freezingLevelM?.let { s.modelId to it } })
        val freezingAvg = weightedAvg(freezingLevels, ::snowWeight)
        val snowline = freezingAvg?.let {
            val drop = if (precipVal >= 0.1 || snowVal >= 0.1) 300.0 else 250.0
            (it - drop).roundToInt().coerceAtLeast(0)
        }
        val windVal = weightedField(samples, { it.windSpeed10mKmh }, ::precipWeight) ?: 0.0
        val gustVal = weightedFieldPreferHighRes(samples, { it.windGusts10mKmh }, ::precipWeight) ?: windVal
        val dirs = samples.mapNotNull { s -> s.windDirection10mDeg?.let { s.modelId to it } }
        val humVal = (weightedField(samples, { it.humidityPercent?.toDouble() }, ::precipWeight) ?: 50.0)
            .roundToInt().coerceIn(0, 100)
        val cloudVal = (weightedField(samples, { it.cloudCoverPercent?.toDouble() }, ::precipWeight) ?: 0.0)
            .roundToInt().coerceIn(0, 100)
        val capeMax = samples.mapNotNull { it.capeJkg }.maxOrNull()
        val weatherCodeVal = resolveWeatherCode(samples, precipVal, snowVal, capeMax, cloudVal)

        return MountainHourlyConsensus(
            timeIso = timeIso,
            epochMs = epochMs,
            tempC = tempVal,
            apparentTempC = apparentVal,
            precipMm = precipVal,
            rainMm = rainVal,
            snowfallCm = snowVal,
            snowDepthM = snowDepthVal,
            freezingLevelM = freezingAvg,
            freezingLevelMinM = freezingLevels.minOfOrNull { it.second },
            freezingLevelMaxM = freezingLevels.maxOfOrNull { it.second },
            snowlineM = snowline,
            visibilityM = weightedField(samples, { it.visibilityM }, ::snowWeight),
            capeJkg = capeMax,
            windSpeed10mKmh = windVal,
            windGusts10mKmh = gustVal,
            windSpeed80mKmh = weightedFieldPreferHighRes(samples, { it.windSpeed80mKmh }, ::precipWeight),
            windDirDeg = ConsensusEngine.weightedCircularMeanDeg(dirs),
            humidityPercent = humVal,
            cloudCoverPercent = cloudVal,
            modelsUsed = samples.map { it.modelId }.distinct(),
            weatherCode = weatherCodeVal
        )
    }

    private fun resolveWeatherCode(
        samples: List<MountainModelSample>,
        precipMm: Double,
        snowfallCm: Double,
        capeJkg: Double?,
        cloudCoverPercent: Int
    ): Int {
        val raw = samples.mapNotNull { s -> s.weatherCode?.let { s.modelId to it } }
        if (raw.isNotEmpty()) {
            val highRes = raw.filter { it.first in HIGH_RES_MODELS }
            val pool = highRes.ifEmpty { raw }
            val votes = mutableMapOf<Int, Double>()
            for ((model, code) in pool) {
                votes[code] = (votes[code] ?: 0.0) + precipWeight(model)
            }
            return votes.entries
                .sortedWith(compareByDescending<Map.Entry<Int, Double>> { it.value }.thenByDescending { it.key })
                .first()
                .key
        }
        return when {
            (capeJkg ?: 0.0) >= 500.0 && precipMm >= 1.0 -> 95
            snowfallCm >= 0.2 -> 73
            precipMm >= 0.2 -> 61
            cloudCoverPercent >= 80 -> 3
            cloudCoverPercent >= 40 -> 2
            else -> 0
        }
    }

    private fun preferHighRes(values: List<Pair<String, Double>>): List<Pair<String, Double>> {
        val highRes = values.filter { it.first in HIGH_RES_MODELS }
        return highRes.ifEmpty { values }
    }

    private fun weightedFieldPreferHighRes(
        samples: List<MountainModelSample>,
        selector: (MountainModelSample) -> Double?,
        weightFn: (String) -> Double
    ): Double? {
        val all = samples.mapNotNull { s -> selector(s)?.let { s.modelId to it } }
        return weightedAvg(preferHighRes(all), weightFn)
    }

    private fun weightedField(
        samples: List<MountainModelSample>,
        selector: (MountainModelSample) -> Double?,
        weightFn: (String) -> Double
    ): Double? = weightedAvg(samples.mapNotNull { s -> selector(s)?.let { s.modelId to it } }, weightFn)

    private fun weightedAvg(
        values: List<Pair<String, Double>>,
        weightFn: (String) -> Double
    ): Double? {
        if (values.isEmpty()) return null
        var sumW = 0.0
        var sumV = 0.0
        for ((model, value) in values) {
            val w = weightFn(model)
            sumV += value * w
            sumW += w
        }
        return if (sumW > 0.0) sumV / sumW else null
    }
}
