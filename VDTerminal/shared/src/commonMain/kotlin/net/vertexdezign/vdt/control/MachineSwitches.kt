package net.vertexdezign.vdt.control

import net.vertexdezign.vdt.BalePart
import net.vertexdezign.vdt.ClientMessage
import net.vertexdezign.vdt.ControlTarget
import net.vertexdezign.vdt.model.BaleDoor
import net.vertexdezign.vdt.model.BaleType
import net.vertexdezign.vdt.model.BaleUnloadAction
import net.vertexdezign.vdt.model.Cover
import net.vertexdezign.vdt.model.CoverType
import net.vertexdezign.vdt.model.DischargeState
import net.vertexdezign.vdt.model.FoldableState
import net.vertexdezign.vdt.model.Pipe
import net.vertexdezign.vdt.model.PipeState
import net.vertexdezign.vdt.model.TipState
import net.vertexdezign.vdt.model.Tipping
import net.vertexdezign.vdt.model.Vehicle
import net.vertexdezign.vdt.model.WorkMode
import net.vertexdezign.vdt.model.WrapperState
import kotlin.math.roundToInt

/** What a machine can do; [together] where a front and a rear machine are worked as one. */
private class MachineFunction(
  val id: String,
  val name: SwitchName,
  val icon: SwitchIcon,
  val together: Boolean = false,
  private val read: (MachineAspects, ControlTarget) -> SwitchState?,
) {
  fun stateAt(slot: MachineSlot, vehicle: Vehicle): SwitchState? {
    val target = slot.target ?: return together(stateAt(MachineSlot.FRONT, vehicle), stateAt(MachineSlot.REAR, vehicle))
    return vehicle.machineAt(slot)?.let { read(it, target) }
  }
}

private val machineFunctions =
  listOf(
    MachineFunction("fold", SwitchName.FOLD, SwitchIcon.UNFOLDED, together = true, ::fold),
    MachineFunction("power", SwitchName.POWER, SwitchIcon.POWER, together = true, ::power),
    MachineFunction("lower", SwitchName.LOWER, SwitchIcon.LOWERED, together = true, ::lower),
    MachineFunction("unload", SwitchName.UNLOAD, SwitchIcon.UNLOAD, read = ::unload),
    MachineFunction("cover", SwitchName.COVER, SwitchIcon.COVER_CLOSED, read = ::cover),
    MachineFunction("pipe", SwitchName.PIPE, SwitchIcon.UNFOLDED, read = ::pipe),
    MachineFunction("tipSide", SwitchName.TIP_SIDE, SwitchIcon.TIP_SIDE, read = ::tipSide),
    MachineFunction("straw", SwitchName.STRAW, SwitchIcon.SWATH, read = ::straw),
    MachineFunction("workMode", SwitchName.WORK_MODE, SwitchIcon.WORK_MODE, read = ::workMode),
    MachineFunction("autoDrop", SwitchName.AUTO_DROP, SwitchIcon.AUTO_DROP_ON, read = ::autoDrop),
    MachineFunction("baleSize", SwitchName.BALE_SIZE, SwitchIcon.BALE_SIZE, read = ::baleSize),
  )

/**
 * The switches that exist once per [MachineSlot]. Each keeps one meaning whatever machine is there, and has no state on
 * a machine without the function: a key never turns into another one because a different trailer was hitched.
 */
internal fun machineSwitches(slot: MachineSlot): List<VehicleSwitch> =
  machineFunctions.filter { slot != MachineSlot.BOTH || it.together }.map { function ->
    VehicleSwitch("${function.id}.${slot.token}", function.name, function.icon, slot) { v, _ ->
      function.stateAt(slot, v)
    }
  }

/**
 * Two machines as one switch, which is on when both are. A press then switches both off, otherwise on whichever is not.
 * With only one machine that has the function, the switch is that one's.
 */
private fun together(front: SwitchState?, rear: SwitchState?): SwitchState? {
  if (front == null || rear == null) return front ?: rear
  if (front.on == rear.on) return front.copy(second = rear.command)
  val (on, off) = if (front.on) front to rear else rear to front
  return off.copy(word = StateWord.MIXED, ends = SwitchEnds(off = on.commands, on = off.commands))
}

private fun fold(machine: MachineAspects, target: ControlTarget): SwitchState? {
  val extended = (machine.foldable ?: return null) == FoldableState.EXTENDED
  return SwitchState(
    on = extended,
    word = if (extended) StateWord.UNFOLDED else StateWord.FOLDED,
    icon = if (extended) SwitchIcon.UNFOLDED else SwitchIcon.FOLDED,
    // `on` means *folded* on the wire, so an unfolded machine is sent `on = true`.
    command = ClientMessage.SetFolded(target, on = extended),
  )
}

private fun power(machine: MachineAspects, target: ControlTarget): SwitchState? {
  val on = machine.isTurnedOn ?: return null
  return onOff(on, if (on) SwitchIcon.POWER else SwitchIcon.POWER_OFF, ClientMessage.SetActivated(target, !on))
}

private fun lower(machine: MachineAspects, target: ControlTarget): SwitchState? {
  val down = machine.lowered ?: return null
  return SwitchState(
    on = down,
    word = if (down) StateWord.LOWERED else StateWord.RAISED,
    icon = if (down) SwitchIcon.LOWERED else SwitchIcon.RAISED,
    command = ClientMessage.SetLowered(target, !down),
  )
}

/** One of several settings, the next of which a press chooses. */
private fun choice(label: String, icon: SwitchIcon, command: ClientMessage?) =
  SwitchState(on = false, StateText(label), icon, command)

/** A bale on a baler or wrapper, the load on everything else. */
private fun unload(machine: MachineAspects, target: ControlTarget): SwitchState? =
  if (machine.baler != null || machine.baleWrapper != null) dropBale(machine, target) else discharge(machine, target)

private fun discharge(machine: MachineAspects, target: ControlTarget): SwitchState? {
  val discharge = machine.discharge ?: return null
  val unloading = discharge.state != DischargeState.OFF
  // A sprayer unloads by working, never by command. Something already unloading can always be stopped.
  if (discharge.canToggle == false && !unloading) return null
  return SwitchState(
    on = unloading,
    word = if (unloading) StateWord.UNLOADING else StateWord.UNLOAD,
    icon = SwitchIcon.UNLOAD,
    command = ClientMessage.SetDischarging(target, on = !unloading),
  )
}

/**
 * What the game's drop key would do. On a baler with a wrapping table the wrapped bale goes first: it has to leave before
 * the next one can be wrapped.
 */
private fun dropBale(machine: MachineAspects, target: ControlTarget): SwitchState {
  val baler = machine.baler
  val wrapper = machine.baleWrapper
  fun state(word: StateWord, command: ClientMessage? = null, on: Boolean = false) =
    SwitchState(on, word, SwitchIcon.UNLOAD, command)

  if (wrapper?.state == WrapperState.WRAPPED && !wrapper.autoDrop.on) {
    return state(StateWord.DROP_BALE, ClientMessage.DropWrappedBale(target).takeIf { wrapper.canDrop })
  }
  baler?.unload?.let { action ->
    val word = when (action) {
      BaleUnloadAction.UNLOAD -> StateWord.DROP_BALE
      BaleUnloadAction.UNLOAD_UNFINISHED -> StateWord.DROP_UNFINISHED
      BaleUnloadAction.CLOSE -> StateWord.CLOSE_TAILGATE
      BaleUnloadAction.DROP_PLATFORM -> StateWord.TIP_PLATFORM
    }
    return state(word, ClientMessage.UnloadBale(target, action), on = action == BaleUnloadAction.CLOSE)
  }
  return when {
    baler?.door == BaleDoor.OPENING || baler?.door == BaleDoor.CLOSING -> state(StateWord.MOVING)

    else -> when (wrapper?.state) {
      WrapperState.LOADING, WrapperState.LOADED, WrapperState.WRAPPING -> state(StateWord.WRAPPING)
      WrapperState.WRAPPED, WrapperState.DROPPING, WrapperState.RESETTING -> state(StateWord.MOVING)
      WrapperState.EMPTY, null -> state(StateWord.NOT_READY)
    }
  }
}

private fun cover(machine: MachineAspects, target: ControlTarget): SwitchState? {
  val cover = machine.cover?.takeIf { it.count > 0 } ?: return null
  return SwitchState(
    on = cover.isOpen,
    word = when {
      !cover.isOpen -> StateWord.CLOSED
      cover.count > 1 -> StateText("${cover.index}/${cover.count}")
      else -> StateWord.OPEN
    },
    icon = if (cover.isOpen) SwitchIcon.COVER_OPEN else SwitchIcon.COVER_CLOSED,
    command = ClientMessage.SetCoverState(target, cover.next),
    ends = SwitchEnds(off = listOf(ClientMessage.SetCoverState(target, 0)), on = null).takeIf { cover.isOpen },
  )
}

private fun pipe(machine: MachineAspects, target: ControlTarget): SwitchState? {
  val pipe = machine.pipe?.takeIf { it.numStates > 1 } ?: return null
  // While it travels, where it is heading: the key answers the press at once and a second one sends it on.
  val out = pipe.position > 1
  return SwitchState(
    on = out,
    word = when {
      pipe.isMoving -> StateWord.MOVING
      !out -> StateWord.FOLDED
      pipe.numStates > 2 -> StateText("${pipe.position}/${pipe.numStates}")
      else -> StateWord.UNFOLDED
    },
    icon = if (out) SwitchIcon.UNFOLDED else SwitchIcon.FOLDED,
    command = ClientMessage.SetPipeState(target, pipe.next),
    ends = SwitchEnds(off = listOf(ClientMessage.SetPipeState(target, 1)), on = null).takeIf { out },
  )
}

private fun tipSide(machine: MachineAspects, target: ControlTarget): SwitchState? {
  val tipping = machine.tipping ?: return null
  val count = tipping.count?.takeIf { it > 1 } ?: return null
  val label = tipping.shownSideName ?: "${tipping.shownSide ?: 1}/$count"
  return choice(label, SwitchIcon.TIP_SIDE, tipping.nextSide?.let { ClientMessage.SetTipSide(target, it) })
}

private fun straw(machine: MachineAspects, target: ControlTarget): SwitchState? {
  val harvest = machine.harvest?.takeIf { it.swathAvailable == true } ?: return null
  val swath = harvest.swathActive
  return SwitchState(
    on = false,
    word = if (swath) StateWord.SWATH else StateWord.CHOP,
    icon = if (swath) SwitchIcon.SWATH else SwitchIcon.CHOP,
    // Refused on a crop that leaves no straw, and on a machine without a chopper.
    command = ClientMessage.SetSwath(target, !swath).takeIf { harvest.canToggleSwath == true },
  )
}

private fun workMode(machine: MachineAspects, target: ControlTarget): SwitchState? {
  val mode = machine.workMode?.takeIf { it.count > 1 } ?: return null
  val label = mode.name?.ifBlank { null } ?: "${mode.current}/${mode.count}"
  return choice(label, SwitchIcon.WORK_MODE, mode.next?.let { ClientMessage.SetWorkMode(target, it) })
}

/** On a baler with a wrapping table, the table's setting: that is where its bales leave the machine. */
private fun autoDrop(machine: MachineAspects, target: ControlTarget): SwitchState? {
  val wrapper = machine.baleWrapper
  val baler = machine.baler
  val part = if (wrapper != null) BalePart.WRAPPER else BalePart.BALER
  val setting = (if (wrapper != null) wrapper.autoDrop else baler?.autoDrop) ?: return null
  val canToggle = setting.canToggle && (wrapper != null || baler?.powered == true)
  return onOff(
    setting.on,
    if (setting.on) SwitchIcon.AUTO_DROP_ON else SwitchIcon.AUTO_DROP_OFF,
    ClientMessage.SetBaleAutoDrop(target, part, !setting.on).takeIf { canToggle },
  )
}

private fun baleSize(machine: MachineAspects, target: ControlTarget): SwitchState? {
  val baler = machine.baler?.takeIf { it.baleTypes.size > 1 } ?: return null
  // A size chosen while a bale is being formed applies to the next one; the key shows what was chosen.
  val index = baler.nextBaleType ?: baler.baleType
  val type = baler.baleTypes.getOrNull(index - 1) ?: return null
  val next = if (index >= baler.baleTypes.size) 1 else index + 1
  return choice(
    type.sizeLabel,
    SwitchIcon.BALE_SIZE,
    ClientMessage.SetBaleType(target, next).takeIf { baler.powered },
  )
}

val Cover.isOpen: Boolean get() = state == CoverType.OPEN || index > 0

/** The state after this one: 0 is everything shut, and of several covers one is open at a time. */
val Cover.next: Int get() = if (index >= count) 0 else index + 1

val Pipe.isMoving: Boolean get() = state == PipeState.MOVING || (current != 0 && current != target)

/** Where the pipe is, or is heading while it travels; 1 is fully folded in. */
private val Pipe.position: Int get() = if (isMoving || current == 0) target else current

/**
 * The position after this one, back to folded in from the last. [Pipe.current] is 0 while the pipe travels; stepping
 * from the target then keeps a second press moving it onward.
 */
val Pipe.next: Int
  get() {
    val from = if (current > 0) current else target
    return if (from >= numStates) 1 else maxOf(from, 1) + 1
  }

/** The side in use while the trough is up, otherwise the one the next tip will take. */
private val Tipping.shownSide: Int?
  get() = if (state != TipState.CLOSED) side ?: preferredSide else preferredSide

val Tipping.shownSideName: String? get() = shownSide?.let { sides.getOrNull(it - 1) }?.ifBlank { null }

/** The side after the preferred one, or null where it cannot be changed: the engine wants the trough shut for that. */
val Tipping.nextSide: Int?
  get() {
    val sides = count ?: 0
    if (sides < 2 || state != TipState.CLOSED) return null
    val from = preferredSide ?: 1
    return if (from >= sides) 1 else from + 1
  }

/**
 * The mode after this one, or null when it cannot be changed: a single mode has nothing to step to, and an unknown
 * [WorkMode.canChange] is not permission.
 */
val WorkMode.next: Int?
  get() {
    if (canChange != true || count < 2) return null
    return if (current in 1 until count) current + 1 else 1
  }

/**
 * A size as the game's own "change bale size" prompt gives it: a round bale by its diameter, a square one by its
 * length, the one dimension each machine lets you change.
 */
val BaleType.sizeLabel: String get() = "${((diameter ?: length ?: width) * 100).roundToInt()} cm"
