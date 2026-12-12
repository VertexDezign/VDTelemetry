package net.vertexdezign.vdt.app.i18n

/** The Crop Rotation app's view of FS25_RealisticCropRotation (per-field rotations). */
interface RealisticRotationStrings {
  val title: String
  val noFields: String
  val fieldsTitle: String
  val unplanned: String
  fun fields(count: Int): String
  fun hectares(value: String): String

  // The mod's rotation families.
  fun family(family: String): String

  // The mod's plan grades, and the two states with no grade.
  fun grade(status: String): String

  // A plan whose grade the mod did not give (its menu page unreachable): not the same as no plan.
  val gradeUnavailable: String
  fun score(grade: String, score: Int): String

  val now: String
  val bare: String
  val fallowYear: String
  val history: String
  val noHistory: String
  val plan: String
  val cover: String
  fun year(index: Int): String
  val none: String
  val clearPlan: String
  val clearTitle: String
  fun clearText(field: String): String
  val change: String

  // The advice card.
  val adviceOutbreak: String
  val adviceWarning: String
  val adviceReady: String
  val adviceFallow: String
  val advicePlan: String
  fun outbreak(disease: String, percent: Int, treatment: String): String
  val fallowNow: String
  fun nextCrop(crop: String, year: Int): String
  fun nextFallow(year: Int): String
  fun afterCrop(after: String, next: String): String
  fun conflict(next: String, what: String, missing: Int?, minimum: Int?): String
  val noPlan: String

  // A plan the mod's planner gave no advice for, although it had a plan to read.
  val adviceUnavailable: String
  val noHistoryYet: String
  val planIncomplete: String
  fun notInPlan(crop: String): String
  fun ambiguous(crop: String): String

  /** The standing [crop] has no slot in the field's plan, so the plan names nothing to follow it. */
  fun cropNotInPlan(crop: String): String

  /** What generally follows a crop of this rotation family — the advice when the plan has none. */
  fun familyTip(family: String): String
  fun pressure(disease: String, band: Int): String

  // Disease and treatment.
  val diseases: String
  val noOutbreak: String
  fun severity(percent: Int): String
  fun treatment(kind: String): String
  fun risk(band: Int): String
  val riskTitle: String
  val treatmentTitle: String
  val fungicide: String
  val nematicide: String
  fun covered(percent: Int): String
  fun periodsLeft(periods: Int): String
  val untilHarvest: String

  // Nitrogen.
  val nitrogen: String
  fun residue(next: Int, after: Int): String
  fun plannedResidue(kg: Int): String

  // The Fields app column and the field-info popup.
  val column: String
  fun outbreakShort(disease: String): String
  fun riskBadge(band: Int): String
}
