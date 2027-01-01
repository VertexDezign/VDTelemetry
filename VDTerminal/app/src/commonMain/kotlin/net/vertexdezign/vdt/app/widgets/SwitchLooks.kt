package net.vertexdezign.vdt.app.widgets

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.KeyOff
import androidx.compose.material.icons.filled.PowerOff
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.TireRepair
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.ui.graphics.vector.ImageVector
import net.vertexdezign.vdt.app.i18n.Strings
import net.vertexdezign.vdt.app.panels.ClusterIcons
import net.vertexdezign.vdt.control.MachineSlot
import net.vertexdezign.vdt.control.StateWord
import net.vertexdezign.vdt.control.SwitchIcon
import net.vertexdezign.vdt.control.SwitchName
import net.vertexdezign.vdt.control.VehicleSwitch

/** The dashboard's words and icons for the switches `shared` defines ([net.vertexdezign.vdt.control.Switches]). */
internal fun VehicleSwitch.title(strings: Strings): String {
  val action = name.label(strings)
  return slot?.let { strings.widgets.actionAt(action, it.label(strings)) } ?: action
}

private fun SwitchName.label(strings: Strings): String = when (this) {
  SwitchName.ENGINE -> strings.widgets.engine
  SwitchName.SPEED_SYNC -> strings.widgets.speedSync
  SwitchName.CRUISE -> strings.widgets.cruise
  SwitchName.AUTO_DRIVE -> strings.apps.autoDrive
  SwitchName.GUIDE_LINES -> strings.vehicle.guideLines
  SwitchName.TIRE_PRESSURE -> strings.tirePressure.title
  SwitchName.BEACON -> strings.widgets.beacon
  SwitchName.LOW_BEAM -> strings.widgets.lowBeam
  SwitchName.HIGH_BEAM -> strings.widgets.highBeam
  SwitchName.WORK_FRONT -> strings.widgets.workFront
  SwitchName.WORK_REAR -> strings.widgets.workRear
  SwitchName.TURN_LEFT -> strings.cluster.turnLeft
  SwitchName.TURN_RIGHT -> strings.cluster.turnRight
  SwitchName.HAZARD -> strings.widgets.hazard
  SwitchName.FOLD -> strings.widgets.fold
  SwitchName.POWER -> strings.widgets.power
  SwitchName.LOWER -> strings.widgets.lower
}

private fun MachineSlot.label(strings: Strings): String = when (this) {
  MachineSlot.VEHICLE -> strings.vehicle.slotVehicle
  MachineSlot.FRONT -> strings.vehicle.slotFront
  MachineSlot.REAR -> strings.vehicle.slotRear
  MachineSlot.SELECTED -> strings.widgets.slotSelected
}

internal fun StateWord.label(strings: Strings): String = when (this) {
  StateWord.ON -> strings.isoBus.on
  StateWord.OFF -> strings.isoBus.off
  StateWord.LOWERED -> strings.isoBus.lowered
  StateWord.RAISED -> strings.isoBus.raised
  StateWord.FOLDED -> strings.isoBus.folded
  StateWord.UNFOLDED -> strings.isoBus.unfolded
  StateWord.ROAD -> strings.tirePressure.road
  StateWord.FIELD -> strings.tirePressure.field
  StateWord.MIXED -> strings.tirePressure.mixed
}

/** The icon the full panels draw for the same thing. */
internal val SwitchIcon.vector: ImageVector
  get() = when (this) {
    SwitchIcon.ENGINE -> Icons.Filled.Key
    SwitchIcon.ENGINE_OFF -> Icons.Filled.KeyOff
    SwitchIcon.SPEED_SYNC -> ClusterIcons.SpeedSync
    SwitchIcon.CRUISE -> Icons.Filled.Speed
    SwitchIcon.AUTO_DRIVE -> Icons.Filled.Route
    SwitchIcon.GUIDE_LINES -> Icons.Filled.Timeline
    SwitchIcon.TIRE_PRESSURE -> Icons.Filled.TireRepair
    SwitchIcon.BEACON -> ClusterIcons.Beacon
    SwitchIcon.LOW_BEAM -> ClusterIcons.LowBeam
    SwitchIcon.HIGH_BEAM -> ClusterIcons.HighBeam
    SwitchIcon.WORK_FRONT -> ClusterIcons.WorkFront
    SwitchIcon.WORK_REAR -> ClusterIcons.WorkRear
    SwitchIcon.TURN_LEFT -> ClusterIcons.TurnLeft
    SwitchIcon.TURN_RIGHT -> ClusterIcons.TurnRight
    SwitchIcon.HAZARD -> ClusterIcons.Hazard
    SwitchIcon.UNFOLDED -> Icons.Filled.UnfoldMore
    SwitchIcon.FOLDED -> Icons.Filled.UnfoldLess
    SwitchIcon.POWER -> Icons.Filled.PowerSettingsNew
    SwitchIcon.POWER_OFF -> Icons.Filled.PowerOff
    SwitchIcon.LOWERED -> Icons.Filled.ArrowDownward
    SwitchIcon.RAISED -> Icons.Filled.ArrowUpward
  }
