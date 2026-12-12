package net.vertexdezign.vdt.app.panels

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.vertexdezign.vdt.app.i18n.LocalStrings
import net.vertexdezign.vdt.app.i18n.Strings
import net.vertexdezign.vdt.model.AdsFuel
import net.vertexdezign.vdt.model.Vehicle

/** One line of the consumption tile: what it is, the figure, and its unit. */
internal data class ConsumptionLine(val label: String, val digits: String, val unit: String)

/**
 * The tile's three lines, always all three and always in this order, so a figure that comes and goes
 * (the per-hectare one, off the field) is a dash in a line the eye already knows rather than a line
 * appearing. A dash is the seven-segment display's own "no figure": its middle bar alone.
 */
internal fun consumptionLines(strings: Strings, fuel: AdsFuel): List<ConsumptionLine> {
  val s = strings.cluster
  fun digits(value: Float?) = value?.let { strings.numbers.fixed(it, 1) } ?: NO_FIGURE
  return listOf(
    ConsumptionLine(s.fuelNow, digits(fuel.current), fuel.unit),
    ConsumptionLine(s.fuelAverage, digits(fuel.average), fuel.unit),
    ConsumptionLine(s.fuelPerHectare, digits(fuel.perHectare), fuel.areaUnit),
  )
}

/** What a line shows while Advanced Damage System has no figure for it. */
internal const val NO_FIGURE = "-"

/**
 * Fuel use, from Advanced Damage System's readout (0.12): litres an hour now, the same averaged over
 * ADS's window, and litres a hectare while working a field — the column ADS puts between the gear and
 * the fuel bar.
 *
 * A tile of its own rather than lines on the service tile: that one answers whether to set off, this
 * one what the work is costing while you do it. Off with the machine, like the rest of the cluster.
 */
@Composable
fun ClusterConsumption(vehicle: Vehicle, modifier: Modifier = Modifier) {
  val strings = LocalStrings.current
  val fuel = vehicle.ads?.fuel
  val dark = clusterDark(vehicle)
  ClusterSurface(modifier) {
    if (fuel == null) {
      // No ADS, an electric machine, or nothing sampled yet.
      ClusterLabel(strings.cluster.noConsumption, Modifier.align(Alignment.Center), ClusterColors.Dim)
      return@ClusterSurface
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
      for (line in consumptionLines(strings, fuel)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
          ClusterLabel(line.label, Modifier.weight(1f))
          ClusterDigits(if (dark) "" else line.digits, cells = 4, size = VALUE_SP.sp, colour = ClusterColors.Digits)
          ClusterLabel(line.unit, Modifier.padding(start = 3.dp))
        }
      }
    }
  }
}

private const val VALUE_SP = 13
