package it.franco.meteo.domain.excursion

import it.franco.meteo.domain.model.RiskLevel
import it.franco.meteo.domain.model.WindScales
import it.franco.meteo.domain.model.WmoCodeMapper
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

object ExcursionRiskEngine {

    fun buildReport(
        target: ExcursionTarget,
        activity: ExcursionActivity,
        hourly: List<MountainHourlyConsensus>,
        officialBulletin: AvalancheBulletin?,
        nowEpochMs: Long = System.currentTimeMillis()
    ): ExcursionReport {
        val window = hourly.filter { it.epochMs >= nowEpochMs - 3_600_000L }.take(24)
            .ifEmpty { hourly.take(24) }

        val maxGust = window.maxOfOrNull { it.windGusts10mKmh } ?: 0.0
        val maxWind80 = window.mapNotNull { it.windSpeed80mKmh }.maxOrNull() ?: 0.0
        val effectiveWind = max(maxGust, maxWind80)
        val totalSnow24h = window.sumOf { it.snowfallCm }
        val maxSnowDepthM = window.mapNotNull { it.snowDepthM }.maxOrNull() ?: 0.0
        val maxSnowRate = window.maxOfOrNull { it.snowfallCm } ?: 0.0
        val maxPrecipRate = window.maxOfOrNull { it.precipMm } ?: 0.0
        val maxCape = window.mapNotNull { it.capeJkg }.maxOrNull() ?: 0.0
        val minVisM = window.mapNotNull { it.visibilityM }.minOrNull()
        val minApparent = window.minOfOrNull { it.apparentTempC } ?: 0.0
        val maxApparent = window.maxOfOrNull { it.apparentTempC } ?: 0.0

        val freezingMin = window.mapNotNull { it.freezingLevelMinM ?: it.freezingLevelM }.minOrNull()?.roundToInt()
        val freezingMax = window.mapNotNull { it.freezingLevelMaxM ?: it.freezingLevelM }.maxOrNull()?.roundToInt()
        val freezingRange = if (freezingMin != null && freezingMax != null) freezingMin..freezingMax else null

        val snowlineMin = window.mapNotNull { it.snowlineM }.minOrNull()
        val snowlineMax = window.mapNotNull { it.snowlineM }.maxOrNull()
        val snowlineRange = if (snowlineMin != null && snowlineMax != null) snowlineMin..snowlineMax else null

        val avalanche = resolveAvalanche(officialBulletin, totalSnow24h, maxSnowDepthM, maxGust)

        val risks = buildList {
            if (isWinterRelevant(activity) || maxSnowDepthM >= 0.1 || totalSnow24h >= 1.0) {
                add(buildAvalancheRisk(avalanche))
            }
            add(buildSnowlineRisk(target.peakElevationM, snowlineRange, freezingRange, totalSnow24h))
            add(buildBlizzardRisk(maxSnowRate, totalSnow24h, maxGust, minVisM))
            add(buildWindRisk(activity, maxGust, maxWind80, effectiveWind))
            add(buildStormRisk(activity, maxPrecipRate, maxCape))
            add(buildThermalRisk(activity, minApparent, maxApparent))
            if (minVisM != null) {
                add(buildVisibilityRisk(activity, minVisM))
            }
        }.sortedByDescending { it.level.priority }

        val overall = risks.maxOfOrNull { it.level } ?: RiskLevel.LOW
        val models = window.flatMap { it.modelsUsed }.distinct().sorted()
        val summary = when (overall) {
            RiskLevel.EXTREME -> "Condizioni critiche per ${activity.label}. Sconsigliata l'uscita in quota."
            RiskLevel.HIGH -> "Rischi elevati previsti per ${activity.label}. Valutare rinvio o percorso alternativo."
            RiskLevel.MODERATE -> "Condizioni gestibili con cautela per ${activity.label}. Verificare i dettagli sotto."
            RiskLevel.LOW -> "Condizioni favorevoli per ${activity.label} nelle prossime 24 ore."
        }

        val (todayForecast, tomorrowForecast) = resolveMacroDays(target, activity, hourly, window)

        return ExcursionReport(
            target = target,
            activity = activity,
            overallLevel = overall,
            overallSummary = summary,
            risks = risks,
            avalanche = avalanche,
            hourly = hourly,
            snowlineRangeM = snowlineRange,
            freezingLevelRangeM = freezingRange,
            modelsContributing = models,
            fetchedAtEpochMs = nowEpochMs,
            tomorrow = tomorrowForecast,
            today = todayForecast
        )
    }

    internal fun buildDayMacroForecast(
        target: ExcursionTarget,
        activity: ExcursionActivity,
        hourly: List<MountainHourlyConsensus>,
        targetDate: LocalDate
    ): ExcursionTomorrowForecast? {
        val dateIso = targetDate.toString()
        val dayHours = hourly.filter { it.timeIso.startsWith(dateIso) }
        if (dayHours.isEmpty()) return null

        val bands = ExcursionMacroSlot.entries.mapNotNull { slot ->
            val bandHours = dayHours.filter { hour ->
                val h = hour.timeIso.substringAfter('T', "").take(2).toIntOrNull()
                h != null && h in slot.startHour..slot.endHourInclusive
            }
            if (bandHours.isEmpty()) return@mapNotNull null
            buildTimeBand(target, activity, slot, bandHours)
        }
        if (bands.isEmpty()) return null

        val rawLabel = targetDate.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALIAN))
        val dateLabelIt = rawLabel.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(Locale.ITALIAN) else ch.toString()
        }

        return ExcursionTomorrowForecast(
            dateIso = dateIso,
            dateLabelIt = dateLabelIt,
            overallLevel = bands.maxOfOrNull { it.riskLevel } ?: RiskLevel.LOW,
            tempMinC = bands.minOf { it.tempMinC },
            tempMaxC = bands.maxOf { it.tempMaxC },
            totalPrecipMm = bands.sumOf { it.precipMm },
            totalSnowfallCm = bands.sumOf { it.snowfallCm },
            maxGustKmh = bands.maxOf { it.gustMaxKmh },
            bands = bands
        )
    }

    private fun buildTimeBand(
        target: ExcursionTarget,
        activity: ExcursionActivity,
        slot: ExcursionMacroSlot,
        bandHours: List<MountainHourlyConsensus>
    ): ExcursionTimeBandForecast {
        val tempMin = bandHours.minOf { it.tempC }
        val tempMax = bandHours.maxOf { it.tempC }
        val apparentMin = bandHours.minOf { it.apparentTempC }
        val apparentMax = bandHours.maxOf { it.apparentTempC }
        val precipSum = bandHours.sumOf { it.precipMm }
        val snowSum = bandHours.sumOf { it.snowfallCm }
        val maxSnowRate = bandHours.maxOf { it.snowfallCm }
        val maxPrecipRate = bandHours.maxOf { it.precipMm }
        val maxCape = bandHours.mapNotNull { it.capeJkg }.maxOrNull() ?: 0.0
        val minVisM = bandHours.mapNotNull { it.visibilityM }.minOrNull()
        val windMax = bandHours.maxOf { it.windSpeed10mKmh }
        val gustMax = bandHours.maxOf { it.windGusts10mKmh }
        val wind80Max = bandHours.mapNotNull { it.windSpeed80mKmh }.maxOrNull()
        val effectiveWind = max(gustMax, wind80Max ?: 0.0)
        val freezingValues = bandHours.mapNotNull { it.freezingLevelM }
        val freezingAvg = if (freezingValues.isNotEmpty()) freezingValues.average().roundToInt() else null
        val snowlineMin = bandHours.mapNotNull { it.snowlineM }.minOrNull()
        val cloudAvg = bandHours.map { it.cloudCoverPercent }.average().roundToInt()

        val freezingRange = if (freezingValues.isNotEmpty()) {
            freezingValues.min().roundToInt()..freezingValues.max().roundToInt()
        } else {
            null
        }
        val snowlineValues = bandHours.mapNotNull { it.snowlineM }
        val snowlineRange = if (snowlineValues.isNotEmpty()) {
            snowlineValues.min()..snowlineValues.max()
        } else {
            null
        }

        val bandRisks = buildList {
            add(buildBlizzardRisk(maxSnowRate, snowSum, gustMax, minVisM))
            add(buildWindRisk(activity, gustMax, wind80Max ?: 0.0, effectiveWind))
            add(buildStormRisk(activity, maxPrecipRate, maxCape))
            add(buildThermalRisk(activity, apparentMin, apparentMax))
            if (minVisM != null) {
                add(buildVisibilityRisk(activity, minVisM))
            }
            add(buildSnowlineRisk(target.peakElevationM, snowlineRange, freezingRange, snowSum))
        }
        val topRisk = bandRisks.maxByOrNull { it.level.priority }
        val riskLevel = topRisk?.level ?: RiskLevel.LOW
        val riskHighlight = if (riskLevel.priority >= RiskLevel.MODERATE.priority && topRisk != null) {
            formatBandHighlight(topRisk, gustMax, snowSum, maxCape, apparentMin, minVisM, snowlineMin)
        } else {
            null
        }

        val weatherCode = resolveBandWeatherCode(bandHours, precipSum, snowSum, cloudAvg)
        return ExcursionTimeBandForecast(
            slot = slot,
            weatherCode = weatherCode,
            conditionLabel = WmoCodeMapper.descriptionIt(weatherCode),
            tempMinC = tempMin,
            tempMaxC = tempMax,
            apparentMinC = apparentMin,
            precipMm = precipSum,
            snowfallCm = snowSum,
            windMaxKmh = windMax,
            gustMaxKmh = gustMax,
            wind80mMaxKmh = wind80Max,
            freezingLevelM = freezingAvg,
            snowlineM = snowlineMin,
            cloudCoverPercent = cloudAvg,
            riskLevel = riskLevel,
            riskHighlight = riskHighlight,
            hours = bandHours
        )
    }

    private fun buildAvalancheRisk(bulletin: AvalancheBulletin): RiskItem {
        val level = when (bulletin.dangerLevel) {
            1 -> RiskLevel.LOW
            2 -> RiskLevel.MODERATE
            3 -> RiskLevel.HIGH
            4, 5 -> RiskLevel.EXTREME
            else -> if (bulletin.estimatedNotice?.contains("elevata") == true) {
                RiskLevel.HIGH
            } else if (bulletin.estimatedNotice?.contains("moderata") == true) {
                RiskLevel.MODERATE
            } else {
                RiskLevel.LOW
            }
        }
        val value = if (bulletin.isOfficial && bulletin.dangerLevel != null) {
            "Grado ${bulletin.dangerLevel} · ${bulletin.dangerLabel}"
        } else {
            "Nessun bollettino ufficiale"
        }
        return RiskItem(
            id = "avalanche",
            scaleId = ExpertScaleId.AVALANCHE_EAWS,
            title = "Rischio valanghe",
            level = level,
            primaryValue = value,
            detail = bulletin.estimatedNotice ?: bulletin.summary,
            modelNote = bulletin.sourceName
        )
    }

    private fun buildSnowlineRisk(
        peakElevM: Int,
        snowline: IntRange?,
        freezing: IntRange?,
        snow24hCm: Double
    ): RiskItem {
        val snowText = if (snowline != null) "${snowline.first}–${snowline.last} m" else "N/D"
        val freezeText = if (freezing != null) "${freezing.first}–${freezing.last} m" else "N/D"
        val level = when {
            snowline != null && peakElevM >= snowline.first && snow24hCm >= 5.0 -> RiskLevel.HIGH
            snowline != null && peakElevM >= snowline.first && snow24hCm >= 1.0 -> RiskLevel.MODERATE
            freezing != null && peakElevM >= freezing.first -> RiskLevel.MODERATE
            else -> RiskLevel.LOW
        }
        return RiskItem(
            id = "snowline",
            scaleId = ExpertScaleId.SNOWLINE_FREEZING,
            title = "Quota neve e zero termico",
            level = level,
            primaryValue = "Neve $snowText",
            detail = "Zero termico: $freezeText · Quota target: $peakElevM m",
            modelNote = "ICON-CH1 · ICON-2I · ICON-D2 · ECMWF · GFS"
        )
    }

    private fun buildBlizzardRisk(
        maxSnowRate: Double,
        totalSnow24h: Double,
        maxGustKmh: Double,
        minVisM: Double?
    ): RiskItem {
        val visCrit = minVisM != null && minVisM < 300.0
        val level = when {
            (maxSnowRate >= 2.0 && maxGustKmh >= 50.0) || (maxSnowRate >= 1.0 && visCrit && maxGustKmh >= 40.0) ->
                RiskLevel.EXTREME
            (maxSnowRate >= 1.0 && maxGustKmh >= 35.0) || (totalSnow24h >= 10.0 && maxGustKmh >= 35.0) ->
                RiskLevel.HIGH
            maxSnowRate >= 0.5 || (totalSnow24h >= 3.0 && maxGustKmh >= 25.0) ->
                RiskLevel.MODERATE
            else -> RiskLevel.LOW
        }
        return RiskItem(
            id = "blizzard",
            scaleId = ExpertScaleId.BLIZZARD_WHITEOUT,
            title = "Rischio bufera / whiteout",
            level = level,
            primaryValue = "${String.format(Locale.US, "%.1f", totalSnow24h)} cm / 24h",
            detail = "Picco ${String.format(Locale.US, "%.1f", maxSnowRate)} cm/h · Raffiche ${maxGustKmh.roundToInt()} km/h",
            modelNote = "Combinazione neve + raffiche + visibilità"
        )
    }

    private fun buildWindRisk(
        activity: ExcursionActivity,
        maxGust: Double,
        maxWind80: Double,
        effectiveWind: Double
    ): RiskItem {
        val (modT, highT, extT) = when (activity) {
            ExcursionActivity.ALPINISM, ExcursionActivity.PISTE_SKI -> Triple(30.0, 50.0, 70.0)
            ExcursionActivity.SKI_TOURING, ExcursionActivity.SNOWSHOEING, ExcursionActivity.MTB -> Triple(35.0, 55.0, 80.0)
            ExcursionActivity.TREKKING, ExcursionActivity.TRAIL_RUNNING -> Triple(40.0, 60.0, 85.0)
            ExcursionActivity.RUNNING -> Triple(45.0, 70.0, 95.0)
        }
        val level = when {
            effectiveWind >= extT -> RiskLevel.EXTREME
            effectiveWind >= highT -> RiskLevel.HIGH
            effectiveWind >= modT -> RiskLevel.MODERATE
            else -> RiskLevel.LOW
        }
        val bft = WindScales.beaufortForKmh(maxGust)
        val w80 = if (maxWind80 > 0.0) " · 80m: ${maxWind80.roundToInt()} km/h" else ""
        return RiskItem(
            id = "wind",
            scaleId = ExpertScaleId.BEAUFORT_WIND,
            title = "Vento forte e raffiche",
            level = level,
            primaryValue = "${maxGust.roundToInt()} km/h (Bft ${bft.force})",
            detail = "${bft.labelIt}$w80",
            modelNote = "Tutti i 6 modelli (10m) + 4 modelli (80m)"
        )
    }

    private fun buildStormRisk(
        activity: ExcursionActivity,
        maxPrecipRate: Double,
        maxCape: Double
    ): RiskItem {
        val strict = activity == ExcursionActivity.ALPINISM ||
            activity == ExcursionActivity.TREKKING ||
            activity == ExcursionActivity.TRAIL_RUNNING
        val level = when {
            maxCape >= 1500.0 || maxPrecipRate >= 10.0 -> RiskLevel.EXTREME
            maxCape >= (if (strict) 500.0 else 800.0) || maxPrecipRate >= 5.0 -> RiskLevel.HIGH
            maxCape >= 300.0 || maxPrecipRate >= 1.5 -> RiskLevel.MODERATE
            else -> RiskLevel.LOW
        }
        return RiskItem(
            id = "storm",
            scaleId = ExpertScaleId.CAPE_STORM,
            title = "Pioggia e temporali (CAPE)",
            level = level,
            primaryValue = "CAPE ${maxCape.roundToInt()} J/kg",
            detail = "Pioggia max ${String.format(Locale.US, "%.1f", maxPrecipRate)} mm/h",
            modelNote = "ICON-2I · ICON-CH1 · AROME · ICON-D2 · ECMWF · GFS"
        )
    }

    private fun buildThermalRisk(
        activity: ExcursionActivity,
        minApparent: Double,
        maxApparent: Double
    ): RiskItem {
        val heatSensitive = activity == ExcursionActivity.RUNNING ||
            activity == ExcursionActivity.TRAIL_RUNNING ||
            activity == ExcursionActivity.MTB
        val level = when {
            minApparent <= -20.0 -> RiskLevel.EXTREME
            minApparent <= -10.0 || (heatSensitive && maxApparent >= 34.0) -> RiskLevel.HIGH
            minApparent <= -3.0 || (heatSensitive && maxApparent >= 28.0) -> RiskLevel.MODERATE
            else -> RiskLevel.LOW
        }
        val label = if (heatSensitive && maxApparent >= 26.0) {
            "Percepita max ${maxApparent.roundToInt()} °C"
        } else {
            "Percepita min ${minApparent.roundToInt()} °C"
        }
        return RiskItem(
            id = "thermal",
            scaleId = ExpertScaleId.WIND_CHILL_HEAT,
            title = "Wind chill / stress termico",
            level = level,
            primaryValue = label,
            detail = "Escursione percepita ${minApparent.roundToInt()}° / ${maxApparent.roundToInt()}°",
            modelNote = "Media pesata temperatura apparente"
        )
    }

    private fun buildVisibilityRisk(activity: ExcursionActivity, minVisM: Double): RiskItem {
        val visKm = minVisM / 1000.0
        val label = if (minVisM < 1000.0) "${minVisM.roundToInt()} m" else "${String.format(Locale.US, "%.1f", visKm)} km"
        val strict = activity == ExcursionActivity.PISTE_SKI ||
            activity == ExcursionActivity.SKI_TOURING ||
            activity == ExcursionActivity.ALPINISM
        val level = when {
            minVisM < 150.0 -> RiskLevel.EXTREME
            minVisM < (if (strict) 500.0 else 300.0) -> RiskLevel.HIGH
            minVisM < 1500.0 -> RiskLevel.MODERATE
            else -> RiskLevel.LOW
        }
        return RiskItem(
            id = "visibility",
            scaleId = ExpertScaleId.VISIBILITY,
            title = "Visibilità / nebbia",
            level = level,
            primaryValue = label,
            detail = if (minVisM < 500.0) "Orientamento visivo critico." else "Riferimenti visivi generalmente leggibili.",
            modelNote = "GFS / copertura nuvolosa"
        )
    }

}

private fun isWinterRelevant(activity: ExcursionActivity): Boolean =
    activity == ExcursionActivity.SKI_TOURING ||
        activity == ExcursionActivity.PISTE_SKI ||
        activity == ExcursionActivity.SNOWSHOEING ||
        activity == ExcursionActivity.ALPINISM

private fun resolveAnchorDate(window: List<MountainHourlyConsensus>): LocalDate? {
    val iso = window.firstOrNull()?.timeIso?.take(10) ?: return null
    return runCatching { LocalDate.parse(iso) }.getOrNull()
}

private fun resolveMacroDays(
    target: ExcursionTarget,
    activity: ExcursionActivity,
    hourly: List<MountainHourlyConsensus>,
    window: List<MountainHourlyConsensus>
): Pair<ExcursionTomorrowForecast?, ExcursionTomorrowForecast?> {
    val anchorDate = resolveAnchorDate(window) ?: return null to null
    return ExcursionRiskEngine.buildDayMacroForecast(target, activity, hourly, anchorDate) to
        ExcursionRiskEngine.buildDayMacroForecast(target, activity, hourly, anchorDate.plusDays(1))
}

private fun resolveAvalanche(
    official: AvalancheBulletin?,
    snow24hCm: Double,
    snowDepthM: Double,
    maxGustKmh: Double
): AvalancheBulletin {
    if (official != null) return official
    val hasSnow = snowDepthM >= 0.15 || snow24hCm >= 5.0
    val estimate = if (hasSnow) {
        when {
            snow24hCm >= 25.0 || (snow24hCm >= 12.0 && maxGustKmh >= 40.0) ->
                "Stima nivo-meteo preliminare: attenzione elevata (accumuli freschi e/o trasporto eolico)."
            snow24hCm >= 8.0 || maxGustKmh >= 35.0 ->
                "Stima nivo-meteo preliminare: prudenza moderata per neve recente o vento."
            else ->
                "Stima nivo-meteo preliminare: nessuna criticità meteorologica immediata rilevata."
        }
    } else {
        null
    }
    return AvalancheBulletin(
        isOfficial = false,
        sourceName = "Bollettino ufficiale",
        regionName = "Fuori copertura o fuori stagione",
        dangerLevel = null,
        dangerLabel = "Non disponibile",
        summary = "Nessun bollettino ufficiale EAWS/AINEVA attivo per questa zona o stagione.",
        estimatedNotice = estimate
    )
}

private fun resolveBandWeatherCode(
    bandHours: List<MountainHourlyConsensus>,
    precipMm: Double,
    snowfallCm: Double,
    cloudAvg: Int
): Int {
    val codes = bandHours.map { it.weatherCode }
    val stormCode = codes.firstOrNull { WmoCodeMapper.isStorm(it) }
    val snowCode = codes.firstOrNull { WmoCodeMapper.isSnow(it) }
    val precipCode = codes.firstOrNull { WmoCodeMapper.isPrecipitation(it) }
    val fogCode = codes.firstOrNull { it == 45 || it == 48 }
    return when {
        stormCode != null -> stormCode
        snowCode != null && snowfallCm >= 0.1 -> snowCode
        snowfallCm >= 0.5 -> 73
        precipCode != null && precipMm >= 0.1 -> precipCode
        precipMm >= 0.5 -> 61
        fogCode != null -> fogCode
        cloudAvg >= 80 -> 3
        cloudAvg >= 45 -> 2
        cloudAvg >= 20 -> 1
        else -> 0
    }
}

private fun formatBandHighlight(
    topRisk: RiskItem,
    gustMax: Double,
    snowSum: Double,
    maxCape: Double,
    apparentMin: Double,
    minVisM: Double?,
    snowlineMin: Int?
): String = when (topRisk.id) {
    "wind" -> "Raffiche ${gustMax.roundToInt()} km/h"
    "blizzard" -> "Neve ${String.format(Locale.US, "%.1f", snowSum)} cm · ${gustMax.roundToInt()} km/h"
    "storm" -> if (maxCape >= 300.0) "Temporali · CAPE ${maxCape.roundToInt()} J/kg" else topRisk.detail
    "thermal" -> "Percepita ${apparentMin.roundToInt()}°C"
    "visibility" -> "Visibilità ${(minVisM ?: 0.0).roundToInt()} m"
    "snowline" -> if (snowlineMin != null) "Neve da $snowlineMin m" else topRisk.primaryValue
    else -> topRisk.primaryValue
}
