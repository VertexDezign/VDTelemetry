package net.vertexdezign.vdt.app.panels

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * The cluster's telltale glyphs, drawn rather than borrowed from Material.
 *
 * A telltale is not an app icon. The shapes a driver reads without thinking are the ISO ones printed
 * on a real lens — the beam with its rays, the (P), the axle with its differential — and Material's
 * set has none of them; it has a lightbulb, a parking sign and a padlock, which are *about* those
 * things rather than being them. This is a A-pillar cluster after a John Deere 6R (issue #49), so it
 * uses the cluster's own vocabulary — and where the machine appears in a glyph it is drawn the way
 * that lamp's own subject is seen: from the side for the lights, from above for the drivetrain and
 * the reverser, where front and rear are what the lamp is distinguishing.
 *
 * Every glyph is a **fill** on a 24×24 viewport, no strokes. A stroke's width is in the vector's own
 * units and its caps and joins are another thing to get right per renderer; a filled outline is one
 * shape that scales exactly, and these are drawn once and then shown anywhere from 14dp to 48dp.
 * Colour is [Color.Black] throughout because `Icon` tints the whole thing — the lamp's colour lives
 * on [Telltale], not here.
 */
object ClusterIcons {
  /** Signal arrows. Chunky and near the full viewport: they are the two lamps read from furthest off-axis. */
  val TurnLeft = telltale("TurnLeft") { fill("M13.5 3.5 L2.5 12 L13.5 20.5 L13.5 15.6 L21 15.6 L21 8.4 L13.5 8.4 Z") }
  val TurnRight = telltale("TurnRight") { fill("M10.5 3.5 L21.5 12 L10.5 20.5 L10.5 15.6 L3 15.6 L3 8.4 L10.5 8.4 Z") }

  /** The hazard triangle, hollow — the outline is the symbol, a solid triangle is a different lamp. */
  val Hazard = telltale("Hazard") { fill("M12 2.6 L22.6 21 L1.4 21 Z M12 7.6 L19 19 L5 19 Z", PathFillType.EvenOdd) }

  /** Headlamps: the same lens, told apart by where the light goes — straight ahead, or dipped. */
  val HighBeam = telltale("HighBeam") { fill("$LAMP $HIGH_BEAM_RAYS") }
  val LowBeam = telltale("LowBeam") { fill("$LAMP $LOW_BEAM_RAYS") }

  /**
   * Work lights, as the machine itself shows them: the tractor with a beam off the cab roof, thrown
   * forward or thrown back. The tractor slides across the viewport to leave its beam the room.
   *
   * Facing left, like the schematic the Lighting panel lays its buttons over — these sit on that
   * panel too, and a tractor pointing one way on the art and the other way on the button over it is
   * a picture that fights itself.
   */
  val WorkFront = telltale("WorkFront") {
    mirrored {
      tractor(scale = 0.75f, dx = -1f, dy = 5f)
      fill("M11.5 7.5 L23 3 L23 8.8 Z")
    }
  }
  val WorkRear = telltale("WorkRear") {
    mirrored {
      tractor(scale = 0.75f, dx = 6f, dy = 5f)
      fill("M12.5 7.5 L1 3 L1 8.8 Z")
    }
  }

  /** A rotating beacon: dome, base, and the light coming off it. */
  val Beacon = telltale("Beacon") {
    fill(
      "M7 17 C7 11.5 9 9 12 9 C15 9 17 11.5 17 17 Z M5.2 17 H18.8 V20 H5.2 Z " +
        "M2.8 7.2 L5.2 9.6 L6.4 8.4 L4 6 Z M20 6 L17.6 8.4 L18.8 9.6 L21.2 7.2 Z M11.15 4 L11.15 6.6 L12.85 6.6 L12.85 4 Z",
    )
  }

  /** The parking brake's (P). */
  val ParkingBrake = telltale("ParkingBrake") {
    fill(
      "M1.6 12 A10.4 10.4 0 1 1 22.4 12 A10.4 10.4 0 1 1 1.6 12 Z " +
        "M3.4 12 A8.6 8.6 0 1 1 20.6 12 A8.6 8.6 0 1 1 3.4 12 Z " +
        "M9.4 7 H13 A2.9 2.9 0 0 1 13 12.8 H11.1 V17 H9.4 Z M11.1 8.7 V11.1 H13 A1.2 1.2 0 0 0 13 8.7 Z",
      PathFillType.EvenOdd,
    )
  }

  /**
   * The drivetrain, drawn from above, and the lamps that are all the same picture of it: all-wheel
   * drive is both axles driven, and a diff lock is an axle with its differential shut.
   *
   * They share [DRIVETRAIN] so they read as one family, and the axle a glyph is *about* is the one
   * drawn solid — the other is left as an outline, which is as close as a single-tint icon gets to
   * "this end, not that one". **The front wheels are steered**; that is the only thing in the
   * picture that says which end is the front, and without it [DiffLockFront] and [DiffLockRear] are
   * one drawing upside down.
   *
   * The three diff-lock glyphs are one lamp, not three: [Telltale.DiffLock] picks between them from
   * what is actually shut (see [Telltale.iconIn]), so which end is locked is a change of shape in a
   * slot the eye is already on rather than a second lamp to find.
   */
  val Awd = telltale("Awd") { fill("$DRIVETRAIN $FRONT_WHEELS $REAR_WHEELS") }

  val DiffLockFront = telltale("DiffLockFront") {
    fill("$DRIVETRAIN $FRONT_WHEELS $DIFF_FRONT")
    fill(REAR_WHEELS_OPEN, PathFillType.EvenOdd)
  }
  val DiffLockRear = telltale("DiffLockRear") {
    fill("$DRIVETRAIN $REAR_WHEELS $DIFF_REAR")
    fill(FRONT_WHEELS_OPEN, PathFillType.EvenOdd)
  }

  /**
   * Both differentials shut — and, dimmed, the lamp's resting state, on the same convention as the
   * segment display's ghost cell: what it looks like with everything lit, at an alpha you cannot
   * mistake for lit. [Awd] is the same axles without the differentials, which is the distinction
   * between "both ends are driven" and "both ends are locked together".
   */
  val DiffLockBoth = telltale("DiffLockBoth") {
    fill("$DRIVETRAIN $FRONT_WHEELS $REAR_WHEELS $DIFF_FRONT $DIFF_REAR")
  }

  /** The engine block, finned down its left side — the fins are what stop it reading as a blob. */
  val EngineWarning = telltale("EngineWarning") {
    fill(
      "M5.5 8 H18.5 V18 H5.5 Z M7.5 4.5 H13.5 V8 H7.5 Z M15.5 6 H18.5 V8 H15.5 Z " +
        "M18.5 10.5 H21.5 V15 H18.5 Z M8 18 H11 V19.5 H8 Z " +
        "M2.5 9.5 H5.5 V11 H2.5 Z M2.5 12.5 H5.5 V14 H2.5 Z M2.5 15.5 H5.5 V17 H2.5 Z",
    )
  }

  /**
   * The reverser: one arrow, filling the viewport, for the way the transmission is pointed.
   *
   * It used to be the machine drawn from above *with* an arrow, and that is what the pair looked
   * like: at 24 units there is no room for both, so the wheels fused with the arrowhead into a blob
   * that read as neither. Going back to `references/img.png` settles it — the 6R's own direction
   * indicators are a plain up arrow and a plain down arrow, and the little plan-view chassis between
   * them is a different symbol altogether, not part of either.
   *
   * The two are exact mirrors of each other about the middle of the viewport, so switching direction
   * flips one shape and moves nothing.
   */
  val DriveForward = telltale("DriveForward") { fill("M12 1.4 L21.8 11.2 H15.7 V22.6 H8.3 V11.2 H2.2 Z") }
  val DriveReverse = telltale("DriveReverse") { fill("M12 22.6 L2.2 12.8 H8.3 V1.4 H15.7 V12.8 H21.8 Z") }

  /**
   * The steering modes, on the same plan view as the drivetrain above — its own chassis, though,
   * pulled in narrow ([STEER_CHASSIS]) so that four wheels turned [STEER_ANGLE] have room to swing
   * clear of the axle ends instead of fusing with them.
   *
   * The wheels carry the whole value, and they say two things at once. **Their angle** is which way
   * that end of the machine points — both ends the same way is the crab walk, opposite ways the
   * tight four-wheel turn. **Solid or outline** is whether they answer the steering wheel at all,
   * borrowed from the diff-lock trio above for the same reason it works there: it is as close as a
   * single-tint glyph gets to saying "this end, not that one".
   *
   * The two dog walks are drawn the way the machine actually stands in one: all four wheels held
   * over together, to the left or to the right. Both axles go on steering from there, which is why
   * neither pair is an outline — a dog walk is a rest angle, not a locked axle.
   *
   * All four wheels appear on every one of them. A mode that dropped the wheels it doesn't steer
   * would be changing the machine's shape rather than its wheels' angle.
   */
  val SteerFront = steering("Front", front = -STEER_ANGLE, back = 0f, backSteers = false)
  val SteerBack = steering("Back", front = 0f, back = -STEER_ANGLE, frontSteers = false)
  val SteerAllWheel = steering("AllWheel", front = -STEER_ANGLE, back = STEER_ANGLE)

  /**
   * The dog walks: every wheel over the same way, so the machine tracks diagonally.
   *
   * [SteerCrabLeft] does double duty for the crab that has no side of its own — the kind built by
   * steering the rear axle along with the front, which walks whichever way the driver turns. Left is
   * the same arbitrary reference every other glyph here is drawn against; there is nothing to mirror
   * it against.
   */
  val SteerCrabLeft = steering("CrabLeft", front = -STEER_ANGLE, back = -STEER_ANGLE)
  val SteerCrabRight = steering("CrabRight", front = STEER_ANGLE, back = STEER_ANGLE)

  /**
   * The driving position turned round: the seat itself, from the side, facing the back of the
   * machine — which is to the right here, since every machine drawn in this cluster faces left (see
   * [WorkFront]).
   *
   * The seat rather than the machine, because it is the seat that moved. And the seat *alone*: a
   * swivel arc over it and an arrow beside it were both tried against the render loop and both
   * closed up into the chair's own back at the size this gets, which is the same lesson [DriveForward]
   * learned. It does not need one — a telltale says "this is happening" by being lit, and what is
   * happening is that the driver is facing the other way.
   */
  val SeatReversed = telltale("SeatReversed") {
    fill(
      "M5 3.5 L9 3.5 L10.5 13.8 L6.5 13.8 Z M6.5 13.8 H18.5 V17.2 H6.5 Z " +
        "M6.6 17.2 H9.2 V22.5 H6.6 Z M15.4 17.2 H18 V22.5 H15.4 Z",
    )
  }

  /**
   * Steering assist: the leaning `A` the reference cluster lights over the word AUTO, traced off
   * `references/img.png` and redrawn to this viewport.
   *
   * Borrowed rather than invented, because it is the one glyph here the driver has already learnt
   * somewhere else — a real machine's guidance lamp is this shape, and a satellite or a road would be
   * our own idea of the same thing. It is a letter and a picture at once: an `A` for auto, and a lane
   * running away to a vanishing point, which is what the assist is actually following.
   *
   * The counter is a hole rather than a gap between two strokes, so the whole mark scales as one
   * shape — see the class doc on why nothing here is stroked.
   */
  val AutoSteer = telltale("AutoSteer") {
    fill(
      "M5.5 2.2 L7.8 2.2 L22.5 17 L20.8 18 L10.2 15.4 L3.2 21.8 L1.5 21.2 L7.3 14.5 L7.7 4.2 Z " +
        "M9.2 6.5 L17.5 14.5 L12.8 14.5 Z",
      PathFillType.EvenOdd,
    )
  }

  /**
   * Vehicle Speed Sync: a dot sending out two pairs of arcs — the mod's own HUD lamp, redrawn as
   * fills. Symmetric, so it has no side to face. Each arc is a band of a ring, ±48° either side of
   * the horizontal; none of them overlap, so the winding has nothing to union.
   */
  val SpeedSync = telltale("SpeedSync") {
    fill(
      "M9.5 12 A2.5 2.5 0 1 1 14.5 12 A2.5 2.5 0 1 1 9.5 12 Z " +
        "M16.88 6.58 A7.3 7.3 0 0 1 16.88 17.42 L15.48 15.86 A5.2 5.2 0 0 0 15.48 8.14 Z " +
        "M7.12 17.42 A7.3 7.3 0 0 1 7.12 6.58 L8.52 8.14 A5.2 5.2 0 0 0 8.52 15.86 Z " +
        "M19.23 3.97 A10.8 10.8 0 0 1 19.23 20.03 L17.82 18.47 A8.7 8.7 0 0 0 17.82 5.53 Z " +
        "M4.77 20.03 A10.8 10.8 0 0 1 4.77 3.97 L6.18 5.53 A8.7 8.7 0 0 0 6.18 18.47 Z",
    )
  }

  /**
   * The working-speed limit: the ring of a road speed-limit sign, empty, because the number goes
   * inside it as segment digits — see [speedLimitMark]. The ring alone is the sign's shape; what makes
   * it that sign rather than any circle is the figure in it, which is also why the inner circle is
   * generous. A thick ring, so it survives being drawn at the size of a line's mark slot.
   */
  val SpeedLimit = telltale("SpeedLimit") {
    fill(
      "M1.2 12 A10.8 10.8 0 1 1 22.8 12 A10.8 10.8 0 1 1 1.2 12 Z " +
        "M3.9 12 A8.1 8.1 0 1 1 20.1 12 A8.1 8.1 0 1 1 3.9 12 Z",
      PathFillType.EvenOdd,
    )
  }

  // ---------------------------------------------------------------------------------------------
  // The level strip's gauges. Not lamps — these caption a bar rather than lighting on their own —
  // but drawn here and to the same rules, because a strip of Material icons under a row of hand-drawn
  // bars is two drawings of the same machine in one tile. [Temperature] captions a bar too.
  // ---------------------------------------------------------------------------------------------

  /** A pump: the body with its window, and the hose hooked up and over to the nozzle. */
  val Fuel = telltale("Fuel") {
    fill("M3.4 3 H14.2 V22.6 H3.4 Z M5.4 5.2 H12.2 V10 H5.4 Z", PathFillType.EvenOdd)
    fill("M14.2 16.2 H17 V18.2 H14.2 Z M17 7.6 H19.2 V18.2 H17 Z M17 5.6 H21.2 V7.6 H17 Z M19.4 3.6 H21.4 V6.2 H19.4 Z")
  }

  /** DEF: a drop, which is what every machine in the game calls that tank on its own dashboard. */
  val Def = telltale("Def") {
    fill("M12 1.8 C12 1.8 4.4 10.4 4.4 15.2 A7.6 7.6 0 0 0 19.6 15.2 C19.6 10.4 12 1.8 12 1.8 Z")
  }

  /** Brake air: three courses of it, the ISO way of drawing something you cannot draw. */
  val Air = telltale("Air") { fill("${airCourse(6.2f)} ${airCourse(12.2f)} ${airCourse(18.2f)}") }

  // ---------------------------------------------------------------------------------------------
  // Drawn ahead of the data. The maintenance mod these belong to isn't exported yet, so each is a
  // telltale whose state is permanently null — absent rather than unlit, the same rule the drivetrain
  // lamps follow. [EngineWarning] is one of them and is drawn further up, beside the lamps it sits
  // among in the band.
  // ---------------------------------------------------------------------------------------------

  /** Charging system: the battery box with its terminals and its two poles. */
  val Battery = telltale("Battery") {
    fill("M2.5 6.5 H21.5 V18.5 H2.5 Z M4.3 8.3 H19.7 V16.7 H4.3 Z", PathFillType.EvenOdd)
    fill(
      "M6 4 H9.5 V6.5 H6 Z M14.5 4 H18 V6.5 H14.5 Z " +
        "M6.2 11.6 H11.2 V13.2 H6.2 Z M7.9 9.9 H9.5 V14.9 H7.9 Z M13.2 11.6 H18.2 V13.2 H13.2 Z",
    )
  }

  /** Coolant temperature: the thermometer standing in the water it is reading. */
  val Temperature = telltale("Temperature") { fill("$THERMOMETER $WAVES") }

  /**
   * The same thermometer, not yet warmed up — the blue lamp a machine shows before it will take
   * load, which under Advanced Damage System is the state that wears an engine if you work it.
   *
   * A snowflake where [Temperature] has its water, rather than the same glyph in another colour: not
   * warmed up is not a milder version of boiling, and one shape for both would leave the difference
   * resting entirely on hue.
   */
  val TemperatureCold = telltale("TemperatureCold") { fill("$THERMOMETER $SNOWFLAKE") }

  /**
   * The transmission's oil temperature: the same thermometer, over a gear rather than over water.
   *
   * It exists because the level strip is read by **icon alone** — the labels there are for the screen
   * reader — so a second thermometer beside the coolant one would be two marks that cannot be told
   * apart at the size the bars are drawn at. What is being measured is the difference, so what is
   * being measured is what changes in the glyph.
   */
  val TemperatureTransmission = telltale("TemperatureTransmission") {
    fill("$THERMOMETER $GEAR_TEETH")
    fill(GEAR_RING, PathFillType.EvenOdd)
  }

  /**
   * The work hydraulics' oil temperature (Advanced Damage System 0.12): the thermometer again, over a
   * drop of oil — the third of the strip's temperatures, so the third thing beside the same reading.
   */
  val TemperatureHydraulic = telltale("TemperatureHydraulic") { fill("$THERMOMETER $OIL_DROP") }

  /**
   * Transmission fault: a gear with the (!) in its hub — the gear says which system, the mark that
   * it is a fault. Bigger and centred where [TemperatureTransmission]'s gear is small and to one
   * side, so the lamp and the gauge caption are not the same mark at two sizes.
   */
  val TransmissionWarning = telltale("TransmissionWarning") {
    fill(
      "M4.6 12 A7.4 7.4 0 1 1 19.4 12 A7.4 7.4 0 1 1 4.6 12 Z M7 12 A5 5 0 1 1 17 12 A5 5 0 1 1 7 12 Z",
      PathFillType.EvenOdd,
    )
    fill(TRANSMISSION_TEETH)
    fill("M11.1 7.9 H12.9 V13 H11.1 Z M11.1 14.2 H12.9 V16 H11.1 Z")
  }

  /**
   * Engine oil: the oil can with a drop leaving its spout, as every tractor's lens draws it. The can
   * is a tool rather than a machine, so it keeps the spout to the right the symbol always has.
   */
  val EngineOil = telltale("EngineOil") {
    fill("M3 10 H14 L15.5 16 H3 Z M6 7.9 H10 V10 H6 Z")
    fill("M13.6 10.9 L21.6 6.7 L22.4 8.1 L15 13.1 Z")
    fill("M3.4 10.7 C-0.2 10.7 -0.2 15.3 3.4 15.3 L3.4 13.8 C1.6 13.8 1.6 12.2 3.4 12.2 Z")
    fill("M21.8 9.9 C21.8 9.9 20.5 11.8 20.5 12.7 A1.3 1.3 0 0 0 23.1 12.7 C23.1 11.8 21.8 9.9 21.8 9.9 Z")
  }

  /** The general warning triangle, as the reference cluster shows it. */
  val GeneralWarning = telltale("GeneralWarning") {
    fill("M12 2.6 L22.6 21 L1.4 21 Z M12 7.6 L19 19 L5 19 Z", PathFillType.EvenOdd)
    fill("M11.1 10 H12.9 V15.6 H11.1 Z M11.1 16.8 H12.9 V18.6 H11.1 Z")
  }

  /**
   * The brake system's bracketed (!). The brackets are what make it the brake lamp rather than a
   * general warning — which is why [ParkingBrake] has none.
   */
  val BrakeSystem = telltale("BrakeSystem") {
    fill(
      "M3.6 12 A8.4 8.4 0 1 1 20.4 12 A8.4 8.4 0 1 1 3.6 12 Z " +
        "M5.4 12 A6.6 6.6 0 1 1 18.6 12 A6.6 6.6 0 1 1 5.4 12 Z",
      PathFillType.EvenOdd,
    )
    fill("M11.1 7.6 H12.9 V12.6 H11.1 Z M11.1 13.8 H12.9 V15.6 H11.1 Z $BRAKE_ARCS")
  }

  /**
   * Service due. The mod this is waiting on puts the word SERVICE over its own speedometer; a band
   * of glyphs is the wrong place to carry a word that size, so it gets a lamp like everything else.
   */
  val Service = telltale("Service") {
    fill("M5.66 16.16 L13.16 8.66 L15.84 11.34 L8.34 18.84 Z $SPANNER_JAW")
  }

  /**
   * The cooling fan blowing backwards (Advanced Damage System's reversible fan, clearing the radiator):
   * three blades round a hub, inside an arrow running the other way round. Separate fills, so the hub
   * where the blades meet it and the ring never meet in one path's winding.
   */
  val FanReversal = telltale("FanReversal") {
    fill(FAN_BLADES)
    fill("M10.3 12 A1.7 1.7 0 1 1 13.7 12 A1.7 1.7 0 1 1 10.3 12 Z")
    fill("M2.04 8.37 A10.6 10.6 0 1 1 12 22.6 L12 21.1 A9.1 9.1 0 1 0 3.45 8.89 Z")
    fill("M0.62 7.74 L2.2 10.97 L4.93 9.36 Z")
  }
}

/** A drop of oil beside the thermometer, in the space [WAVES] takes on the coolant glyph. */
private const val OIL_DROP =
  "M7.25 3.6 C7.25 3.6 2.4 10.2 2.4 13.9 A4.85 4.85 0 0 0 12.1 13.9 C12.1 10.2 7.25 3.6 7.25 3.6 Z"

/** [ClusterIcons.FanReversal]'s three blades, one shape turned by a third each time. */
private const val FAN_BLADES =
  "M12.72 10.16 C14.88 9.44 15.68 6.88 13.76 5.28 C12.16 4.32 9.92 5.92 10.88 10.08 Z " +
    "M13.23 13.54 C12.78 15.77 14.59 17.75 16.94 16.88 C18.57 15.98 18.31 13.24 14.22 11.99 Z " +
    "M10.05 12.3 C8.34 10.79 5.73 11.37 5.3 13.84 C5.27 15.7 7.77 16.84 10.9 13.93 Z"

/**
 * The tractor, drawn once: cab with the window knocked out, hood, and two wheels with their hubs.
 * Four lamps are built on it, each placing it with [scale]/[dx]/[dy] to leave room for what it has
 * to say — so the machine is the same machine on all of them.
 */
private const val TRACTOR =
  "M4.5 4 H13 V11 H21.5 V15 H4.5 Z M6.2 5.6 H11.3 V9.4 H6.2 Z " +
    "M3.2 16.5 A4.3 4.3 0 1 1 11.8 16.5 A4.3 4.3 0 1 1 3.2 16.5 Z " +
    "M5.9 16.5 A1.6 1.6 0 1 1 9.1 16.5 A1.6 1.6 0 1 1 5.9 16.5 Z " +
    "M16 17.5 A3 3 0 1 1 22 17.5 A3 3 0 1 1 16 17.5 Z " +
    "M17.9 17.5 A1.1 1.1 0 1 1 20.1 17.5 A1.1 1.1 0 1 1 17.9 17.5 Z"

/** One wave of [ClusterIcons.Air], centred on [y]. Three of them stacked make the glyph. */
private fun airCourse(y: Float): String =
  "M2 $y C5.2 ${y - 2} 8.4 ${y + 2} 11.6 $y C14.8 ${y - 2} 18 ${y + 2} 21.2 $y " +
    "L21.2 ${y + 2.2f} C18 ${y + 4.2f} 14.8 ${y + 0.2f} 11.6 ${y + 2.2f} " +
    "C8.4 ${y + 4.2f} 5.2 ${y + 0.2f} 2 ${y + 2.2f} Z"

/**
 * The instrument itself: bulb and stem, standing to the right of the viewport. Three lamps are built
 * on it, each putting something different in the space to its left — water, snow or a gear — so what
 * is being measured is what changes and the reading stays the same shape.
 */
private const val THERMOMETER =
  "M15.4 3 H18.6 V14.5 H15.4 Z M13.4 17.3 A3.6 3.6 0 1 1 20.6 17.3 A3.6 3.6 0 1 1 13.4 17.3 Z"

/**
 * A gear beside the thermometer, in two parts because it has a hole in it: a ring drawn even-odd, and
 * eight teeth that live entirely in the annulus so they never fill that hole back in.
 */
private const val GEAR_RING =
  "M3.2 11.5 A4 4 0 1 1 11.2 11.5 A4 4 0 1 1 3.2 11.5 Z " +
    "M5.3 11.5 A1.9 1.9 0 1 1 9.1 11.5 A1.9 1.9 0 1 1 5.3 11.5 Z"

/** Eight teeth round [ClusterIcons.TransmissionWarning]'s ring, each starting inside the annulus. */
private const val TRANSMISSION_TEETH =
  "M18.4 10.55 L22 10.84 L22 13.16 L18.4 13.45 Z M17.55 15.5 L19.89 18.25 L18.25 19.89 L15.5 17.55 Z " +
    "M13.45 18.4 L13.16 22 L10.84 22 L10.55 18.4 Z M8.5 17.55 L5.75 19.89 L4.11 18.25 L6.45 15.5 Z " +
    "M5.6 13.45 L2 13.16 L2 10.84 L5.6 10.55 Z M6.45 8.5 L4.11 5.75 L5.75 4.11 L8.5 6.45 Z " +
    "M10.55 5.6 L10.84 2 L13.16 2 L13.45 5.6 Z M15.5 6.45 L18.25 4.11 L19.89 5.75 L17.55 8.5 Z"

private const val GEAR_TEETH =
  "M10.7 10.4 H12.6 V12.6 H10.7 Z M1.8 10.4 H3.7 V12.6 H1.8 Z " +
    "M6.1 15 H8.3 V16.9 H6.1 Z M6.1 6.1 H8.3 V8 H6.1 Z " +
    "M10.45 13.2 L11.8 14.54 L10.24 16.1 L8.9 14.75 Z " +
    "M5.5 14.75 L4.16 16.1 L2.6 14.54 L3.95 13.2 Z " +
    "M3.95 9.8 L2.6 8.46 L4.16 6.9 L5.5 8.25 Z " +
    "M8.9 8.25 L10.24 6.9 L11.8 8.46 L10.45 9.8 Z"

/**
 * Snow beside the thermometer: six spokes through one centre, which is how a dashboard draws a
 * snowflake at a size where anything finer would close up. Sits in the same space [WAVES] does, so
 * the two coolant lamps are the same thermometer with the same weight of mark beside it.
 */
private const val SNOWFLAKE =
  "M2.2 10.75 H12.2 V12.25 H2.2 Z " +
    "M4.05 7.55 L9.05 16.21 L10.35 15.46 L5.35 6.8 Z " +
    "M9.05 6.8 L4.05 15.46 L5.35 16.21 L10.35 7.55 Z"

/** Water under the thermometer. */
private const val WAVES =
  "M2 8 C4.62 6.4 7.25 6.4 7.25 8 C9.88 9.6 9.88 9.6 12.5 8 L12.5 9.7 " +
    "C9.88 11.3 9.88 11.3 7.25 9.7 C4.62 8.1 4.62 8.1 2 9.7 Z " +
    "M2 14 C4.62 12.4 7.25 12.4 7.25 14 C9.88 15.6 9.88 15.6 12.5 14 L12.5 15.7 " +
    "C9.88 17.3 9.88 17.3 7.25 15.7 C4.62 14.1 4.62 14.1 2 15.7 Z"

/** The two arcs flanking the brake lamp's circle, and the spanner's open jaw. */
private const val BRAKE_ARCS =
  "M2.5 5.35 A11.6 11.6 0 0 0 2.5 18.65 L3.81 17.74 A10 10 0 0 1 3.81 6.26 Z " +
    "M21.5 18.65 A11.6 11.6 0 0 0 21.5 5.35 L20.19 6.26 A10 10 0 0 1 20.19 17.74 Z"

private const val SPANNER_JAW =
  "M17.63 2.47 A4.8 4.8 0 1 0 21.53 6.37 L19.46 6.73 A2.7 2.7 0 1 1 17.27 4.54 Z"

/** The headlamp lens both beam lamps are built on, and the two ways light leaves it. */
private const val LAMP = "M13.5 4.8 C19.4 4.8 22 8 22 12 C22 16 19.4 19.2 13.5 19.2 Z"

private const val HIGH_BEAM_RAYS =
  "M2.2 6.6 L10.8 6.6 L10.8 5 L2.2 5 Z M2.2 9.8 L10.8 9.8 L10.8 8.2 L2.2 8.2 Z " +
    "M2.2 13 L10.8 13 L10.8 11.4 L2.2 11.4 Z M2.2 16.2 L10.8 16.2 L10.8 14.6 L2.2 14.6 Z " +
    "M2.2 19.4 L10.8 19.4 L10.8 17.8 L2.2 17.8 Z"

private const val LOW_BEAM_RAYS =
  "M10.56 4.84 L2.36 7.44 L2.84 8.96 L11.04 6.36 Z M10.56 8.44 L2.36 11.04 L2.84 12.56 L11.04 9.96 Z " +
    "M10.56 12.04 L2.36 14.64 L2.84 16.16 L11.04 13.56 Z M10.56 15.64 L2.36 18.24 L2.84 19.76 L11.04 17.16 Z"

/** Both axles and the shaft between them: what [ClusterIcons.Awd] and the two diff locks share. */
private const val DRIVETRAIN =
  "M5.8 5.7 H18.2 V7.1 H5.8 Z M11.2 6.4 H12.8 V17.8 H11.2 Z M5.8 17.1 H18.2 V18.5 H5.8 Z"

/** The wheels on each axle, driven (solid) or along for the ride (open). The front pair is steered. */
private const val FRONT_WHEELS =
  "M5.43 2.75 L8.43 3.85 L6.17 10.05 L3.17 8.95 Z M17.83 2.75 L20.83 3.85 L18.57 10.05 L15.57 8.95 Z"

private const val FRONT_WHEELS_OPEN =
  "M5.43 2.75 L8.43 3.85 L6.17 10.05 L3.17 8.95 Z M5.9 3.78 L7.41 4.32 L5.7 9.02 L4.19 8.48 Z " +
    "M17.83 2.75 L20.83 3.85 L18.57 10.05 L15.57 8.95 Z M18.3 3.78 L19.81 4.32 L18.1 9.02 L16.59 8.48 Z"

private const val REAR_WHEELS = "M4 14.2 H7.6 V21.4 H4 Z M16.4 14.2 H20 V21.4 H16.4 Z"

private const val REAR_WHEELS_OPEN =
  "M4 14.2 H7.6 V21.4 H4 Z M5 15.2 H6.6 V20.4 H5 Z M16.4 14.2 H20 V21.4 H16.4 Z M17.4 15.2 H19 V20.4 H17.4 Z"

/**
 * How far a steered wheel is turned in the steering glyphs. Far enough to read as *turned* at the
 * ~26dp the pillar's gear line gives it, and not so far that a rotated wheel leaves the viewport:
 * at 25° the outer corner of an outermost wheel lands at 22.2 of 24.
 */
private const val STEER_ANGLE = 25f

/**
 * The steering glyphs' chassis: two short axles on a spine. Narrower than [DRIVETRAIN], which the
 * diff-lock lamps use — those wheels never move, so they can sit on the axle *ends*, while these
 * have to swing without the wheel and the axle running into one shape.
 */
private const val STEER_CHASSIS = "M8 6.2 H16 V7.8 H8 Z M11.2 7 H12.8 V17 H11.2 Z M8 16.2 H16 V17.8 H8 Z"

/**
 * One wheel of the steering glyphs, centred on the origin so a group can rotate it about itself —
 * driven by the steering wheel, or merely held where the mode put it.
 */
private const val STEER_WHEEL = "M-1.6 -3.3 H1.6 V3.3 H-1.6 Z"

private const val STEER_WHEEL_OPEN = "M-1.6 -3.3 H1.6 V3.3 H-1.6 Z M-0.7 -2.4 H0.7 V2.4 H-0.7 Z"

/** Where the four wheels sit: outboard of [STEER_CHASSIS]'s axles, front pair first. */
private val WHEEL_POSITIONS = listOf(4.5f to 7f, 19.5f to 7f, 4.5f to 17f, 19.5f to 17f)

/**
 * A steering glyph: the chassis, and its four wheels turned by [front] and [back] degrees, each pair
 * solid if it answers the steering wheel and left as an outline if it does not.
 *
 * Negative is turned to the left, which is arbitrary in itself — it is the reference the *other*
 * axle's angle is read against.
 */
private fun steering(
  name: String,
  front: Float,
  back: Float,
  frontSteers: Boolean = true,
  backSteers: Boolean = true,
): ImageVector = telltale("Steer$name") {
  fill(STEER_CHASSIS)
  for ((index, position) in WHEEL_POSITIONS.withIndex()) {
    val (x, y) = position
    val steers = if (index < 2) frontSteers else backSteers
    addGroup(rotate = if (index < 2) front else back, translationX = x, translationY = y)
    if (steers) fill(STEER_WHEEL) else fill(STEER_WHEEL_OPEN, PathFillType.EvenOdd)
    clearGroup()
  }
}

/** The differential itself, shut, on one axle or the other. */
private const val DIFF_FRONT = "M9.1 6.4 A2.9 2.9 0 1 1 14.9 6.4 A2.9 2.9 0 1 1 9.1 6.4 Z"
private const val DIFF_REAR = "M9.1 17.8 A2.9 2.9 0 1 1 14.9 17.8 A2.9 2.9 0 1 1 9.1 17.8 Z"

private fun telltale(name: String, block: ImageVector.Builder.() -> Unit): ImageVector = ImageVector.Builder(
  name = "cluster.$name",
  defaultWidth = 24.dp,
  defaultHeight = 24.dp,
  viewportWidth = 24f,
  viewportHeight = 24f,
).apply(block).build()

/** One filled subpath set. [Color.Black] is a placeholder — `Icon` tints over it. */
private fun ImageVector.Builder.fill(pathData: String, fillType: PathFillType = PathFillType.NonZero) {
  addPath(addPathNodes(pathData), pathFillType = fillType, fill = SolidColor(Color.Black))
}

/** The shared tractor, scaled by [scale] and moved to ([dx], [dy]) in viewport units. */
private fun ImageVector.Builder.tractor(scale: Float, dx: Float, dy: Float) {
  addGroup(scaleX = scale, scaleY = scale, translationX = dx, translationY = dy)
  fill(TRACTOR, PathFillType.EvenOdd)
  clearGroup()
}

/** [block] flipped about the middle of the viewport, for the glyphs that face the other way. */
private fun ImageVector.Builder.mirrored(block: ImageVector.Builder.() -> Unit) {
  addGroup(scaleX = -1f, translationX = 24f)
  block()
  clearGroup()
}
