package net.vertexdezign.vdt.app.apps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Agriculture
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import net.vertexdezign.vdt.app.alerts.AlertInputs
import net.vertexdezign.vdt.app.alerts.AlertRule
import net.vertexdezign.vdt.app.alerts.AlertSeverity
import net.vertexdezign.vdt.app.alerts.ThresholdAlertRule
import net.vertexdezign.vdt.app.i18n.Strings
import net.vertexdezign.vdt.app.panels.RigSlot
import net.vertexdezign.vdt.app.widgets.ClusterConsumptionWidget
import net.vertexdezign.vdt.app.widgets.ClusterHydraulicsWidget
import net.vertexdezign.vdt.app.widgets.ClusterLevelsWidget
import net.vertexdezign.vdt.app.widgets.ClusterReadoutWidget
import net.vertexdezign.vdt.app.widgets.ClusterServiceWidget
import net.vertexdezign.vdt.app.widgets.EngineWidget
import net.vertexdezign.vdt.app.widgets.LightingWidget
import net.vertexdezign.vdt.app.widgets.NavigationWidget
import net.vertexdezign.vdt.app.widgets.RigSlotWidget
import net.vertexdezign.vdt.app.widgets.TelltaleWidget
import net.vertexdezign.vdt.app.widgets.TirePressureWidget
import net.vertexdezign.vdt.app.widgets.Widget

/**
 * The vehicle itself: owns everything about the machine you're driving. Provides the engine, rig-slot,
 * lighting and tyre-pressure tiles, and a full page laying the rig out the way it sits: front, the machine, rear.
 */
object VehicleApp : VdtApp {
  /** Below this the low-fuel alert fires… */
  private const val FUEL_ENTER_PERCENT = 10

  /** …and only above this does it re-arm, so sloshing around the threshold can't flap it. */
  private const val FUEL_EXIT_PERCENT = 15

  const val LOW_FUEL_ALERT_ID = "vehicle.fuel.low"

  override val id = "vehicle"
  override fun title(strings: Strings) = strings.apps.vehicle
  override val icon: ImageVector = Icons.Filled.Agriculture
  override val widgets: List<Widget> =
    listOf(
      EngineWidget,
      RigSlotWidget,
      NavigationWidget,
      LightingWidget,
      // Only says anything with Variable Tire Pressure installed; without it, the tile says so.
      TirePressureWidget,
      // The pillar-cluster four. They belong to the vehicle like everything else here; what makes them
      // a cluster is the page they are stacked on, not anything they know about each other.
      TelltaleWidget,
      ClusterReadoutWidget,
      ClusterLevelsWidget,
      ClusterServiceWidget,
      // Advanced Damage System's hydraulic rings and fuel readout; without the mod, they say so.
      ClusterHydraulicsWidget,
      ClusterConsumptionWidget,
    )

  override val alerts: List<AlertRule> =
    listOf(
      ThresholdAlertRule(
        id = LOW_FUEL_ALERT_ID,
        severity = AlertSeverity.Warning,
        title = { it.vehicle.lowFuel },
        message = { strings, data -> strings.vehicle.fuelAt(data.fuelPercent ?: 0) },
        enter = { data -> data.fuelPercent?.let { it <= FUEL_ENTER_PERCENT } == true },
        exit = { data -> data.fuelPercent?.let { it > FUEL_EXIT_PERCENT } == true },
      ),
    )

  @Composable
  override fun FullPage(modifier: Modifier) {
    // Front, machine, rear — left to right, the order they're hitched in. The engine and lights sit
    // outside that run because they belong to the machine rather than to a position on it.
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      RigSlotWidget.Content(Modifier.weight(1f).fillMaxHeight(), slotConfig(RigSlot.FRONT))
      RigSlotWidget.Content(Modifier.weight(1f).fillMaxHeight(), slotConfig(RigSlot.VEHICLE))
      RigSlotWidget.Content(Modifier.weight(1f).fillMaxHeight(), slotConfig(RigSlot.REAR))
      EngineWidget.Content(Modifier.weight(1f).fillMaxHeight())
      LightingWidget.Content(Modifier.weight(1f).fillMaxHeight())
    }
  }

  private fun slotConfig(slot: RigSlot) = mapOf(RigSlotWidget.SLOT_KEY to slot.name)
}

/** Null when on foot or the vehicle reports no fuel unit — the alert then holds its state. */
private val AlertInputs.fuelPercent: Int?
  get() =
    telemetry
      ?.vehicle
      ?.motor
      ?.fillUnits
      ?.fuel
      ?.fillLevelPercentage
