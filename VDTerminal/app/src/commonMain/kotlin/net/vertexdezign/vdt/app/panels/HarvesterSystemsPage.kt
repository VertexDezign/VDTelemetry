package net.vertexdezign.vdt.app.panels

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.vertexdezign.vdt.app.i18n.LocalStrings
import net.vertexdezign.vdt.app.i18n.Strings
import net.vertexdezign.vdt.app.theme.VdtColors
import net.vertexdezign.vdt.model.CropCondition
import net.vertexdezign.vdt.model.HarvesterPower
import net.vertexdezign.vdt.model.HarvesterSystems
import net.vertexdezign.vdt.model.RealisticHarvesting
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** `moistureMode` of a root crop, whose soil is measured and not the crop. */
private const val MODE_SOIL = "SOIL"

/** A share of the bar too narrow to print its percentage in. */
private const val SHARE_PRINTED_FROM = 0.08

/** Where the slope bar ends, in degrees either way. The mod's window's own scale, as are the limits below. */
private const val SLOPE_BAR_MAX = 15.0

internal fun conditionLevel(condition: CropCondition): LossLevel = when (condition) {
  CropCondition.OPTIMAL -> LossLevel.FINE
  CropCondition.DAMP, CropCondition.DRY -> LossLevel.HIGH
  CropCondition.WET, CropCondition.FROZEN -> LossLevel.BAD
}

private fun level(value: Double, high: Double, bad: Double): LossLevel = when {
  value >= bad -> LossLevel.BAD
  value >= high -> LossLevel.HIGH
  else -> LossLevel.FINE
}

/** The ends of the moisture scale: some room either side of what is fit to harvest. */
internal fun moistureScale(harvesting: RealisticHarvesting): ClosedFloatingPointRange<Double> {
  if (harvesting.moistureMode == MODE_SOIL) return 10.0..38.0
  val limit = harvesting.moistureLimit ?: return 0.0..100.0
  return max(2.0, (harvesting.moistureMin ?: 0.0) - 4)..min(85.0, limit + 8)
}

/** One taker of engine power: what it is called and its HP. */
internal data class PowerShare(val name: String, val hp: Double)

/** Who takes the power, in the order of the window. The last is the soil where nothing is chopped but lifted. */
internal fun powerShares(strings: Strings, power: HarvesterPower, mode: String?): List<PowerShare> {
  val s = strings.harvester
  val lifts = power.chopper <= 0.1 && (power.soil > 0 || mode == MODE_SOIL)
  return listOf(
    PowerShare(s.basePower, power.base),
    PowerShare(s.headerPower, power.header),
    PowerShare(power.processName, power.process),
    if (lifts) PowerShare(s.soil, power.soil) else PowerShare(s.chopperPower, power.chopper),
  )
}

/** The mod's systems page: the weather over the crop, where the power goes, and slope, weeds and wear. */
@Composable
internal fun SystemsPage(harvesting: RealisticHarvesting, wide: Boolean) {
  val s = LocalStrings.current.harvester
  val systems = harvesting.systems
  if (systems == null) {
    HarvesterCard(Modifier.fillMaxWidth()) {
      Text(s.needsTelemetry, fontSize = 12.sp, color = VdtColors.DarkGray)
    }
    return
  }
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (systems.dew != null || systems.air != null) Weather(harvesting, systems, if (wide) 4 else 2)
    if (wide) {
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PowerBalance(harvesting, systems, Modifier.weight(1f))
        SlopeAndWear(harvesting, systems, Modifier.weight(1f))
      }
    } else {
      PowerBalance(harvesting, systems, Modifier.fillMaxWidth())
      SlopeAndWear(harvesting, systems, Modifier.fillMaxWidth())
    }
  }
}

@Composable
private fun Weather(harvesting: RealisticHarvesting, systems: HarvesterSystems, columns: Int) {
  val s = LocalStrings.current.harvester
  val combine = LocalStrings.current.combine
  val numbers = LocalStrings.current.numbers
  val level = systems.condition?.let(::conditionLevel) ?: LossLevel.FINE
  val moisture = harvesting.moisture
  HarvesterCard(Modifier.fillMaxWidth()) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(Modifier.weight(1f)) { HarvesterTitle(s.weather) }
      if (systems.condition != null) systems.conditionName?.let { LevelMark(it, level) }
    }
    if (moisture != null) {
      val from = harvesting.moistureMin
      val to = harvesting.moistureLimit
      val best = if (from != null && to != null) "${numbers.fixed(from, 1)}-${numbers.fixed(to, 1)}%" else null
      Line(
        s.moistureScale,
        listOfNotNull("${numbers.fixed(moisture, 1)}%", best?.let(combine::bestMoisture)).joinToString(" · "),
      )
      val scale = moistureScale(harvesting)
      val at = { percent: Double -> (percent - scale.start) / (scale.endInclusive - scale.start) }
      LevelTrack(at(moisture), levelColor(level), listOfNotNull(from, to).map(at), 10.dp)
    }
    val percent = { value: Double -> "${numbers.fixed(value, 0)}%" }
    val share = { name: String, value: Double? -> value?.let { SystemReading(name, percent(it), it / 100) } }
    val dew = share(s.dew, systems.dew)
    // The mod's window's scale: the bar runs from -5 to 38 degrees.
    val air = systems.air?.let { SystemReading(s.air, "${numbers.fixed(it, 0)} °C", (it + 5) / 43) }
    val readings =
      if (harvesting.moistureMode == MODE_SOIL) {
        listOfNotNull(share(s.soil, systems.soil)?.copy(level = level), share(s.frost, systems.frost), dew, air)
      } else {
        val crop = moisture?.let { SystemReading(combine.moistureTitle, "${numbers.fixed(it, 1)}%", it / 25, level) }
        listOfNotNull(crop, dew, air, share(s.dryness, systems.dryness))
      }
    Tiles(readings.map { reading -> { ReadingTile(reading) } }, columns)
    systems.forecast?.let { Line(s.forecast, it) }
  }
}

@Composable
private fun PowerBalance(harvesting: RealisticHarvesting, systems: HarvesterSystems, modifier: Modifier = Modifier) {
  val strings = LocalStrings.current
  val s = strings.harvester
  val numbers = strings.numbers
  val shares = powerShares(strings, systems.power, harvesting.moistureMode)
  val total = shares.sumOf { it.hp }
  val available = systems.power.available
  // The colour only ties a tile to its part of the bar; both print the percentage and keep one order.
  val inks = listOf(VdtColors.DarkGray, VdtColors.ProgressBlue, VdtColors.Green, VdtColors.Amber)
  val percent = { hp: Double -> if (total > 0) (hp / total * 100).roundToInt() else 0 }
  HarvesterCard(modifier) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(Modifier.weight(1f)) { HarvesterTitle(s.powerBalance) }
      Text(
        s.horsepower("${numbers.fixed(total, 0)} / ${numbers.fixed(available, 0)}"),
        style = figureStyle(13.sp, VdtColors.TextDark, FontWeight.Bold),
        maxLines = 1,
      )
    }
    val full = max(max(total, available), 1.0)
    Box(Modifier.fillMaxWidth().height(28.dp).padding(vertical = 3.dp)) {
      Row(
        Modifier.fillMaxSize().clip(RoundedCornerShape(4.dp)).background(VdtColors.TrackGray),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        shares.forEachIndexed { i, share ->
          val part = share.hp / full
          if (part > 0) {
            Box(
              Modifier.weight(part.toFloat()).fillMaxHeight().background(inks[i]),
              contentAlignment = Alignment.Center,
            ) {
              if (part >= SHARE_PRINTED_FROM) {
                Text(
                  "${percent(share.hp)}%",
                  style = figureStyle(10.sp, VdtColors.OnFill, FontWeight.Bold),
                  maxLines = 1,
                )
              }
            }
          }
        }
        val rest = (1 - total / full).toFloat()
        if (rest > 0) Spacer(Modifier.weight(rest))
      }
      harvesting.targetLoad?.let { Ticks(listOf(it * available / full), Modifier.fillMaxSize()) }
    }
    Tiles(
      shares.mapIndexed { i, share ->
        {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.width(4.dp).height(30.dp).background(inks[i], RoundedCornerShape(2.dp)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Caption(share.name, "${percent(share.hp)}%")
              Text(
                s.horsepower(numbers.fixed(share.hp, 0)),
                style = figureStyle(15.sp, VdtColors.TextDark, FontWeight.Bold),
                maxLines = 1,
              )
            }
          }
        }
      },
      2,
    )
    Line(s.fuelUse, "${numbers.fixed(systems.fuel, 1)} l/h")
  }
}

@Composable
private fun SlopeAndWear(harvesting: RealisticHarvesting, systems: HarvesterSystems, modifier: Modifier = Modifier) {
  val s = LocalStrings.current.harvester
  val numbers = LocalStrings.current.numbers
  HarvesterCard(modifier) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(Modifier.weight(1f)) { HarvesterTitle(s.slopeAndWear) }
      if (systems.autoLevel) HarvesterMark(Icons.Filled.Check, "AUTO-LEVEL", VdtColors.AccentText, bold = true)
    }
    val wear = { name: String, worn: Double, loss: Double ->
      SystemReading(
        name,
        "+${numbers.fixed(loss, 2)}%",
        worn / 100,
        level(worn, 25.0, 55.0),
        aside = "${numbers.fixed(worn, 0)}%",
      )
    }
    val slope = SystemReading(
      s.rollPitch,
      "${numbers.fixed(systems.roll, 1)}° / ${numbers.fixed(systems.pitch, 1)}°",
      0.0,
      level(max(abs(systems.roll), abs(systems.pitch)), 8.0, Double.MAX_VALUE),
      tick = systems.roll / SLOPE_BAR_MAX / 2 + 0.5,
    )
    val readings = listOfNotNull(
      slope,
      harvesting.weeds?.let { SystemReading(s.weeds, "${numbers.fixed(it, 1)}%", it / 50, level(it, 6.0, 15.0)) },
      wear(s.headerWear, systems.headerWear, systems.headerWearLoss),
      wear(s.machineWear, systems.machineWear, systems.machineWearLoss),
    )
    Tiles(readings.map { reading -> { ReadingTile(reading) } }, 2)
  }
}

/** A figure over its bar. [tick] marks a place on it, for a scale with its zero in the middle. */
private data class SystemReading(
  val name: String,
  val value: String,
  val fraction: Double,
  val level: LossLevel = LossLevel.FINE,
  val aside: String? = null,
  val tick: Double? = null,
)

@Composable
private fun ReadingTile(reading: SystemReading) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Caption(reading.name, reading.aside)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(reading.value, style = figureStyle(18.sp, VdtColors.TextDark, FontWeight.Bold), maxLines = 1)
      WarningSign(reading.level, 14.dp)
    }
    LevelTrack(reading.fraction, levelColor(reading.level), listOfNotNull(reading.tick))
  }
}

/** Tiles in rows of [columns], each as wide as its neighbour. */
@Composable
private fun Tiles(tiles: List<@Composable () -> Unit>, columns: Int) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    for (row in tiles.chunked(columns)) {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (tile in row) {
          Box(
            Modifier
              .weight(1f)
              .clip(RoundedCornerShape(6.dp))
              .background(VdtColors.Panel)
              .padding(horizontal = 8.dp, vertical = 6.dp),
          ) { tile() }
        }
        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
      }
    }
  }
}

@Composable
private fun Caption(name: String, aside: String?) {
  Row {
    Text(
      name,
      style = figureStyle(11.sp, VdtColors.DarkGray, FontWeight.Normal),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    aside?.let { Text(it, style = figureStyle(11.sp, VdtColors.DarkGray, FontWeight.Bold), maxLines = 1) }
  }
}

@Composable
private fun Line(name: String, value: String) {
  Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
    Text(
      name,
      style = figureStyle(12.sp, VdtColors.DarkGray, FontWeight.Normal),
      maxLines = 1,
      modifier = Modifier.weight(1f),
    )
    Text(value, style = figureStyle(12.sp, VdtColors.TextDark, FontWeight.Bold), maxLines = 1)
  }
}

/** What says that a figure is past its limit; its bar's colour only repeats it. */
@Composable
internal fun WarningSign(level: LossLevel, size: Dp) {
  if (level != LossLevel.FINE) {
    Icon(Icons.Filled.Warning, contentDescription = null, tint = levelColor(level), modifier = Modifier.size(size))
  }
}

/** A bar filled to [fraction], with a line across it at each of [ticks]. */
@Composable
internal fun LevelTrack(fraction: Double, fill: Color, ticks: List<Double> = emptyList(), height: Dp = 6.dp) {
  val track = VdtColors.TrackGray
  // Room for the lines to stand out of the bar, and none where there are none.
  val room = if (ticks.isEmpty()) 0.dp else 3.dp
  Box(Modifier.fillMaxWidth().height(height + room * 2)) {
    Canvas(Modifier.fillMaxSize().padding(vertical = room)) {
      val corner = CornerRadius(size.height / 2)
      drawRoundRect(track, cornerRadius = corner)
      drawRoundRect(
        fill,
        size = Size(size.width * fraction.coerceIn(0.0, 1.0).toFloat(), size.height),
        cornerRadius = corner,
      )
    }
    Ticks(ticks, Modifier.fillMaxSize())
  }
}

@Composable
private fun Ticks(at: List<Double>, modifier: Modifier = Modifier) {
  val ink = VdtColors.TextDark
  Canvas(modifier) {
    val line = 2.dp.toPx()
    for (tick in at) {
      val x = size.width * tick.coerceIn(0.0, 1.0).toFloat() - line / 2
      drawRect(ink, Offset(x.coerceIn(0f, size.width - line), 0f), Size(line, size.height))
    }
  }
}
