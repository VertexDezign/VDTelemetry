package net.vertexdezign.vdt.app.panels

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import net.vertexdezign.vdt.app.i18n.LocalStrings
import net.vertexdezign.vdt.app.i18n.Strings
import net.vertexdezign.vdt.model.FillUnit
import net.vertexdezign.vdt.model.Temperatur
import net.vertexdezign.vdt.model.Vehicle

/** At or beyond this share of the gauge a level is critical… */
private const val CRITICAL_FRACTION = 0.1f

/** …and beyond this, worth watching. */
private const val LOW_FRACTION = 0.25f

/**
 * A bar is read against its neighbour, so past a point it stops being a bar and becomes a slab. The
 * limit is a share of its own height rather than a fixed width, because the tile is two very
 * different shapes: tall and narrow under a portrait cluster, short and wide beside a landscape one.
 * A fixed cap sized for the second left four bars stranded in the middle of the first with half the
 * tile empty either side.
 */
private const val BAR_MAX_ASPECT = 0.34f

/** …but never thinner than this, however short the tile gets. */
private val BAR_MIN_WIDTH = 10.dp

/**
 * Which end of a bar the trouble is at.
 *
 * A tank is in trouble when it is nearly empty and a temperature when it is nearly full, and both are
 * on this strip. Without this the coolant gauge would read as a fuel tank with plenty left in it —
 * which is the wrong way round in the one case where it matters.
 */
internal enum class Danger { Low, High }

/** How a bar reads right now: fine, worth watching, or in trouble. */
internal enum class LevelState { Fine, Watch, Trouble }

/** [what], with the state it is in said after it — the spoken half of a state the eye reads off a mark. */
internal fun Strings.spoken(what: String, state: LevelState): String = when (state) {
  LevelState.Fine -> what
  LevelState.Watch -> "$what, ${cluster.watchSpoken}"
  LevelState.Trouble -> "$what, ${cluster.troubleSpoken}"
}

/**
 * One bar: a level, which end of it is bad, what it is, and the icon that says so at a glance.
 *
 * [watchAt] and [troubleAt] are where it turns amber and red, as shares of the way to its bad end (so
 * in [severity]'s terms, not the gauge's). Every bar uses the strip's own bands unless its source
 * says otherwise — the hydraulic oil does, because Advanced Damage System moves its warning point
 * with the circuit, and a bar that went red later than ADS's own dashboard would be a second opinion
 * nobody asked for.
 *
 * [watchMarked] puts a notch on the frame at [watchAt]. A bar that brings its own warning point gets
 * one, since nothing else on the strip says where that point is — the amber it turns on arrival is a
 * hue, and the frame's red zone only marks the critical point.
 */
internal data class Level(
  val label: String,
  val fraction: Float,
  val icon: ImageVector,
  val danger: Danger = Danger.Low,
  val watchAt: Float = 1f - LOW_FRACTION,
  val troubleAt: Float = 1f - CRITICAL_FRACTION,
  val watchMarked: Boolean = false,
) {
  /** How far into the bad end this level is, 0 at the safe end and 1 at the bad one. */
  val severity: Float get() = if (danger == Danger.Low) 1f - fraction else fraction

  /** Both bands "at or above", as ADS draws its own instruments. */
  val state: LevelState get() = when {
    severity >= troubleAt -> LevelState.Trouble
    severity >= watchAt -> LevelState.Watch
    else -> LevelState.Fine
  }
}

/**
 * The strip of vertical bars along the bottom of the cluster: what the engine needs to keep running,
 * and only that.
 *
 * The compact form of [net.vertexdezign.vdt.app.components.FillUnitsDisplay], which is horizontal and
 * labelled and belongs on a page you read. Here a level is a column you compare against its
 * neighbours without reading anything: height is the level, the frame around it says where the
 * trouble starts, and the icon underneath says which gauge it is.
 *
 * Cargo is deliberately not here — not the vehicle's, not the implements'. This strip answers "can
 * the machine keep going", which is a fixed handful of bars that mean the same thing on every rig.
 * What is in the hopper is a different question, it changes shape as you hitch things up, and the
 * rig-slot tiles already answer it properly with names and figures.
 */
@Composable
fun ClusterLevels(vehicle: Vehicle, modifier: Modifier = Modifier) {
  val strings = LocalStrings.current
  val levels = levelsOf(strings, vehicle)
  // Switched off: empty frames and ghosted icons, the same tile with its power off. Which bars the
  // machine has is still worked out, because a strip that changed shape as the key turned would be a
  // different gauge cluster rather than the same one lighting up. See [clusterDark].
  val dark = clusterDark(vehicle)
  ClusterSurface(modifier) {
    if (levels.isEmpty()) {
      Text("-", color = ClusterColors.Dim, fontFamily = clusterDigitFont(), modifier = Modifier.align(Alignment.Center))
      return@ClusterSurface
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
      // The bar itself, less the icon under it — which is what the cap is a share of.
      val barHeight = maxHeight - ICON_SIZE - ICON_GAP
      val cap = (barHeight * BAR_MAX_ASPECT).coerceAtLeast(BAR_MIN_WIDTH)
      Row(
        Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(BAR_GAP, Alignment.CenterHorizontally),
      ) {
        // An equal share of the width each, up to that cap: a bar's job is to be compared with its
        // neighbour, not to be big.
        for (level in levels) {
          LevelBar(level, strings, dark, Modifier.weight(1f).widthIn(max = cap).fillMaxHeight())
        }
      }
    }
  }
}

/**
 * The gauges, in a fixed order — so a bar is always in the same place, whatever this machine happens
 * to carry.
 *
 * Condition before contents, as on the reference cluster: the temperatures sit to the left of the
 * tanks. That ordering is what lets the strip grow without moving anything — the transmission bar arrived
 * beside the coolant one rather than shoving the fuel bar the driver has learned the position of, and
 * anything else Advanced Damage System comes to export belongs in the same place.
 */
internal fun levelsOf(strings: Strings, vehicle: Vehicle): List<Level> = buildList {
  val s = strings.cluster
  vehicle.motor?.temperatur?.level(s.temp, ClusterIcons.Temperature)?.let { add(it) }
  // The transmission's own oil, which Advanced Damage System models separately — on slow heavy work
  // it is the one that cooks while the coolant still reads fine. Straight after the coolant it is
  // compared against, and only where ADS's own dashboard shows it (every gearbox but a plain manual),
  // which is most of the point of a bar being here at all. Its glyph is a thermometer over a gear rather than a second plain thermometer: this strip is
  // read by icon alone, so two identical marks would be two bars nobody could tell apart.
  vehicle.ads?.transmissionTemperatur?.level(s.trans, ClusterIcons.TemperatureTransmission)?.let { add(it) }
  // The work hydraulics' oil, last of the three temperatures (ADS 0.12). Its own glyph again, and its
  // own bands: ADS warns earlier on a circuit of its own than on one shared with the transmission, and
  // puts the red zone lower than the coolant's, so the frame is drawn where ADS's dashboard turns.
  vehicle.ads?.hydraulics?.oil?.let { oil ->
    oil.temperatur.level(s.hydraulic, ClusterIcons.TemperatureHydraulic)?.let {
      add(it.withBands(oil.temperatur, oil.warnAt, oil.critAt))
    }
  }
  val engine = vehicle.motor?.fillUnits ?: return@buildList
  engine.fuel?.let { add(it.level(ClusterIcons.Fuel, s.fuel)) }
  engine.def?.let { add(it.level(ClusterIcons.Def, s.def)) }
  engine.air?.let { add(it.level(ClusterIcons.Air, s.air)) }
}

/**
 * A temperature as a bar, read against its own gauge's ends and in trouble at the top.
 *
 * Null for a gauge with no span, which cannot be read at all — better no bar than a bar sat at zero.
 */
private fun Temperatur.level(label: String, icon: ImageVector): Level? {
  val span = (max - min).toFloat()
  if (span <= 0f) return null
  return Level(label, ((value - min) / span).coerceIn(0f, 1f), icon, Danger.High)
}

/**
 * This temperature bar with its bands moved to [warnAt] and [critAt] on [gauge]'s scale. A threshold
 * that is missing, or falls outside the gauge, keeps the strip's own band rather than drawing a zone
 * off the end of the bar — except that the strip's red band never caps a warning ADS did give: with a
 * warning above it and no critical point, the bar has no red zone below its top, rather than going
 * red at the strip's band and never showing the warning at all.
 */
private fun Level.withBands(gauge: Temperatur, warnAt: Float?, critAt: Float?): Level {
  val span = (gauge.max - gauge.min).toFloat()
  fun share(at: Float?) = at?.let { (it - gauge.min) / span }?.takeIf { it > 0f && it < 1f }
  val warn = share(warnAt)
  val trouble = share(critAt) ?: troubleAt.takeIf { warn == null || warn < it } ?: 1f
  val watch = (warn ?: watchAt).coerceAtMost(trouble)
  return copy(watchAt = watch, troubleAt = trouble, watchMarked = warn != null && watch < trouble)
}

/** A named engine tank always shows, even full — a missing air bar reads as a fault, not as "fine". */
private fun FillUnit.level(icon: ImageVector, label: String) = Level(label, fraction(), icon)

/**
 * Prefer litres over capacity to the pre-rounded percentage: the integer percent staircases about 1%
 * at a time and visibly judders on a bar this size while the litres climb smoothly.
 */
private fun FillUnit.fraction(): Float =
  (if (capacity > 0) value / capacity else fillLevelPercentage / 100f).coerceIn(0f, 1f)

private val BAR_GAP = 8.dp
private val FRAME_WIDTH = 2.dp
private val ICON_SIZE = 16.dp

/** Air between a bar and the icon that captions it. */
private val ICON_GAP = 6.dp

/** Segments the bar is divided into, so the bottom one is exactly the reserve. */
private const val SEGMENTS = 10

/** The dark line between two segments. */
private val SEGMENT_GAP = 1.5.dp

/**
 * One bar, after the reference cluster: an open-topped frame with a light, segmented level standing
 * inside it.
 *
 * The colour is on the **frame**, not on the level. A frame that is green down to its last tenth and
 * red across it says where the trouble starts *before* you are in it — which a bar that only turns
 * red on arrival cannot do, since by then there is nothing left to compare it against. The level goes
 * coloured too, but only once it is actually in trouble, so a glance sees "how much" and "is that a
 * problem" as two separate marks.
 *
 * Segmented rather than solid because a solid column has no scale on it: ten bands make a half-full
 * tank readable as five without a number beside it, and put the reserve at exactly one band.
 *
 * [unlit] is the bar with no power behind it: the frame at the ghost level, nothing standing in it,
 * and the icon ghosted with it. An empty frame is the honest picture — the tank is as full as it
 * ever was, and a machine that is switched off is not telling you about it.
 */
@Composable
private fun LevelBar(level: Level, strings: Strings, unlit: Boolean, modifier: Modifier = Modifier) {
  // No warning colour on a dark panel: a red frame on a tile that is reporting nothing would be a
  // fault nobody can act on until they have started the machine and read it again.
  val state = when {
    unlit -> null
    level.state == LevelState.Trouble -> ClusterColors.Warn
    level.state == LevelState.Watch -> ClusterColors.Set
    else -> null
  }
  Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Canvas(Modifier.weight(1f).fillMaxWidth()) {
      val frame = FRAME_WIDTH.toPx()
      val gap = SEGMENT_GAP.toPx()

      // The frame first, and the level inside it, so the two never overlap and the level's own width
      // stays the same whatever the frame is doing.
      drawFrame(level.danger, frame, 1f - level.troubleAt, unlit)
      if (level.watchMarked) drawNotch(level.danger, level.watchAt, frame, unlit)
      if (!unlit) {
        val inner = Offset(frame, 0f)
        val innerSize = Size(size.width - 2 * frame, size.height - frame)
        drawLevel(level.fraction, state ?: ClusterColors.Fill, inner, innerSize, gap)
      }
    }
    // Icon only, as on the reference: a pump, a droplet and a thermometer need no caption, and the
    // bars are in a fixed order anyway. The label lives on for the screen reader — and it is the icon
    // that carries the state colour, since the frame's colours are about the scale, not the value.
    // The screen reader hears the state as a word, which is what the colour is to the eye; a dark bar
    // reports nothing, so it is only its name.
    Icon(
      level.icon,
      contentDescription = if (unlit) level.label else strings.spoken(level.label, level.state),
      tint = (state ?: ClusterColors.Fill).let { if (unlit) it.ghosted() else it },
      modifier = Modifier.padding(top = ICON_GAP).size(ICON_SIZE),
    )
  }
}

/**
 * The frame: left, bottom and right, open at the top exactly as the reference draws it, green over
 * the working range and red across the part where the gauge is in trouble (the last tenth, unless the
 * bar brings its own bands) — the bottom for a tank,
 * the top for a temperature.
 *
 * [unlit] draws the same frame at the ghost level, which is the printed scale on an unpowered
 * display: still visibly a gauge, telling you nothing.
 */
private fun DrawScope.drawFrame(danger: Danger, frame: Float, troubleShare: Float, unlit: Boolean = false) {
  val height = size.height - frame
  val bad = height * troubleShare
  val badTop = if (danger == Danger.Low) height - bad else 0f
  val good = if (unlit) ClusterColors.Go.ghosted() else ClusterColors.Go
  val trouble = if (unlit) ClusterColors.Warn.ghosted() else ClusterColors.Warn

  for (x in listOf(0f, size.width - frame)) {
    drawRect(good, Offset(x, 0f), Size(frame, height))
    drawRect(trouble, Offset(x, badTop), Size(frame, bad))
  }
  // The bottom edge closes the frame, and belongs to whichever end the trouble is at.
  drawRect(
    if (danger == Danger.Low) trouble else good,
    Offset(0f, height),
    Size(size.width, frame),
  )
}

/**
 * The warning notch: a short tick standing out from both sides of the frame at [watchAt] (a share of
 * the way to the [danger] end), bright where the frame is coloured, so where the bar turns is a place
 * on the scale and not only a change of hue. Outside the frame rather than across it, so it never
 * hides the level. Ghosted with the rest of an unlit bar: still the printed scale.
 */
private fun DrawScope.drawNotch(danger: Danger, watchAt: Float, frame: Float, unlit: Boolean) {
  val height = size.height - frame
  val y = if (danger == Danger.Low) height * watchAt else height * (1f - watchAt)
  val reach = frame * NOTCH_REACH
  val colour = if (unlit) ClusterColors.Digits.ghosted() else ClusterColors.Digits
  drawRect(colour, Offset(-reach, y - frame / 2), Size(reach + frame, frame))
  drawRect(colour, Offset(size.width - frame, y - frame / 2), Size(reach + frame, frame))
}

/** How far the warning notch stands out from the frame, in frame widths. */
private const val NOTCH_REACH = 1.5f

/** The level standing in the frame, cut into [SEGMENTS] bands by gaps of the surface showing through. */
private fun DrawScope.drawLevel(fraction: Float, colour: Color, origin: Offset, area: Size, gap: Float) {
  val filled = area.height * fraction
  if (filled <= 0f) return
  drawRect(colour, Offset(origin.x, origin.y + area.height - filled), Size(area.width, filled))

  // Cut afterwards rather than drawing band by band, so the band the level stops part-way up is
  // simply a short one instead of an all-or-nothing step.
  val band = area.height / SEGMENTS
  for (i in 1 until SEGMENTS) {
    drawRect(ClusterColors.Surface, Offset(origin.x, origin.y + i * band - gap / 2), Size(area.width, gap))
  }
}
