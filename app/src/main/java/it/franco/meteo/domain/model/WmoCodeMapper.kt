package it.franco.meteo.domain.model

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
}
