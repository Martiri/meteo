package it.franco.meteo.domain.model

import java.util.Locale

/**
 * Maps WMO weather interpretation codes to Italian descriptions and categories.
 */
object WmoCodeMapper {

    fun descriptionIt(code: Int): String = when (code) {
        0 -> "Sereno"
        1 -> "Prevalentemente sereno"
        2 -> "Parzialmente nuvoloso"
        3 -> "Coperto"
        45, 48 -> "Nebbia"
        51, 53, 55 -> "Pioviggine"
        56, 57 -> "Pioviggine gelata"
        61 -> "Pioggia debole"
        63 -> "Pioggia moderata"
        65 -> "Pioggia forte"
        66, 67 -> "Pioggia gelata"
        71 -> "Neve debole"
        73 -> "Neve moderata"
        75 -> "Neve forte"
        77 -> "Granuli di neve"
        80 -> "Rovesci deboli"
        81 -> "Rovesci moderati"
        82 -> "Rovesci violenti"
        85, 86 -> "Rovesci di neve"
        95 -> "Temporale"
        96, 99 -> "Temporale con grandine"
        else -> "Variabile"
    }

    fun isPrecipitation(code: Int): Boolean = code in 51..67 || code in 71..86 || code in 95..99

    fun isStorm(code: Int): Boolean = code in 95..99

    fun isSnow(code: Int): Boolean = code in 71..77 || code in 85..86

    fun isFreezingPrecip(code: Int): Boolean = code in listOf(56, 57, 66, 67)

    fun formatHeroSubtitle(
        weatherCode: Int,
        precipProb: Int,
        precipMm: Double = 0.0,
        snowfallCm: Double = 0.0,
        temperatureC: Double? = null
    ): String {
        val desc = descriptionIt(weatherCode)
        if (precipProb < 15) return desc

        val snowContext = isSnow(weatherCode) ||
            snowfallCm >= 0.1 ||
            (!isPrecipitation(weatherCode) && temperatureC != null && temperatureC <= 1.0)

        val amountSuffix = when {
            snowContext && snowfallCm >= 0.1 ->
                " · ${String.format(Locale.ITALIAN, "%.1f", snowfallCm)} cm"
            !snowContext && precipMm >= 0.1 ->
                " · ${String.format(Locale.ITALIAN, "%.1f", precipMm)} mm"
            else -> ""
        }

        val probLabel = when {
            !isPrecipitation(weatherCode) && precipProb < 55 ->
                if (snowContext) "Possibile neve $precipProb%" else "Possibili piogge $precipProb%"
            snowContext -> "Neve $precipProb%"
            isStorm(weatherCode) -> "Temporale $precipProb%"
            else -> "Pioggia $precipProb%"
        }
        return "$desc · $probLabel$amountSuffix"
    }
}
