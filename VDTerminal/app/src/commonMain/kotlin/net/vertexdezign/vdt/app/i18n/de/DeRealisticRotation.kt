package net.vertexdezign.vdt.app.i18n.de

import net.vertexdezign.vdt.app.i18n.RealisticRotationStrings

internal object DeRealisticRotation : RealisticRotationStrings {
  override val title = "Realistische Fruchtfolge"
  override val noFields = "Noch keine Felder mit Fruchtfolge"
  override val fieldsTitle = "Felder"
  override val unplanned = "Nicht geplant"
  override fun fields(count: Int) = if (count == 1) "1 Feld" else "$count Felder"
  override fun hectares(value: String) = "$value ha"

  override fun family(family: String) = when (family) {
    "CEREAL" -> "Getreide"
    "LEGUME" -> "Leguminose"
    "OILSEED" -> "Ölsaat"
    "ROOT" -> "Hackfrucht"
    "VEGETABLE" -> "Gemüse"
    "FORAGE" -> "Futterpflanze"
    "PSEUDOCEREAL" -> "Pseudogetreide"
    "AROMATIC" -> "Aromapflanze"
    "COVER" -> "Zwischenfrucht"
    "FALLOW" -> "Brache"
    else -> "Ohne Wertung"
  }

  override fun grade(status: String) = when (status) {
    "EXCELLENT" -> "Ausgezeichnet"
    "GOOD" -> "Gut"
    "FAIR" -> "Mittel"
    "POOR" -> "Schwach"
    "BAD" -> "Schlecht"
    "INCOMPLETE" -> "Unvollständig"
    else -> "Kein Plan"
  }

  override fun score(grade: String, score: Int) = "$grade · $score"

  override val gradeUnavailable = "Keine Bewertung"

  override val now = "Jetzt"
  override val bare = "Brachliegend"
  override val fallowYear = "Brachejahr"
  override val history = "Verlauf"
  override val noHistory = "Noch kein Verlauf"
  override val plan = "Plan"
  override val cover = "Zwischenfrucht"
  override fun year(index: Int) = "Jahr $index"
  override val none = "Keine"
  override val clearPlan = "Plan löschen"
  override val clearTitle = "Plan löschen?"
  override fun clearText(field: String) = "Fruchtfolge und Zwischenfrucht-Plan von $field werden entfernt."
  override val change = "ändern"

  override val adviceOutbreak = "Befall"
  override val adviceWarning = "Fruchtfolge-Konflikt"
  override val adviceReady = "Nach Plan"
  override val adviceFallow = "Brache"
  override val advicePlan = "Plan"
  override fun outbreak(disease: String, percent: Int, treatment: String) = "$disease mit $percent % Befall. $treatment"
  override val fallowNow = "Ein geplantes Ruhejahr: Krankheiten im Boden bekommen Zeit, abzuklingen."
  override fun nextCrop(crop: String, year: Int) = "Als Nächstes: $crop (Jahr $year)."
  override fun nextFallow(year: Int) = "Als Nächstes: ein Brachejahr (Jahr $year)."
  override fun afterCrop(after: String, next: String) = "Nach $after folgt $next."
  override fun conflict(next: String, what: String, missing: Int?, minimum: Int?): String {
    val gap = when {
      missing != null && minimum != null -> {
        val years = if (missing == 1) "Jahr" else "Jahre"
        " — es fehlen noch $missing $years (mindestens $minimum)"
      }

      else -> ""
    }
    return "$next bringt $what zu früh zurück$gap."
  }
  override val noPlan = "Für dieses Feld gibt es keinen Plan."
  override val adviceUnavailable = "Die Mod hat zu diesem Plan keine Empfehlung gegeben."
  override val noHistoryYet = "Noch keine Ernte erfasst, der Plan hat noch keinen Anfang."
  override val planIncomplete = "Der Plan ist unvollständig: Er braucht zwei Früchte ohne Lücke."
  override fun notInPlan(crop: String) = "$crop, die letzte Frucht, steht nicht im Plan."
  override fun ambiguous(crop: String) = "$crop steht mehrmals im Plan, der nächste Schritt ist unklar."
  override fun cropNotInPlan(crop: String) =
    "$crop steht nicht im Plan dieses Felds, der Plan nennt also keinen nächsten Schritt."
  override fun familyTip(family: String) = when (family) {
    "CEREAL" ->
      "Nach Getreide bringt eine Hülsenfrucht Stickstoff, eine Blattfrucht bremst Fusskrankheiten; zwei Jahre Pause."

    "LEGUME" ->
      "Nach einer Hülsenfrucht nutzt Getreide den Stickstoff; die nächste Hülsenfrucht sollte drei Jahre warten."

    "OILSEED" ->
      "Nach einer Ölsaat drei Jahre bis zur nächsten lassen, am besten Getreide und dann eine Hülsenfrucht."

    "ROOT" ->
      "Nach einer Hackfrucht vier Jahre bis zur nächsten warten; Getreide baut den Boden nach der späten Ernte auf."

    "VEGETABLE" ->
      "Nach Gemüse drei Jahre bis zur Wiederholung warten; Getreide ist eine saubere Pause."

    "FORAGE" ->
      "Nach Gras nutzt Getreide die unter der Grasnarbe aufgebaute Fruchtbarkeit und Struktur."

    "PSEUDOCEREAL" ->
      "Nach Pseudogetreide mit Durchwuchs in der Folgefrucht rechnen, und mit lockerem, erosionsanfälligem Boden."

    "AROMATIC" ->
      "Nach einer Aromapflanze fünf Jahre Pause einhalten; Mais oder Luzerne dazwischen sanieren den Boden."

    else -> ""
  }
  override fun pressure(disease: String, band: Int) = "$disease-Druck ist ${risk(band).lowercase()}."

  override val diseases = "Krankheit"
  override val noOutbreak = "Kein Befall"
  override fun severity(percent: Int) = "$percent %"
  override fun treatment(kind: String) = when (kind) {
    "FUNGICIDE" -> "Fungizid spritzen."
    "NEMATICIDE" -> "Nematizid spritzen."
    else -> "Dagegen hilft kein Mittel, nur die Fruchtfolge."
  }
  override fun risk(band: Int) = when (band) {
    3 -> "Hoch"
    2 -> "Mittel"
    1 -> "Gering"
    else -> "Keiner"
  }
  override val riskTitle = "Risiko"
  override val treatmentTitle = "Behandlung"
  override val fungicide = "Fungizid"
  override val nematicide = "Nematizid"
  override fun covered(percent: Int) = if (percent >= 95) "vollständig" else "$percent % behandelt"
  override fun periodsLeft(periods: Int) = if (periods == 1) "noch 1 Monat" else "noch $periods Monate"
  override val untilHarvest = "bis zur Ernte"

  override val nitrogen = "Stickstoff"
  override fun residue(next: Int, after: Int) = "Gibt $next kg N/ha an die nächste Frucht, $after an die übernächste"
  override fun plannedResidue(kg: Int) = "Plan liefert $kg kg N/ha"

  override val column = "Fruchtfolge"
  override fun outbreakShort(disease: String) = "Befall: $disease"
  override fun riskBadge(band: Int) = "Krankheitsrisiko ${risk(band).lowercase()}"
}
