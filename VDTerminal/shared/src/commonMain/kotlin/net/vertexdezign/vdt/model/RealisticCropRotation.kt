package net.vertexdezign.vdt.model

import kotlinx.serialization.Serializable

/**
 * Typed model of the optional **FS25_RealisticCropRotation** channel the mod writes to
 * `realisticCropRotation.json` (see the mod's `src/integrations/RealisticCropRotation.lua`): the rotation
 * state of every field the local farm owns. Absent when the mod isn't installed.
 *
 * A different mod from FS25_CropRotation ([CropRotationData]): that one keeps named plans with no link
 * to a field, this one keeps everything per farmland — history, a 2-4 year plan, diseases, treatments.
 * [RcrField.id] is the farmland id, the same key as [MapField.id] and [FieldInfoEntry.id].
 *
 * Its own [version]. Same tolerance rules as the rest of the model: omitted keys fall back to these
 * defaults, so the mod can add fields ahead of the client.
 */
@Serializable
data class RealisticCropRotationData(
  val version: String = "",
  val fields: List<RcrField> = emptyList(),
  /** The main crops the plan editor offers (fallow included), in the mod's order. */
  val crops: List<RcrCrop> = emptyList(),
  /** The cover crops the cover-plan editor offers. */
  val coverCrops: List<RcrCrop> = emptyList(),
) {
  fun field(id: Int): RcrField? = fields.firstOrNull { it.id == id }
}

/**
 * A crop as the mod names it: [name] is its key (`WHEAT`, `__FALLOW`) — what a plan edit sends back —
 * [title] the game's localized name, and [family] the mod's rotation family. An empty [name] is an
 * empty plan slot.
 */
@Serializable
data class RcrCrop(val name: String = "", val title: String = "", val family: String = "") {
  val isEmpty: Boolean get() = name.isEmpty()
  val isFallow: Boolean get() = family == FAMILY_FALLOW

  companion object {
    const val FAMILY_FALLOW = "FALLOW"
    const val FAMILY_COVER = "COVER"
    const val FAMILY_UNKNOWN = "UNKNOWN"
  }
}

/** One field's rotation record. */
@Serializable
data class RcrField(
  val id: Int = 0,
  val name: String = "",
  val areaHa: Float? = null,
  /** The crop the mod is tracking on the field (a cover crop included); null on bare ground. */
  val crop: RcrCrop? = null,
  /** Bare ground in a year the plan leaves fallow — a planned rest, not a field waiting for work. */
  val fallowYear: Boolean = false,
  /** The last crops or fallow years, newest first, at most four. */
  val history: List<RcrCrop> = emptyList(),
  /** The four plan slots, an empty [RcrCrop] for an empty one; empty list when nothing is planned. */
  val plan: List<RcrCrop> = emptyList(),
  /** The cover-crop plan, slot for slot with [plan]; empty when none is planned. */
  val coverPlan: List<RcrCrop> = emptyList(),
  /**
   * How the mod rates [plan]: `NONE` (no plan), `INCOMPLETE` (a gap, or fewer than two crops), or a
   * grade — `EXCELLENT`, `GOOD`, `FAIR`, `POOR`, `BAD`. Null when the mod could not be asked.
   */
  val scoreStatus: String? = null,
  /** The mod's 0-100 score; only for a graded plan. */
  val score: Int? = null,
  /** Nitrogen the plan's legumes and cover crops return over one cycle, kg N/ha. */
  val plannedResidue: Int? = null,
  /** What the standing legume will return, to the next crop and the one after. */
  val residue: RcrResidue? = null,
  val nextStep: RcrNextStep? = null,
  /** Outbreaks damaging the crop now, in the mod's order; an infection still hidden is not here. */
  val outbreaks: List<RcrOutbreak> = emptyList(),
  /** The worst disease pressure on the standing crop; null without a crop. */
  val risk: RcrRisk? = null,
  /** How much of the field the two products cover; null when neither is on it or nothing to protect. */
  val treatment: RcrTreatment? = null,
) {
  /** Plan and cover plan as one identity: fields that share it are one rotation, as the mod groups them. */
  val planKey: String get() = plan.joinToString(",") { it.name } + "|" + coverPlan.joinToString(",") { it.name }
}

@Serializable
data class RcrResidue(val next: Int = 0, val after: Int = 0)

/**
 * The next step of the plan. From the standing main crop when there is one, otherwise from the newest
 * history entry ([fromHistory], with [after] the crop it follows). [status] is `OK` or the planner's
 * reason there is none: `NO_PLAN`, `NO_HISTORY`, `INCOMPLETE_GAP`, `INCOMPLETE_SHORT`, `NOT_ALIGNED`,
 * `AMBIGUOUS` — and `CROP_NOT_IN_PLAN` when the standing main crop has no slot in the plan (then, as for
 * `NO_PLAN` on a standing crop, [after] is that crop). A standing crop the plan does hold, in a plan too
 * short or gapped for the planner to walk, is `INCOMPLETE_SHORT` / `INCOMPLETE_GAP` with [after] that crop.
 * Absent when the planner could not answer at all. [year] is the plan slot (1-4) the next crop sits in.
 */
@Serializable
data class RcrNextStep(
  val status: String = "",
  val crop: RcrCrop? = null,
  val year: Int? = null,
  val fromHistory: Boolean = false,
  val after: RcrCrop? = null,
  val conflict: RcrConflict? = null,
)

/**
 * The next crop comes back too soon: [kind] `FAMILY` (the same rotation family) or `DISEASE` (a shared
 * pathogen), [label] the mod's localized family or disease name, [yearsRemaining] the years still
 * missing to [minInterval].
 */
@Serializable
data class RcrConflict(
  val kind: String = "",
  val label: String = "",
  val yearsRemaining: Int? = null,
  val minInterval: Int? = null,
)

/**
 * An outbreak: [group] the mod's pathogen key, [title] its localized name, [severity] the attack level
 * in percent, [treatment] what controls it — `FUNGICIDE`, `NEMATICIDE`, or `NONE` (rotation only).
 */
@Serializable
data class RcrOutbreak(
  val group: String = "",
  val title: String = "",
  val severity: Int = 0,
  val treatment: String = "",
)

/** Disease pressure [band] 0 (none) to 3 (high), and from 1 up the pathogen behind it. */
@Serializable
data class RcrRisk(val band: Int = 0, val group: String? = null, val title: String? = null)

/**
 * Share of the field's worked ground each product covers, in percent, and the nematicide's periods
 * left while it is on the field. The mod counts 95% as complete.
 */
@Serializable
data class RcrTreatment(val fungicide: Int = 0, val nematicide: Int = 0, val nematicidePeriods: Int? = null) {
  companion object {
    const val COMPLETE_PERCENT = 95
  }
}
