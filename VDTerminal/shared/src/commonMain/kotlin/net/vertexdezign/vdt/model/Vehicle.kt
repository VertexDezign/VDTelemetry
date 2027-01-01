package net.vertexdezign.vdt.model

import kotlinx.serialization.Serializable

@Serializable
data class Vehicle(
  val name: String = "",
  /** Which model of machine this is (mod version 42); null from an older mod. */
  val model: MachineModel? = null,
  val type: String = "",
  val speed: Speed? = null,
  val brand: Brand? = null,
  val operatingTime: OperatingTime? = null,
  /** Drivable's odometer (mod version 27); null on anything that cannot be driven. */
  val odometer: Odometer? = null,
  val motor: Motor? = null,
  val lights: Lights? = null,
  val steering: Steering? = null,
  val gps: Gps? = null,
  val ai: Ai? = null,
  val cruiseControl: CruiseControl? = null,
  /** Vehicle Speed Sync, when that mod is installed and handles this machine (mod version 33). */
  val speedSync: SpeedSync? = null,
  /** AutoDrive, when that mod is installed and drives this machine (mod version 34). */
  val autoDrive: AutoDrive? = null,
  /** Variable Tire Pressure, when that mod is installed and this machine's wheels have it (mod version 36). */
  val tirePressure: TirePressure? = null,
  val isTurnedOn: Boolean? = null,
  val foldable: FoldableState? = null,
  val lowered: Boolean? = null,
  val fillUnits: FillUnits? = null,
  val mass: Mass? = null,
  val pipe: Pipe? = null,
  val cover: Cover? = null,
  val wearable: Wearable? = null,
  val schema: Schema? = null,
  val selection: Selection? = null,
  val discharge: Discharge? = null,
  val tipping: Tipping? = null,
  val harvest: Harvest? = null,
  val cutter: Cutter? = null,
  val workMode: WorkMode? = null,
  val workWidth: WorkWidth? = null,
  val workAreas: List<WorkArea> = emptyList(),
  val baleCounter: BaleCounter? = null,
  val baler: Baler? = null,
  val baleWrapper: BaleWrapper? = null,
  val sowing: Sowing? = null,
  val spraying: Spraying? = null,
  val plow: Plow? = null,
  val tillage: Tillage? = null,
  val mixer: Mixer? = null,
  val tensionBelts: TensionBelts? = null,
  /** The machine drowned and needs a reset (mod version 27). See [Implement.broken]. */
  val broken: Boolean = false,
  /** On a tool hitched to a loader's tool joint (mod version 30). See [LoaderTool]. */
  val loaderTool: LoaderTool? = null,
  /** A self-propelled loader's own cylinders (mod version 30). See [LoaderCylinder]. */
  val loaderCylinders: List<LoaderCylinder> = emptyList(),
  val precisionFarming: PrecisionFarming? = null,
  /** Advanced Damage System, when that mod is installed and manages this machine. See [Ads]. */
  val ads: Ads? = null,
  val implement: List<Implement> = emptyList(),
  val combined: Combined? = null,
)

/**
 * A model of machine: the same for every copy of it, in every savegame and for every player. It does not
 * tell two identical tractors apart, since the game has no id for one machine that a multiplayer client knows.
 */
@Serializable
data class MachineModel(
  /** The machine's config file, without the mods folder: `data/vehicles/…` or `FS25_SomeMod/…`. */
  val key: String = "",
  /** [Vehicle.name] without the name of the helper driving it. */
  val name: String = "",
)

/**
 * [direction] is the way the machine is *travelling*, and the game reports it as stopped below
 * walking pace — so it goes blank whenever the tractor is standing still. What the transmission is
 * *set to* is [Motor.direction], which does not.
 *
 * [limit] (mod version 27) is the working-speed cap in km/h — the tightest limit of every machine on
 * the rig that is working right now (a lowered cultivator, a running sprayer), already cut by the
 * root's damage. It is what the game hands the motor alongside the cruise-control speed. **Null while
 * nothing is working**, which means no limit rather than an unknown one.
 */
@Serializable
data class Speed(
  val value: Float = 0f,
  val unit: String = "",
  val direction: DriveDirection = DriveDirection.STOPPED,
  val limit: Float? = null,
)

/**
 * [image] (mod version 24) is the logo's absolute path — in the game install for a base-game brand,
 * in the DLC or mod folder otherwise. A file on the player's machine, never fetched by the app directly: the server looks it up by [name] and serves it at
 * `/api/brand-image/{name}`. It names the `.png` the brand's XML declared, although only a `.dds`
 * ships beside it.
 */
@Serializable
data class Brand(val name: String? = null, val title: String? = null, val image: String? = null)

// ---------------------------------------------------------------------------
// Steering (mod version 10)
// ---------------------------------------------------------------------------

/**
 * How the machine is set up to be driven, as opposed to where it is going.
 *
 * The two halves are independent and either can be absent: a telehandler has steering modes and a
 * fixed seat, a Fendt with a reversible console the other way round, a Xerion both at once.
 *
 * [reversed] is null when the vehicle has no reversible driving position at all — which is a
 * different thing from `false`, meaning it has one and is facing the normal way. Only the second is
 * worth drawing an indicator for.
 */
@Serializable
data class Steering(
  val mode: SteeringMode? = null,
  val reversed: Boolean? = null,
  /** The seat is mid-swivel: the animation is running and the machine is briefly neither way round. */
  val changing: Boolean = false,
)

/**
 * The steering mode a crab-steering machine is in — [index] of [count], counting from 1. [count] is
 * every mode the machine has rather than every one it could be put in this moment; the engine draws
 * that distinction but only a mod that overrides its availability test can make the two differ.
 *
 * [name] is the game's own wording, out of the vehicle's XML and translated; it is all the game
 * itself shows for a mode, and being free text it is not something a glyph can be picked from. That
 * is what [layout] is for: the mod derives it from the wheels themselves — which of them answer the
 * steering wheel, and whether the two ends turn the same way — so it means the same thing on a base
 * game telehandler and on a mod nobody has seen.
 *
 * [layout] is null when the machine can't be read that way (a single axle, a frame that steers on
 * its own joint). [name] still arrives, so there is always something to fall back on.
 */
@Serializable
data class SteeringMode(
  val name: String = "",
  val index: Int = 0,
  val count: Int = 0,
  val layout: SteeringLayout? = null,
)

/**
 * Which wheels a steering mode steers, and whether the two ends agree.
 *
 * There are two ways a machine crabs, and they are not the same mode. The usual one holds every
 * wheel over at a rest angle and goes on steering from there — the axles keep whatever senses they
 * had, so such a mode is *not* told apart from four-wheel steering by which way the wheels turn. It
 * bakes the direction in, which is why a machine built that way offers two of them, [CRAB_LEFT] and
 * [CRAB_RIGHT]. The other steers the rear axle along with the front and holds nothing over, giving
 * [CRAB], which walks whichever way the driver turns and so has no side of its own.
 */
@Serializable
enum class SteeringLayout {
  /** Only the front wheels answer the steering wheel — what most machines do all the time. */
  FRONT,

  /** Only the rear ones, as a combine or a telehandler steers. */
  BACK,

  /** Both ends, turning opposite ways: the tight turn a four-wheel-steer machine is bought for. */
  ALL_WHEEL,

  /** Both ends the same way, so the machine tracks diagonally, in whichever direction it is steered. */
  CRAB,

  /** Every wheel held over to the left, so the machine tracks diagonally: a left dog walk. */
  CRAB_LEFT,

  /** The same, held the other way. */
  CRAB_RIGHT,
}

@Serializable
data class OperatingTime(val value: String = "", val unit: String = "")

/** Kilometres driven, to a tenth, as the cab's own odometer counts them. */
@Serializable
data class Odometer(val value: Double = 0.0, val unit: String = "")

// ---------------------------------------------------------------------------
// Motor
// ---------------------------------------------------------------------------

@Serializable
data class Motor(
  val state: MotorState = MotorState.OFF,
  val temperatur: Temperatur? = null,
  val rpm: Rpm? = null,
  val load: Load? = null,
  val gear: Gear? = null,
  /**
   * The direction the transmission is **set to** — the motor's own answer, and the one the game
   * prints on a vehicle's dashboard as F / R / N. Unlike [Speed.direction] it holds at a standstill,
   * which is what makes it worth showing on a cluster.
   *
   * [DriveDirection.STOPPED] here means **neutral**, not "not moving": with automatic direction
   * change the motor reports neutral below about 1 km/h. Null means the mod predates the field
   * (before version 6) or the vehicle has no motor to ask.
   */
  val direction: DriveDirection? = null,
  val maxSpeed: MaxSpeed? = null,
  val fillUnits: MotorFillUnits? = null,
  // The three drivetrain telltales below come from an optional integration: Enhanced Vehicle
  // (FS25_EnhancedVehicle) or More Vehicle Controls (FS25_moreVehicleControls). `null` means "we
  // don't know" — neither mod is installed, or it doesn't manage this vehicle (More Vehicle Controls
  // leaves `awd` null on a machine without a centre differential) — and must never be
  // rendered as "off": an unlit diff-lock lamp is a claim, and we don't have the state to make it.
  val diffLock: DiffLock? = null,
  val awd: Boolean? = null,
  val parkingBrake: Boolean? = null,
)

/**
 * A temperature and the gauge it is read on. [min] / [max] are the scale's ends, not the safe range —
 * the base game's coolant gauge is 20..120 °C and the mod keeps that frame whatever drives the value,
 * so two temperature bars stay comparable.
 *
 * Under Advanced Damage System [value] is **that mod's** engine temperature, which is the only one
 * worth having: it can sit below [min] on a cold morning (the model is anchored to the ambient
 * temperature), and the vanilla figure it replaces is never synced to a multiplayer client at all.
 */
@Serializable
data class Temperatur(val value: Int = 0, val min: Int = 0, val max: Int = 0, val unit: String = "")

/**
 * Engine speed, and the face of the gauge it is read on.
 *
 * [value] is **0 whenever the crankshaft is not turning** (mod version 15) — neither
 * [MotorState.ON] nor [MotorState.STARTING]. The game stops updating its own figure when the motor
 * stops rather than clearing it, and on a multiplayer client a smoothed remnant of idle used to
 * survive the shutdown and sit under 100 rpm on a machine that was plainly off. [min] / [max] are
 * the scale's ends and keep describing it whatever the engine is doing.
 */
@Serializable
data class Rpm(val value: Int = 0, val min: Int = 0, val max: Int = 0)

/** Engine load in percent. [value] is 0 on a stopped engine, on the same rule as [Rpm.value]. */
@Serializable
data class Load(val value: Double = 0.0, val min: Int = 0, val max: Int = 0, val unit: String = "")

/**
 * What the transmission is in.
 *
 * [value] is a gear *name*, not a number: a geared tractor reports `"12"`, but a machine with no
 * discrete gears — a combine, a CVT, anything fully automatic — reports `"D"` / `"R"`, and either
 * kind reports `"N"` in neutral.
 *
 * [group] is the range the gear sits in (`"E"`, `"M"`), and **only a transmission that has ranges
 * reports one** — the mod drops the placeholder the engine hands back for the rest, so an empty
 * group means "this machine has no ranges" rather than "we didn't look". A ranged transmission with
 * its range lever out reports `"N"` here, which is a range like any other.
 */
@Serializable
data class Gear(val value: String = "", val isNeutral: Boolean = false, val group: String = "")

@Serializable
data class MaxSpeed(val forward: Int? = null, val backward: Int? = null)

/** Motor fill units use fixed, named children (`fuel`/`def`/`air`) — distinct from [FillUnits]. */
@Serializable
data class MotorFillUnits(val fuel: FillUnit? = null, val def: FillUnit? = null, val air: FillUnit? = null)

/**
 * Front / rear differential locks, from Enhanced Vehicle or More Vehicle Controls.
 *
 * The two sides are reported independently and each is null on its own: the integration only sets a
 * side once the mod hands it a boolean, so a tractor with a rear lock only yields
 * `front == null`. Same rule as [Motor.diffLock] itself — null is "unknown", not "unlocked".
 */
@Serializable
data class DiffLock(val front: Boolean? = null, val back: Boolean? = null)

// ---------------------------------------------------------------------------
// Fill units (repeated `fillUnit` form, used by vehicle / implement / combined)
// ---------------------------------------------------------------------------

@Serializable
data class FillUnits(val fillUnit: List<FillUnit> = emptyList())

/**
 * Shared fill-unit shape: a fill level plus descriptive attributes.
 *
 * [value] is fractional, not a count of litres. A `Consumable` unit (bale net / twine / wrap) is
 * measured in **slots**, and the mod reports the game's display level — spare rolls in storage *plus*
 * the partially-used one on the machine — so one spare and a half-used roll reads `1.5`. Rendering it
 * as a whole number is a per-unit decision: see [precision] and [display].
 */
@Serializable
data class FillUnit(
  val value: Float = 0f,
  val type: String? = null,
  val title: String = "",
  val unit: String = "",
  val capacity: Int = 0,
  val fillLevelPercentage: Int = 0,
  val usage: Float? = null,
  /** Decimals the game prints for this unit. Absent means 0 — *not* a rounding hint for [value]. */
  val precision: Int = 0,
  val display: FillDisplayType = FillDisplayType.BAR,
)

/**
 * How the game draws this fill unit's level.
 *
 * [STEP] means one segment per unit of capacity, with the current segment filled fractionally — how
 * consumables are shown, where capacity is a slot count. [BAR] is the default continuous bar.
 */
@Serializable
enum class FillDisplayType { BAR, STEP }

// ---------------------------------------------------------------------------
// Lights
// ---------------------------------------------------------------------------

@Serializable
data class Lights(
  val indicator: Indicator? = null,
  val beaconLight: Boolean? = null,
  val light: Light? = null,
  val workLight: WorkLight? = null,
)

@Serializable
data class Indicator(val left: Boolean = false, val right: Boolean = false, val hazard: Boolean = false)

@Serializable
data class Light(val lowBeam: Boolean = false, val highBeam: Boolean = false)

@Serializable
data class WorkLight(val front: Boolean = false, val back: Boolean = false)

// ---------------------------------------------------------------------------
// GPS / AI / cruise control
// ---------------------------------------------------------------------------

/**
 * [linesVisible] is the odd one out: the steering-assist guide lines are drawn from a *global* client
 * setting, not from vehicle state. It rides here because it only means anything for a vehicle that
 * has the steering spec — which is exactly when the mod emits a `gps` subtree at all.
 */
@Serializable
data class Gps(
  val enabled: Boolean = false,
  val active: Boolean = false,
  val heading: Int = 0,
  val headingUnit: String = "",
  val linesVisible: Boolean = false,
  /** Null when the vehicle has no steering course — off a field, or not in steering-assist mode. */
  val course: GpsCourseState? = null,
)

/**
 * The live half of the steering course: which line, how far off it, how far to its end, which lines
 * are done. It rides on the 10 Hz telemetry because all of it changes as you drive; the geometry it
 * indexes into is its own channel ([GpsCourseData], `gpsCourse.json`), rewritten only when the course
 * itself changes.
 *
 * [courseId] joins the two. A consumer must **ignore [segmentIndex] and [worked] unless the course
 * geometry it holds carries the same id**: the mod publishes a new id the moment the game replaces
 * the course, and the geometry file follows a beat later, so for that beat these indices refer to
 * lines the app has not received yet.
 */
@Serializable
data class GpsCourseState(
  val courseId: String = "",
  /** The line being followed; -1 when the game has not picked one (nothing to engage on). */
  val segmentIndex: Int = -1,
  /** Which side of the line the game has the vehicle assigned to. */
  val isLeft: Boolean = false,
  val segmentCount: Int = 0,
  val workedCount: Int = 0,
  /**
   * Hex bitmask over segment indices, four per character: character *k* covers indices `4k-3..4k`,
   * bit 0 being the lowest of those, and the all-zero tail is trimmed. Read it through [isWorked]
   * rather than by hand.
   *
   * The game's own flag, which it sets after 2.5 s of steering on a line whether or not anything was
   * worked. The dashboard draws and counts [CourseProgress] instead, the stretches actually driven;
   * this stays in the contract as the raw record of what the game believes.
   */
  val worked: String? = null,
  /**
   * Signed cross-track error in meters — **positive means right of the line**, in the sense the
   * game itself uses (its `sideOffset` shifts a line left by `(dirZ, -dirX)`), measured relative to
   * the direction of travel so driving a line the other way does not mirror it. Null until the game
   * has a line picked.
   */
  val deviationM: Float? = null,
  /** Meters of the current line left ahead of the vehicle; null while no line is picked. */
  val distanceToEndM: Float? = null,
) {
  /** Whether the line with the mod's 1-based [index] has been worked. */
  fun isWorked(index: Int): Boolean {
    val mask = worked ?: return false
    if (index < 1) return false
    val char = mask.getOrNull((index - 1) / 4) ?: return false
    val nibble = char.digitToIntOrNull(16) ?: return false
    return (nibble shr ((index - 1) % 4)) and 1 == 1
  }
}

@Serializable
data class Ai(val active: Boolean = false)

@Serializable
data class CruiseControl(val targetSpeed: Float? = null, val active: Boolean? = null)

/**
 * **Vehicle Speed Sync**'s lamp (FS25_VehicleSpeedSync, issue #145): the driver has tied this machine's
 * speed to the nearest moving one — the tractor running beside a combine it is unloading. Null when
 * the mod isn't installed, so "not synced" is only ever said by a mod that could be.
 *
 * The speed being followed is the machine's own, so it is on the speedometer already; and the mod's
 * cruise-control copy just sets [CruiseControl.targetSpeed]. See the mod's
 * `src/integrations/VehicleSpeedSync.lua`.
 */
@Serializable
data class SpeedSync(
  val active: Boolean = false,
  /** Synced, but the other machine has not started moving yet. Only ever true with [active]. */
  val waiting: Boolean = false,
  /**
   * Whether the mod's own key would switch it right now — always while [active], since switching off
   * needs nothing; otherwise only with another machine's engine running within the mod's 25 m, no AI
   * helper driving, and the feature on in the mod's settings. What greys out the terminal's toggle
   * ([net.vertexdezign.vdt.ClientMessage.SetSpeedSync]), and the command asks the mod the same thing.
   */
  val available: Boolean = false,
)

// ---------------------------------------------------------------------------
// Tyre pressure (mod version 36)
// ---------------------------------------------------------------------------

/**
 * **Variable Tire Pressure**'s inflation system on one machine (FS25_VariableTirePressure, issue #193):
 * the tyres run at a road pressure or a lower field pressure, and the compressor moves them between the
 * two over a few seconds. Null when the mod isn't installed *or* this machine's wheels were not bought
 * with the system — the mod rides on every wheeled machine but works only on those.
 *
 * Both a vehicle and its implements carry one; the tractor's key and the implements' key are the two
 * scopes [net.vertexdezign.vdt.ClientMessage.SetTirePressure] switches. See the mod's
 * `src/integrations/VariableTirePressure.lua`.
 */
@Serializable
data class TirePressure(
  val mode: TireMode = TireMode.ROAD,
  /** Pressure now, in bar — the mean of the axles while they run apart ([front]/[rear]). */
  val bar: Float = 0f,
  /** Where the compressor is taking it; equal to [bar] once it has settled. */
  val targetBar: Float = 0f,
  /** The road setpoint, always the higher of the two — the axles' mean while they run apart. Null on a file that lacked it. */
  val roadBar: Float? = null,
  /** The field setpoint. */
  val fieldBar: Float? = null,
  /**
   * Each axle, only while they run apart: the player gave front and rear different setpoints in the
   * mod's window. Otherwise the mod moves both as one.
   */
  val front: TireAxle? = null,
  val rear: TireAxle? = null,
) {
  /**
   * Which way the pressure is moving, or null when it has settled. Off [bar] against [targetBar]
   * rather than a flag of the mod's: the two meet exactly when the transition ends, and a pressure the
   * player froze half-way (the mod's "pressure memory") has its target pulled to where it stopped.
   */
  val change: TireChange?
    get() = when {
      targetBar - bar > SETTLED_BAR -> TireChange.INFLATING
      bar - targetBar > SETTLED_BAR -> TireChange.DEFLATING
      else -> null
    }

  private companion object {
    /** Below this the two are the same pressure, rounded apart (the mod writes two decimals). */
    const val SETTLED_BAR = 0.015f
  }
}

/** One axle of a tractor that runs them apart. */
@Serializable
data class TireAxle(val bar: Float = 0f, val mode: TireMode = TireMode.ROAD)

@Serializable
enum class TireMode {
  ROAD,
  FIELD,

  /**
   * A tractor's axles in different modes, one at road and one at field. Never on an axle itself. Not
   * reachable in Variable Tire Pressure 1.0.0.13, whose bound keys move both axles together (see the mod's
   * `src/integrations/VariableTirePressure.lua`); handled so a later version that binds its axle keys
   * reads right.
   */
  MIXED,
}

enum class TireChange {
  INFLATING,
  DEFLATING,
}

// ---------------------------------------------------------------------------
// Wear
// ---------------------------------------------------------------------------

/**
 * Vanilla wear, wash and damage.
 *
 * [damage] is **pinned to 0 on any vehicle Advanced Damage System manages** — ADS replaces the
 * vanilla damage model and the server zeroes this every tick. An implement's is still real (ADS
 * attaches to motorized vehicles only). Where ADS is installed a machine's condition is behind ADS's
 * own workshop inspection, and is not exported at all.
 */
@Serializable
data class Wearable(val damage: Int = 0, val wear: Int = 0, val dirt: Int = 0, val unit: String = "")

/**
 * Load straps (mod version 27): [fastened] of [count] are done up, and all of them is the game's own
 * "all fastened".
 *
 * Says nothing about whether anything is on the bed — the game only looks when a strap is tightened,
 * so an unstrapped load is invisible to it. A "load not secured" warning pairs this with the
 * machine's fill units or mass.
 */
@Serializable
data class TensionBelts(val fastened: Int = 0, val count: Int = 0)

/**
 * Where the linkage an implement hangs off sits in its travel (mod version 27), in percent with 100
 * at the top — the game's `bottomArmPosition` dashboard value. It belongs to the *parent's* joint, so
 * it is on the implement: a tractor's front linkage reads on the front implement, the rear one on the
 * rear.
 *
 * [min] and [max] are where the arm stops for *this* implement when lowered and when raised. The game
 * works them out from the implement, so they are not the arm's mechanical limits and differ from
 * one implement to the next.
 */
@Serializable
data class Hitch(val position: Int = 0, val min: Int? = null, val max: Int? = null)

// ---------------------------------------------------------------------------
// Pipe / cover
// ---------------------------------------------------------------------------

/**
 * Unloading pipe (combines, auger wagons).
 *
 * The game reads positions from the vehicle's XML, so [numStates] is often greater than 2 and
 * [state] alone can't distinguish "half out" from "fully out". [current] is `0` *while the pipe is
 * moving* and `1..numStates` once it settles, where `1` is fully retracted; [target] is where it is
 * heading, so `current != target` means it is still travelling.
 */
@Serializable
data class Pipe(
  val state: PipeState = PipeState.RETRACTED,
  val current: Int = 0,
  val target: Int = 0,
  val numStates: Int = 0,
)

/**
 * Tarp / cover. A vehicle can have several (a trailer with separate sections): [index] is `0` when
 * everything is closed, otherwise the 1-based index of the open one, out of [count].
 */
@Serializable
data class Cover(val state: CoverType = CoverType.CLOSED, val index: Int = 0, val count: Int = 0)

// ---------------------------------------------------------------------------
// Schema (rig diagram) + selection
// ---------------------------------------------------------------------------

/**
 * The object's silhouette in the game's rig diagram, and where children hang off it.
 *
 * These are the engine's raw values — the mod does no layout arithmetic, so composing offsets,
 * rotations and [SchemaJoint.invertX] down the implement tree is this side's job. The game's own
 * implementation (`InputHelpDisplay.collectVehicleSchemaDisplayOverlays`) is the reference: each
 * child indexes its parent's [attacherJoint] list via [Implement.jointDescIndex], and the walk is
 * depth-capped at 5.
 */
@Serializable
data class Schema(
  /** `VEHICLE` / `HARVESTER` / `TRAILER` / … — mod-prefixed for modded silhouettes, `""` if unnamed. */
  val name: String = "",
  val offsetX: Float = 0f,
  val offsetY: Float = 0f,
  /** Share of the silhouette's width that is padding, so neighbours can be butted up against it. */
  val borderLeft: Float? = null,
  val borderRight: Float? = null,
  val attacherJoint: List<SchemaJoint> = emptyList(),
)

/** One attachment point in a [Schema]: where a child sits relative to this object. */
@Serializable
data class SchemaJoint(
  val x: Float = 0f,
  val y: Float = 0f,
  val rotation: Float = 0f,
  val invertX: Boolean = false,
  /** Extra offset applied while the child is raised rather than lowered. */
  val liftedOffsetX: Float = 0f,
  val liftedOffsetY: Float = 0f,
)

/**
 * What the player's controls are currently acting on. [selected] is the engine's own flag, mirrored
 * onto every object in the rig, so exactly one node in the tree is normally true.
 *
 * [selectable] is whether the game would let the player select this object at all — the engine's own
 * `getCanBeSelected() and not getBlockSelection()`, which is the test it applies when it builds the
 * root's selectable list. It is the gate on **writing** the selection, and it exists because
 * `setSelectedVehicle` does not refuse a machine that fails it: it selects the first machine that
 * passes instead, so an ungated tap can move the selection to somewhere nobody pointed at.
 *
 * Almost everything hitched to a tractor is selectable — `Attachable` overrides the engine's test to
 * `true` outright — so what this usually marks is the **tractor**, and its answer is a fact about the
 * *save* rather than about the machine: `Motorized` allows selection only while automatic motor start
 * is off, since the player then has to select the tractor to start it by hand. On a default save the
 * tractor is therefore not selectable, and the game's own selection key skips it too.
 *
 * Null on a machine that could not answer — an export from before mod version 20, or an object with
 * no selection functions at all. Read that as *unknown*, never as permission.
 */
@Serializable
data class Selection(
  val selected: Boolean = false,
  val selectable: Boolean? = null,
  val controlGroup: ControlGroup? = null,
)

/**
 * The moving-tool group being cycled on a `Cylindered` object (a crane or front loader splits its
 * controls into named groups). [current] is `0` when none is active, otherwise a 1-based index into
 * [names]; [name] is the resolved entry. The game's HUD only ever shows the number.
 *
 * [available] is which of those groups can be switched to **right now**, in the order the game's own
 * selection cycle visits them. Not the same list as [names] and not a cosmetic subset of it: a group
 * whose moving tools are inactive has no sub-selection registered for it, and no argument to
 * `setSelectedVehicle` reaches it. Cycle over this, not over [names], or the control offers a step
 * that does nothing.
 *
 * Empty means **no group can be reached right now** — every declared group's tools are inactive, or
 * the export predates mod version 20 and could not say. The two are not told apart on the wire and
 * do not need to be: neither one names a group a command could reach, so both read as *nothing to
 * step to*. [names] is still the readout.
 */
@Serializable
data class ControlGroup(
  val current: Int = 0,
  val name: String? = null,
  val names: List<String> = emptyList(),
  val available: List<Int> = emptyList(),
)

// ---------------------------------------------------------------------------
// Unloading / tipping / work configuration
// ---------------------------------------------------------------------------

/**
 * Unloading state — trailers, combines, auger wagons.
 *
 * Distinct from [Pipe], which only says where the spout is: this says whether material is actually
 * moving and, via [reason], why it isn't. That reason is the engine's own verdict, the same one
 * behind its on-screen warning, and is not something a dashboard could derive for itself.
 */
@Serializable
data class Discharge(
  val state: DischargeState = DischargeState.OFF,
  /**
   * Whether unloading is permitted **at all** — a master gate (`setIsDischargeAllowed`) other
   * specializations latch off, e.g. while a cover is shut or a machine is mid-fold, and one the engine
   * saves per vehicle.
   *
   * It is **not** a verdict on the spot the machine is standing on: a captured wagon reads `true` here
   * while [reason] says the engine is refusing the trough in front of it. Gating the refusal on this
   * would show the driver nothing at exactly the moment it matters.
   */
  val allowed: Boolean = true,
  val nodeIndex: Int? = null,
  val fillUnitIndex: Int? = null,
  /** Something fillable is under the discharge node right now. */
  val hasObject: Boolean? = null,
  /** The node is pointed at terrain, i.e. tipping on the ground is physically possible here. */
  val hitTerrain: Boolean? = null,
  /**
   * Whether unloading is something a **player can start at all** on this machine, as opposed to
   * something the engine does by itself while the machine works.
   *
   * This is what tells a sprayer or a seeder apart from a trailer. They are `Dischargeable` too —
   * that is how the material leaves them — but it leaves continuously rather than on a command, so
   * the game registers no tip action for them and neither of the engine's `getCanToggleDischarge*`
   * is true. Offer no unload control where this is false: there is nothing for it to do.
   *
   * Null from a mod older than version 19, which is read as "no idea, so assume it can" — the
   * behaviour that shipped before the flag existed.
   */
  val canToggle: Boolean? = null,
  val reason: DischargeReason? = null,
)

@Serializable
enum class DischargeState { OFF, OBJECT, GROUND }

/** Why the game is refusing to unload. `null` means nothing is wrong. */
@Serializable
enum class DischargeReason {
  NOT_ALLOWED_HERE,
  NO_FREE_CAPACITY,
  FILLTYPE_NOT_SUPPORTED,
  TOOLTYPE_NOT_SUPPORTED,
  NO_ACCESS,
  NO_ACCESS_LAND,
}

/**
 * The trough itself moving, as opposed to material leaving it ([Discharge]). A tipper can sit in
 * [TipState.OPENING] with nothing coming out yet.
 *
 * [side] is which tip side is in use on a multi-way tipper and is null until one is chosen;
 * [preferredSide] is the one the next tip will use, so it is always set.
 */
@Serializable
data class Tipping(
  val state: TipState = TipState.CLOSED,
  val side: Int? = null,
  val preferredSide: Int? = null,
  val count: Int? = null,
  /**
   * The sides' localized names, **1-indexed by [side] / [preferredSide]** — so read them as
   * `sides[side - 1]`. Empty on a machine whose sides the game never named.
   */
  val sides: List<String> = emptyList(),
)

@Serializable
enum class TipState { CLOSED, OPENING, OPEN, CLOSING }

/**
 * The combine: what it is threshing, whether crop is flowing into the tank, how much ground it has
 * covered, what it does with the straw, and whether the weather is about to stop it.
 *
 * Present on the machine carrying the `Combine` specialization — self-propelled harvesters, but also
 * towed and stationary ones — which is **not** the machine that carries [Cutter]. The header is its
 * own node on the rig, and the two aspects answer different questions: this one says what is going
 * into the tank, the header says what is coming off the field, and on a converting machine (maize
 * into chaff) those are different materials.
 *
 * The straw pair is what a harvester operator actually changes mid-field. [swathActive] is the live
 * state; [swathAvailable] and [chopperAvailable] say whether the machine offers each at all. Neither
 * of those is the gate for a *control*, though — [canToggleSwath] is; see its own note.
 *
 * [hectares] is the machine's lifetime figure and [hectaresSession] the difference from where it
 * started. Both are exported rather than only the difference, because "started" means different
 * things in multiplayer: on the host it comes from the savegame, on a joined client from the join
 * stream, so a client's session counts from when that player joined.
 */
@Serializable
data class Harvest(
  val swathActive: Boolean = false,
  val swathAvailable: Boolean? = null,
  val chopperAvailable: Boolean? = null,
  /**
   * Whether the engine would accept the straw toggle right now — the machine offers both a swath and
   * a chopper **and** the crop in the tank drops a windrow.
   *
   * The gate a control uses, rather than the two `*Available` flags: the game binds its own
   * `TOGGLE_CHOPPER` key only when both are true, and then refuses anyway — with a blinking warning,
   * having changed nothing — on a crop with no windrow. Maize is the everyday case. An empty tank
   * names no crop and is allowed.
   *
   * Null on an export from before mod version 22, where the question had no answer.
   */
  val canToggleSwath: Boolean? = null,
  /** Crop is entering the tank right now — not the same as the header being over crop. */
  val filling: Boolean = false,
  /**
   * A buffer combine — a forage harvester, a beet or potato harvester — holds what it cuts only until
   * the pipe passes it on, so its fill unit is not a tank and its level is not a level. What such a
   * machine *does* report a level for is something else entirely: the 9900i's only fill unit is its
   * silage-additive tank.
   */
  val bufferCombine: Boolean? = null,
  /** Lifetime worked area, in hectares. */
  val hectares: Double? = null,
  /** Worked area since the machine's counter was last based — see the class note. */
  val hectaresSession: Double? = null,
  /** The crop token being threshed (`SOYBEAN`, `SILAGEMAIZE`), kept from the last valid input. */
  val fruitType: String? = null,
  /** What the tank is taking — `CHAFF` where the machine converts. Joins this to the matching [FillUnit]. */
  val fillType: String? = null,
  /** Localized name of [fillType], the one name here that can be printed as-is. */
  val title: String? = null,
  /** Rain is stopping the threshing now. */
  val rainBlocked: Boolean? = null,
  /**
   * The engine's earlier warning that rain is about to stop it — it fires at a tenth of the rainfall
   * the stop needs, which is roughly half an hour of notice. A machine whose XML allows threshing in
   * the rain answers false to both.
   */
  val rainWarning: Boolean? = null,
  /** Combine XP's own measure of the machine, when that mod is installed. See [CombineXp]. */
  val combineXp: CombineXp? = null,
  /** Realistic Harvesting's model of the machine, when that is the mod installed. Never beside [combineXp]. */
  val realisticHarvesting: RealisticHarvesting? = null,
)

/**
 * FS25_CombineXP's model of the harvester: it measures what the drum is actually taking, compares it
 * against a rated performance derived from the machine's power, and caps the harvesting speed when
 * the drum is over-fed. These are the three numbers the mod's own HUD prints beside the speedometer,
 * plus the two states behind them.
 *
 * The mod's estimates, not game state read back — which is why they are nested here rather than sat
 * flat beside the engine's own fields, and why [load] does not collide with [Cutter.load]. Every
 * field is nullable: the mod divides by measured quantities that can be zero, and a measurement it
 * could not make is dropped rather than encoded as a number.
 */
@Serializable
data class CombineXp(
  /** Tonnes per hour, as the mod's HUD prints it. */
  val throughput: Double? = null,
  /** Tonnes per hectare over the measured window. */
  val yield: Double? = null,
  /** `0..1` of the machine's rated capacity. The mod's HUD shows this ×100 as a percentage. */
  val load: Double? = null,
  /** The crop is too damp for full speed right now. */
  val highMoisture: Boolean? = null,
  /**
   * km/h the limiter is currently allowing. **Absent on a multiplayer client** — the mod computes it
   * server-side and never streams it, so a client would read the load-time default rather than the
   * real limit.
   */
  val speedLimit: Double? = null,
)

/**
 * FS25_RealisticHarvesting's model of the harvester: an engine power balance that caps the speed like
 * [CombineXp]'s, and on top of it grain lost to pushing too hard, the crop's moisture, and a feeder
 * that clogs until the machine stops.
 *
 * **An absent field is one the driver cannot see either.** The mod sells its readouts as electronics
 * packages ([tier]) and its HUD leaves out what the installed one has no sensor for; the export follows
 * it. The server can switch loss, moisture and weeds off as well, or show every readout on every package.
 * [throughput], [yield], [moisture] and [weeds] take tier 3.
 */
@Serializable
data class RealisticHarvesting(
  /** The electronics package, 1 (mechanical) to 4. */
  val tier: Int? = null,
  /** `1` is the engine's capacity; reads past it when overloaded. */
  val load: Double? = null,
  /** The load the limiter steers for, on [load]'s scale. */
  val targetLoad: Double? = null,
  /** Tonnes per hour. */
  val throughput: Double? = null,
  /** Tonnes per hectare. */
  val yield: Double? = null,
  /** km/h the limiter recommends. Streamed, so it is there on a multiplayer client too. */
  val speedLimit: Double? = null,
  /** Percent of the crop being lost right now. From tier 2, and never on a forage or cotton harvester. */
  val loss: Double? = null,
  /** Percent; what it is the moisture *of* is [moistureMode]. */
  val moisture: Double? = null,
  /** Percent, above which the crop counts as damp. */
  val moistureLimit: Double? = null,
  /** Percent, below which the crop is over-dry and shatters. Mod version 41. */
  val moistureMin: Double? = null,
  /** `GRAIN`, `SOIL` (root crops), `SURFACE`, `FORAGE` or `WINDROW`. */
  val moistureMode: String? = null,
  /** [moisture] is over [moistureLimit]. */
  val highMoisture: Boolean? = null,
  /** Percent of weeds in what the header is taking. */
  val weeds: Double? = null,
  /** Null while there is nothing the driver would see of one. */
  val clog: HarvesterClog? = null,
  /** The mod's settings window (Shift+K). Mod version 40. */
  val calibration: HarvesterCalibration? = null,
  /** That window's systems page. From tier 3. Mod version 41. */
  val systems: HarvesterSystems? = null,
)

/**
 * What the parts of a harvester are set to, and what Realistic Harvesting makes of it. Written to by
 * [net.vertexdezign.vdt.ClientMessage.SetHarvesterParameter] and the harvester commands beside it.
 */
@Serializable
data class HarvesterCalibration(
  /** Network object id: tells two harvesters of the same make apart. Stable for a session, not across saves. */
  val machine: Int? = null,
  /** The crop the machine is set for, localized. Null until it has met one. */
  val crop: String? = null,
  /** The parts this kind of machine has: five on a combine, three on the others. */
  val parameters: List<HarvesterParameter> = emptyList(),
  /** What to change first, or that nothing is; localized by the mod. From tier 3. */
  val advice: String? = null,
  /** From tier 2. Null on a machine without a loss sensor, or with crop loss switched off. */
  val losses: HarvesterLosses? = null,
  /** From tier 2. Null where the server does not track the quality, or the crop has none. */
  val quality: HarvesterQuality? = null,
  /** What the machine tunes itself for. Tier 4 only, as are the three below. */
  val strategy: HarvesterStrategy? = null,
  /** The machine keeps itself tuned while it drives. */
  val autoTrim: Boolean? = null,
  /** [autoTrim] is moving a part right now. */
  val trimming: Boolean? = null,
  /** The machine slows down as its feeder clogs. Null with clogging switched off too. */
  val antiSlug: Boolean? = null,
  /** Saving a profile takes tier 2, unless the server shows every readout on every package. */
  val canSave: Boolean = false,
  /** The player's saved profiles, for every crop, then the mod's own for the crops this machine takes. */
  val profiles: List<HarvesterProfile> = emptyList(),
  /** The farmland the machine is on, or was last on. */
  val field: Int? = null,
  /** Meters the header takes. */
  val width: Double? = null,
  /** HP the engine has to give. */
  val engine: Double? = null,
  /** km/h the header allows. */
  val maxSpeed: Double? = null,
  /** Hectares on the mod's trip counter. */
  val area: Double? = null,
  /** Null where the server switched clogging off. */
  val clogging: HarvesterClogging? = null,
)

/** The window's clogging bar. Unlike [HarvesterClog] it is there on a clean feeder and on every tier. */
@Serializable
data class HarvesterClogging(
  /** `0..100`. */
  val level: Double = 0.0,
  /** [net.vertexdezign.vdt.ClientMessage.SetHarvesterReversing] would clear it now: there is a clog, and the machine stands. */
  val canReverse: Boolean = false,
  /** Percent of the speed Anti-Slug takes off right now. */
  val relief: Double? = null,
)

/** What the window's systems page shows. The weather is absent where the server switched moisture off. */
@Serializable
data class HarvesterSystems(
  /** Null while no moisture is measured. */
  val condition: CropCondition? = null,
  /** Localized by the mod. */
  val conditionName: String? = null,
  /** When the crop will be fit to harvest, in the mod's words. */
  val forecast: String? = null,
  /** Percent, as are [soil] (its moisture), [frost] and [dryness]. */
  val dew: Double? = null,
  val soil: Double? = null,
  val frost: Double? = null,
  val dryness: Double? = null,
  /** Degrees Celsius. */
  val air: Double? = null,
  val power: HarvesterPower = HarvesterPower(),
  /** Litres per hour. */
  val fuel: Double = 0.0,
  /** Degrees, as is [pitch]. */
  val roll: Double = 0.0,
  val pitch: Double = 0.0,
  /** The machine levels itself on a slope. */
  val autoLevel: Boolean = false,
  /** Percent worn, and the percent of the crop that costs. */
  val headerWear: Double = 0.0,
  val headerWearLoss: Double = 0.0,
  val machineWear: Double = 0.0,
  val machineWearLoss: Double = 0.0,
)

/** How damp the crop is, or on root crops the soil. */
@Serializable
enum class CropCondition { OPTIMAL, DAMP, WET, DRY, FROZEN }

/** Where the engine's HP go, and how many it has. */
@Serializable
data class HarvesterPower(
  val base: Double = 0.0,
  val header: Double = 0.0,
  val process: Double = 0.0,
  /** Localized by the mod, by the kind of machine: threshing, chopping, cleaning. */
  val processName: String = "",
  val chopper: Double = 0.0,
  /** Lifting root crops. */
  val soil: Double = 0.0,
  val available: Double = 0.0,
)

/** One adjustable part. [value] and [base] are `0..100`, which [min]..[max] is the physical span of. */
@Serializable
data class HarvesterParameter(
  /** What [net.vertexdezign.vdt.ClientMessage.SetHarvesterParameter] takes. */
  val id: String = "",
  /** Localized by the mod. */
  val name: String = "",
  val section: HarvesterSection? = null,
  val value: Double = 0.0,
  /** The physical setting at 0. Null on a part the mod gives no unit. */
  val min: Double? = null,
  /** The physical setting at 100. */
  val max: Double? = null,
  /** The physical step of one press in the mod's window. */
  val step: Double? = null,
  val unit: String? = null,
  /** The factory setting for the [HarvesterCalibration.crop]: where to start from, not where it is best. */
  val base: Double? = null,
  /** Which way to move it, from tier 3. The mod names two parts at most; null on one to leave alone. */
  val advice: HarvesterAdvice? = null,
)

@Serializable
enum class HarvesterSection { SEPARATION, CLEANING }

@Serializable
enum class HarvesterAdvice { RAISE, LOWER }

/** Percent of the crop lost in each section right now, overload and slope included. */
@Serializable
data class HarvesterLosses(
  val separation: Double = 0.0,
  val cleaning: Double = 0.0,
  /** Percent of the crop sent round again. Grain combines only. */
  val tailings: Double? = null,
)

/** The quality of what is in the tank, or of what is being threshed while that is empty. */
@Serializable
data class HarvesterQuality(
  /** 1, the best, to 4. */
  val grade: Int = 0,
  /** Percent of what does not belong in the crop. */
  val impurity: Double = 0.0,
  /** Localized by the mod: trash, dirt or leaves, by the kind of machine. */
  val impurityName: String = "",
  /** Percent cracked or bruised. */
  val damage: Double = 0.0,
  /** Localized by the mod. */
  val damageName: String = "",
  /** The moisture is what keeps the [grade] down. */
  val damp: Boolean = false,
  /** Percent the [grade] does to the price. Null where the server does not price it. */
  val priceChange: Int? = null,
)

/** What a harvester of tier 4 tunes itself for. [token] is the wire vocabulary (`strategy=` in `commands.xml`). */
@Serializable
enum class HarvesterStrategy(val token: String) {
  BALANCED("balanced"),
  QUALITY("quality"),
  THROUGHPUT("throughput"),
}

@Serializable
data class HarvesterProfile(
  val id: String = "",
  val name: String = "",
  /** Localized. */
  val crop: String? = null,
  /** The machine is set to this profile right now. */
  val active: Boolean = false,
  /** One of the mod's own: it can be loaded, not overwritten or deleted. */
  val factory: Boolean = false,
)

/** How far the feeder has clogged. A jam has stopped the machine, and it stays stopped until it is cleared. */
@Serializable
data class HarvesterClog(
  val state: ClogState? = null,
  /** `0..100`; a jam is 100. */
  val level: Double = 0.0,
  val cause: ClogCause? = null,
  /** The driver is running the feeder backwards to clear it. */
  val reversing: Boolean = false,
)

@Serializable
enum class ClogState {
  /** Clogging up, still taking crop. From tier 2, except while the feeder is reversing. */
  BUILDING,

  /** The slip clutch has let go: the feeder takes no more crop. */
  SLIPPING,

  /** Blocked; the thresher has shut down. */
  JAMMED,
}

@Serializable
enum class ClogCause { OVERLOAD, MOISTURE, WEEDS, SETTINGS, SURGE }

/**
 * The header — what the machine at the front is cutting or picking up, and how hard it is working.
 *
 * Sits on combine headers, on forage-harvester headers (which convert their crop into `CHAFF`) and on
 * the pickups that feed both, so it is an aspect of the *implement*, next to [Harvest] on the machine
 * pulling it. It is also the only aspect that answers "am I actually cutting anything": the work areas
 * say the header is over ground and [Vehicle.isTurnedOn] says the drum is spinning, and neither says
 * crop is being taken.
 */
@Serializable
data class Cutter(
  /**
   * Crop taken within the last 300 ms, which is the engine's own window rather than this frame.
   * The underlying flag is per-frame and cleared again at the end of work-area processing, so an
   * export poll lands on a false frame often enough to matter.
   */
  val working: Boolean = false,
  /** Picking up a windrow rather than cutting standing crop. */
  val windrow: Boolean = false,
  /**
   * The header keeps cutting with the hydraulics up. Draper and pickup headers declare it, and without
   * it a raised header that is still taking crop looks like a fault in the readout.
   */
  val cutWhileRaised: Boolean = false,
  /** The crop under the header right now. Null over bare ground — [Harvest.fruitType] keeps the last one. */
  val fruitType: String? = null,
  /** What the header hands to the machine behind it. Not the crop's own fill type on a converting header. */
  val fillType: String? = null,
  /** Localized name of [fillType]. */
  val title: String? = null,
  /** What a windrow pickup is lifting — the only thing that identifies a pass with no standing crop. */
  val inputFillType: String? = null,
  /**
   * How much straw this header leaves behind, as a share of what the crop would drop. A machine
   * constant from the XML, and what explains why two headers on the same field produce different
   * swaths.
   */
  val strawRatio: Double? = null,
  /**
   * How hard the header is working, `0..1`. **Absent on a multiplayer client**, where the number it
   * comes from is written inside server-side work-area processing and never sent — absent meaning
   * unknown, where a hard zero would mean "not loaded", which is a different and wrong claim.
   */
  val load: Double? = null,
)

/**
 * The discrete mode a tool is switched to — a merger's delivery side, a mower-conditioner's swath
 * against spread, a cultivator's depth. [current] is 1-based into [count]. [name] comes from the
 * vehicle XML, already localized, and may be absent.
 *
 * Mod version 25 made the mode writable ([net.vertexdezign.vdt.ClientMessage.SetWorkMode]) and added
 * what a control needs:
 * - [names] — every mode, index-aligned with [current], `""` where one is unnamed. Empty before 25.
 * - [canChange] — whether the game's own work-mode key would switch it now: false while the tool is
 *   folded past its limits, lowered on a raised-only machine, running on an off-only one, or with no
 *   motor running on the rig (the key is a powered action). **Null means unknown**
 *   (an export from before 25), which must not read as permission.
 */
@Serializable
data class WorkMode(
  val current: Int = 0,
  val count: Int = 0,
  val name: String? = null,
  val names: List<String> = emptyList(),
  val canChange: Boolean? = null,
)

/**
 * Live working width of a tool with retractable sections — it changes as sections are switched off,
 * so it is not a static spec value. The two sides are independent (half-width on one side is a normal
 * headland technique).
 *
 * [sections] is the same data one level deeper: the individual shutoff sections, which are the base
 * game's whole answer to "section control". They arrive in the order the game's own HUD draws them,
 * left to right across the boom, so a bar can render them straight through.
 */
@Serializable
data class WorkWidth(
  val left: Float = 0f,
  val leftMax: Float = 0f,
  val right: Float = 0f,
  val rightMax: Float = 0f,
  /** [left] + [right]: the whole swath, both sides being measured from the tool's centre line. */
  val total: Float = 0f,
  val unit: String = "",
  val sections: List<WorkSection> = emptyList(),
  /** How many of [sections] are on; absent on a tool with no sections at all. */
  val activeCount: Int? = null,
)

/**
 * Which side of the boom a section sits on. A [CENTER] section belongs to neither of the engine's two
 * side lists, so it is never switched off — the game brackets it with separators instead of counting
 * it in either side's fold-in state.
 */
@Serializable
enum class SectionSide { LEFT, CENTER, RIGHT }

/** One shutoff section of a boom. */
@Serializable
data class WorkSection(val active: Boolean = false, val side: SectionSide = SectionSide.CENTER)

/**
 * One work area of a tool: a parallelogram of ground it processes.
 *
 * The two flags are the engine's own and say different things. [active] is capability — the area is
 * lowered, in contact, driving the right way, and its section is switched on. [processing] is
 * evidence: it actually worked ground within the last 200 ms. A raised sprayer has neither; a lowered
 * one running dry over a finished field has the first but not the second.
 *
 * [shape] is three corners of the footprint parallelogram — start, width, height — in the same
 * normalized `[0,1]` map frame as [MapData] and [GpsCourseData], so it draws with the map's own
 * projection. The fourth corner is `width + height - start`. Absent when the world size is unknown.
 *
 * **Which corner is which is not fixed.** On most tools the parallelogram is a rectangle whose
 * `start -> width` edge runs across the machine, but a solid spreader's is a rhombus: `start` and the
 * derived corner sit on the centre line, and `width` and `height` are the two ends of the fan. Nothing
 * may read a swath off one edge — see [WorkSweep], which learned that the hard way.
 */
@Serializable
data class WorkArea(
  val index: Int = 0,
  /** `"SPRAYER"`, `"CULTIVATOR"`, … — a token, not an enum: mods register their own types. */
  val type: String? = null,
  val active: Boolean = false,
  val processing: Boolean = false,
  /**
   * Why an area that is off could not work even with the tool lowered and switched on: `"FOLDED"`,
   * `"EMPTY"` (nothing left to spread) or `"FILL_TYPE"` (a spreader's area for another material than the
   * one loaded). Null when it could, and always from a mod older than version 38.
   */
  val unavailable: String? = null,
  /** How far the area reaches across the tool, in [unit] — not the length of any one edge. */
  val width: Float? = null,
  val unit: String? = null,
  val shape: List<Float> = emptyList(),
)

/**
 * Work-area types that put material out behind the machine instead of working the ground under them.
 *
 * A combine registers two (`Combine.lua`, at load): `COMBINESWATH` for the straw dropped in a windrow
 * and `COMBINECHOPPER` for the same straw spread chopped. A potato harvester's cutter registers the
 * third, `HAULMDROP`, for the haulm it throws out the back. All three trail the machine, and none of
 * them is the width of anything the machine cut — a chopper's spread is deliberately wider than the
 * header that fed it, and a swath is a fraction of it.
 *
 * They are exported like any other area and read like any other area by anything asking *is this
 * machine working*: a threshing combine's chopper is active and processing, and the rig header says so.
 * What they must not do is stand for **where the machine has been**. A combine covers the ground its
 * header cuts; the straw behind it is that same pass again, a machine-length late and the wrong width.
 */
private val DEPOSIT_AREA_TYPES = setOf("COMBINESWATH", "COMBINECHOPPER", "HAULMDROP")

/**
 * Whether this area's footprint is ground the machine *works* — the question coverage and the map's
 * swath overlay ask, as against "is this machine running", which [WorkArea.active] answers for every
 * area including the ones in [DEPOSIT_AREA_TYPES].
 *
 * True for an unknown or absent [WorkArea.type], which is the safe default in both directions: a
 * modded type nobody here has heard of is far more likely to be a tool that works ground than another
 * way of dropping straw, and drawing one area too many is a smaller wrong than silently leaving a
 * tool's coverage unrecorded.
 */
val WorkArea.coversGround: Boolean get() = type !in DEPOSIT_AREA_TYPES

/** [session] is resettable from the vehicle's own action; [lifetime] is not. */
@Serializable
data class BaleCounter(val session: Int = 0, val lifetime: Int = 0)

/**
 * A baler, round or square (mod version 26). The bale's level is **not** here: [fillUnit] is the
 * chamber's 1-based position in the same machine's [FillUnits], and [consumable] the net's or twine's —
 * resolve them with [chamberIn] / [consumableIn]. A baler carries other units beside the chamber (a
 * non-stop baler's [buffer], an additive tank), and the chamber's fill type is just the crop, so
 * neither is found by type. The net in particular cannot be: a captured GÖWEIL VARIO-Master exports its
 * net roll with no fill type at all.
 */
@Serializable
data class Baler(
  val round: Boolean = false,
  val fillUnit: Int? = null,
  val consumable: Int? = null,
  /** Crop is coming in right now. */
  val working: Boolean = false,
  /** A motor on the rig is running. Every one of the game's baler keys refuses without it. */
  val powered: Boolean = false,
  /** The tailgate, on a round baler; null on a square one, which has none. */
  val door: BaleDoor? = null,
  /**
   * Finished bales still on the machine: the one waiting behind a round baler's shut door, or the ones
   * in a square baler's channel.
   */
  val bales: List<Bale> = emptyList(),
  val baleTypes: List<BaleType> = emptyList(),
  /** 1-based into [baleTypes]: the size being formed. */
  val baleType: Int = 1,
  /** 1-based: a size chosen while a bale was in progress. The engine applies it once the chamber empties. */
  val nextBaleType: Int? = null,
  /** Null where the machine has no drop to automate (a square baler without platform). */
  val autoDrop: AutoDrop? = null,
  val platform: BalerPlatform? = null,
  /** A non-stop baler's pre-chamber, which keeps filling while the chamber ties and drops. */
  val buffer: BalerBuffer? = null,
  /** A bale collector on the back of a square baler; resolve its count with [BaleCollector.fillUnit]. */
  val collector: BaleCollector? = null,
  /** What the game's drop key would do right now; null when it would do nothing. */
  val unload: BaleUnloadAction? = null,
) {
  fun chamberIn(units: FillUnits?): FillUnit? = units.at(fillUnit)

  fun consumableIn(units: FillUnits?): FillUnit? = units.at(consumable)

  val currentBaleType: BaleType? get() = baleTypes.getOrNull(baleType - 1)
}

/** The 1-based [index] into [FillUnits.fillUnit], as the baler aspects point into it. */
internal fun FillUnits?.at(index: Int?): FillUnit? = index?.let { this?.fillUnit?.getOrNull(it - 1) }

enum class BaleDoor { CLOSED, OPENING, OPEN, CLOSING }

/** The game's own drop-key verdict, which the `unloadBale` command must echo back to be carried out. */
enum class BaleUnloadAction {
  /** Open the door on a finished bale. */
  UNLOAD,

  /** Push out a part-formed bale — only machines that allow it, past a minimum fill. */
  UNLOAD_UNFINISHED,

  /** Shut the door after a drop. */
  CLOSE,

  /** Tip the bale waiting on the platform. */
  DROP_PLATFORM,
}

/** [position] runs 0..1 along a square baler's channel, the bale leaving at 1; null on a round baler. */
@Serializable
data class Bale(val position: Double? = null)

/** Metres. A round bale has [diameter] and [width]; a square one [width], [height] and [length]. */
@Serializable
data class BaleType(
  val diameter: Double? = null,
  val width: Double = 0.0,
  val height: Double? = null,
  val length: Double? = null,
)

@Serializable
data class AutoDrop(val on: Boolean = false, val canToggle: Boolean = false)

/** [ready]: a bale is waiting on the platform to be tipped. */
@Serializable
data class BalerPlatform(val ready: Boolean = false)

/**
 * [fillUnit] as [Baler.fillUnit]: a unit counted in bales, whose capacity is the places on the rack.
 * Setting the stack down is not commandable — that is the collector's own specialization (BaleLoader),
 * left for later.
 */
@Serializable
data class BaleCollector(val fillUnit: Int? = null)

/** [fillUnit] as [Baler.fillUnit]; [overloading] while the buffer empties into the chamber. */
@Serializable
data class BalerBuffer(val fillUnit: Int? = null, val overloading: Boolean = false)

/**
 * A bale wrapper — standalone, or the table on a baler-wrapper, which is the same machine to the
 * engine (mod version 26). [consumable] is the film's position in [FillUnits], as [Baler.consumable].
 */
@Serializable
data class BaleWrapper(
  val state: WrapperState = WrapperState.EMPTY,
  val round: Boolean = true,
  val consumable: Int? = null,
  /** 0..1 while [WrapperState.WRAPPING], 1 once wrapped. */
  val progress: Double? = null,
  val autoDrop: AutoDrop = AutoDrop(),
  /** The game's drop key would drop the wrapped bale now. The drop area is only checked when it lands. */
  val canDrop: Boolean = false,
  /** The bale in reach is one this machine cannot wrap — the game's own warning. */
  val unsupportedBale: Boolean = false,
) {
  fun consumableIn(units: FillUnits?): FillUnit? = units.at(consumable)
}

enum class WrapperState {
  /** Nothing on the table; ready for a bale. */
  EMPTY,

  /** The arm is carrying a bale onto the table. */
  LOADING,

  /** Bale on the table, arm going back; wrapping starts next. */
  LOADED,
  WRAPPING,

  /** Wrapped, waiting to be dropped. */
  WRAPPED,
  DROPPING,

  /** The table tilting back after a drop. */
  RESETTING,
}

/**
 * A sowing machine's hopper — which crop is selected, out of the list the machine itself declares.
 *
 * The fill unit only ever says SEEDS, so this is the only place the crop appears. [fruitType] is the
 * crop token (`WHEAT`), [fillType] the fill type it is carried as — which is what joins this to the
 * matching [FillUnit] — and [title] the localized name to print. **All three are null together**,
 * when the machine declares no seeds or the crop can't be resolved; the rest of the aspect still
 * describes the hopper, so an unresolvable crop is a missing name rather than a missing subtree.
 *
 * [seedIndex] is 1-based into the machine's own list, so it pairs with [seedCount] as "2 of 3" and
 * says whether there is a choice at all. Deliberately absent: whether the machine is currently
 * working — `workAreas` answers that from the engine's own predicate, and the sowing spec's own flag
 * does not survive on a multiplayer client.
 */
@Serializable
data class Sowing(
  val seedIndex: Int = 0,
  val seedCount: Int = 0,
  /** False while something else holds the hopper (a mission locking the crop). */
  val changeAllowed: Boolean = true,
  /** Sows straight into stubble — no seedbed needed. */
  val directPlanting: Boolean = false,
  /** Seed consumption multiplier; absent at the engine default of 1. */
  val usageScale: Float? = null,
  val fruitType: String? = null,
  val fillType: String? = null,
  val title: String? = null,
)

/**
 * Anything that puts material on the ground: liquid sprayers, **solid fertilizer and lime spreaders**,
 * slurry tankers and manure spreaders. The game has no separate spreader specialization — a disc
 * spreader is a `Sprayer` as far as the engine is concerned — so they all arrive here.
 *
 * [kind] and [category] answer different questions and a panel wants both. [kind] is a **capability**:
 * what the tank accepts, fixed for the machine, and what decides the unit a rate should be quoted in
 * (kg/ha solid, l/ha liquid, m³/ha slurry, t/ha manure). [category] is **what is loaded right now**.
 * A lime spreader is [SprayerKind.SOLID_FERTILIZER] carrying [SprayCategory.LIME].
 *
 * [fillType] is the join key to the matching [FillUnit]: the fill unit list carries no indices, and a
 * combination machine has more than one tank, so this is the only way to know which one the sprayer
 * draws from. It and [title] are null when the tank is empty. [sprayType] and [category] are null for
 * a material the game registers no spray type for (water, an unregistered modded fill type) — the
 * tank still reports.
 */
@Serializable
data class Spraying(
  val kind: SprayerKind = SprayerKind.SPRAYER,
  /**
   * The sprayer effect is running — material actually leaving the machine, not merely switched on
   * (that is `isTurnedOn`).
   *
   * **A positive signal only.** It tracks work areas the *sprayer* processes, so a combination machine
   * that applies through its cultivator areas instead — a fertilizing cultivator — reads false while
   * visibly injecting. [WorkArea.processing] is the reliable "is it working".
   */
  val active: Boolean = false,
  val doubledAmount: Boolean = false,
  /**
   * Whether the machine has the doubled-amount control at all. The base game offers it **only on
   * slurry tankers and manure spreaders**, not on fertilizer sprayers — the opposite way round from
   * how it reads. **Precision Farming removes it outright** (its variable-rate control replaces it),
   * so with PF installed this is false on everything, which is the honest answer.
   */
  val doubledAmountAvailable: Boolean = false,
  val allowsSpraying: Boolean = true,
  val fillType: String? = null,
  val title: String? = null,
  val sprayType: String? = null,
  val category: SprayCategory? = null,
  /**
   * The material is coming from a tank on **another vehicle** — a dribble bar, injector or disc
   * harrow drawing from the barrel it is hitched to, which is a common rig rather than an exotic one.
   * [fillType] still names the material (resolved from what the engine last applied), but the fill
   * level worth watching belongs to the machine in front, not to this one — this implement's own
   * `fillUnits` will read empty.
   */
  val externalSource: Boolean = false,
  /**
   * Litres per minute **at the machine's speed limit**, not the current draw — the game scales usage
   * by the speed limit rather than actual speed to hold consumption per hectare constant, so this
   * figure does not move as you slow down. Label it as a rating, never as live consumption.
   * Precision Farming publishes true application rates when it is installed.
   */
  val nominalUsagePerMin: Float? = null,
)

/**
 * What a spreader/sprayer is *for*, by what its tank accepts.
 *
 * The base game only splits out slurry and manure and lumps everything else together; this follows
 * Precision Farming's finer split instead (which PF derives from base-game calls, so it holds whether
 * or not PF is installed). [SPRAYER] is the remainder — herbicide, water, unclassified modded
 * materials — not "a liquid sprayer".
 */
@Serializable
enum class SprayerKind { SOLID_FERTILIZER, LIQUID_FERTILIZER, SLURRY_TANKER, MANURE_SPREADER, SPRAYER }

@Serializable
enum class SprayCategory { FERTILIZER, LIME, HERBICIDE }

/**
 * A plough.
 *
 * [side] is which way the bodies are turned, and is **null on a plough that does not reverse** — the
 * engine stores a bool meaning "at the max end of the turn animation", whose left/right sense is a
 * per-machine XML value, so a non-reversible plough has no side rather than a default one.
 *
 * [rotationAllowed] is the mechanical half (not mid-fold); [canToggleRotation] adds lowered and
 * powered. They are separate so a terminal can eventually say *why* the plough will not turn.
 *
 * [limitToField] is not carried in the multiplayer join stream — only broadcast on change — so on a
 * client that joined mid-session it reads the load default until somebody toggles it.
 */
@Serializable
data class Plow(
  val rotationAllowed: Boolean = false,
  val canToggleRotation: Boolean = false,
  val limitToField: Boolean = true,
  /** The player does not get to choose — the machine or the platform forces it. */
  val forceLimitToField: Boolean = false,
  val side: PlowSide? = null,
)

@Serializable
enum class PlowSide { LEFT, RIGHT }

/**
 * A cultivator, power harrow or subsoiler. Thin by design: width, sections and depth modes are
 * already answered by [WorkWidth], [WorkArea] and [WorkMode].
 *
 * None of this is synchronized in multiplayer. [kind] is read from the vehicle XML so it is identical
 * everywhere, but [limitToField] is engine state a client only ever sees at its load default.
 */
@Serializable
data class Tillage(
  val kind: TillageKind = TillageKind.CULTIVATOR,
  val deepMode: Boolean = true,
  val limitToField: Boolean = true,
)

@Serializable
enum class TillageKind { CULTIVATOR, POWER_HARROW, SUBSOILER }

/**
 * A mixer wagon: the feed recipe it is mixing to, what is in the tub, and whether the drum turns.
 *
 * [fillType] is the *engine's own verdict on the mix* — [recipe]'s fill type once every ingredient
 * sits inside its window, `FORAGE_MIXING` while one does not, and the single ingredient's own type
 * while only one thing is loaded. Read it; never re-derive it from the bars. [state] folds it into
 * the three-way a panel actually renders.
 *
 * [running] is the drum turning, which is **not** the same question as [Implement.isTurnedOn]: on a
 * mixer wagon turn-on is the *pickup*. [remaining] counts the mix cycle down to 0.
 *
 * [ingredients] and their windows come from the map's `animalFood.xml`, so nothing may assume a
 * count, a set of materials, or that `FORAGE` is what comes out. A machine whose XML names no recipe
 * has none at all and is a trailer with a drum.
 */
@Serializable
data class Mixer(
  /** Powered, and either mid-mix, picking up, or discharging. */
  val running: Boolean = false,
  val powered: Boolean = false,
  /** Milliseconds left of the mix cycle; 0 once mixed. */
  val remaining: Int = 0,
  /** Milliseconds this machine takes to mix after a fill change. */
  val mixingTime: Int = 0,
  /** Litres in the tub. */
  val value: Double = 0.0,
  val capacity: Int = 0,
  /**
   * Tonnes of feed in the tub — 0 when empty, null when the material has no density the mod could
   * resolve.
   *
   * **This, not `Mass.value - Mass.empty`, is the load.** That difference is everything the engine
   * adds to a machine's components: every fill unit *including the diesel and DEF tanks*, a
   * hard-attached implement's whole mass, the tension belts. On a self-propelled mixer it carries a
   * constant several hundred kilograms with an empty tub. This is the tub alone, weighed with the
   * engine's own arithmetic for that unit.
   *
   * It is also **not** the ingredients' masses summed: this is the density of the *mix*, and it is
   * right in exactly the case that sum is incomplete — an ingredient pooling several materials has no
   * weight of its own.
   */
  val mass: Double? = null,
  val fillType: String? = null,
  val title: String? = null,
  /** Fill type the finished mix becomes; null when the recipe could not be resolved. */
  val recipe: String? = null,
  val ingredients: List<MixerIngredient> = emptyList(),
) {
  /**
   * The denominator every bar divides by: the sum of the ingredient levels, which is what the game's
   * own HUD sums. Deliberately **not** [value] — a bar shows a share of the load, not of [capacity].
   */
  val loaded: Double get() = ingredients.sumOf { it.value }

  /** [ingredient]'s share of [loaded], 0..1. 0 when nothing is loaded. */
  fun shareOf(ingredient: MixerIngredient): Double = if (loaded > 0.0) ingredient.value / loaded else 0.0

  /** What the tub holds, as the three-way a panel renders. See [MixState]. */
  val state: MixState get() =
    when {
      value <= 0.0 -> MixState.EMPTY

      fillType == FORAGE_MIXING -> MixState.OUT_OF_RATIO

      recipe != null && fillType == recipe -> MixState.READY

      // Only one ingredient in: the tub reports that material, not a mix. Also where an unresolved
      // recipe lands, which is the honest answer — without one we cannot claim the mix is finished.
      else -> MixState.SINGLE
    }

  companion object {
    /** The engine constant for "loaded, but at least one ingredient is outside its window". */
    const val FORAGE_MIXING = "FORAGE_MIXING"
  }
}

/**
 * One bar of the mixing-ratio readout.
 *
 * [value] is **litres**, and the share the bar draws is `value / Mixer.loaded` — a share of what is
 * loaded, never of the tub's capacity. [mass] is present only when the ingredient pools a single
 * material: several materials share one litre count with no record of which went in, so no honest
 * weight exists for those.
 */
@Serializable
data class MixerIngredient(
  /** The recipe's own token for this ingredient. */
  val name: String = "",
  val title: String? = null,
  /** The materials this ingredient accepts, by ascending fill type index. */
  val fillTypes: List<String> = emptyList(),
  val minPercentage: Int = 0,
  val maxPercentage: Int = 100,
  val value: Double = 0.0,
  /** Tonnes; null when the ingredient pools more than one material. */
  val mass: Double? = null,
) {
  /** Whether [share] (0..1) sits inside this ingredient's window. */
  fun holds(share: Double): Boolean {
    val percent = share * 100.0
    return percent >= minPercentage && percent <= maxPercentage
  }
}

/**
 * What the tub holds. The distinction the bars alone cannot make: [OUT_OF_RATIO] and [READY] can
 * carry identical-looking bars when a window is only just missed, and [SINGLE] has no ratio at all.
 */
enum class MixState {
  EMPTY,

  /** One ingredient loaded — a material, not a mix. */
  SINGLE,

  /** Loaded, but at least one ingredient sits outside its window. */
  OUT_OF_RATIO,

  /** Every ingredient inside its window: this is feed. */
  READY,
}

/**
 * What a machine weighs right now, in **tonnes**, and what the same machine weighs as an empty model.
 *
 * Two things the difference between them is **not**.
 *
 * It is not a payload. `Vehicle:updateMass` adds everything `getAdditionalComponentMass` returns —
 * every fill unit the machine has, the diesel and DEF tanks included, plus a hard-attached implement's
 * whole mass and the tension belts. A self-propelled mixer with an empty tub still reads several
 * hundred kilograms over its empty mass. Whatever is *loaded* has to be weighed by whoever knows what
 * the load is; see [Mixer.mass].
 *
 * And they do not add up into a train weight, for the same reason from the other end: a tractor
 * already carries what is hard-attached to it (`AttacherJoints:getAdditionalComponentMass`), so
 * summing a rig's machines counts the implements twice.
 *
 * [empty] is null until the engine has run its first mass update on the machine.
 */
@Serializable
data class Mass(val value: Double = 0.0, val empty: Double? = null)

// ---------------------------------------------------------------------------
// Implements (recursive) + combined
// ---------------------------------------------------------------------------

@Serializable
data class Implement(
  val position: String = "",
  val name: String = "",
  val type: String = "",
  val isTurnedOn: Boolean? = null,
  val foldable: FoldableState? = null,
  val lowered: Boolean? = null,
  val fillUnits: FillUnits? = null,
  val mass: Mass? = null,
  val pipe: Pipe? = null,
  val cover: Cover? = null,
  val wearable: Wearable? = null,
  val schema: Schema? = null,
  val selection: Selection? = null,
  val discharge: Discharge? = null,
  val tipping: Tipping? = null,
  val harvest: Harvest? = null,
  val cutter: Cutter? = null,
  val workMode: WorkMode? = null,
  val workWidth: WorkWidth? = null,
  val workAreas: List<WorkArea> = emptyList(),
  val baleCounter: BaleCounter? = null,
  val baler: Baler? = null,
  val baleWrapper: BaleWrapper? = null,
  val sowing: Sowing? = null,
  val spraying: Spraying? = null,
  val plow: Plow? = null,
  val tillage: Tillage? = null,
  val mixer: Mixer? = null,
  val tensionBelts: TensionBelts? = null,
  /**
   * The machine drowned (mod version 27): the game's one-way `isBroken`, set when it went into water
   * deeper than it tolerates. It cannot be used again until it is reset. Unrelated to wear.
   */
  val broken: Boolean = false,
  /** The shovel, fork or grab on a loader: its raw angle and height (mod version 30). See [LoaderTool]. */
  val loaderTool: LoaderTool? = null,
  /** A loader's cylinders, or a tool's own clamp (mod version 30). See [LoaderCylinder]. */
  val loaderCylinders: List<LoaderCylinder> = emptyList(),
  val precisionFarming: PrecisionFarming? = null,
  /** Variable Tire Pressure, when this implement's wheels have it (mod version 36). See [TirePressure]. */
  val tirePressure: TirePressure? = null,
  /** Index into the *parent's* [Schema.attacherJoint] list — where this implement hangs off it. */
  val jointDescIndex: Int? = null,
  /** Null unless the parent's joint lowers this implement. */
  val hitch: Hitch? = null,
  val implement: List<Implement> = emptyList(),
)

@Serializable
data class Combined(
  val fillUnits: FillUnits? = null,
  val wearable: Wearable? = null,
  val implement: CombinedImplement? = null,
)

@Serializable
data class CombinedImplement(val front: CombinedImplementState? = null, val back: CombinedImplementState? = null)

@Serializable
data class CombinedImplementState(
  val isTurnedOn: Boolean? = null,
  val lowered: Boolean? = null,
  val foldable: FoldableState? = null,
)

/**
 * Every work area on the rig that is currently able to work ground — the machine's own and every
 * implement's, however deep it is hitched.
 *
 * [WorkArea.active] rather than [WorkArea.processing] on purpose. `active` is the engine's capability
 * predicate (lowered, in contact, moving forward, and its shutoff section on), and it is steady while
 * you drive; `processing` only says ground *changed* in the last 200 ms, which a tedder over already
 * spread grass — or a spot sprayer over clean crop — never does. Anything asking "where has this tool
 * been" wants the former.
 *
 * Flattened in hitch order (the machine, then each implement depth-first) — see [allWorkAreas], which
 * this filters.
 *
 * "Able to work ground" in the engine's sense, which includes the areas that only spread material
 * behind the machine. Anything drawing a swath or recording coverage wants [coversGround] on top.
 */
fun Vehicle.activeWorkAreas(): List<WorkArea> = allWorkAreas().filter { it.active }

/**
 * Every work area on the rig in hitch order, working or not — the machine's own first, then each
 * implement's depth-first, however deep it is hitched.
 *
 * A work area's position in THIS list is the only stable identity it has, which is what anything
 * pairing areas between samples has to key on. [WorkArea.index] is not: it is the engine's index
 * within the area's own object (`workArea.index = #spec.workAreas`), so a tractor's first area and its
 * seeder's first area are both 1. Neither is a position in [activeWorkAreas] — a section switching off
 * shifts every area behind it up a place.
 */
fun Vehicle.allWorkAreas(): List<WorkArea> {
  val out = mutableListOf<WorkArea>()

  fun walk(implements: List<Implement>) {
    for (implement in implements) {
      out += implement.workAreas
      walk(implement.implement)
    }
  }

  out += workAreas
  walk(implement)
  return out
}
