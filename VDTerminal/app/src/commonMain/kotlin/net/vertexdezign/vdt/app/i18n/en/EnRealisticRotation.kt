package net.vertexdezign.vdt.app.i18n.en

import net.vertexdezign.vdt.app.i18n.RealisticRotationStrings

internal object EnRealisticRotation : RealisticRotationStrings {
  override val title = "Realistic Crop Rotation"
  override val noFields = "No fields with a rotation yet"
  override val fieldsTitle = "Fields"
  override val unplanned = "Not planned"
  override fun fields(count: Int) = if (count == 1) "1 field" else "$count fields"
  override fun hectares(value: String) = "$value ha"

  override fun family(family: String) = when (family) {
    "CEREAL" -> "Cereal"
    "LEGUME" -> "Legume"
    "OILSEED" -> "Oilseed"
    "ROOT" -> "Root crop"
    "VEGETABLE" -> "Vegetable"
    "FORAGE" -> "Forage"
    "PSEUDOCEREAL" -> "Pseudocereal"
    "AROMATIC" -> "Aromatic"
    "COVER" -> "Cover crop"
    "FALLOW" -> "Fallow"
    else -> "Unrated"
  }

  override fun grade(status: String) = when (status) {
    "EXCELLENT" -> "Excellent"
    "GOOD" -> "Good"
    "FAIR" -> "Fair"
    "POOR" -> "Poor"
    "BAD" -> "Bad"
    "INCOMPLETE" -> "Incomplete"
    else -> "No plan"
  }

  override fun score(grade: String, score: Int) = "$grade · $score"

  override val gradeUnavailable = "No grade"

  override val now = "Now"
  override val bare = "Bare ground"
  override val fallowYear = "Fallow year"
  override val history = "History"
  override val noHistory = "No history yet"
  override val plan = "Plan"
  override val cover = "Cover crop"
  override fun year(index: Int) = "Year $index"
  override val none = "None"
  override val clearPlan = "Clear plan"
  override val clearTitle = "Clear the plan?"
  override fun clearText(field: String) = "The rotation and cover-crop plan of $field are removed."
  override val change = "change"

  override val adviceOutbreak = "Outbreak"
  override val adviceWarning = "Rotation conflict"
  override val adviceReady = "On plan"
  override val adviceFallow = "Fallow"
  override val advicePlan = "Plan"
  override fun outbreak(disease: String, percent: Int, treatment: String) = "$disease at $percent % attack. $treatment"
  override val fallowNow = "A planned rest year: the field gives disease time to fade."
  override fun nextCrop(crop: String, year: Int) = "Next: $crop (year $year)."
  override fun nextFallow(year: Int) = "Next: a fallow year (year $year)."
  override fun afterCrop(after: String, next: String) = "After $after comes $next."
  override fun conflict(next: String, what: String, missing: Int?, minimum: Int?): String {
    val gap = when {
      missing != null && minimum != null -> {
        val years = if (missing == 1) "year" else "years"
        " — $missing more $years needed (at least $minimum)"
      }

      else -> ""
    }
    return "$next brings $what back too soon$gap."
  }
  override val noPlan = "No plan for this field."
  override val adviceUnavailable = "The mod gave no advice for this plan."
  override val noHistoryYet = "No harvest recorded yet, so the plan has no place to start."
  override val planIncomplete = "The plan is incomplete: it needs two crops in a row without gaps."
  override fun notInPlan(crop: String) = "$crop, the last crop, is not in the plan."
  override fun ambiguous(crop: String) = "$crop is in the plan more than once; the next step is unclear."
  override fun cropNotInPlan(crop: String) = "$crop is not in this field's plan, so the plan has no next step."
  override fun familyTip(family: String) = when (family) {
    "CEREAL" ->
      "After a cereal, a legume puts nitrogen back and a break crop cuts foot diseases; two years between cereals."

    "LEGUME" ->
      "After a legume, a cereal uses the nitrogen it leaves; the next legume should wait three years."

    "OILSEED" ->
      "After an oilseed, keep three years before the next one, ideally a cereal and then a legume."

    "ROOT" ->
      "After a root crop, wait four years before roots return; a cereal rebuilds the soil after the late lifting."

    "VEGETABLE" ->
      "After a vegetable, wait three years before repeating it; a cereal makes a clean break."

    "FORAGE" ->
      "After grass, a cereal makes use of the fertility and structure built up under the sward."

    "PSEUDOCEREAL" ->
      "After a pseudocereal, expect volunteers in the next crop, and loose soil that erodes easily."

    "AROMATIC" ->
      "After an aromatic plant, keep it off the field for five years; maize or alfalfa in between clean the soil."

    else -> ""
  }
  override fun pressure(disease: String, band: Int) = "$disease pressure is ${risk(band).lowercase()}."

  override val diseases = "Disease"
  override val noOutbreak = "No outbreak"
  override fun severity(percent: Int) = "$percent %"
  override fun treatment(kind: String) = when (kind) {
    "FUNGICIDE" -> "Spray fungicide."
    "NEMATICIDE" -> "Spray nematicide."
    else -> "No product works against it; only rotation keeps it down."
  }
  override fun risk(band: Int) = when (band) {
    3 -> "High"
    2 -> "Moderate"
    1 -> "Low"
    else -> "None"
  }
  override val riskTitle = "Risk"
  override val treatmentTitle = "Treatment"
  override val fungicide = "Fungicide"
  override val nematicide = "Nematicide"
  override fun covered(percent: Int) = if (percent >= 95) "complete" else "$percent % covered"
  override fun periodsLeft(periods: Int) = if (periods == 1) "1 month left" else "$periods months left"
  override val untilHarvest = "until harvest"

  override val nitrogen = "Nitrogen"
  override fun residue(next: Int, after: Int) = "Returns $next kg N/ha to the next crop, $after to the one after"
  override fun plannedResidue(kg: Int) = "Plan returns $kg kg N/ha"

  override val column = "Rotation"
  override fun outbreakShort(disease: String) = "$disease outbreak"
  override fun riskBadge(band: Int) = "${risk(band)} disease risk"
}
