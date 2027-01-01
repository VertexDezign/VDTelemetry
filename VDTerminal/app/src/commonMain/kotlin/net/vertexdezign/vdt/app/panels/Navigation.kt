package net.vertexdezign.vdt.app.panels

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.vertexdezign.vdt.ClientMessage
import net.vertexdezign.vdt.app.components.Panel
import net.vertexdezign.vdt.app.components.StatusColor
import net.vertexdezign.vdt.app.components.StatusIconButton
import net.vertexdezign.vdt.app.i18n.LocalStrings
import net.vertexdezign.vdt.app.i18n.Strings
import net.vertexdezign.vdt.app.theme.VdtColors
import net.vertexdezign.vdt.control.steeringAssistCommand
import net.vertexdezign.vdt.model.CourseProgress
import net.vertexdezign.vdt.model.GpsCourseState
import net.vertexdezign.vdt.model.Vehicle
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Compass point for a heading in degrees, matching the game's own 8-point rounding: eight 45° sectors
 * centred on the points, as `AIAutomaticSteering`'s heading letter cuts them. It used to divide by
 * 22.5° instead, which put every heading past north-north-east two points too far round — east read
 * "S".
 */
internal fun directionFromHeading(strings: Strings, heading: Int): String {
  val index = floor(heading / 45.0 + 0.5).toInt() % 8
  return strings.vehicle.compass((index + 8) % 8)
}

/** Cells in the lightbar. Odd, so there is a true centre cell to sit on when you are on the line. */
internal const val LIGHTBAR_CELLS = 11

/** Cross-track error (m) at which the bar is pinned to its end. Beyond this you are on another line. */
internal const val LIGHTBAR_FULL_SCALE_M = 1f

/** Within this much error (m) the bar reads as on-line and goes green. */
private const val ON_LINE_M = 0.1f

/**
 * The game sounds its own line-end warning this far out
 * (`AIAutomaticSteering.LINE_END_SOUND_DISTANCE`), so the countdown turns amber at the same distance
 * the tractor starts beeping rather than at a number of our own invention.
 */
private const val LINE_END_WARN_M = 10f

/**
 * Which cell the marker sits in for a cross-track error of [deviationM], 0-based.
 *
 * A bubble level, not a steer-this-way arrow: the marker shows where the **vehicle** is relative to
 * the line, so positive (right of the line) moves it right. Terminals differ on this and let you flip
 * it; showing position rather than correction is the reading that cannot be misinterpreted, because it
 * matches the map right above it.
 */
internal fun lightbarCell(
  deviationM: Float,
  cells: Int = LIGHTBAR_CELLS,
  fullScaleM: Float = LIGHTBAR_FULL_SCALE_M,
): Int {
  val centre = cells / 2
  val steps = ((deviationM / fullScaleM) * centre).roundToInt().coerceIn(-centre, centre)
  return centre + steps
}

/**
 * Cross-track error as a driver reads it: centimetres up to a metre, then metres, with the side it is
 * on. Dead centre drops the side rather than flickering L/R around zero.
 */
internal fun deviationLabel(strings: Strings, deviationM: Float): String {
  val cm = (abs(deviationM) * 100).roundToInt()
  if (cm == 0) return "0 cm"
  val side = if (deviationM > 0) strings.vehicle.right else strings.vehicle.left
  if (cm < 100) return "$side $cm cm"
  // Through Numbers rather than by formatting a Double: Double.toString() is target-dependent ("1.0"
  // on the JVM the tests run on, "1" in the browser this actually renders in), and a lightbar that
  // reads "1 m" here and "1.0 m" there is a difference the driver would notice.
  return "$side ${strings.numbers.fixed(abs(deviationM), 1)} m"
}

/**
 * Steering and guidance: heading, GPS/steering-assist state, AI helper state, the assist and guide-lines toggles,
 * and — on a steering course — the lightbar and how far through the field the driver is.
 *
 * This is where the old bottom bar's navigation cluster moved to when the bar became a shell surface
 * (launcher + page position + alerts). It is deliberately a widget rather than chrome: it is the
 * status of one subsystem, only meaningful in a vehicle, and so belongs on a page the user chooses to
 * place it on rather than in a band that is always on screen.
 */
@Composable
fun Navigation(
  vehicle: Vehicle,
  modifier: Modifier = Modifier,
  progress: CourseProgress? = null,
  onCommand: (ClientMessage) -> Unit = {},
) {
  val strings = LocalStrings.current
  Panel(strings.vehicle.navigation, modifier, icon = Icons.Filled.Explore) {
    val gps = vehicle.gps

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        // No gps subtree means there is no heading to report — say so rather than reading out a due
        // north the vehicle never claimed.
        Text(
          gps?.heading?.toString() ?: "--",
          fontSize = 40.sp,
          fontWeight = FontWeight.Black,
          color = VdtColors.TextDark,
        )
        if (gps != null) {
          Text(
            "${gps.headingUnit.ifBlank { "°" }} ${directionFromHeading(strings, gps.heading)}",
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = VdtColors.DarkGray,
            modifier = Modifier.align(Alignment.CenterVertically),
          )
        }
      }

      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        // Steering assist: dim when the vehicle has no steering spec at all, white when it has one
        // but is idle, green while it is actually steering.
        GuidanceLamp(
          Icons.Filled.SatelliteAlt,
          strings.vehicle.steeringAssist,
          enabled = gps?.enabled == true,
          active = gps?.active == true,
        )
        // Same three states: no ai subtree is *absent*, not idle.
        GuidanceLamp(
          Icons.Filled.Memory,
          strings.vehicle.aiHelper,
          enabled = vehicle.ai != null,
          active = vehicle.ai?.active == true,
        )
      }

      // The steering course, when the vehicle is on one: how far off the line, how far to its end,
      // and how much of the field is done. Absent off a field, which is the honest thing to show —
      // there is no line to be off.
      gps?.course?.let { course ->
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Lightbar(course.deviationM ?: 0f, Modifier.fillMaxWidth())
          CourseReadout(course, progress)
        }
      }

      // Only offered where it has an effect: no gps subtree means the vehicle has no steering spec,
      // so there is nothing to engage and no guide lines to hide. The tap sends the ABSOLUTE target,
      // like every other command (see ClientMessage) — never a toggle.
      if (gps != null) {
        fun labelled(name: String, on: Boolean) = "$name ${if (on) strings.vehicle.lampOn else strings.vehicle.lampOff}"
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          // Greyed and inert while the game has no line to follow; the lamp above names it.
          val steer = vehicle.steeringAssistCommand
          StatusIconButton(
            Icons.Filled.SatelliteAlt,
            Modifier.weight(1f),
            active = steer != null,
            color = if (gps.active) StatusColor.Green else StatusColor.White,
            label = labelled(strings.vehicle.steeringAssist, gps.active),
            onClick = steer?.let { { onCommand(it) } },
          )
          StatusIconButton(
            Icons.Filled.Timeline,
            Modifier.weight(1f),
            active = true,
            color = if (gps.linesVisible) StatusColor.Green else StatusColor.White,
            label = labelled(strings.vehicle.guideLines, gps.linesVisible),
            onClick = { onCommand(ClientMessage.SetGpsLinesVisible(on = !gps.linesVisible)) },
          )
        }
      }
    }
  }
}

/**
 * The lightbar: cross-track error as a row of cells, lit from the centre out to where the vehicle is.
 *
 * Green while within [ON_LINE_M], amber once the error is worth correcting — the two states a driver
 * acts on. The centre cell is always marked, so the bar reads as a line to sit on even at a glance and
 * even when the error is zero.
 */
@Composable
internal fun Lightbar(deviationM: Float, modifier: Modifier = Modifier, cellHeight: Dp = 12.dp) {
  val centre = LIGHTBAR_CELLS / 2
  val marker = lightbarCell(deviationM)
  val onLine = abs(deviationM) <= ON_LINE_M
  val lit = if (onLine) VdtColors.Accent else VdtColors.Amber
  Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
    for (cell in 0 until LIGHTBAR_CELLS) {
      // Lit from the centre out to the marker inclusive: the length of the lit run IS the error.
      val isLit = if (marker >= centre) cell in centre..marker else cell in marker..centre
      Box(
        Modifier
          .size(width = 6.dp, height = cellHeight)
          .clip(RoundedCornerShape(1.dp))
          .background(if (isLit) lit else VdtColors.Gray)
          .then(if (cell == centre) Modifier.border(1.dp, VdtColors.DarkGray, RoundedCornerShape(1.dp)) else Modifier),
      )
    }
  }
}

/**
 * The numbers beside the bar: how far off the line, how much of this line is left, and where you are
 * in the field.
 *
 * The distance counts down to the headland and turns amber inside the game's own line-end warning
 * distance. The done count is [progress] — lines the steering assist has actually followed for most of
 * their length — and never the game's own tally, which counts a line as done once it has been steered
 * for 2.5 s. It is left off
 * until the server has scored this very course: a count for the previous field, or none yet, would
 * read as a statement about this one.
 */
@Composable
internal fun CourseReadout(
  course: GpsCourseState,
  progress: CourseProgress?,
  modifier: Modifier = Modifier,
  fontSize: TextUnit = 12.sp,
) {
  val strings = LocalStrings.current
  Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    course.deviationM?.let {
      Text(
        deviationLabel(strings, it),
        fontSize = fontSize,
        fontWeight = FontWeight.Bold,
        color = if (abs(it) <= ON_LINE_M) VdtColors.Green else VdtColors.TextDark,
      )
    }
    course.distanceToEndM?.let {
      Text(
        "${it.roundToInt()} m",
        fontSize = fontSize,
        fontWeight = FontWeight.Bold,
        color = if (it <= LINE_END_WARN_M) VdtColors.Amber else VdtColors.DarkGray,
      )
    }
    if (course.segmentCount > 0) {
      val line = if (course.segmentIndex > 0) course.segmentIndex.toString() else "–"
      val done = progress?.takeIf { it.courseId == course.courseId && it.courseId.isNotBlank() }?.doneCount
      Text(
        "$line/${course.segmentCount}" + if (done != null) strings.vehicle.linesDone(done) else "",
        fontSize = fontSize,
        color = VdtColors.DarkGray,
      )
    }
  }
}

/**
 * Subsystem lamp: greyed when absent, dark ink when idle, and **filled** when live. Read-only unless
 * given an [onClick], which is how the guide-lines toggle borrows it — a setting that is on or off is
 * the same two states as a lamp that is lit or not, and there is no reason for the driver to learn
 * two pictures of on.
 *
 * A live lamp is a solid green chip with its mark knocked out in white, not the same mark recoloured
 * green. Recolouring was what this did, and it did not work: idle sat at `DarkGray` (5.0:1 on the
 * panel) and live at `AccentText` (5.3:1), so the two states were the same weight, the same size and
 * the same shape, and *only* a hue apart — green against grey, which is the axis a red-green
 * colour-blind reader has least of. There was nothing else in the lamp to fall back on.
 *
 * Filling it changes what the eye actually measures: light mark on dark against dark mark on light,
 * a full inversion that reads across the room and survives any colour vision, sunlight on the screen,
 * or a greyscale screenshot. It is also the app's existing vocabulary for on — see
 * [net.vertexdezign.vdt.app.components.StatusIconButton], which fills its chip the same way — so
 * these lamps now say "on" the way every other control here says it.
 *
 * The chip's padding is always spent, transparent when the lamp is not live, so a lamp coming on
 * does not nudge the row it is in sideways. The state rides on the content description too, which is
 * the one reading of a lamp that never depended on colour in the first place.
 *
 * [showLabel] off is the map's guidance strip, where the row has to stay narrow enough not to cover
 * the terrain it sits on — the label survives as the icon's content description, so what a lamp means
 * is still reachable without reading it off the screen.
 */
@Composable
internal fun GuidanceLamp(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  enabled: Boolean,
  active: Boolean,
  showLabel: Boolean = true,
  size: Dp = 20.dp,
  onClick: (() -> Unit)? = null,
) {
  val tint = when {
    active -> VdtColors.OnFill
    enabled -> VdtColors.DarkGray
    else -> VdtColors.TextDisabled
  }
  val strings = LocalStrings.current.vehicle
  val state = when {
    active -> strings.lampOn
    enabled -> strings.lampOff
    else -> strings.lampUnavailable
  }
  Row(
    Modifier
      .clip(RoundedCornerShape(4.dp))
      .background(if (active) VdtColors.Green else Color.Transparent)
      .then(if (onClick != null) Modifier.clickableNoRipple(onClick) else Modifier)
      .padding(horizontal = 4.dp, vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Icon(icon, "$label $state", tint = tint, modifier = Modifier.size(size))
    if (showLabel) {
      Text(label.uppercase(), fontSize = 9.sp, fontWeight = FontWeight.Bold, color = tint)
    }
  }
}

/**
 * The navigation cluster as map chrome: heading, the two subsystem lamps and the guide-lines toggle
 * on one line, with the lightbar and course readout on a second when there is a course to fly.
 *
 * This is issue #43's "integrate Current navigation widget into Map" — on a guidance screen the
 * heading belongs *with* the terrain it points across, not in a tile somewhere else on the page. It
 * is the same state [Navigation] shows and the same command it sends, laid out for an overlay: no
 * panel chrome, no lamp captions, and the 40sp heading traded for something that leaves the map
 * visible. The standalone widget stays for pages that have no map on them.
 *
 * [heading] comes from the map itself, which already unifies the vehicle's GPS heading with the
 * on-foot player heading — so the strip still reads out a bearing when [vehicle] is null, and only
 * the lamps and the toggle need a vehicle.
 */
@Composable
fun BoxScope.GuidanceStrip(
  heading: Int,
  vehicle: Vehicle?,
  modifier: Modifier = Modifier,
  progress: CourseProgress? = null,
  onCommand: (ClientMessage) -> Unit = {},
) {
  val gps = vehicle?.gps
  Column(
    modifier
      .align(Alignment.TopStart)
      .padding(6.dp)
      .clip(RoundedCornerShape(4.dp))
      .background(VdtColors.Panel)
      .border(1.dp, VdtColors.PanelBorder, RoundedCornerShape(4.dp))
      .padding(horizontal = 8.dp, vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Text("$heading°", fontSize = 16.sp, fontWeight = FontWeight.Black, color = VdtColors.TextDark)
        Text(
          directionFromHeading(LocalStrings.current, heading),
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          color = VdtColors.DarkGray,
          modifier = Modifier.padding(bottom = 2.dp),
        )
      }

      // Only in a vehicle: on foot there is no steering assist to be idle, and no AI to be absent.
      if (vehicle != null) {
        GuidanceLamp(
          Icons.Filled.SatelliteAlt,
          LocalStrings.current.vehicle.steeringAssist,
          enabled = gps?.enabled == true,
          active = gps?.active == true,
          showLabel = false,
          size = 16.dp,
          onClick = vehicle.steeringAssistCommand?.let { { onCommand(it) } },
        )
        GuidanceLamp(
          Icons.Filled.Memory,
          LocalStrings.current.vehicle.aiHelper,
          enabled = vehicle.ai != null,
          active = vehicle.ai?.active == true,
          showLabel = false,
          size = 16.dp,
        )
        // Same rule as the widget's button: offered only where it has an effect, and it sends the
        // ABSOLUTE target rather than a toggle.
        //
        // Drawn as one of the lamps beside it rather than as a bare tinted icon. It used to be
        // `Green` when on and `DarkGray` when off — 5.5:1 against 5.0:1, the same near-identical pair
        // the lamps themselves were caught on, and here it was worse: a *control* whose only signal
        // for its own state was a hue, sitting on a moving map.
        if (gps != null) {
          GuidanceLamp(
            Icons.Filled.Timeline,
            LocalStrings.current.vehicle.guideLines,
            enabled = true,
            active = gps.linesVisible,
            showLabel = false,
            size = 16.dp,
            onClick = { onCommand(ClientMessage.SetGpsLinesVisible(on = !gps.linesVisible)) },
          )
        }
      }
    }

    // Second line, only on a course: the run-screen half — how far off the line, how far to its end,
    // where you are in the field. Off a field the strip stays the single row it was, so a map used
    // for driving to somewhere doesn't carry a bar that has nothing to say.
    gps?.course?.let { course ->
      Lightbar(course.deviationM ?: 0f, cellHeight = 8.dp)
      CourseReadout(course, progress, fontSize = 10.sp)
    }
  }
}
