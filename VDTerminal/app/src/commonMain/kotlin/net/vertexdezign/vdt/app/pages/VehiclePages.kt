package net.vertexdezign.vdt.app.pages

import kotlinx.serialization.Serializable
import net.vertexdezign.vdt.model.MachineModel
import net.vertexdezign.vdt.model.VdtData

/**
 * The vehicle a [Page] belongs to: a model of machine, so two identical tractors share their pages.
 *
 * Stored with the page, and a type of its own rather than the wire's [MachineModel], which may change
 * shape with the mod.
 */
@Serializable
data class PageVehicle(
  /** [MachineModel.key]. */
  val key: String,
  /** What to call it while sitting in another one; [key] decides which vehicle it is. */
  val name: String,
)

/** The vehicle to file pages under, or null when the mod is too old to say which model it is. */
fun MachineModel?.toPageVehicle(): PageVehicle? =
  this?.takeIf { it.key.isNotEmpty() }?.let { PageVehicle(it.key, it.name.ifEmpty { it.key }) }

/** Where the player is, as far as it decides which pages there are and which one opens. */
data class Situation(val inVehicle: Boolean, val vehicle: PageVehicle? = null) {
  companion object {
    fun of(data: VdtData): Situation = Situation(data.vehicle != null, data.vehicle?.model.toPageVehicle())
  }
}

/** The pages there are in [situation]: everyone's, and those of the vehicle the player sits in. */
fun List<Page>.visibleIn(situation: Situation?): List<Page> =
  filter { it.vehicle == null || it.vehicle.key == situation?.vehicle?.key }

/**
 * The page that opens by itself in [situation], if any: the vehicle's default, else the first page for
 * everyone that asks for it. A vehicle's own page never opens unless it is the default — its [AutoShow]
 * is a leftover from when it was everyone's.
 */
fun List<Page>.autoPage(situation: Situation): Page? {
  val key = situation.vehicle?.key
  val mode = if (situation.inVehicle) AutoShow.InVehicle else AutoShow.OnFoot
  return key?.let { visibleIn(situation).firstOrNull { page -> it in page.defaultFor } }
    ?: firstOrNull { it.vehicle == null && it.autoShow == mode }
}

/**
 * The page to switch to when the player goes from [from] to [to], or null to stay. Changing between two
 * vehicles that open the same page is no reason to close the app someone is looking at.
 */
fun List<Page>.autoSwitch(from: Situation?, to: Situation): Page? {
  val page = autoPage(to) ?: return null
  val same = from != null && from.inVehicle == to.inVehicle && autoPage(from)?.id == page.id
  return page.takeUnless { same }
}

/**
 * Says when a page opens by itself: on getting in or out, on changing vehicles, and when another profile's
 * pages open a different one than before. Editing the pages never does, a new default included.
 */
class AutoOpener {
  private class Last(val situation: Situation, val generation: Int, val pageId: String?)

  private var last: Last? = null

  /**
   * The page to open now, or null to stay. To be called on every change of any of the three, edits too, or
   * it would hold a profile's pages against a default that is long gone. [generation] counts the profiles
   * loaded; without a [situation] nothing opens, and the next one counts as arriving.
   */
  fun next(pages: List<Page>, situation: Situation?, generation: Int): Page? {
    val before = last
    val auto = situation?.let(pages::autoPage)
    last = situation?.let { Last(it, generation, auto?.id) }
    return when {
      situation == null -> null
      before == null -> auto
      before.generation != generation -> auto?.takeIf { it.id != before.pageId }
      before.situation != situation -> pages.autoSwitch(before.situation, situation)
      else -> null
    }
  }
}

/** A vehicle with pages of its own, as a source to copy them from. */
data class PageSource(val vehicle: PageVehicle, val pages: List<Page>)

/** The vehicles that have pages of their own, by name, without [except]. */
fun List<Page>.pageSources(except: PageVehicle?): List<PageSource> = filter { it.vehicle != null }
  .groupBy { it.vehicle!!.key }
  .filterKeys { it != except?.key }
  .map { (_, pages) -> PageSource(pages.first().vehicle!!, pages) }
  .sortedBy { it.vehicle.name.lowercase() }
