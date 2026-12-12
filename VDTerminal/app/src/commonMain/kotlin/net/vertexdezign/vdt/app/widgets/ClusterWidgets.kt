package net.vertexdezign.vdt.app.widgets

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import net.vertexdezign.vdt.app.i18n.LocalStrings
import net.vertexdezign.vdt.app.i18n.Strings
import net.vertexdezign.vdt.app.panels.ClusterConsumption
import net.vertexdezign.vdt.app.panels.ClusterEmpty
import net.vertexdezign.vdt.app.panels.ClusterHydraulics
import net.vertexdezign.vdt.app.panels.ClusterLevels
import net.vertexdezign.vdt.app.panels.ClusterReadout
import net.vertexdezign.vdt.app.panels.ClusterService
import net.vertexdezign.vdt.app.panels.Telltale
import net.vertexdezign.vdt.app.panels.TelltaleBand
import net.vertexdezign.vdt.app.state.LocalVdtStore

// The tiles that make an A-pillar instrument cluster — the lamps, the numbers, the levels and what
// the machine is due for.
//
// Separate widgets rather than one "cluster" widget, so they can be stacked into the cluster *and*
// placed individually on the tablet's pages: a telltale band above a map is a perfectly good thing to
// want, and it matches how widgets work everywhere else, where a tile is a tile and its configuration
// is per instance.
//
// They all render dark (see ClusterColors) rather than in the panel chrome the other widgets use,
// because the cluster is a different instrument: read off at a glance, off-axis, in a moving cab.

/** The band of warning and status lamps; which lamps is per instance. */
object TelltaleWidget : Widget {
  override val id = "telltales"
  override fun title(strings: Strings) = strings.widgets.telltales
  override val icon: ImageVector = Icons.Filled.WarningAmber

  // A row of lamps that wraps: it needs width far more than height, and one row of them is a
  // perfectly useful tile.
  override val minWidth = 120.dp
  override val minHeight = 56.dp

  /** The config key holding which lamps this band shows. */
  const val LAMPS_KEY = "lamps"

  @Composable
  private fun lampsOption() = ConfigOption(
    key = LAMPS_KEY,
    label = LocalStrings.current.widgets.lamps,
    choices = Telltale.entries.map { ConfigOption.Choice(it.key, it.label(LocalStrings.current), it.icon) },
    // Which lamps matter differs per rig, and without this the band is the part of the cluster that
    // would grow forever as the model gains states.
    multi = true,
  )

  @Composable
  override fun configOptions(): List<ConfigOption> = listOf(lampsOption())

  @Composable
  override fun Content(modifier: Modifier, config: WidgetConfig) {
    val store = LocalVdtStore.current
    val telemetry by store.telemetry.collectAsState()
    val vehicle = telemetry?.vehicle
    if (vehicle == null) {
      ClusterEmpty(modifier)
    } else {
      // Resolved against the enum, so a key from a lamp that has since been renamed away simply
      // isn't shown — for a set, a stale entry is one missing lamp rather than a broken tile.
      val chosen = lampsOption().resolveAll(config).toSet()
      TelltaleBand(vehicle, Telltale.entries.filter { it.key in chosen }, modifier)
    }
  }
}

/** Engine speed, ground speed, gear and cruise, in the largest type that fits. */
object ClusterReadoutWidget : Widget {
  override val id = "clusterReadout"
  override fun title(strings: Strings) = strings.widgets.clusterReadout
  override val icon: ImageVector = Icons.Filled.Speed

  override val minWidth = 120.dp
  override val minHeight = 120.dp

  @Composable
  override fun Content(modifier: Modifier, config: WidgetConfig) {
    val store = LocalVdtStore.current
    val telemetry by store.telemetry.collectAsState()
    val sampleIntervalMs by store.sampleIntervalMs.collectAsState()
    val vehicle = telemetry?.vehicle
    if (vehicle == null) {
      ClusterEmpty(modifier)
    } else {
      ClusterReadout(vehicle, sampleIntervalMs, modifier)
    }
  }
}

/**
 * Service interval and system voltage, from Advanced Damage System.
 *
 * A cluster tile rather than a panel because it belongs beside the lamps: the lamps say what has
 * already gone wrong, this says whether to set off at all. It renders its own "no data" state on a
 * game without the mod, like every other tile whose source is optional.
 */
object ClusterServiceWidget : Widget {
  override val id = "clusterService"
  override fun title(strings: Strings) = strings.widgets.service
  override val icon: ImageVector = Icons.Filled.Build

  // A wide short tile: with the walk-round chores gone there is only the interval and the volts left
  // in it, and two rows of small type in a tall tile is mostly empty space. Wide rather than tall is
  // the shape it wants — the bar is read along its length. 80dp tall is what the two readouts, the bar
  // and the surface padding actually come to (each line of small digits still takes a 24dp line box);
  // at 56dp the volts row was cut off.
  override val minWidth = 120.dp
  override val minHeight = 80.dp

  @Composable
  override fun Content(modifier: Modifier, config: WidgetConfig) {
    val store = LocalVdtStore.current
    val telemetry by store.telemetry.collectAsState()
    val vehicle = telemetry?.vehicle
    if (vehicle == null) {
      ClusterEmpty(modifier)
    } else {
      ClusterService(vehicle, modifier)
    }
  }
}

/** Vertical bars for the engine's own levels — the temperatures and the tanks. Never cargo. */
object ClusterLevelsWidget : Widget {
  override val id = "clusterLevels"
  override fun title(strings: Strings) = strings.widgets.levelStrip
  override val icon: ImageVector = Icons.Filled.Straighten

  // Bars are read by height, so height is what it wants; it narrows to about 120dp before the bars
  // stop being comparable.
  override val minWidth = 120.dp
  override val minHeight = 120.dp

  @Composable
  override fun Content(modifier: Modifier, config: WidgetConfig) {
    val store = LocalVdtStore.current
    val telemetry by store.telemetry.collectAsState()
    val vehicle = telemetry?.vehicle
    if (vehicle == null) {
      ClusterEmpty(modifier)
    } else {
      ClusterLevels(vehicle, modifier)
    }
  }
}

/**
 * Advanced Damage System's hydraulic flow and pressure rings. Renders its own "no data" state on a
 * game without the mod or a machine with no work hydraulics, like the service tile.
 */
object ClusterHydraulicsWidget : Widget {
  override val id = "clusterHydraulics"
  override fun title(strings: Strings) = strings.widgets.hydraulics
  override val icon: ImageVector = Icons.Filled.Opacity

  // Two rings side by side: wider than tall, and each ring wants room for its figure inside it.
  override val minWidth = 160.dp
  override val minHeight = 100.dp

  @Composable
  override fun Content(modifier: Modifier, config: WidgetConfig) {
    val store = LocalVdtStore.current
    val telemetry by store.telemetry.collectAsState()
    val vehicle = telemetry?.vehicle
    if (vehicle == null) {
      ClusterEmpty(modifier)
    } else {
      ClusterHydraulics(vehicle, modifier)
    }
  }
}

/** Advanced Damage System's fuel readout: now, averaged and per hectare. */
object ClusterConsumptionWidget : Widget {
  override val id = "clusterConsumption"
  override fun title(strings: Strings) = strings.widgets.consumption
  override val icon: ImageVector = Icons.Filled.LocalGasStation

  // Three lines of small digits, like the service tile; each line still takes a 24dp line box.
  override val minWidth = 120.dp
  override val minHeight = 100.dp

  @Composable
  override fun Content(modifier: Modifier, config: WidgetConfig) {
    val store = LocalVdtStore.current
    val telemetry by store.telemetry.collectAsState()
    val vehicle = telemetry?.vehicle
    if (vehicle == null) {
      ClusterEmpty(modifier)
    } else {
      ClusterConsumption(vehicle, modifier)
    }
  }
}
