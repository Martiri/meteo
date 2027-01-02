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
    MULTI_MODEL_CONSENSUS,
    GROUND_MUD_RAIN_72H,
    REFREEZE_ICE,
    DAYLIGHT_WINDOW,
    HEAT_THOM_UV,
    EMILIA_ROMAGNA_ALERTS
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
            purpose = "Standard ufficiale europeo (Meteomont Carabinieri per Appennino ER/Toscana, " +
                "AINEVA ed EUREGIO/ALBINA per le Alpi) che stima probabilità di distacco e dimensione valanghe.",
            levels = listOf(
                "1 · Debole" to "Manto stabile. Distacchi possibili solo con forte sovraccarico su pochissimi pendii estremi.",
                "2 · Moderato" to "Manto moderatamente consolidato su alcuni pendii ripidi. Attenzione ai punti del bollettino.",
                "3 · Marcato" to "Manto debolmente consolidato su molti pendii ripidi. Valanghe possibili anche con debole sovraccarico.",
                "4 · Forte" to "Manto instabile sulla maggior parte dei pendii ripidi. Probabili valanghe spontanee medie e grandi.",
                "5 · Molto forte" to "Instabilità estrema. Numerose valanghe spontanee molto grandi anche su terreno moderato."
            ),
            practicalAdvice = "Applica la Regola 3×3 (CAI/Meteomont): controlla sempre fascia altimetrica critica, " +
                "esposizioni N/S, problemi valanghivi (lastroni da vento, neve bagnata, strati deboli) e stazione manuale vicina."
        ),
        ExpertScaleId.SNOWLINE_FREEZING to ExpertScaleDoc(
            id = ExpertScaleId.SNOWLINE_FREEZING,
            title = "Zero Termico & Quota Neve",
            unit = "m s.l.m.",
            purpose = "Lo Zero Termico indica la quota in cui l'aria raggiunge 0 °C. " +
                "Durante le precipitazioni la quota neve si colloca in genere 200–400 m più in basso.",
            levels = listOf(
                "Quota target > Zero Termico" to "Temperature sotto lo zero: neve asciutta, rischio ghiaccio e wind chill severo.",
                "Tra Quota Neve e 0 °C" to "Zona di transizione: neve umida, nevischio o pioggia ghiacciata.",
                "Quota target < Quota Neve" to "Precipitazioni liquide al suolo; verificare tenuta fango e guscio antipioggia."
            ),
            practicalAdvice = "Uno spread ampio (> 300 m) tra modelli segnala incertezza: prepara strati e ramponcini se la vetta è vicina alla fascia."
        ),
        ExpertScaleId.BLIZZARD_WHITEOUT to ExpertScaleDoc(
            id = ExpertScaleId.BLIZZARD_WHITEOUT,
            title = "Rischio Bufera di Neve & Whiteout",
            unit = "Indice combinato",
            purpose = "Combina intensità nevosa (cm/h), raffiche (km/h) e visibilità (m) " +
                "per individuare perdita di orientamento e rapido raffreddamento.",
            levels = listOf(
                "Basso" to "Neve debole o assente, vento contenuto e buona leggibilità del terreno.",
                "Moderato" to "Nevicata moderata o trasporto eolico: visibilità in calo sui tratti esposti.",
                "Elevato" to "Neve intensa con raffiche >= 35 km/h o visibilità < 300 m: orientamento difficile.",
                "Critico" to "Bufera attiva / whiteout: vento forte + neve abbondante + contrasto nullo."
            ),
            practicalAdvice = "In caso di whiteout i riferimenti visivi spariscono e l'elicottero di soccorso " +
                "non può operare: resta su tracciati sicuri o rinvia."
        ),
        ExpertScaleId.BEAUFORT_WIND to ExpertScaleDoc(
            id = ExpertScaleId.BEAUFORT_WIND,
            title = "Scala Beaufort & Vento (10m vs 80m)",
            unit = "Forza 0–12 · km/h",
            purpose = "Classifica l'intensità del vento e confronta 10 m con 80 m " +
                "per evidenziare il wind shear sui crinali appenninici, sulle creste alpine e nei tratti esposti in bici.",
            levels = listOf(
                "0–3 · Calma–Brezza (0–19 km/h)" to "Condizioni ottime per quasi tutte le attività all'aperto.",
                "4–5 · Moderato–Teso (20–38 km/h)" to "Vento sensibile su creste e laterale in bici; freddo percepito in aumento.",
                "6–7 · Fresco–Forte (39–61 km/h)" to "Equilibrio ostacolato in cresta e ferrata; possibili rallentamenti agli impianti.",
                "8–9 · Burrasca (62–88 km/h)" to "Pericolo caduta rami e raffiche violente su alpinismo, creste e bici.",
                "10–12 · Tempesta–Uragano (>= 89 km/h)" to "Condizioni proibitive e pericolose per qualsiasi attività esposta."
            ),
            practicalAdvice = "Su crinali, cime e ferrate fai sempre riferimento alle raffiche e al vento a 80 m, non alla sola media a 10 m."
        ),
        ExpertScaleId.CAPE_STORM to ExpertScaleDoc(
            id = ExpertScaleId.CAPE_STORM,
            title = "Pioggia & Temporali (CAPE)",
            unit = "J/kg · mm/h",
            purpose = "Misura l'energia convettiva disponibile per generare temporali, rovesci intensi, grandine e fulmini.",
            levels = listOf(
                "< 300 J/kg · Basso" to "Atmosfera stabile o debolmente instabile; rischio fulmini contenuto.",
                "300–500 J/kg · Moderato" to "Possibili rovesci pomeridiani specie sui rilievi appenninici e alpini.",
                "500–1500 J/kg · Elevato" to "Temporali organizzati probabili con attività elettrica e raffiche.",
                ">= 1500 J/kg · Estremo" to "Elevato potenziale di temporali violenti, grandine e colpi di vento."
            ),
            practicalAdvice = "Su vie ferrate, cavi metallici e creste il rischio fulmini inizia già " +
                "con CAPE 300–500 J/kg: anticipa la partenza e scendi prima."
        ),
        ExpertScaleId.WIND_CHILL_HEAT to ExpertScaleDoc(
            id = ExpertScaleId.WIND_CHILL_HEAT,
            title = "Wind Chill & Stress Termico",
            unit = "°C percepiti",
            purpose = "Valuta l'effetto combinato di temperatura, vento e umidità sul corpo umano " +
                "(prevenzione ipotermia CNSAS in quota e stress da caldo).",
            levels = listOf(
                "<= -20 °C · Critico" to "Rischio congelamento pelle esposta in 15–30 minuti.",
                "-19 a -5 °C · Freddo severo" to "Rischio ipotermia se si resta fermi o bagnati; strati antivento indispensabili.",
                "-4 a 25 °C · Comfort / Gestibile" to "Fascia ideale per quasi tutti gli sport con abbigliamento a strati.",
                "26–31 °C · Caldo" to "Aumento disidratazione durante sforzo aerobico.",
                ">= 32 °C · Stress termico" to "Rischio colpo di calore: idratarsi e ridurre intensità."
            ),
            practicalAdvice = "Porta sempre un guscio antivento e un ricambio asciutto: in sosta o in discesa in bici il vento moltiplica la perdita di calore."
        ),
        ExpertScaleId.VISIBILITY to ExpertScaleDoc(
            id = ExpertScaleId.VISIBILITY,
            title = "Visibilità Orizzontale & Nebbia",
            unit = "m / km",
            purpose = "Indica la distanza massima per distinguere segnavia CAI, bivi e ostacoli " +
                "in caso di nebbia appenninica, nubi basse o whiteout.",
            levels = listOf(
                "< 150 m · Critica" to "Nebbia fitta o whiteout: impossibilità di orientarsi a vista.",
                "150–500 m · Scarsa" to "Orientamento difficile fuori traccia e sulle creste.",
                "500–1500 m · Ridotta" to "Contrasto attenuato; attenzione ai bivi e alle discese.",
                ">= 1500 m · Buona" to "Buona leggibilità del terreno e dell'orizzonte."
            ),
            practicalAdvice = "Se scende sotto 1000 m tieni traccia GPX offline, batteria di scorta e bussola a portata di mano."
        ),
        ExpertScaleId.GROUND_MUD_RAIN_72H to ExpertScaleDoc(
            id = ExpertScaleId.GROUND_MUD_RAIN_72H,
            title = "Terreno, Fango & Guadi (24–72h)",
            unit = "mm cumulati passati",
            purpose = "Somma la pioggia caduta nelle ultime 24–72 ore (Open-Meteo past_days=3) " +
                "e la incrocia con eventuali allerte idrogeologiche ER per stimare fango argilloso, sassi scivolosi e portata torrenti.",
            levels = listOf(
                "< 10 mm / 72h · Basso" to "Fondo generalmente asciutto o compatto; buon grip per trekking, trail e bici.",
                "10–20 mm / 72h · Moderato" to "Tratti umidi e scivolosi nel bosco, su radici e rocce levigate.",
                "20–35 mm / 72h · Elevato" to "Fango profondo sui suoli argillosi (Colli Bolognesi / Via degli Dei) e guadi mossi.",
                "> 35 mm / 72h · Critico" to "Terreno saturo, rischio caduta sassi/frane e piene rapide nei corsi minori."
            ),
            practicalAdvice = "Su Colli Bolognesi e Appennino Emiliano le argille trattengono l'acqua per giorni: " +
                "scegli scarpe tassellate o copertoni da fango."
        ),
        ExpertScaleId.REFREEZE_ICE to ExpertScaleDoc(
            id = ExpertScaleId.REFREEZE_ICE,
            title = "Rigelo Notturno & Ghiaccio / Verglas",
            unit = "T min notturna + umidità",
            purpose = "Rileva il rischio di lastre invisibili (verglas), croste rigelate e ghiaccio di fusione " +
                "incrociando temperatura minima notturna, precipitazioni/umidità recente e allerta pioggia che gela.",
            levels = listOf(
                "Basso" to "Temperature notturne miti (> 1 °C) o fondo ben asciutto.",
                "Moderato" to "Rigelo mattutino probabile nei tratti in ombra, ponti e vallette fredde.",
                "Elevato" to "Gelo attivo dopo pioggia o neve umida: rischio scivolamento elevato su roccia e asfalto.",
                "Critico" to "Pioggia che gela / gelicidio o verglas diffuso su creste e vie ferrate."
            ),
            practicalAdvice = "Sui versanti Nord e nei canaloni il ghiaccio resiste fino a tarda mattina: " +
                "porta ramponcini o valuta orario di partenza più caldo."
        ),
        ExpertScaleId.DAYLIGHT_WINDOW to ExpertScaleDoc(
            id = ExpertScaleId.DAYLIGHT_WINDOW,
            title = "Finestra di Luce & Tramonto",
            unit = "minuti di margine",
            purpose = "Confronta l'orario stimato di fine percorso (partenza + durata sport-specifica) " +
                "con il tramonto astronomico locale della giornata selezionata.",
            levels = listOf(
                ">= 45 min · Buono" to "Rientro comodo con luce naturale piena.",
                "0–44 min · Stretto" to "Margine ridotto: un imprevisto porta al buio in bosco o in discesa.",
                "< 0 min · Critico" to "Arrivo previsto dopo il tramonto: lampada frontale obbligatoria."
            ),
            practicalAdvice = "In inverno e nei boschi fitti la luce utile cala 20–30 minuti prima del tramonto ufficiale."
        ),
        ExpertScaleId.HEAT_THOM_UV to ExpertScaleDoc(
            id = ExpertScaleId.HEAT_THOM_UV,
            title = "Indice di Calore (Thom) & UV",
            unit = "Indice Thom · UV 0–11+",
            purpose = "Combina temperatura e umidità secondo l'indice biometeo Thom (standard ARPAE Emilia-Romagna) " +
                "insieme al picco giornaliero di radiazione UV.",
            levels = listOf(
                "Thom < 21 / UV < 3" to "Comfort termico elevato; esposizione UV contenuta.",
                "Thom 21–24 / UV 3–5" to "Leggero disagio da caldo o UV moderati: protezione solare e sali.",
                "Thom 25–27 / UV 6–7" to "Disagio marcato sotto sforzo (Corsa, MTB, Gravel, Colli in estate).",
                "Thom >= 28 / UV >= 8" to "Stress termico severo: evitare le ore centrali e raddoppiare l'idratazione."
            ),
            practicalAdvice = "In quota i raggi UV aumentano circa del 10% ogni 1000 m e vengono riflessi fino all'80% sulla neve."
        ),
        ExpertScaleId.EMILIA_ROMAGNA_ALERTS to ExpertScaleDoc(
            id = ExpertScaleId.EMILIA_ROMAGNA_ALERTS,
            title = "Allerta Meteo Emilia-Romagna",
            unit = "Zone ufficiali A1–H2",
            purpose = "Integra i bollettini JSON ufficiali di allertameteo.regione.emilia-romagna.it " +
                "(idrogeologica/frane, idraulica, temporali, vento, neve, pioggia che gela e temperature estreme).",
            levels = listOf(
                "Verde" to "Nessuna criticità prevista nella sottozona selezionata.",
                "Gialla" to "Criticità localizzate: attenzione a torrenti, versanti franosi, vento e viabilità.",
                "Arancione" to "Fenomeni diffusi e intensi: evitare creste, boschi ventati e corsi d'acqua.",
                "Rossa" to "Pericolo molto elevato: rinviare qualsiasi uscita e seguire la Protezione Civile."
            ),
            practicalAdvice = "Bologna e Colli Bolognesi ricadono in Zona C2; l'Appennino Bolognese in C1; Cimone e Cusna in E1."
        ),
        ExpertScaleId.MULTI_MODEL_CONSENSUS to ExpertScaleDoc(
            id = ExpertScaleId.MULTI_MODEL_CONSENSUS,
            title = "Consenso & Spread Multi-Modello",
            unit = "7 modelli · ± °C",
            purpose = "Combina modelli ad alta risoluzione per Alpi/Italia e globali per ridurre l'errore del singolo Run " +
                "e quantificare l'affidabilità tramite dispersione termica (spread).",
            levels = listOf(
                "ICON-CH1 (1 km) & ICON-2I (2.2 km)" to "Peso massimo su Alpi, Appennino italiano, foehn, neve e zero termico.",
                "ICON-D2 (2 km) & AROME (1.3 km)" to "Alta risoluzione per temporali (CAPE), raffiche e vento a 80 m.",
                "ICON-EU (7 km)" to "Ponte europeo fino a 5 giorni oltre la fine dei modelli ad altissima risoluzione.",
                "ECMWF IFS & GFS" to "Copertura globale completa fino a 7–10 giorni e visibilità."
            ),
            practicalAdvice = "Spread (deviazione standard pesata) <= ±0.8 °C indica forte accordo tra modelli; " +
                "oltre ±1.6 °C (tipico dopo 4 giorni) prevedi un piano B."
        )
    )

    fun get(id: ExpertScaleId): ExpertScaleDoc =
        docs[id] ?: docs.getValue(ExpertScaleId.MULTI_MODEL_CONSENSUS)
}
