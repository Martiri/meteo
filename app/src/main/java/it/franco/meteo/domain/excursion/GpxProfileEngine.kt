package it.franco.meteo.domain.excursion

import it.franco.meteo.domain.model.RiskLevel
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

data class AnchorForecastSeries(
    val anchor: GpxPoint,
    val hourly: List<MountainHourlyConsensus>
)

data class MultiDayProfileResult(
    val evaluations: List<GpxPointEvaluation>,
    val criticalPoints: List<GpxCriticalPoint>,
    val stageSummaries: List<StageEvaluationSummary>,
    val totalDurationMin: Int
)

data class MultiDayProfileConfig(
    val points: List<GpxPoint>,
    val stages: List<RouteStage>,
    val anchors: List<AnchorForecastSeries>,
    val dailyMetaByDate: Map<String, MountainDailyMeta>,
    val paceMultiplier: Double,
    val globalCustomAvgSpeedKmh: Double?,
    val activity: ExcursionActivity,
    val pastRain72hMm: Double
)

object GpxProfileEngine {

    private const val LAPSE_RATE_C_PER_100M = -0.65

    fun selectAnchorPoints(points: List<GpxPoint>, maxAnchors: Int = 6): List<GpxPoint> {
        if (points.size <= maxAnchors) return points
        val peakIdx = points.indices.maxByOrNull { points[it].elevationM } ?: 0
        val chosenIndices = linkedSetOf(0, points.lastIndex, peakIdx)
        val slots = (maxAnchors - chosenIndices.size).coerceAtLeast(0)
        if (slots > 0) {
            val stride = (points.lastIndex.toDouble()) / (slots + 1)
            for (k in 1..slots) {
                chosenIndices.add((k * stride).roundToInt().coerceIn(0, points.lastIndex))
            }
        }
        return chosenIndices.sorted().map { points[it] }
    }

    fun sportSpeedParams(activity: ExcursionActivity): Triple<Double, Double, Double> = when (activity) {
        ExcursionActivity.TREKKING -> Triple(3.9, 360.0, 1200.0)
        ExcursionActivity.VIA_FERRATA_CLIMBING -> Triple(3.0, 290.0, 1000.0)
        ExcursionActivity.ALPINISM -> Triple(2.8, 280.0, 950.0)
        ExcursionActivity.SKI_TOURING -> Triple(4.5, 380.0, 1800.0)
        ExcursionActivity.SNOWSHOEING -> Triple(3.0, 290.0, 1100.0)
        ExcursionActivity.TRAIL_RUNNING -> Triple(7.2, 680.0, 2000.0)
        ExcursionActivity.ROAD_GRAVEL_CYCLING -> Triple(15.5, 950.0, 3500.0)
        ExcursionActivity.MTB -> Triple(11.8, 760.0, 2800.0)
        ExcursionActivity.RUNNING -> Triple(8.6, 720.0, 2200.0)
        ExcursionActivity.PISTE_SKI -> Triple(10.0, 650.0, 3000.0)
    }

    fun computeCumulativeOffsetsMin(
        points: List<GpxPoint>,
        activity: ExcursionActivity,
        paceMultiplier: Double = 1.0,
        customAvgSpeedKmh: Double? = null
    ): List<Double> {
        if (points.isEmpty()) return emptyList()
        val (kmh, gainPerHour, dropPerHour) = sportSpeedParams(activity)
        val rawOffsets = mutableListOf(0.0)
        var acc = 0.0
        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val curr = points[i]
            val dd = max(0.0, curr.distanceKm - prev.distanceKm)
            val de = max(0, curr.elevationM - prev.elevationM)
            val drop = max(0, prev.elevationM - curr.elevationM)
            acc += (dd / kmh) * 60.0 + (de / gainPerHour) * 60.0 + (drop / dropPerHour) * 15.0
            rawOffsets.add(acc)
        }
        val rawTotalMin = rawOffsets.last()
        val totalDistKm = max(0.0, points.last().distanceKm - points.first().distanceKm)
        return if (customAvgSpeedKmh != null && customAvgSpeedKmh > 0.0 && rawTotalMin > 0.0 && totalDistKm > 0.0) {
            val safeSpeed = customAvgSpeedKmh.coerceIn(0.5, 60.0)
            val targetTotalMin = (totalDistKm / safeSpeed) * 60.0
            val factor = targetTotalMin / rawTotalMin
            rawOffsets.map { it * factor }
        } else {
            val safePace = paceMultiplier.coerceIn(0.6, 1.8)
            rawOffsets.map { it * safePace }
        }
    }

    fun defaultEffectiveAvgSpeedKmh(
        points: List<GpxPoint>,
        activity: ExcursionActivity,
        paceMultiplier: Double = 1.0
    ): Double {
        val fallback = sportSpeedParams(activity).first / paceMultiplier.coerceIn(0.6, 1.8)
        if (points.size < 2) return fallback
        val totalDistKm = max(0.0, points.last().distanceKm - points.first().distanceKm)
        val durationMin = estimateDurationMin(points, activity, paceMultiplier, customAvgSpeedKmh = null)
        if (totalDistKm <= 0.0 || durationMin <= 0) return fallback
        return (totalDistKm / (durationMin / 60.0)).coerceIn(0.5, 60.0)
    }

    fun estimateDurationMin(
        points: List<GpxPoint>,
        activity: ExcursionActivity,
        paceMultiplier: Double = 1.0,
        customAvgSpeedKmh: Double? = null
    ): Int = computeCumulativeOffsetsMin(points, activity, paceMultiplier, customAvgSpeedKmh).lastOrNull()?.roundToInt() ?: 0

    fun evaluateContinuousProfile(
        points: List<GpxPoint>,
        anchors: List<AnchorForecastSeries>,
        targetDateIso: String,
        departureHour: Int,
        paceMultiplier: Double,
        activity: ExcursionActivity,
        pastRain72hMm: Double,
        sunsetMinutesFromMidnight: Int?,
        customAvgSpeedKmh: Double? = null,
        departureMinutes: Int? = null
    ): Pair<List<GpxPointEvaluation>, List<GpxCriticalPoint>> {
        if (points.isEmpty() || anchors.isEmpty()) return emptyList<GpxPointEvaluation>() to emptyList()
        val offsets = computeCumulativeOffsetsMin(points, activity, paceMultiplier, customAvgSpeedKmh)
        val sortedAnchors = anchors.sortedBy { it.anchor.distanceKm }
        val startMin = (departureMinutes ?: (departureHour * 60)).coerceIn(0, 1439)

        val evaluations = points.mapIndexed { idx, pt ->
            val etaMin = startMin + offsets[idx].roundToInt()
            val targetHour = (etaMin / 60).coerceIn(0, 23)
            val bracket = findBracketAnchors(sortedAnchors, pt.distanceKm)
            val hLeft = pickHourForDate(bracket.left.hourly, targetDateIso, targetHour)
            val hRight = pickHourForDate(bracket.right.hourly, targetDateIso, targetHour)
            val ctx = PointEvalContext(
                idx = idx,
                pt = pt,
                etaMin = etaMin,
                bracket = bracket,
                hLeft = hLeft,
                hRight = hRight,
                activity = activity,
                pastRain72hMm = pastRain72hMm,
                sunsetMin = sunsetMinutesFromMidnight,
                dateIso = targetDateIso,
                stageIndex = null
            )
            evaluatePoint(ctx)
        }
        val criticals = findCriticalPoints(evaluations, points.last().distanceKm, sunsetMinutesFromMidnight)
        return evaluations to criticals
    }

    fun evaluateMultiDayProfile(config: MultiDayProfileConfig): MultiDayProfileResult {
        val points = config.points
        val sortedStages = config.stages.sortedBy { it.startKm }
        if (points.isEmpty() || sortedStages.isEmpty() || config.anchors.isEmpty()) {
            return MultiDayProfileResult(emptyList(), emptyList(), emptyList(), 0)
        }
        val sortedAnchors = config.anchors.sortedBy { it.anchor.distanceKm }
        val pointStageMap = points.indices.groupBy { idx ->
            val d = points[idx].distanceKm
            sortedStages.indexOfFirst { d <= it.endKm + 1e-3 }.takeIf { it >= 0 } ?: sortedStages.lastIndex
        }

        val allEvals = ArrayList<GpxPointEvaluation>(points.size)
        val stageSummaries = ArrayList<StageEvaluationSummary>(sortedStages.size)
        var totalDurationMin = 0

        sortedStages.forEachIndexed { stageIdx, stage ->
            val indices = pointStageMap[stageIdx].orEmpty()
            val stagePts = indices.map { points[it] }
            val sunsetMin = ExcursionExtendedRiskCalculators.parseIsoTimeToMinutes(
                config.dailyMetaByDate[stage.dateIso]?.sunsetIso
            )
            val stageSpeed = stage.customAvgSpeedKmh ?: config.globalCustomAvgSpeedKmh
            val stageOffsets = computeCumulativeOffsetsMin(
                points = stagePts,
                activity = config.activity,
                paceMultiplier = config.paceMultiplier,
                customAvgSpeedKmh = stageSpeed
            )
            val stageEvals = indices.mapIndexed { localIdx, globalIdx ->
                val pt = points[globalIdx]
                val etaMin = stage.effectiveDepartureMinutes + stageOffsets[localIdx].roundToInt()
                val targetHour = (etaMin / 60).coerceIn(0, 23)
                val bracket = findBracketAnchors(sortedAnchors, pt.distanceKm)
                val hLeft = pickHourForDate(bracket.left.hourly, stage.dateIso, targetHour)
                val hRight = pickHourForDate(bracket.right.hourly, stage.dateIso, targetHour)
                val ctx = PointEvalContext(
                    idx = globalIdx,
                    pt = pt,
                    etaMin = etaMin,
                    bracket = bracket,
                    hLeft = hLeft,
                    hRight = hRight,
                    activity = config.activity,
                    pastRain72hMm = config.pastRain72hMm,
                    sunsetMin = sunsetMin,
                    dateIso = stage.dateIso,
                    stageIndex = stageIdx
                )
                evaluatePoint(ctx)
            }
            allEvals.addAll(stageEvals)
            val durationMin = stageOffsets.lastOrNull()?.roundToInt() ?: 0
            totalDurationMin += durationMin
            stageSummaries.add(buildStageSummary(stage, stageIdx, stagePts, stageEvals, durationMin, sunsetMin))
        }

        val orderedEvals = allEvals.sortedBy { it.index }
        val criticals = findCriticalPoints(orderedEvals, points.last().distanceKm, sunsetMin = null)
        return MultiDayProfileResult(orderedEvals, criticals, stageSummaries, totalDurationMin)
    }

    fun formatMinutes(totalMin: Int): String {
        val m = ((totalMin % 1440) + 1440) % 1440
        return "${(m / 60).toString().padStart(2, '0')}:${(m % 60).toString().padStart(2, '0')}"
    }

    fun parseTimeToMinutes(raw: String): Int? {
        val cleaned = raw.trim().replace('.', ':')
        if (cleaned.isEmpty()) return null
        val (hour, minute) = when {
            ':' in cleaned -> {
                val parts = cleaned.split(':')
                if (parts.size != 2 || parts[0].isEmpty() || parts[1].isEmpty()) return null
                val h = parts[0].toIntOrNull() ?: return null
                val m = parts[1].toIntOrNull() ?: return null
                h to m
            }
            cleaned.length == 4 && cleaned.all { it.isDigit() } -> {
                cleaned.substring(0, 2).toInt() to cleaned.substring(2, 4).toInt()
            }
            cleaned.length in 1..2 && cleaned.all { it.isDigit() } -> {
                cleaned.toInt() to 0
            }
            else -> return null
        }
        return if (hour in 0..23 && minute in 0..59) hour * 60 + minute else null
    }
}

private const val LAPSE_RATE_C_PER_100M = -0.65

private data class AnchorBracket(
    val left: AnchorForecastSeries,
    val right: AnchorForecastSeries,
    val ratio: Double
)

private data class PointEvalContext(
    val idx: Int,
    val pt: GpxPoint,
    val etaMin: Int,
    val bracket: AnchorBracket,
    val hLeft: MountainHourlyConsensus?,
    val hRight: MountainHourlyConsensus?,
    val activity: ExcursionActivity,
    val pastRain72hMm: Double,
    val sunsetMin: Int?,
    val dateIso: String = "",
    val stageIndex: Int? = null
)

private data class PointRiskInput(
    val pt: GpxPoint,
    val etaMin: Int,
    val tempC: Double,
    val gustKmh: Double,
    val wind80m: Double?,
    val precipMm: Double,
    val snowCm: Double,
    val freezingM: Int?,
    val snowlineM: Int?,
    val visM: Double?,
    val cape: Double?,
    val activity: ExcursionActivity,
    val pastRain72hMm: Double,
    val sunsetMin: Int?
)

private fun evaluatePoint(ctx: PointEvalContext): GpxPointEvaluation {
    val ratio = ctx.bracket.ratio
    val aLeft = ctx.bracket.left.anchor
    val aRight = ctx.bracket.right.anchor
    val baseTemp = lerp(ctx.hLeft?.tempC, ctx.hRight?.tempC, ratio) ?: 0.0
    val baseApp = lerp(ctx.hLeft?.apparentTempC, ctx.hRight?.apparentTempC, ratio) ?: baseTemp
    val refElev = aLeft.elevationM + (aRight.elevationM - aLeft.elevationM) * ratio
    val delta100m = (ctx.pt.elevationM - refElev) / 100.0
    val tempC = baseTemp + delta100m * LAPSE_RATE_C_PER_100M
    val apparentC = baseApp + delta100m * LAPSE_RATE_C_PER_100M

    val wind10m = lerp(ctx.hLeft?.windSpeed10mKmh, ctx.hRight?.windSpeed10mKmh, ratio) ?: 0.0
    val gustKmh = lerp(ctx.hLeft?.windGusts10mKmh, ctx.hRight?.windGusts10mKmh, ratio) ?: wind10m
    val wind80m = lerp(ctx.hLeft?.windSpeed80mKmh, ctx.hRight?.windSpeed80mKmh, ratio)
    val precipMm = (lerp(ctx.hLeft?.precipMm, ctx.hRight?.precipMm, ratio) ?: 0.0).coerceAtLeast(0.0)
    val snowCm = (lerp(ctx.hLeft?.snowfallCm, ctx.hRight?.snowfallCm, ratio) ?: 0.0).coerceAtLeast(0.0)
    val freezingM = lerp(ctx.hLeft?.freezingLevelM, ctx.hRight?.freezingLevelM, ratio)?.roundToInt()
    val snowlineM = lerp(ctx.hLeft?.snowlineM?.toDouble(), ctx.hRight?.snowlineM?.toDouble(), ratio)?.roundToInt()
    val visM = lerp(ctx.hLeft?.visibilityM, ctx.hRight?.visibilityM, ratio)
    val cape = max(ctx.hLeft?.capeJkg ?: 0.0, ctx.hRight?.capeJkg ?: 0.0).takeIf { it > 0.0 }

    val riskInput = PointRiskInput(
        pt = ctx.pt,
        etaMin = ctx.etaMin,
        tempC = tempC,
        gustKmh = gustKmh,
        wind80m = wind80m,
        precipMm = precipMm,
        snowCm = snowCm,
        freezingM = freezingM,
        snowlineM = snowlineM,
        visM = visM,
        cape = cape,
        activity = ctx.activity,
        pastRain72hMm = ctx.pastRain72hMm,
        sunsetMin = ctx.sunsetMin
    )
    val (level, reason) = classifyPointRisk(riskInput)
    return GpxPointEvaluation(
        index = ctx.idx,
        point = ctx.pt,
        etaMinutesFromMidnight = ctx.etaMin,
        etaLabel = GpxProfileEngine.formatMinutes(ctx.etaMin),
        tempC = tempC,
        apparentTempC = apparentC,
        wind10mKmh = wind10m,
        gustKmh = gustKmh,
        wind80mKmh = wind80m,
        precipMm = precipMm,
        snowfallCm = snowCm,
        freezingLevelM = freezingM,
        snowlineM = snowlineM,
        visibilityM = visM,
        capeJkg = cape,
        level = level,
        reason = reason,
        dateIso = ctx.dateIso,
        stageIndex = ctx.stageIndex
    )
}

private fun buildStageSummary(
    stage: RouteStage,
    stageIndex: Int,
    stagePts: List<GpxPoint>,
    stageEvals: List<GpxPointEvaluation>,
    durationMin: Int,
    sunsetMin: Int?
): StageEvaluationSummary {
    var gain = 0
    var loss = 0
    for (i in 1 until stagePts.size) {
        val diff = stagePts[i].elevationM - stagePts[i - 1].elevationM
        if (diff > 0) gain += diff else loss -= diff
    }
    val distKm = (stage.endKm - stage.startKm).coerceAtLeast(0.0)
    val startMin = stage.effectiveDepartureMinutes
    val endMin = startMin + durationMin
    val worst = stageEvals.maxByOrNull { it.level.priority }
    val totalPrecip = stageEvals
        .groupBy { it.dateIso to (it.etaMinutesFromMidnight / 60) }
        .values
        .sumOf { slot -> slot.maxOfOrNull { it.precipMm } ?: 0.0 }

    return StageEvaluationSummary(
        stage = stage,
        stageIndex = stageIndex,
        distanceKm = distKm,
        elevationGainM = gain,
        elevationLossM = loss,
        estimatedDurationMin = durationMin,
        startEtaLabel = GpxProfileEngine.formatMinutes(startMin),
        endEtaLabel = GpxProfileEngine.formatMinutes(endMin),
        sunsetLabel = sunsetMin?.let { GpxProfileEngine.formatMinutes(it) },
        daylightMarginMin = sunsetMin?.minus(endMin),
        tempMinC = stageEvals.minOfOrNull { it.tempC } ?: 0.0,
        tempMaxC = stageEvals.maxOfOrNull { it.tempC } ?: 0.0,
        maxGustKmh = stageEvals.maxOfOrNull { it.gustKmh } ?: 0.0,
        totalPrecipMm = totalPrecip,
        overallLevel = worst?.level ?: RiskLevel.LOW,
        highlightReason = worst?.reason ?: "Condizioni regolari"
    )
}

private fun classifyPointRisk(input: PointRiskInput): Pair<RiskLevel, String> {
    val candidates = listOfNotNull(
        evaluateWindAndStormRisk(input),
        evaluateSurfaceAndLightRisk(input)
    )
    return candidates.maxByOrNull { it.first.priority }
        ?: (RiskLevel.LOW to "Condizioni regolari su questo tratto")
}

private fun windThresholdsFor(activity: ExcursionActivity): Pair<Double, Double> = when (activity) {
    ExcursionActivity.VIA_FERRATA_CLIMBING -> 28.0 to 45.0
    ExcursionActivity.ALPINISM, ExcursionActivity.PISTE_SKI -> 30.0 to 50.0
    ExcursionActivity.ROAD_GRAVEL_CYCLING -> 32.0 to 50.0
    else -> 38.0 to 58.0
}

private fun evaluateWindAndStormRisk(input: PointRiskInput): Pair<RiskLevel, String>? {
    val effWind = max(input.gustKmh, input.wind80m ?: 0.0)
    val (modW, highW) = windThresholdsFor(input.activity)
    var best: Pair<RiskLevel, String>? = null
    fun raise(lvl: RiskLevel, msg: String) {
        if (best == null || lvl.priority > best!!.first.priority) best = lvl to msg
    }
    if (effWind >= highW) raise(RiskLevel.HIGH, "Raffiche ${input.gustKmh.roundToInt()} km/h su tratto esposto")
    else if (effWind >= modW) raise(RiskLevel.MODERATE, "Vento sostenuto (${input.gustKmh.roundToInt()} km/h)")

    val capeVal = input.cape ?: 0.0
    if (capeVal >= 500.0) raise(RiskLevel.HIGH, "Fulmini/CAPE ${capeVal.roundToInt()} J/kg")
    else if (capeVal >= 300.0 && input.activity == ExcursionActivity.VIA_FERRATA_CLIMBING) {
        raise(RiskLevel.HIGH, "Rischio fulmini su ferrata (CAPE ${capeVal.roundToInt()})")
    }

    val visM = input.visM
    if (visM != null && visM < 350.0) raise(RiskLevel.HIGH, "Visibilità critica (${visM.roundToInt()} m)")
    else if (visM != null && visM < 1200.0) raise(RiskLevel.MODERATE, "Foschia / nubi basse (${visM.roundToInt()} m)")
    return best
}

private fun evaluateSurfaceAndLightRisk(input: PointRiskInput): Pair<RiskLevel, String>? {
    var best: Pair<RiskLevel, String>? = null
    fun raise(lvl: RiskLevel, msg: String) {
        if (best == null || lvl.priority > best!!.first.priority) best = lvl to msg
    }
    if (input.snowlineM != null && input.pt.elevationM >= input.snowlineM && (input.snowCm >= 0.4 || input.precipMm >= 0.4)) {
        raise(if (input.snowCm >= 1.5) RiskLevel.HIGH else RiskLevel.MODERATE, "Neve in quota (da ${input.snowlineM} m)")
    } else if (input.freezingM != null && input.pt.elevationM >= input.freezingM && (input.precipMm >= 0.2 || input.tempC <= 0.5)) {
        raise(RiskLevel.MODERATE, "Sopra zero termico · rischio ghiaccio")
    }

    val mudSensitive = input.activity in setOf(
        ExcursionActivity.MTB,
        ExcursionActivity.ROAD_GRAVEL_CYCLING,
        ExcursionActivity.TRAIL_RUNNING,
        ExcursionActivity.TREKKING
    )
    if (mudSensitive && input.pastRain72hMm >= 20.0 && input.pt.slopePercent <= -7) {
        val mmStr = String.format(Locale.US, "%.0f", input.pastRain72hMm)
        raise(RiskLevel.MODERATE, "Discesa scivolosa · fango ($mmStr mm/72h)")
    }
    if (input.sunsetMin != null && input.etaMin >= input.sunsetMin) {
        raise(RiskLevel.HIGH, "Dopo il tramonto (${GpxProfileEngine.formatMinutes(input.sunsetMin)})")
    }
    return best
}

private fun findCriticalPoints(
    evals: List<GpxPointEvaluation>,
    totalDistKm: Double,
    sunsetMin: Int?
): List<GpxCriticalPoint> {
    if (evals.isEmpty()) return emptyList()
    val picks = mutableListOf<GpxCriticalPoint>()
    val minSpacing = max(0.6, totalDistKm * 0.1)

    fun addIfDistinct(ev: GpxPointEvaluation, kind: String, label: String, lvl: RiskLevel = ev.level) {
        if (picks.none { abs(it.distanceKm - ev.point.distanceKm) < minSpacing }) {
            picks.add(GpxCriticalPoint(ev.index, ev.point.distanceKm, ev.point.elevationM, kind, label, lvl))
        }
    }

    val maxGust = evals.maxByOrNull { it.gustKmh }
    if (maxGust != null && maxGust.gustKmh >= 30.0) {
        addIfDistinct(maxGust, "wind", "Raff. ${maxGust.gustKmh.roundToInt()} km/h", maxGust.level)
    }
    val freezeCross = evals.zipWithNext().firstOrNull { (a, b) ->
        val fl = b.freezingLevelM ?: return@firstOrNull false
        a.point.elevationM < fl && b.point.elevationM >= fl
    }?.second
    if (freezeCross != null) {
        addIfDistinct(freezeCross, "ice", "0°C ${freezeCross.freezingLevelM} m", RiskLevel.MODERATE)
    }
    val worstVis = evals.filter { it.visibilityM != null }.minByOrNull { it.visibilityM ?: Double.MAX_VALUE }
    if (worstVis != null && (worstVis.visibilityM ?: 9999.0) < 1200.0) {
        addIfDistinct(worstVis, "vis", "Vis. ${worstVis.visibilityM?.roundToInt()} m", worstVis.level)
    }
    val darkPoint = if (sunsetMin != null) {
        evals.firstOrNull { it.etaMinutesFromMidnight >= sunsetMin }
    } else {
        evals.firstOrNull { it.reason.startsWith("Dopo il tramonto") }
    }
    if (darkPoint != null) {
        val label = if (sunsetMin != null) {
            "Buio ${GpxProfileEngine.formatMinutes(sunsetMin)}"
        } else {
            darkPoint.reason.substringBefore(")").replace("Dopo il tramonto (", "Buio ")
        }
        addIfDistinct(darkPoint, "dark", label, RiskLevel.HIGH)
    }
    return picks.take(4)
}

private fun findBracketAnchors(
    sorted: List<AnchorForecastSeries>,
    distKm: Double
): AnchorBracket {
    if (sorted.size == 1 || distKm <= sorted.first().anchor.distanceKm) {
        return AnchorBracket(sorted.first(), sorted.first(), 0.0)
    }
    if (distKm >= sorted.last().anchor.distanceKm) {
        return AnchorBracket(sorted.last(), sorted.last(), 0.0)
    }
    for (i in 0 until sorted.lastIndex) {
        val l = sorted[i]
        val r = sorted[i + 1]
        if (distKm in l.anchor.distanceKm..r.anchor.distanceKm) {
            val span = (r.anchor.distanceKm - l.anchor.distanceKm).coerceAtLeast(0.001)
            return AnchorBracket(l, r, (distKm - l.anchor.distanceKm) / span)
        }
    }
    return AnchorBracket(sorted.last(), sorted.last(), 0.0)
}

private fun pickHourForDate(
    hourly: List<MountainHourlyConsensus>,
    dateIso: String,
    hour: Int
): MountainHourlyConsensus? {
    val hh = hour.toString().padStart(2, '0')
    val dayHours = hourly.filter { it.timeIso.startsWith(dateIso) }
    return dayHours.firstOrNull { it.timeIso.substringAfter('T', "").startsWith(hh) }
        ?: dayHours.minByOrNull { abs((it.timeIso.substringAfter('T', "").take(2).toIntOrNull() ?: 12) - hour) }
        ?: hourly.firstOrNull()
}

private fun lerp(a: Double?, b: Double?, ratio: Double): Double? = when {
    a != null && b != null -> a + (b - a) * ratio
    a != null -> a
    else -> b
}
