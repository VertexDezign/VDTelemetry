package net.vertexdezign.vdt.app.panels

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import net.vertexdezign.vdt.app.i18n.LocalStrings
import net.vertexdezign.vdt.app.i18n.Strings
import net.vertexdezign.vdt.model.AdsHydraulicFlow
import net.vertexdezign.vdt.model.AdsHydraulicPressure
import net.vertexdezign.vdt.model.Vehicle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Where ADS's dashboard turns a hydraulic ring orange: this share of its scale. ADS's own
 * `READINGS_WARNING_RATIO`, which its flags are computed against — the ring's colour comes from those
 * flags, so this only places the mark on the scale that says where that happens.
 *
 * The mark is also the ring's warning light: dim on a ring that is fine, lit and longer once it is
 * not. ADS's flag can turn the ring before the lagged fill has reached the mark, and a load-sensing
 * pump can be flagged with the fill nowhere near it, so the fill's position alone does not say
 * "warning" — and the orange must not say it alone either.
 */
private const val WARNING_SHARE = 0.85f

/**
 * One hydraulic ring, worked out: how far round it is filled, where the demand tick sits, and what
 * state it is in. Pure, so the arithmetic is testable without drawing anything.
 *
 * [fraction] and [tick] are null where there is no scale to place them on — a pump ADS could not rate
 * has no maximum, and a ring with no end can show its figure but not how full it is.
 *
 * [tickBeyond] is the demand running off the end of the scale: more asked of the pump than it can
 * ever deliver. The tick is pinned at the end and drawn longer, so that state is a shape and not only
 * a colour.
 */
internal data class RingGauge(
  val digits: String,
  val cells: Int,
  val fraction: Float?,
  val tick: Float?,
  val tickBeyond: Boolean,
  val state: LevelState,
  val caption: String,
  val scale: String?,
  val description: String,
)

/**
 * Flow as ADS draws it: filled to what the pump delivers, a tick at what is asked of it.
 *
 * The states are ADS's: red when the demand is beyond what the pump can ever give, orange when it is
 * delivering less than is asked or when ADS flags a load-sensing pump close to its limit. Each one is
 * also a shape on the ring — a tick standing beyond the fill is a pump falling short, one pinned past
 * the end is a pump that never could, and either state lights the warning mark (see [WARNING_SHARE]),
 * which is all ADS's flag on its own has to show — so the colour only repeats what the geometry
 * already says.
 */
internal fun flowGauge(strings: Strings, flow: AdsHydraulicFlow): RingGauge {
  val n = strings.numbers
  val max = flow.max?.takeIf { it > 0f }
  val state = when {
    flow.overMax -> LevelState.Trouble
    flow.short || flow.warning -> LevelState.Watch
    else -> LevelState.Fine
  }
  val digits = n.fixed(flow.value, 1)
  return RingGauge(
    digits = digits,
    cells = 4,
    fraction = max?.let { (flow.value / it).coerceIn(0f, 1f) },
    tick = max?.let { m -> flow.demand?.let { (it / m).coerceIn(0f, 1f) } },
    tickBeyond = flow.overMax,
    state = state,
    caption = strings.cluster.flow,
    scale = max?.let { "/${n.integer(it.toInt())} ${flow.unit}" } ?: flow.unit,
    description = strings.spoken(
      strings.cluster.flowDescription(
        digits,
        flow.demand?.let {
          n.fixed(it, 1)
        },
        max?.let { n.integer(it.toInt()) },
        flow.unit,
      ),
      state,
    ),
  )
}

/**
 * Pressure as ADS draws it: filled to the outlet pressure against the relief pressure it is capped
 * at. Red at the relief (the ring full — the circuit blowing off), orange on ADS's warning flag (the
 * ring nearly full). Both light the warning mark (see [WARNING_SHARE]) — the flag can fire before the
 * lagged fill has got there — so again the colour is a second telling.
 */
internal fun pressureGauge(strings: Strings, pressure: AdsHydraulicPressure): RingGauge {
  val n = strings.numbers
  val max = pressure.max?.takeIf { it > 0 }
  val state = when {
    pressure.atRelief -> LevelState.Trouble
    pressure.warning -> LevelState.Watch
    else -> LevelState.Fine
  }
  return RingGauge(
    digits = n.integer(pressure.value),
    cells = 3,
    fraction = max?.let { (pressure.value.toFloat() / it).coerceIn(0f, 1f) },
    tick = null,
    tickBeyond = false,
    state = state,
    caption = strings.cluster.pressure,
    scale = max?.let { "/${n.integer(it)} ${pressure.unit}" } ?: pressure.unit,
    description = strings.spoken(strings.cluster.pressureDescription(pressure.value, max, pressure.unit), state),
  )
}

/**
 * The hydraulics tile: Advanced Damage System's flow and pressure rings (0.12), side by side as on its
 * dashboard. The oil temperature is not here — it is a temperature, so it stands with the other two
 * on the level strip.
 *
 * Off with the machine, like the rest of the cluster: the rings drop to their ghost and the digits go
 * dark (see [clusterDark]). ADS's own dashboard keeps printing the last figures with the engine off;
 * on this instrument a lit figure means a running machine.
 */
@Composable
fun ClusterHydraulics(vehicle: Vehicle, modifier: Modifier = Modifier) {
  val strings = LocalStrings.current
  val hydraulics = vehicle.ads?.hydraulics
  // A new machine starts from its own figures rather than sweeping from the last one's, as ADS does.
  // Keyed on the name because the telemetry carries no per-machine id: switching between two machines
  // of the same model sweeps once from the previous one's figures, for about a second. Accepted — an
  // id on the wire for that alone is not worth an export version.
  val (flow, pressure) = key(vehicle.name) { lagged(hydraulics?.flow) to lagged(hydraulics?.pressure) }
  val gauges = listOfNotNull(
    flow?.let { flowGauge(strings, it) },
    pressure?.let { pressureGauge(strings, it) },
  )
  val dark = clusterDark(vehicle)
  ClusterSurface(modifier) {
    if (gauges.isEmpty()) {
      // No ADS, or a machine it simulates no work hydraulics for.
      ClusterLabel(strings.cluster.noHydraulics, Modifier.align(Alignment.Center), ClusterColors.Dim)
      return@ClusterSurface
    }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      for (gauge in gauges) Ring(gauge, dark, Modifier.weight(1f).fillMaxHeight())
    }
  }
}

/**
 * How quickly the rings follow the readings: ADS's own `readingSmoothingTauMs`, the first-order lag
 * its dashboard puts on flow, demand and pressure. The pump's figures are jumpy — a front loader
 * starting to lift takes the flow from nothing to the pump's maximum in one sample — and ADS lets
 * the rings sweep up to them instead. Without the same lag here the terminal jumped straight to a
 * figure ADS was still climbing towards, and the two disagreed for half a second every time.
 */
internal const val READING_LAG_MS = 500f

/**
 * One frame of that lag: [shown] moved towards [target] by the share a first-order lag of [tauMs]
 * covers in [dtMs]. Within half a display [step] it snaps onto the reading, so a ring still
 * reaches a threshold such as full relief instead of creeping towards it for ever — ADS's rule too.
 */
internal fun lagStep(shown: Float, target: Float, dtMs: Float, step: Float, tauMs: Float = READING_LAG_MS): Float {
  if (dtMs <= 0f) return shown
  val next = shown + (target - shown) * (1f - exp(-dtMs / tauMs))
  return if (abs(next - target) < step / 2f) target else next
}

/**
 * [target], lagged per drawn frame (see [lagStep]); null while it is null, and a reading that comes
 * back starts from itself. The frame loop only runs until the shown figure has caught up, so a
 * steady circuit costs nothing.
 */
@Composable
private fun laggedFloat(target: Float?, step: Float): Float? {
  var shown by remember { mutableStateOf(target) }
  LaunchedEffect(target) {
    if (target == null || shown == null) {
      shown = target
      return@LaunchedEffect
    }
    var last = withFrameNanos { it }
    while (shown != target) {
      withFrameNanos { now ->
        shown = lagStep(shown ?: target, target, (now - last) / 1_000_000f, step)
        last = now
      }
    }
  }
  return if (target == null) null else shown ?: target
}

/**
 * Flow with its value and demand lagged as ADS's rings are. The warning flag stays raw, as it does
 * in ADS — only what is drawn is smoothed — while short and over-the-pump are read off the lagged
 * pair, which is what ADS colours its ring from too.
 */
@Composable
private fun lagged(flow: AdsHydraulicFlow?): AdsHydraulicFlow? {
  val value = laggedFloat(flow?.value, FLOW_STEP)
  val demand = laggedFloat(flow?.demand, FLOW_STEP)
  return flow?.copy(value = value ?: flow.value, demand = demand)
}

/** Pressure lagged the same way, in whole bar. */
@Composable
private fun lagged(pressure: AdsHydraulicPressure?): AdsHydraulicPressure? {
  val value = laggedFloat(pressure?.value?.toFloat(), PRESSURE_STEP)
  return pressure?.copy(value = value?.roundToInt() ?: pressure.value)
}

/** The display steps the lag snaps within half of: tenths of l/min, whole bar. */
private const val FLOW_STEP = 0.1f
private const val PRESSURE_STEP = 1f

@Composable
private fun Ring(gauge: RingGauge, dark: Boolean, modifier: Modifier = Modifier) {
  val colour = when {
    dark -> ClusterColors.Fill.ghosted()
    gauge.state == LevelState.Trouble -> ClusterColors.Warn
    gauge.state == LevelState.Watch -> ClusterColors.Set
    else -> ClusterColors.Fill
  }
  Column(
    // A dark ring reads nothing, so it says nothing either: only what it is, not the last figure.
    modifier.semantics { contentDescription = if (dark) gauge.caption else gauge.description },
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    BoxWithConstraints(Modifier.weight(1f), contentAlignment = Alignment.Center) {
      val diameter = min(maxWidth.value, maxHeight.value).dp
      Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { drawRing(gauge, colour, dark) }
        val digitSize = with(LocalDensity.current) { (diameter * DIGIT_SHARE).toSp() }
        ClusterDigits(
          if (dark) "" else gauge.digits,
          cells = gauge.cells,
          size = digitSize,
          colour = if (dark || gauge.state == LevelState.Fine) ClusterColors.Digits else colour,
        )
      }
    }
    ClusterLabel(gauge.caption, tight = true)
    gauge.scale?.let { ClusterLabel(it, tight = true) }
  }
}

/** How much of the ring's diameter a digit is tall. */
private const val DIGIT_SHARE = 0.2f

/** The ring is a gauge open at the bottom: it starts at seven o'clock and runs clockwise to five. */
private const val START_DEGREES = 135f
private const val SWEEP_DEGREES = 270f

private fun DrawScope.drawRing(gauge: RingGauge, colour: Color, dark: Boolean) {
  val stroke = size.minDimension * 0.09f
  val inset = stroke * 1.4f
  val arcSize = Size(size.width - 2 * inset, size.height - 2 * inset)
  val topLeft = Offset(inset, inset)
  val track = if (dark) ClusterColors.Label.ghosted() else ClusterColors.Dim
  drawArc(
    track,
    START_DEGREES,
    SWEEP_DEGREES,
    useCenter = false,
    topLeft = topLeft,
    size = arcSize,
    style = Stroke(stroke),
  )
  if (dark) return

  // The warning mark on the scale, where ADS turns the ring orange — so "nearly full" has a place to
  // be read against rather than being a judgement about how full the ring looks. Lit once the ring
  // is past fine (see WARNING_SHARE): brighter and longer, so the state is a shape and not a hue.
  if (gauge.state == LevelState.Fine) {
    mark(WARNING_SHARE, ClusterColors.Label, inset, stroke, length = 0.6f)
  } else {
    mark(WARNING_SHARE, ClusterColors.Digits, inset, stroke, length = 1.5f)
  }
  gauge.fraction?.let { fraction ->
    if (fraction > 0f) {
      drawArc(
        colour,
        START_DEGREES,
        SWEEP_DEGREES * fraction,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(stroke),
      )
    }
  }
  gauge.tick?.let { tick ->
    mark(
      tick,
      if (gauge.tickBeyond) ClusterColors.Warn else ClusterColors.Digits,
      inset,
      stroke,
      length = if (gauge.tickBeyond) 2.2f else 1.5f,
    )
  }
}

/** A radial mark across the ring at [share] of its sweep, [length] stroke widths long. */
private fun DrawScope.mark(share: Float, colour: Color, inset: Float, stroke: Float, length: Float) {
  val radius = (size.minDimension - 2 * inset) / 2f
  val angle = (START_DEGREES + SWEEP_DEGREES * share) * PI / 180.0
  val half = stroke * length / 2f
  val centre = Offset(size.width / 2f, size.height / 2f)
  fun at(r: Float) = Offset(centre.x + r * cos(angle).toFloat(), centre.y + r * sin(angle).toFloat())
  drawLine(colour, at(radius - half), at(radius + half), strokeWidth = stroke * 0.35f)
}
