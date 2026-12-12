package net.vertexdezign.vdt.app.panels

import net.vertexdezign.vdt.app.i18n.Strings
import net.vertexdezign.vdt.model.RcrCrop
import net.vertexdezign.vdt.model.RcrField
import net.vertexdezign.vdt.model.RealisticCropRotationData

/**
 * Fields that follow the same plan, as FS25_RealisticCropRotation's own overview groups them: one plan
 * and cover plan, the fields on it and their combined area. The score is the plan's, so it is the same
 * for every member.
 */
internal data class RotationGroup(val key: String, val fields: List<RcrField>) {
  val lead: RcrField get() = fields.first()
  val planned: Boolean get() = lead.plan.any { !it.isEmpty }
  val areaHa: Float get() = fields.sumOf { (it.areaHa ?: 0f).toDouble() }.toFloat()
}

/**
 * The fields grouped by plan, in the order their first field appears (the mod's, by field number), with
 * the unplanned ones always last — the mod's overview does the same, so a farm's real rotations come
 * first and the fields still waiting for one gather at the bottom.
 */
internal fun rotationGroups(data: RealisticCropRotationData): List<RotationGroup> {
  val groups = data.fields.groupBy { it.planKey }.map { (key, fields) -> RotationGroup(key, fields) }
  return groups.filter { it.planned } + groups.filterNot { it.planned }
}

/**
 * A plan's grade in words, with the number when there is one: "Good · 72", "Incomplete", "No plan". A
 * plan the mod gave no grade for (its menu page out of reach) says so, rather than "No plan" next to
 * its own slots.
 */
internal fun gradeLabel(strings: Strings, field: RcrField): String {
  val s = strings.realisticRotation
  val status = field.scoreStatus ?: return if (field.plan.isEmpty()) s.grade("NONE") else s.gradeUnavailable
  val grade = s.grade(status)
  return field.score?.let { s.score(grade, it) } ?: grade
}

/** How a plan's grade ranks, worst first — what decides whether it is shown as a warning. */
internal fun gradeRank(status: String?): Int = when (status) {
  "BAD" -> 0
  "POOR" -> 1
  "FAIR" -> 2
  "GOOD" -> 3
  "EXCELLENT" -> 4
  else -> -1
}

/**
 * What the advice card says, and how loudly. Each tone has its own icon and title word on the card, so
 * the tone is never only the card's colour.
 */
internal enum class AdviceTone { Danger, Warning, Ready, Neutral }

internal data class Advice(val tone: AdviceTone, val title: String, val text: String)

/** A crop's name for a sentence: the game's title, or the family word for fallow. */
private fun cropName(strings: Strings, crop: RcrCrop?): String = when {
  crop == null -> ""
  crop.isFallow -> strings.realisticRotation.family(RcrCrop.FAMILY_FALLOW)
  else -> crop.title.ifBlank { crop.name }
}

/**
 * The field's advice, in the precedence the mod's own card uses (`updateAdviceStatusCard`): an outbreak
 * on the field beats a fallow year, which beats the next step of the plan. A pressure warning on the
 * standing crop is added to the next-step text, as the mod does with its pressure tip.
 *
 * The wording is the terminal's own (our catalogue, in the game's language); the facts — which disease,
 * what conflicts, how many years — are the mod's.
 */
internal fun adviceFor(strings: Strings, field: RcrField): Advice {
  val s = strings.realisticRotation

  val worst = field.outbreaks.maxByOrNull { it.severity }
  if (worst != null) {
    return Advice(
      AdviceTone.Danger,
      s.adviceOutbreak,
      s.outbreak(worst.title.ifBlank { worst.group }, worst.severity, s.treatment(worst.treatment)),
    )
  }

  if (field.fallowYear || field.crop?.isFallow == true) {
    return Advice(AdviceTone.Ready, s.adviceFallow, s.fallowNow)
  }

  val pressure = field.risk
    ?.takeIf { it.band >= 2 }
    ?.let { risk -> " " + s.pressure(risk.title ?: risk.group.orEmpty(), risk.band) }
    .orEmpty()

  // No step at all: with a plan to read, the planner could not answer -- which is not "no plan".
  val step = field.nextStep
    ?: return Advice(
      AdviceTone.Neutral,
      s.advicePlan,
      (if (field.plan.isEmpty()) s.noPlan else s.adviceUnavailable) + pressure,
    )
  val next = step.crop
  if (step.status == "OK" && next != null) {
    val conflict = step.conflict
    if (conflict != null) {
      return Advice(
        AdviceTone.Warning,
        s.adviceWarning,
        s.conflict(cropName(strings, next), conflict.label, conflict.yearsRemaining, conflict.minInterval) + pressure,
      )
    }
    val year = step.year ?: 0
    val text = when {
      next.isFallow -> s.nextFallow(year)
      step.fromHistory && step.after != null -> s.afterCrop(cropName(strings, step.after), cropName(strings, next))
      else -> s.nextCrop(cropName(strings, next), year)
    }
    return Advice(AdviceTone.Ready, s.adviceReady, text + pressure)
  }

  val after = cropName(strings, step.after)
  // A standing main crop the plan does not continue: the mod's card gives its general tip for the
  // crop's family there, and so does this one.
  val tip = step.after?.takeIf { !step.fromHistory }?.let { s.familyTip(it.family) }?.takeIf { it.isNotEmpty() }
  val withTip: (String) -> String = { text -> (if (tip != null) "$text $tip" else text) + pressure }
  return when (step.status) {
    "CROP_NOT_IN_PLAN" -> Advice(AdviceTone.Neutral, s.advicePlan, withTip(s.cropNotInPlan(after)))

    "NO_PLAN" -> Advice(AdviceTone.Neutral, s.advicePlan, withTip(s.noPlan))

    "NO_HISTORY" -> Advice(AdviceTone.Neutral, s.advicePlan, s.noHistoryYet + pressure)

    // Also a standing crop the plan holds but the planner cannot walk to (too short, or a gap): the
    // mod's card gives the family tip there, so this one adds it too.
    "INCOMPLETE_GAP", "INCOMPLETE_SHORT" -> Advice(AdviceTone.Warning, s.grade("INCOMPLETE"), withTip(s.planIncomplete))

    "NOT_ALIGNED" -> Advice(AdviceTone.Warning, s.advicePlan, s.notInPlan(after))

    "AMBIGUOUS" -> Advice(AdviceTone.Warning, s.advicePlan, s.ambiguous(after))

    else -> Advice(AdviceTone.Neutral, s.advicePlan, s.noPlan + pressure)
  }
}

/**
 * The field's state for one line in a list — the Fields app's column and the field-info popup: an
 * outbreak when there is one, else the plan's grade. Null when the field is not in the channel.
 */
internal fun rotationSummary(strings: Strings, field: RcrField): String {
  val worst = field.outbreaks.maxByOrNull { it.severity }
  if (worst != null) return strings.realisticRotation.outbreakShort(worst.title.ifBlank { worst.group })
  return gradeLabel(strings, field)
}
