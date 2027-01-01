package net.vertexdezign.vdt.control

import net.vertexdezign.vdt.ControlTarget
import net.vertexdezign.vdt.model.BaleWrapper
import net.vertexdezign.vdt.model.Baler
import net.vertexdezign.vdt.model.Cover
import net.vertexdezign.vdt.model.Discharge
import net.vertexdezign.vdt.model.FillUnit
import net.vertexdezign.vdt.model.FillUnits
import net.vertexdezign.vdt.model.FoldableState
import net.vertexdezign.vdt.model.Harvest
import net.vertexdezign.vdt.model.Implement
import net.vertexdezign.vdt.model.Pipe
import net.vertexdezign.vdt.model.Tipping
import net.vertexdezign.vdt.model.Vehicle
import net.vertexdezign.vdt.model.WorkMode

/**
 * The positions a machine on the rig can be addressed by: the vehicle, what hangs off its front or back, and the game's
 * own selection, which is the only way to reach a machine further down a hitch chain (see [ControlTarget.SELECTED]).
 *
 * [token] is part of the switches' saved ids, so it must never change. [position] is the `position` the mod exports for
 * an implement there, null for the two that are not found that way.
 */
enum class MachineSlot(val token: String, val target: ControlTarget, val position: String?) {
  VEHICLE("vehicle", ControlTarget.VEHICLE, null),
  FRONT("front", ControlTarget.FRONT, "FRONT"),
  REAR("rear", ControlTarget.BACK, "BACK"),
  SELECTED("selected", ControlTarget.SELECTED, null),
}

/**
 * The machine at export position [pos], searched depth-first so a chain's head wins over anything hitched behind it.
 * Everything that names a position resolves it here: two tiles saying "Rear" must never be reading different implements.
 */
fun findImplement(list: List<Implement>, pos: String): Implement? = find(list) { it.position == pos }

private fun find(list: List<Implement>, wanted: (Implement) -> Boolean): Implement? {
  for (implement in list) {
    if (wanted(implement)) return implement
    find(implement.implement, wanted)?.let { return it }
  }
  return null
}

/** The aspects read off a machine by its position. The vehicle and an implement both have them. */
internal class MachineAspects(
  val foldable: FoldableState?,
  val isTurnedOn: Boolean?,
  val lowered: Boolean?,
  val fillUnits: FillUnits?,
  val discharge: Discharge?,
  val cover: Cover?,
  val pipe: Pipe?,
  val tipping: Tipping?,
  val harvest: Harvest?,
  val workMode: WorkMode?,
  val baler: Baler?,
  val baleWrapper: BaleWrapper?,
)

private fun Vehicle.aspects() = MachineAspects(
  foldable,
  isTurnedOn,
  lowered,
  fillUnits,
  discharge,
  cover,
  pipe,
  tipping,
  harvest,
  workMode,
  baler,
  baleWrapper,
)

private fun Implement.aspects() = MachineAspects(
  foldable,
  isTurnedOn,
  lowered,
  fillUnits,
  discharge,
  cover,
  pipe,
  tipping,
  harvest,
  workMode,
  baler,
  baleWrapper,
)

/**
 * What the machine at [slot] can hold, empty tanks included, so that one running dry does not move the others up. Units
 * without a capacity are left out: some machines have one only to pass material through.
 */
fun Vehicle.fillUnitsAt(slot: MachineSlot): List<FillUnit> =
  machineAt(slot)?.fillUnits?.fillUnit.orEmpty().filter { it.capacity > 0 }

/**
 * The machine at [slot], or null when nothing is there. The selection is the one node the game has flagged, and that can
 * be the vehicle itself.
 */
internal fun Vehicle.machineAt(slot: MachineSlot): MachineAspects? = when (slot) {
  MachineSlot.VEHICLE -> aspects()

  MachineSlot.FRONT, MachineSlot.REAR -> findImplement(implement, slot.position!!)?.aspects()

  MachineSlot.SELECTED ->
    if (selection?.selected == true) aspects() else find(implement) { it.selection?.selected == true }?.aspects()
}
