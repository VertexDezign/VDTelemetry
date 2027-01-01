package net.vertexdezign.vdt.streamdeck

import net.vertexdezign.vdt.control.Glyph
import net.vertexdezign.vdt.control.MachineSlot
import net.vertexdezign.vdt.control.SwitchIcon
import net.vertexdezign.vdt.control.SwitchName
import net.vertexdezign.vdt.control.Switches
import net.vertexdezign.vdt.control.VehicleSwitch

const val PLUGIN_ID = "net.vertexdezign.vdterminal"

/**
 * One entry in the deck software's list of actions.
 *
 * [uuid] is saved with every placed key, so it must never change once released. Elgato allows only lower case, digits,
 * dots and hyphens in it.
 */
sealed class DeckAction(id: String, val title: String, val tooltip: String, val icon: Glyph) {
  val uuid = "$PLUGIN_ID.${id.lowercase()}"

  /** Whether it can go on a Stream Deck Neo's infobar as well as on a key. */
  open val fitsInfobar: Boolean = false

  /** The settings page. Each ends with VDTerminal's address; this one has nothing else. */
  open val inspector: String = "ui/connection.html"

  /**
   * What off and on are called where the user can give each its own picture, which the deck software then shows instead
   * of ours. Null on a key that is not one or the other.
   */
  open val states: StateNames? = null
}

/** The order is the deck software's numbering: [off] is its state 0 and [on] its state 1. */
class StateNames(val off: String, val on: String)

/** A switch there is one of, such as a light. */
class SwitchAction(val switch: VehicleSwitch) :
  DeckAction(
    switch.id,
    switch.name.title,
    if (switch.name.isChoice) "Choose the next one" else "Switch it, and show its state",
    switch.icon.glyph,
  ) {
  override val states = switch.name.states
}

/** What a machine can do, such as fold or unload: one entry, with the machine it acts on as its setting. */
class MachineAction(name: SwitchName, private val switches: List<VehicleSwitch>) :
  DeckAction(
    // The switches' ids without the machine, as in "tipSide.rear".
    switches.first().id.substringBefore('.'),
    name.title,
    "For the selected machine, or for a fixed position",
    switches.first().icon.glyph,
  ) {
  /** The second also offers the front and rear together, which only some functions have. */
  override val inspector =
    if (switches.any { it.slot == MachineSlot.BOTH }) "ui/machines.html" else "ui/machine.html"
  override val states = name.states

  /** [slot] is a [MachineSlot.token]; without one it is the selected machine. */
  fun switchFor(slot: String?): VehicleSwitch =
    switches.firstOrNull { it.slot?.token == slot } ?: switches.first { it.slot == MachineSlot.SELECTED }
}

/** Speed, fuel or a fill level, on a key or the infobar; see [DisplayView]. */
object DisplayAction :
  DeckAction("display", "Display", "Speed and cruise control, fuel, or a fill level", SwitchIcon.CRUISE.glyph) {
  override val fitsInfobar = true
  override val inspector = "ui/display.html"
}

/** Steps every [DisplayAction] that is not fixed to one view. */
object NextViewAction :
  DeckAction("nextview", "Next view", "Show the next view on the displays", MaterialGlyphs.DoubleArrow)

/**
 * Everything that can be placed, each with one meaning for good. A page of keys per vehicle is not possible: OpenDeck
 * lets only its own plugin switch profiles.
 */
object DeckActions {
  val all: List<DeckAction> =
    Switches.all.filter { it.slot == null }.map(::SwitchAction) +
      Switches.all.filter { it.slot != null }.groupBy { it.name }.map { (name, list) -> MachineAction(name, list) } +
      DisplayAction +
      NextViewAction

  fun byUuid(uuid: String): DeckAction? = all.firstOrNull { it.uuid == uuid }
}

private val SwitchName.states: StateNames?
  get() = when (this) {
    SwitchName.FOLD, SwitchName.PIPE -> StateNames("Folded", "Unfolded")
    SwitchName.LOWER -> StateNames("Raised", "Lowered")
    SwitchName.COVER -> StateNames("Closed", "Open")
    SwitchName.TIRE_PRESSURE -> StateNames("Road", "Field")
    else -> if (isChoice) null else StateNames("Off", "On")
  }

/** English only: the deck software lists the actions before there is a game to take a language from. */
private val SwitchName.title: String
  get() = when (this) {
    SwitchName.ENGINE -> "Engine"
    SwitchName.SPEED_SYNC -> "Speed sync"
    SwitchName.CRUISE -> "Cruise control"
    SwitchName.AUTO_DRIVE -> "AutoDrive"
    SwitchName.STEERING_ASSIST -> "Steering assist"
    SwitchName.GUIDE_LINES -> "Guide lines"
    SwitchName.TIRE_PRESSURE -> "Tyre pressure"
    SwitchName.BEACON -> "Beacon"
    SwitchName.LOW_BEAM -> "Low beam"
    SwitchName.HIGH_BEAM -> "High beam"
    SwitchName.WORK_FRONT -> "Front work lights"
    SwitchName.WORK_REAR -> "Rear work lights"
    SwitchName.TURN_LEFT -> "Turn left"
    SwitchName.TURN_RIGHT -> "Turn right"
    SwitchName.HAZARD -> "Hazard lights"
    SwitchName.NEXT_MACHINE -> "Next machine"
    SwitchName.FOLD -> "Fold"
    SwitchName.POWER -> "Power"
    SwitchName.LOWER -> "Lower"
    SwitchName.UNLOAD -> "Unload"
    SwitchName.COVER -> "Cover"
    SwitchName.PIPE -> "Pipe"
    SwitchName.TIP_SIDE -> "Tip side"
    SwitchName.STRAW -> "Straw"
    SwitchName.WORK_MODE -> "Work mode"
    SwitchName.AUTO_DROP -> "Auto drop"
    SwitchName.BALE_SIZE -> "Bale size"
  }
