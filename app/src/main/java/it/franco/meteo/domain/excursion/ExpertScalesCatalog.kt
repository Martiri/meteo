package it.franco.meteo.domain.excursion

import androidx.compose.runtime.Immutable

enum class ExpertScaleId {
    AVALANCHE_EAWS,
    SNOWLINE_FREEZING,
    BLIZZARD_WHITEOUT,
    BEAUFORT_WIND,
    CAPE_STORM,
    WIND_CHILL_HEAT,
    VISIBILITY,
    MULTI_MODEL_CONSENSUS
}

@Immutable
data class ExpertScaleDoc(
    val id: ExpertScaleId,
    val title: String,
    val unit: String,
    val purpose: String,
    val levels: List<Pair<String, String>>,
    val practicalAdvice: String
)

object ExpertScalesCatalog {

    private val docs: Map<ExpertScaleId, ExpertScaleDoc> = mapOf(
        ExpertScaleId.AVALANCHE_EAWS to ExpertScaleDoc(
            id = ExpertScaleId.AVALANCHE_EAWS,
            title = "Scala Europea Pericolo Valanghe (EAWS)",
            unit = "Grado 1–5",
            purpose = "Standard ufficiale europeo (AINEVA, EUREGIO/ALBINA, SLF) che misura " +
                "la probabilità di distacco e la dimensione delle valanghe previste.",
            levels = listOf(
                "1 · Debole" to "Manto stabile. Distacchi possibili solo con forte sovraccarico su pochissimi pendii estremi.",
                "2 · Moderato" to "Manto moderatamente consolidato su alcuni pendii ripidi. Attenzione ai punti indicati nel bollettino.",
                "3 · Marcato" to "Manto da moderatamente a debolmente consolidato su molti pendii ripidi. Valanghe possibili anche con debole sovraccarico.",
                "4 · Forte" to "Manto instabile sulla maggior parte dei pendii ripidi. Probabili valanghe spontanee medie e grandi.",
                "5 · Molto forte" to "Manto estremamente instabile. Numerose valanghe spontanee molto grandi attese anche su terreno moderatamente ripido."
            ),
            practicalAdvice = "Il grado da solo non basta: controlla sempre fascia altimetrica critica, " +
                "esposizione e problemi valanghivi (lastroni da vento, neve fresca, strati deboli persistenti)."
        ),
        ExpertScaleId.SNOWLINE_FREEZING to ExpertScaleDoc(
            id = ExpertScaleId.SNOWLINE_FREEZING,
            title = "Zero Termico & Quota Neve",
            unit = "m s.l.m.",
            purpose = "Lo Zero Termico indica la quota in cui la temperatura dell'aria raggiunge 0 °C. " +
                "La quota neve durante le precipitazioni si colloca di norma 200–400 m più in basso.",
            levels = listOf(
                "Vetta > Zero Termico" to "Temperature sotto lo zero in quota: neve asciutta, rischio ghiaccio e verglas.",
                "Vetta tra Quota Neve e 0 °C" to "Zona di transizione: neve umida o pioggia mista a neve, manto appesantito.",
                "Vetta < Quota Neve" to "Precipitazioni prevalentemente liquide anche nel punto più alto del percorso."
            ),
            practicalAdvice = "Confronta l'intervallo min–max tra i modelli con la tua quota vetta: " +
                "uno spread ampio (> 300 m) segnala incertezza sulla quota neve."
        ),
        ExpertScaleId.BLIZZARD_WHITEOUT to ExpertScaleDoc(
            id = ExpertScaleId.BLIZZARD_WHITEOUT,
            title = "Rischio Bufera di Neve & Whiteout",
            unit = "Indice combinato",
            purpose = "Combina intensità delle nevicate (cm/h), raffiche di vento (km/h) e visibilità (m) " +
                "per stimare condizioni di perdita di orientamento e forte stress termico.",
            levels = listOf(
                "Basso" to "Neve debole o assente, vento contenuto e buona leggibilità del terreno.",
                "Moderato" to "Nevicata moderata o vento di trasporto: visibilità in calo sui tratti esposti.",
                "Elevato" to "Neve intensa con raffiche >= 40 km/h o visibilità < 300 m: orientamento difficile.",
                "Critico" to "Bufera attiva / whiteout: vento forte + neve abbondante + contrasto nullo tra cielo e suolo."
            ),
            practicalAdvice = "In caso di whiteout i riferimenti visivi spariscono: resta su itinerari tracciati o rinvia l'uscita in quota."
        ),
        ExpertScaleId.BEAUFORT_WIND to ExpertScaleDoc(
            id = ExpertScaleId.BEAUFORT_WIND,
            title = "Scala Beaufort & Vento in Quota (10m vs 80m)",
            unit = "Forza 0–12 · km/h",
            purpose = "Classifica l'intensità del vento dagli effetti pratici al suolo. " +
                "Il confronto 10m vs 80m mostra il wind shear su crinali e pendii esposti.",
            levels = listOf(
                "0–3 · Calma–Brezza (0–19 km/h)" to "Condizioni ottime per quasi tutte le attività all'aperto.",
                "4–5 · Moderato–Teso (20–38 km/h)" to "Vento percepibile su creste e in bicicletta; trasporto debole di neve soffice.",
                "6–7 · Fresco–Forte (39–61 km/h)" to "Equilibrio e camminata ostacolati in cresta; possibili rallentamenti agli impianti sciistici.",
                "8–9 · Burrasca (62–88 km/h)" to "Rischio elevato per alpinismo, creste e boschi; impianti spesso chiusi.",
                "10–12 · Tempesta–Uragano (>= 89 km/h)" to "Condizioni proibitive e pericolose per qualsiasi attività esposta."
            ),
            practicalAdvice = "Su crinali e cime fai riferimento alle raffiche e al vento a 80m: il valore medio a 10m sottostima spesso la spinta reale."
        ),
        ExpertScaleId.CAPE_STORM to ExpertScaleDoc(
            id = ExpertScaleId.CAPE_STORM,
            title = "Indice CAPE (Energia Convettiva Temporalesca)",
            unit = "J/kg",
            purpose = "Misura l'instabilità dell'atmosfera e la spinta disponibile per generare temporali, rovesci intensi, grandine e fulmini.",
            levels = listOf(
                "< 300 J/kg · Basso" to "Atmosfera stabile o debolmente instabile; rischio temporali molto contenuto.",
                "300–1000 J/kg · Moderato" to "Possibili rovesci pomeridiani e isolati temporali specie sui rilievi.",
                "1000–2000 J/kg · Elevato" to "Temporali organizzati probabili con forte attività elettrica e raffiche.",
                "> 2000 J/kg · Estremo" to "Elevato potenziale di temporali violenti, grandine e colpi di vento."
            ),
            practicalAdvice = "Su creste, ferrate e cime il rischio fulmini può presentarsi già con CAPE 300–600 J/kg se associato a pioggia convettiva."
        ),
        ExpertScaleId.WIND_CHILL_HEAT to ExpertScaleDoc(
            id = ExpertScaleId.WIND_CHILL_HEAT,
            title = "Temperatura Percepita (Wind Chill / Stress Termico)",
            unit = "°C",
            purpose = "Valuta l'effetto combinato di temperatura, vento e umidità sul corpo umano " +
                "(raffreddamento rapido con vento o affaticamento da caldo umido).",
            levels = listOf(
                "<= -20 °C · Critico" to "Rischio congelamento pelle esposta in 15–30 minuti.",
                "-19 a -5 °C · Freddo severo" to "Rischio ipotermia se si resta fermi o bagnati; strati antivento indispensabili.",
                "-4 a 25 °C · Comfort / Gestibile" to "Fascia ideale per la maggior parte delle attività sportive con abbigliamento adeguato.",
                "26–31 °C · Caldo" to "Aumento disidratazione e affaticamento durante sforzo aerobico.",
                ">= 32 °C · Stress termico" to "Rischio colpo di calore: idratarsi e ridurre intensità nelle ore centrali."
            ),
            practicalAdvice = "In montagna e in bici la discesa amplifica fortemente il raffreddamento da vento: porta sempre uno strato antivento."
        ),
        ExpertScaleId.VISIBILITY to ExpertScaleDoc(
            id = ExpertScaleId.VISIBILITY,
            title = "Visibilità Orizzontale",
            unit = "m / km",
            purpose = "Indica la distanza massima alla quale è possibile distinguere riferimenti " +
                "e ostacoli sul terreno (nebbia, nubi basse o precipitazioni intense).",
            levels = listOf(
                "< 100 m · Critica" to "Nebbia fitta o whiteout: impossibilità di orientarsi a vista.",
                "100–500 m · Scarsa" to "Orientamento difficile fuori sentiero o in campo aperto.",
                "500–2000 m · Ridotta" to "Contrasto attenuato; attenzione ai bivi e alla discesa.",
                ">= 2000 m · Buona" to "Buona leggibilità del terreno e dell'orizzonte."
            ),
            practicalAdvice = "Sulle piste da sci e nei boschi una visibilità sotto i 300 m nasconde avvallamenti e cambi di pendenza."
        ),
        ExpertScaleId.MULTI_MODEL_CONSENSUS to ExpertScaleDoc(
            id = ExpertScaleId.MULTI_MODEL_CONSENSUS,
            title = "Consenso Multi-Modello Specializzato",
            unit = "Media pesata & Spread",
            purpose = "Combina fino a 6 modelli gratuiti ad alta risoluzione per Alpi, Italia e scala globale " +
                "riducendo l'errore del singolo modello.",
            levels = listOf(
                "ICON-CH1 (1 km)" to "Peso massimo su neve, zero termico e rilievi alpini.",
                "ICON-2I (2.2 km)" to "Modello nazionale ItaliaMeteo/ARPAE per precipitazioni e temperature locali.",
                "ICON-D2 (2 km) & AROME (1.3 km)" to "Alta risoluzione per temporali (CAPE), raffiche e vento a 80m.",
                "ECMWF IFS & GFS" to "Copertura globale completa, visibilità e tendenza oltre 48–72 ore."
            ),
            practicalAdvice = "Quando i modelli concordano (spread basso) l'affidabilità è alta; con spread ampio prepara un piano B conservativo."
        )
    )

    fun get(id: ExpertScaleId): ExpertScaleDoc =
        docs[id] ?: docs.getValue(ExpertScaleId.MULTI_MODEL_CONSENSUS)
}
