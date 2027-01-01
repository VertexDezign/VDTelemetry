package net.vertexdezign.vdt.control

import net.vertexdezign.vdt.ClientMessage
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
import net.vertexdezign.vdt.model.Selection
import net.vertexdezign.vdt.model.Tipping
import net.vertexdezign.vdt.model.Vehicle
import net.vertexdezign.vdt.model.WorkMode

/**
 * The positions a machine on the rig can be addressed by: the vehicle, what hangs off its front or back, and the game's
 * own selection, which is the only way to reach a machine further down a hitch chain (see [ControlTarget.SELECTED]).
 * [BOTH] is the front and the rear at once, for the few functions two machines work with together.
 *
 * [token] is part of the switches' saved ids, so it must never change. [target] is null for [BOTH], which takes a
 * command for each. [position] is the `position` the mod exports for an implement there, null where there is not one.
 */
enum class MachineSlot(val token: String, val target: ControlTarget?, val position: String?) {
  VEHICLE("vehicle", ControlTarget.VEHICLE, null),
  FRONT("front", ControlTarget.FRONT, "FRONT"),
  REAR("rear", ControlTarget.BACK, "BACK"),
  BOTH("both", null, null),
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
 * The machine at [slot], or null when nothing is there; [MachineSlot.BOTH] is not one machine. The selection is the one
 * node the game has flagged, and that can be the vehicle itself.
 */
internal fun Vehicle.machineAt(slot: MachineSlot): MachineAspects? = when (slot) {
  MachineSlot.VEHICLE -> aspects()

  MachineSlot.FRONT, MachineSlot.REAR -> findImplement(implement, slot.position!!)?.aspects()

  MachineSlot.BOTH -> null

  MachineSlot.SELECTED ->
    if (selection?.selected == true) aspects() else find(implement) { it.selection?.selected == true }?.aspects()
}

/** A machine of the rig by its path, as [ClientMessage.SetSelected] names it: "0/1" is the vehicle's second implement. */
private class RigMachine(val node: String, val name: String, val selection: Selection?)

/** The whole rig, each machine before what is hitched to it, which is the order the game's own selection key takes. */
private fun Vehicle.rig(): List<RigMachine> {
  fun below(list: List<Implement>, node: String): List<RigMachine> = list.flatMapIndexed { index, implement ->
    val path = "$node/$index"
    listOf(RigMachine(path, implement.name, implement.selection)) + below(implement.implement, path)
  }
  return listOf(RigMachine("0", name, selection)) + below(implement, "0")
}

/**
 * Names the selected machine and selects the next one that can be, back to the first after the last. Unlike the game's
 * own key it does not stop at each control group of a crane. Null where nothing can be selected.
 */
internal fun nextMachine(vehicle: Vehicle): SwitchState? {
  val rig = vehicle.rig()
  // An unknown `selectable` is not permission: the game would select some other machine instead.
  if (rig.none { it.selection?.selectable == true }) return null
  val current = rig.indexOfFirst { it.selection?.selected == true }
  val others = rig.drop(current + 1) + rig.take(maxOf(current, 0))
  return SwitchState(
    on = false,
    word = StateText(rig.getOrNull(current)?.name?.ifBlank { null } ?: "--"),
    icon = SwitchIcon.NEXT_MACHINE,
    command = others.firstOrNull { it.selection?.selectable == true }?.let { ClientMessage.SetSelected(it.node) },
  )
}
