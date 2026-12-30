package it.franco.meteo.domain.excursion

import it.franco.meteo.domain.model.RiskLevel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

object ExcursionExtendedRiskCalculators {

    fun buildMudAndGroundRisk(
        activity: ExcursionActivity,
        past24hMm: Double,
        past72hMm: Double,
        dayPrecipMm: Double,
        regionalAlert: EmiliaRomagnaAlertSummary?
    ): RiskItem {
        val sensitive = activity in setOf(
            ExcursionActivity.MTB,
            ExcursionActivity.ROAD_GRAVEL_CYCLING,
            ExcursionActivity.TRAIL_RUNNING,
            ExcursionActivity.TREKKING
        )
        val effectiveRain = past72hMm + dayPrecipMm * 0.6
        val idroLevel = regionalAlert?.hazards?.get("idrogeologica")
        var level = when {
            effectiveRain >= (if (sensitive) 35.0 else 45.0) -> RiskLevel.EXTREME
            effectiveRain >= (if (sensitive) 20.0 else 30.0) -> RiskLevel.HIGH
            effectiveRain >= (if (sensitive) 10.0 else 18.0) -> RiskLevel.MODERATE
            else -> RiskLevel.LOW
        }
        when (idroLevel) {
            "red" -> level = RiskLevel.EXTREME
            "orange" -> if (level.priority < RiskLevel.HIGH.priority) level = RiskLevel.HIGH
            "yellow" -> if (level.priority < RiskLevel.MODERATE.priority) level = RiskLevel.MODERATE
        }
        val stateText = when (level) {
            RiskLevel.EXTREME -> "Terreno saturo / rischio frane o guadi."
            RiskLevel.HIGH -> "Fango elevato sui tratti argillosi."
            RiskLevel.MODERATE -> "Fondo umido e radici/rocce scivolose."
            RiskLevel.LOW -> "Fondo generalmente asciutto o compatto."
        }
        val erSuffix = if (idroLevel != null && idroLevel != "green") " · Allerta idrogeologica ER" else ""
        return RiskItem(
            id = "mud_72h",
            scaleId = ExpertScaleId.GROUND_MUD_RAIN_72H,
            title = "Terreno, fango e guadi (72h)",
            level = level,
            primaryValue = "${String.format(Locale.US, "%.1f", past72hMm)} mm / 72h",
            detail = "$stateText 24h passate: ${String.format(Locale.US, "%.1f", past24hMm)} mm$erSuffix",
            modelNote = "Open-Meteo past_days=3 + Allerta ER"
        )
    }

    fun buildRefreezeIceRisk(
        activity: ExcursionActivity,
        window: List<MountainHourlyConsensus>,
        past24hMm: Double,
        regionalAlert: EmiliaRomagnaAlertSummary?
    ): RiskItem {
        val nightHours = window.filter {
            val h = it.timeIso.substringAfter('T', "").take(2).toIntOrNull() ?: 12
            h in 0..8 || h >= 21
        }.ifEmpty { window }
        val minTemp = nightHours.minOfOrNull { it.tempC } ?: 5.0
        val maxRh = nightHours.maxOfOrNull { it.humidityPercent } ?: 50
        val hasWetSurface = past24hMm >= 0.8 || window.any { it.precipMm >= 0.3 || it.snowfallCm >= 0.2 } || maxRh >= 85
        val iceAlert = regionalAlert?.hazards?.get("ghiaccio_pioggia_gela")
        val strict = activity == ExcursionActivity.VIA_FERRATA_CLIMBING ||
            activity == ExcursionActivity.ALPINISM ||
            activity == ExcursionActivity.ROAD_GRAVEL_CYCLING

        val level = resolveRefreezeLevel(minTemp, hasWetSurface, iceAlert, strict)
        val label = when (level) {
            RiskLevel.EXTREME -> "Gelicidio / verglas critico"
            RiskLevel.HIGH -> "Verglas e ghiaccio probabili"
            RiskLevel.MODERATE -> "Rigelo mattutino possibile"
            RiskLevel.LOW -> "Assenza rigelo critico"
        }
        return RiskItem(
            id = "refreeze_ice",
            scaleId = ExpertScaleId.REFREEZE_ICE,
            title = "Rigelo e ghiaccio / verglas",
            level = level,
            primaryValue = label,
            detail = "T min notturna ${String.format(Locale.US, "%.1f", minTemp)} °C · UR max $maxRh%",
            modelNote = "Temperatura notturna + umidità + Allerta ER"
        )
    }

    fun buildDaylightRisk(
        departureHour: Int,
        estimatedDurationMin: Int,
        sunsetIso: String?,
        departureMinutes: Int? = null
    ): RiskItem? {
        if (estimatedDurationMin <= 0) return null
        val sunsetMin = parseIsoTimeToMinutes(sunsetIso) ?: return null
        val startMin = (departureMinutes ?: (departureHour * 60)).coerceIn(0, 1439)
        val endMin = startMin + estimatedDurationMin
        val margin = sunsetMin - endMin
        val level = when {
            margin < 0 -> RiskLevel.HIGH
            margin < 45 -> RiskLevel.MODERATE
            else -> RiskLevel.LOW
        }
        val primary = if (margin < 0) "Arrivo al buio ($margin min)" else "Margine +$margin min"
        val endLabel = GpxProfileEngine.formatMinutes(endMin)
        val sunLabel = GpxProfileEngine.formatMinutes(sunsetMin)
        return RiskItem(
            id = "daylight",
            scaleId = ExpertScaleId.DAYLIGHT_WINDOW,
            title = "Finestra di luce e tramonto",
            level = level,
            primaryValue = primary,
            detail = "Fine stimata $endLabel · Tramonto $sunLabel",
            modelNote = "Calcolo su orario partenza e passo sport"
        )
    }

    fun buildHeatThomUvRisk(
        activity: ExcursionActivity,
        window: List<MountainHourlyConsensus>,
        uvIndexMax: Double?
    ): RiskItem {
        val thomMax = window.maxOfOrNull { h ->
            h.tempC - 0.55 * (1.0 - 0.01 * h.humidityPercent) * (h.tempC - 14.5)
        } ?: 15.0
        val uv = uvIndexMax ?: 0.0
        val aerobic = activity in setOf(
            ExcursionActivity.RUNNING,
            ExcursionActivity.TRAIL_RUNNING,
            ExcursionActivity.MTB,
            ExcursionActivity.ROAD_GRAVEL_CYCLING
        )
        val level = when {
            thomMax >= 28.0 || uv >= 8.0 -> RiskLevel.HIGH
            thomMax >= (if (aerobic) 23.0 else 25.0) || uv >= 6.0 -> RiskLevel.MODERATE
            else -> RiskLevel.LOW
        }
        return RiskItem(
            id = "heat_thom_uv",
            scaleId = ExpertScaleId.HEAT_THOM_UV,
            title = "Calore (Thom) e indice UV",
            level = level,
            primaryValue = "UV ${String.format(Locale.US, "%.1f", uv)}",
            detail = "Indice Thom max ${String.format(Locale.US, "%.1f", thomMax)} · Comfort termico estivo",
            modelNote = "Formula biometeo ARPAE (Thom) + UV max"
        )
    }

    fun buildRegionalAlertRisk(alert: EmiliaRomagnaAlertSummary): RiskItem {
        val level = when (alert.maxSeverity) {
            "red" -> RiskLevel.EXTREME
            "orange" -> RiskLevel.HIGH
            "yellow" -> RiskLevel.MODERATE
            else -> RiskLevel.LOW
        }
        val activeHazards = alert.hazards.filter { it.value != "green" }.keys
        val primary = when (alert.maxSeverity) {
            "red" -> "Allerta Rossa (${alert.zoneCode})"
            "orange" -> "Allerta Arancione (${alert.zoneCode})"
            "yellow" -> "Allerta Gialla (${alert.zoneCode})"
            else -> "Verde · Nessuna allerta"
        }
        val detail = if (activeHazards.isNotEmpty()) {
            "Criticità: ${activeHazards.joinToString(", ")} · ${alert.zoneLabel}"
        } else {
            "${alert.zoneLabel} · Nessuna criticità attiva nel bollettino."
        }
        return RiskItem(
            id = "er_alerts",
            scaleId = ExpertScaleId.EMILIA_ROMAGNA_ALERTS,
            title = "Allerta Meteo ER",
            level = level,
            primaryValue = primary,
            detail = detail,
            modelNote = "allertameteo.regione.emilia-romagna.it"
        )
    }

    fun buildSpreadRisk(spread: ModelSpreadSummary): RiskItem {
        val spreadTxt = spread.tempSpreadC?.let { "±${String.format(Locale.US, "%.1f", it)} °C" } ?: "N/D"
        return RiskItem(
            id = "model_spread",
            scaleId = ExpertScaleId.MULTI_MODEL_CONSENSUS,
            title = "Affidabilità e spread modelli",
            level = spread.level,
            primaryValue = spreadTxt,
            detail = "${spread.reliabilityLabel} · ${spread.activeModelCount} modelli (${spread.highResModelCount} high-res)",
            modelNote = "Dispersione termica multi-modello"
        )
    }

    fun buildSevenDayOutlooks(
        target: ExcursionTarget,
        activity: ExcursionActivity,
        hourly: List<MountainHourlyConsensus>,
        anchorDate: LocalDate,
        buildDay: (ExcursionTarget, ExcursionActivity, List<MountainHourlyConsensus>, LocalDate) -> ExcursionTomorrowForecast?
    ): List<DayOutlookSummary> {
        val raw = (0L..6L).mapNotNull { offset ->
            val date = anchorDate.plusDays(offset)
            val macro = buildDay(target, activity, hourly, date) ?: return@mapNotNull null
            val dayHours = hourly.filter { it.timeIso.startsWith(date.toString()) }
            val highResCovered = dayHours.any { it.highResModelCount > 0 }
            val shortLabel = when (offset) {
                0L -> "Oggi"
                1L -> "Domani"
                else -> date.format(DateTimeFormatter.ofPattern("EEE", Locale.ITALIAN))
                    .replaceFirstChar { it.uppercase() }
            }
            val subLabel = date.format(DateTimeFormatter.ofPattern("d MMM", Locale.ITALIAN))
            val score = computeDayScore(macro, highResCovered)
            val note = buildDayNote(macro, highResCovered)
            DayOutlookSummary(
                dateIso = macro.dateIso,
                shortLabel = shortLabel,
                subLabel = subLabel,
                dateLabelIt = macro.dateLabelIt,
                overallLevel = macro.overallLevel,
                score = score,
                tempMinC = macro.tempMinC,
                tempMaxC = macro.tempMaxC,
                maxGustKmh = macro.maxGustKmh,
                totalPrecipMm = macro.totalPrecipMm,
                totalSnowfallCm = macro.totalSnowfallCm,
                highResCovered = highResCovered,
                isBestDay = false,
                summaryNote = note
            )
        }
        val bestIdx = raw.indices.maxByOrNull { raw[it].score }
        return raw.mapIndexed { idx, item -> item.copy(isBestDay = idx == bestIdx && item.score >= 50) }
    }

    private fun computeDayScore(macro: ExcursionTomorrowForecast, highResCovered: Boolean): Int {
        var score = 100
        score -= macro.overallLevel.priority * 24
        score -= (macro.maxGustKmh * 0.45).roundToInt()
        score -= (macro.totalPrecipMm * 2.5).roundToInt()
        score -= (macro.totalSnowfallCm * 1.8).roundToInt()
        if (highResCovered) score += 6
        return score.coerceIn(0, 100)
    }

    private fun buildDayNote(macro: ExcursionTomorrowForecast, highResCovered: Boolean): String {
        val precipNote = when {
            macro.totalSnowfallCm >= 2.0 -> "Neve ${String.format(Locale.US, "%.1f", macro.totalSnowfallCm)} cm"
            macro.totalPrecipMm >= 2.0 -> "Pioggia ${String.format(Locale.US, "%.1f", macro.totalPrecipMm)} mm"
            else -> "Prevalentemente asciutto"
        }
        val modelTag = if (highResCovered) "High-Res" else "ECMWF/GFS"
        return "$precipNote · Raffiche max ${macro.maxGustKmh.roundToInt()} km/h · $modelTag"
    }

    fun parseIsoTimeToMinutes(iso: String?): Int? {
        if (iso.isNullOrBlank()) return null
        val hhmm = iso.substringAfter('T', iso).take(5)
        val parts = hhmm.split(":")
        if (parts.size < 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return h * 60 + m
    }
}

private fun resolveRefreezeLevel(
    minTemp: Double,
    hasWetSurface: Boolean,
    iceAlert: String?,
    strict: Boolean
): RiskLevel {
    var level = when {
        iceAlert == "red" -> RiskLevel.EXTREME
        iceAlert == "orange" -> RiskLevel.HIGH
        minTemp <= -2.0 && hasWetSurface -> if (strict) RiskLevel.HIGH else RiskLevel.MODERATE
        minTemp <= 0.5 && hasWetSurface -> RiskLevel.MODERATE
        else -> RiskLevel.LOW
    }
    if (iceAlert == "yellow" && level.priority < RiskLevel.MODERATE.priority) {
        level = RiskLevel.MODERATE
    }
    return level
}
