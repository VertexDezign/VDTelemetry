package net.vertexdezign.vdt.app.widgets

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Cached
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Grass
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.KeyOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PowerOff
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.TireRepair
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.ui.graphics.vector.ImageVector
import net.vertexdezign.vdt.app.i18n.Strings
import net.vertexdezign.vdt.app.panels.ClusterIcons
import net.vertexdezign.vdt.control.MachineSlot
import net.vertexdezign.vdt.control.StateLabel
import net.vertexdezign.vdt.control.StateText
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
  SwitchName.STEERING_ASSIST -> strings.vehicle.steeringAssist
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
  SwitchName.NEXT_MACHINE -> strings.widgets.nextMachine
  SwitchName.FOLD -> strings.widgets.fold
  SwitchName.POWER -> strings.widgets.power
  SwitchName.LOWER -> strings.widgets.lower
  SwitchName.UNLOAD -> strings.isoBus.unload
  SwitchName.COVER -> strings.widgets.cover
  SwitchName.PIPE -> strings.widgets.pipe
  SwitchName.TIP_SIDE -> strings.widgets.tipSide
  SwitchName.STRAW -> strings.widgets.straw
  SwitchName.WORK_MODE -> strings.widgets.workMode
  SwitchName.AUTO_DROP -> strings.widgets.autoDrop
  SwitchName.BALE_SIZE -> strings.widgets.baleSize
}

private fun MachineSlot.label(strings: Strings): String = when (this) {
  MachineSlot.VEHICLE -> strings.vehicle.slotVehicle
  MachineSlot.FRONT -> strings.vehicle.slotFront
  MachineSlot.REAR -> strings.vehicle.slotRear
  MachineSlot.BOTH -> strings.widgets.slotBoth
  MachineSlot.SELECTED -> strings.widgets.slotSelected
}

internal fun StateLabel.label(strings: Strings): String = when (this) {
  is StateText -> text
  is StateWord -> label(strings)
}

private fun StateWord.label(strings: Strings): String = when (this) {
  StateWord.ON -> strings.isoBus.on
  StateWord.OFF -> strings.isoBus.off
  StateWord.LOWERED -> strings.isoBus.lowered
  StateWord.RAISED -> strings.isoBus.raised
  StateWord.FOLDED -> strings.isoBus.folded
  StateWord.UNFOLDED -> strings.isoBus.unfolded
  StateWord.ROAD -> strings.tirePressure.road
  StateWord.FIELD -> strings.tirePressure.field
  StateWord.MIXED -> strings.tirePressure.mixed
  StateWord.OPEN -> strings.isoBus.open
  StateWord.CLOSED -> strings.isoBus.closed
  StateWord.MOVING -> strings.widgets.moving
  StateWord.SWATH -> strings.combine.swath
  StateWord.CHOP -> strings.combine.chop
  StateWord.UNLOAD -> strings.isoBus.unload
  StateWord.UNLOADING -> strings.isoBus.unloading
  StateWord.NOT_READY -> strings.widgets.notReady
  StateWord.WRAPPING -> strings.baler.wrapping
  StateWord.DROP_BALE -> strings.baler.dropBale
  StateWord.DROP_UNFINISHED -> strings.baler.dropUnfinished
  StateWord.CLOSE_TAILGATE -> strings.baler.closeTailgate
  StateWord.TIP_PLATFORM -> strings.baler.tipPlatform
}

/** The icon the full panels draw for the same thing. */
internal val SwitchIcon.vector: ImageVector
  get() = when (this) {
    SwitchIcon.ENGINE -> Icons.Filled.Key
    SwitchIcon.ENGINE_OFF -> Icons.Filled.KeyOff
    SwitchIcon.SPEED_SYNC -> ClusterIcons.SpeedSync
    SwitchIcon.CRUISE -> Icons.Filled.Speed
    SwitchIcon.AUTO_DRIVE -> Icons.Filled.Route
    SwitchIcon.STEERING_ASSIST -> Icons.Filled.SatelliteAlt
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
    SwitchIcon.NEXT_MACHINE -> Icons.Filled.Cached
    SwitchIcon.UNFOLDED -> Icons.Filled.UnfoldMore
    SwitchIcon.FOLDED -> Icons.Filled.UnfoldLess
    SwitchIcon.POWER -> Icons.Filled.PowerSettingsNew
    SwitchIcon.POWER_OFF -> Icons.Filled.PowerOff
    SwitchIcon.LOWERED -> Icons.Filled.ArrowDownward
    SwitchIcon.RAISED -> Icons.Filled.ArrowUpward
    SwitchIcon.UNLOAD -> Icons.Filled.Download
    SwitchIcon.COVER_OPEN -> Icons.Filled.LockOpen
    SwitchIcon.COVER_CLOSED -> Icons.Filled.Lock
    SwitchIcon.TIP_SIDE -> Icons.AutoMirrored.Filled.CallSplit
    SwitchIcon.SWATH -> Icons.Filled.Grass
    SwitchIcon.CHOP -> Icons.Filled.ContentCut
    SwitchIcon.WORK_MODE -> Icons.Filled.SwapHoriz
    SwitchIcon.AUTO_DROP_ON -> Icons.Filled.CheckBox
    SwitchIcon.AUTO_DROP_OFF -> Icons.Filled.CheckBoxOutlineBlank
    SwitchIcon.BALE_SIZE -> Icons.Filled.Straighten
  }
