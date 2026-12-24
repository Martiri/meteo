package it.franco.meteo.domain.model

import androidx.compose.runtime.Immutable
import kotlin.math.roundToInt

enum class RiskLevel(val labelIt: String, val priority: Int) {
    LOW("Basso", 0),
    MODERATE("Moderato", 1),
    HIGH("Elevato", 2),
    EXTREME("Critico", 3)
}

@Immutable
data class BeaufortInfo(
    val force: Int,
    val labelIt: String,
    val rangeKmh: String,
    val effectsIt: String,
    val severity: RiskLevel
)

@Immutable
data class WindAlertSummary(
    val title: String,
    val description: String,
    val severity: RiskLevel,
    val isOfficial: Boolean
)

object WindScales {

    private val WIND_KEYWORDS = listOf("vento", "burrasca", "raffic", "wind", "gale", "storm")

    fun beaufortForKmh(kmh: Double): BeaufortInfo = when {
        kmh < 1.0 -> BeaufortInfo(0, "Calma", "< 1 km/h", "Aria immobile, fumo sale verticale.", RiskLevel.LOW)
        kmh < 6.0 -> BeaufortInfo(1, "Bava di vento", "1–5 km/h", "Direzione percepibile solo dal fumo.", RiskLevel.LOW)
        kmh < 12.0 -> BeaufortInfo(2, "Brezza leggera", "6–11 km/h", "Si sente sul viso, foglie frusciano.", RiskLevel.LOW)
        kmh < 20.0 -> BeaufortInfo(3, "Brezza tesa", "12–19 km/h", "Foglie e rametti in movimento costante.", RiskLevel.LOW)
        kmh < 29.0 -> BeaufortInfo(4, "Vento moderato", "20–28 km/h", "Solleva polvere, muove piccoli rami.", RiskLevel.LOW)
        kmh < 39.0 -> BeaufortInfo(5, "Vento teso", "29–38 km/h", "Piccoli alberi oscillano; percepibile in cresta.", RiskLevel.MODERATE)
        kmh < 50.0 -> BeaufortInfo(6, "Vento fresco", "39–49 km/h", "Rami grossi in movimento; fatica controvento.", RiskLevel.MODERATE)
        kmh < 62.0 -> BeaufortInfo(7, "Vento forte", "50–61 km/h", "Difficoltà a camminare controvento; alberi piegati.", RiskLevel.HIGH)
        kmh < 75.0 -> BeaufortInfo(8, "Burrasca", "62–74 km/h", "Rami spezzati, esposizione in cresta pericolosa.", RiskLevel.HIGH)
        kmh < 89.0 -> BeaufortInfo(9, "Burrasca forte", "75–88 km/h", "Danni lievi a strutture, rischio caduta oggetti.", RiskLevel.HIGH)
        kmh < 103.0 -> BeaufortInfo(10, "Tempesta", "89–102 km/h", "Alberi sradicati, condizioni proibitive all'aperto.", RiskLevel.EXTREME)
        kmh < 118.0 -> BeaufortInfo(11, "Tempesta violenta", "103–117 km/h", "Danni estesi, impianti e viabilità interrotti.", RiskLevel.EXTREME)
        else -> BeaufortInfo(12, "Uragano", "≥ 118 km/h", "Condizioni estreme e altamente pericolose.", RiskLevel.EXTREME)
    }

    fun windAlertForGusts(maxGustKmh: Double): WindAlertSummary? = when {
        maxGustKmh >= 100.0 -> WindAlertSummary(
            title = "Allerta raffiche estreme (${maxGustKmh.roundToInt()} km/h)",
            description = "Previste raffiche di tempesta nelle prossime 48 ore. Evitare crinali, boschi e attività esposte.",
            severity = RiskLevel.EXTREME,
            isOfficial = false
        )
        maxGustKmh >= 75.0 -> WindAlertSummary(
            title = "Raffiche molto forti (${maxGustKmh.roundToInt()} km/h)",
            description = "Condizioni di burrasca forte attese nelle prossime 48 ore. Possibili disagi a impianti e spostamenti.",
            severity = RiskLevel.HIGH,
            isOfficial = false
        )
        maxGustKmh >= 50.0 -> WindAlertSummary(
            title = "Raffiche sostenute (${maxGustKmh.roundToInt()} km/h)",
            description = "Vento forte atteso nelle prossime 48 ore. Prestare attenzione in zone aperte e in quota.",
            severity = RiskLevel.MODERATE,
            isOfficial = false
        )
        else -> null
    }

    fun collectWindAlerts(
        officialAlerts: List<WeatherAlert>,
        upcomingHours: List<HourlyForecast>
    ): List<WindAlertSummary> {
        val result = mutableListOf<WindAlertSummary>()
        for (alert in officialAlerts) {
            val text = "${alert.title} ${alert.event} ${alert.description}".lowercase()
            if (WIND_KEYWORDS.any { text.contains(it) }) {
                val risk = when (alert.severity) {
                    AlertSeverity.RED -> RiskLevel.EXTREME
                    AlertSeverity.ORANGE -> RiskLevel.HIGH
                    AlertSeverity.YELLOW -> RiskLevel.MODERATE
                    AlertSeverity.UNKNOWN -> RiskLevel.MODERATE
                }
                result.add(
                    WindAlertSummary(
                        title = alert.title,
                        description = alert.description.ifBlank { alert.areaDesc },
                        severity = risk,
                        isOfficial = true
                    )
                )
            }
        }
        val maxGust = upcomingHours.take(48).maxOfOrNull { it.windGustsKmh } ?: 0.0
        windAlertForGusts(maxGust)?.let { result.add(it) }
        return result.sortedByDescending { it.severity.priority }
    }
}
