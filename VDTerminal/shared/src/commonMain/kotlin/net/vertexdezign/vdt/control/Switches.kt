package net.vertexdezign.vdt.control

import net.vertexdezign.vdt.ClientMessage
import net.vertexdezign.vdt.CruiseAction
import net.vertexdezign.vdt.LightTarget
import net.vertexdezign.vdt.TirePressureScope
import net.vertexdezign.vdt.TurnLightState
import net.vertexdezign.vdt.model.AutoDriveData
import net.vertexdezign.vdt.model.Indicator
import net.vertexdezign.vdt.model.Lights
import net.vertexdezign.vdt.model.MotorState
import net.vertexdezign.vdt.model.TireMode
import net.vertexdezign.vdt.model.Vehicle

/**
 * What a switch is called; the dashboard and the Stream Deck plugin each have their own words for it.
 *
 * One that [isChoice] steps through several settings, such as bale sizes, instead of switching on and off. It is never
 * on, but nothing is switched off either, so it is not drawn dimmed.
 */
enum class SwitchName(val isChoice: Boolean = false) {
  ENGINE,
  SPEED_SYNC,
  CRUISE,
  AUTO_DRIVE,
  STEERING_ASSIST,
  GUIDE_LINES,
  TIRE_PRESSURE,
  BEACON,
  LOW_BEAM,
  HIGH_BEAM,
  WORK_FRONT,
  WORK_REAR,
  TURN_LEFT,
  TURN_RIGHT,
  HAZARD,
  NEXT_MACHINE(isChoice = true),
  FOLD,
  POWER,
  LOWER,
  UNLOAD,
  COVER,
  PIPE,
  TIP_SIDE(isChoice = true),
  STRAW(isChoice = true),
  WORK_MODE(isChoice = true),
  AUTO_DROP,
  BALE_SIZE(isChoice = true),
}

/** What is drawn for a switch, which for some depends on the state it is in. */
enum class SwitchIcon {
  ENGINE,
  ENGINE_OFF,
  SPEED_SYNC,
  CRUISE,
  AUTO_DRIVE,
  STEERING_ASSIST,
  GUIDE_LINES,
  TIRE_PRESSURE,
  BEACON,
  LOW_BEAM,
  HIGH_BEAM,
  WORK_FRONT,
  WORK_REAR,
  TURN_LEFT,
  TURN_RIGHT,
  HAZARD,
  NEXT_MACHINE,
  UNFOLDED,
  FOLDED,
  POWER,
  POWER_OFF,
  LOWERED,
  RAISED,
  UNLOAD,
  COVER_OPEN,
  COVER_CLOSED,
  TIP_SIDE,
  SWATH,
  CHOP,
  WORK_MODE,
  AUTO_DROP_ON,
  AUTO_DROP_OFF,
  BALE_SIZE,
}

/** What is written with a switch to say which state it is in: one of our words, or a name or figure from the game. */
sealed interface StateLabel

/** A label that needs no translating: a name the game already localized, a size, or a position such as "2/3". */
data class StateText(val text: String) : StateLabel

/**
 * The word shown with a switch, saying which state it is in. Unloading is the exception: an idle machine has no state
 * to report there, so the word is what a press would do.
 *
 * The word is there because the fill alone is not enough. Fill and brightness do differ between on
 * and off, but a lamp keeps its icon in both states, and the design rules require two states to
 * differ in a word or a shape as well as in colour (`VDTerminal/README.md` → "Design rules").
 */
enum class StateWord : StateLabel {
  ON,
  OFF,
  LOWERED,
  RAISED,
  FOLDED,
  UNFOLDED,
  ROAD,
  FIELD,
  MIXED,
  OPEN,
  CLOSED,
  MOVING,
  SWATH,
  CHOP,
  UNLOAD,
  UNLOADING,
  NOT_READY,
  WRAPPING,
  DROP_BALE,
  DROP_UNFINISHED,
  CLOSE_TAILGATE,
  TIP_PLATFORM,
}

/**
 * What one switch shows right now, and what a press on it would send.
 *
 * [icon] is the icon for the *state*: a machine folded and unfolded, or an engine running and off, differ in shape, not
 * just in fill. [on] drives the fill.
 *
 * [command] is null when the game would refuse the press right now (Speed Sync with nothing in range,
 * AutoDrive with no destination). The switch is still drawn with its state, but it does nothing when
 * pressed. That is not the same as having no state at all, where [VehicleSwitch.stateOf] returns null and
 * the switch says it is unavailable.
 *
 * [second] goes with [command] where one press switches two machines; whoever sends a press sends all [commands].
 *
 * [ends] are the commands for off and for on, whichever it is at. Not given for a choice, nor for dropping a bale.
 */
data class SwitchState(
  val on: Boolean,
  val word: StateLabel,
  val icon: SwitchIcon,
  val command: ClientMessage?,
  val second: ClientMessage? = null,
  val ends: SwitchEnds? = null,
) {
  val commands: List<ClientMessage> get() = listOfNotNull(command, second)

  /** Whether it is at [wanted]; a mixed one is at neither. */
  fun isAt(wanted: Boolean): Boolean = on == wanted && word != StateWord.MIXED

  /**
   * What takes the switch to on or off when that is asked for outright, as a Stream Deck's multi-action does; empty when
   * the game would refuse. Complete even if it looks to be there already, as an earlier press may be on its way.
   */
  fun commandsTo(wanted: Boolean): List<ClientMessage> = when {
    ends != null -> if (wanted) ends.on else ends.off
    wanted == on -> emptyList()
    else -> commands
  }
}

/** What switches off and what switches on. */
data class SwitchEnds(val off: List<ClientMessage>, val on: List<ClientMessage>) {
  constructor(to: (Boolean) -> ClientMessage?) : this(listOfNotNull(to(false)), listOfNotNull(to(true)))
}

/**
 * One switch on the vehicle or on a machine of its rig: what the dashboard's action button and a Stream Deck key can be
 * pointed at.
 *
 * [id] is persisted in page layouts, so it must never change once shipped. [icon] is the switch's
 * identity in a picker and where it has no state to show. [slot] is the machine it acts on, for the switches that exist
 * once per machine.
 *
 * Every command here carries the **absolute** target worked out from the state being shown, never a
 * toggle. The command channel can drop or repeat a message, and a repeated "set on" does no harm
 * where a repeated toggle would switch the light straight back off (see [ClientMessage]). The game's
 * raw input actions are deliberately not offered for the same reason: pressing a key is a toggle.
 * An action without any state to show, such as resetting the bale counter, is left out.
 */
class VehicleSwitch internal constructor(
  val id: String,
  val name: SwitchName,
  val icon: SwitchIcon,
  val slot: MachineSlot? = null,
  private val read: (Vehicle, AutoDriveData?) -> SwitchState?,
) {
  /**
   * The state on [vehicle], or null when there is none to show: no vehicle, or a vehicle without
   * this switch (no beacon, no Speed Sync installed, nothing hitched at the rear). [autoDrive] is
   * AutoDrive's network channel, which is needed only to tell whether a start would be refused.
   */
  fun stateOf(vehicle: Vehicle?, autoDrive: AutoDriveData? = null): SwitchState? = vehicle?.let { read(it, autoDrive) }
}

/**
 * An on/off switch: the fill and the word carry the state, and [icon] only where it has a shape for each. [to] is the
 * command for on or for off, null where the game would refuse it.
 */
internal fun onOff(
  on: Boolean,
  icon: SwitchIcon,
  word: StateWord = if (on) StateWord.ON else StateWord.OFF,
  to: (Boolean) -> ClientMessage?,
) = SwitchState(on, word, icon, command = to(!on), ends = SwitchEnds(to))

private fun light(id: String, name: SwitchName, icon: SwitchIcon, target: LightTarget, get: (Lights) -> Boolean?) =
  VehicleSwitch(id, name, icon) { v, _ ->
    v.lights?.let(get)?.let { on -> onOff(on, icon) { ClientMessage.SetLight(target, it) } }
  }

/** Left, right and hazard are one setting in the game: choosing one replaces the others, and off clears them all. */
private fun turnLight(
  id: String,
  name: SwitchName,
  icon: SwitchIcon,
  target: TurnLightState,
  get: (Indicator) -> Boolean,
) = VehicleSwitch(id, name, icon) { v, _ ->
  v.lights?.indicator?.let(get)?.let { on ->
    onOff(on, icon) { ClientMessage.SetTurnLight(if (it) target else TurnLightState.OFF) }
  }
}

/**
 * What a press on the steering assist sends, or null where the game would refuse it: it needs a line to follow, and it
 * picks one only in its own mode, on a field. Letting go is always possible.
 */
val Vehicle.steeringAssistCommand: ClientMessage?
  get() = gps?.let { steeringAssistTo(!it.active) }

private fun Vehicle.steeringAssistTo(on: Boolean): ClientMessage? {
  val canEngage = (gps?.course?.segmentIndex ?: -1) > 0 && ai?.active != true
  return ClientMessage.SetGpsSteering(on).takeIf { !on || canEngage }
}

/** Every switch there is, in the order a picker lists them. */
object Switches {
  val all: List<VehicleSwitch> =
    listOf(
      VehicleSwitch("engine", SwitchName.ENGINE, SwitchIcon.ENGINE) { v, _ ->
        v.motor?.let { motor ->
          // Running and nothing looser, as on the engine panel: a key turned or a starter cranking
          // is not a running engine, and a press from either asks for ON again rather than cancelling.
          val running = motor.state.isRunning
          onOff(running, if (motor.state == MotorState.OFF) SwitchIcon.ENGINE_OFF else SwitchIcon.ENGINE) {
            ClientMessage.SetMotorState(on = it)
          }
        }
      },
      VehicleSwitch("speedSync", SwitchName.SPEED_SYNC, SwitchIcon.SPEED_SYNC) { v, _ ->
        // Inert where the mod's own key would refuse (nothing in range, a helper driving), as on the
        // engine panel. The switch stays, so it is there to use when you pull up beside the combine.
        v.speedSync?.let { sync ->
          onOff(sync.active, SwitchIcon.SPEED_SYNC) { ClientMessage.SetSpeedSync(it).takeIf { sync.available } }
        }
      },
      VehicleSwitch("cruise", SwitchName.CRUISE, SwitchIcon.CRUISE) { v, _ ->
        v.cruiseControl?.let { cruise ->
          onOff(cruise.active == true, SwitchIcon.CRUISE) {
            ClientMessage.SetCruiseControl(if (it) CruiseAction.ENABLE else CruiseAction.DISABLE)
          }
        }
      },
      VehicleSwitch("autoDrive", SwitchName.AUTO_DRIVE, SwitchIcon.AUTO_DRIVE) { v, network ->
        v.autoDrive?.let { ad ->
          // A start is refused without a destination or a route network, as AutoDrive's own button
          // refuses it. Stopping is always allowed.
          val canStart = ad.target != null && network?.destinations?.isNotEmpty() == true
          onOff(ad.active, SwitchIcon.AUTO_DRIVE) { on ->
            ClientMessage.SetAutoDriveActive(on).takeIf { !on || canStart }
          }
        }
      },
      VehicleSwitch("steeringAssist", SwitchName.STEERING_ASSIST, SwitchIcon.STEERING_ASSIST) { v, _ ->
        v.gps?.let { gps ->
          onOff(
            gps.active,
            SwitchIcon.STEERING_ASSIST,
            // "Off" would leave open why a press does nothing: there is no line yet, or another mode is selected.
            word = when {
              gps.active -> StateWord.ON
              v.steeringAssistCommand == null -> StateWord.NOT_READY
              else -> StateWord.OFF
            },
            to = v::steeringAssistTo,
          )
        }
      },
      VehicleSwitch("guideLines", SwitchName.GUIDE_LINES, SwitchIcon.GUIDE_LINES) { v, _ ->
        v.gps?.let { gps ->
          onOff(gps.linesVisible, SwitchIcon.GUIDE_LINES) { ClientMessage.SetGpsLinesVisible(it) }
        }
      },
      VehicleSwitch("tirePressure", SwitchName.TIRE_PRESSURE, SwitchIcon.TIRE_PRESSURE) { v, _ ->
        TireRig.of(v)?.let { rig ->
          // Road and field are two modes, not on and off. The fill marks field, the mode that
          // changes how the machine drives, and the word always names which mode it is in. A mixed
          // rig goes to road, as the whole-rig key does.
          val mode = rig.mode
          SwitchState(
            on = mode == TireMode.FIELD,
            word = when (mode) {
              TireMode.ROAD -> StateWord.ROAD
              TireMode.FIELD -> StateWord.FIELD
              else -> StateWord.MIXED
            },
            icon = SwitchIcon.TIRE_PRESSURE,
            command = ClientMessage.SetTirePressure(TirePressureScope.ALL, rig.switchesToRoad),
            ends = SwitchEnds { field -> ClientMessage.SetTirePressure(TirePressureScope.ALL, road = !field) },
          )
        }
      },
      light("light.beacon", SwitchName.BEACON, SwitchIcon.BEACON, LightTarget.BEACON) { it.beaconLight },
      light("light.lowBeam", SwitchName.LOW_BEAM, SwitchIcon.LOW_BEAM, LightTarget.LOW_BEAM) { it.light?.lowBeam },
      light("light.highBeam", SwitchName.HIGH_BEAM, SwitchIcon.HIGH_BEAM, LightTarget.HIGH_BEAM) { it.light?.highBeam },
      light("light.workFront", SwitchName.WORK_FRONT, SwitchIcon.WORK_FRONT, LightTarget.WORK_FRONT) {
        it.workLight?.front
      },
      light("light.workRear", SwitchName.WORK_REAR, SwitchIcon.WORK_REAR, LightTarget.WORK_BACK) {
        it.workLight?.back
      },
      // The mod reports hazards as both sides at once; a signal is on only when it is the one chosen.
      turnLight("turn.left", SwitchName.TURN_LEFT, SwitchIcon.TURN_LEFT, TurnLightState.LEFT) { it.left && !it.hazard },
      turnLight("turn.right", SwitchName.TURN_RIGHT, SwitchIcon.TURN_RIGHT, TurnLightState.RIGHT) {
        it.right && !it.hazard
      },
      turnLight("hazard", SwitchName.HAZARD, SwitchIcon.HAZARD, TurnLightState.HAZARD) { it.hazard },
      VehicleSwitch("nextMachine", SwitchName.NEXT_MACHINE, SwitchIcon.NEXT_MACHINE) { v, _ -> nextMachine(v) },
    ) + MachineSlot.entries.flatMap(::machineSwitches)

  fun byId(id: String): VehicleSwitch? = all.firstOrNull { it.id == id }
}
