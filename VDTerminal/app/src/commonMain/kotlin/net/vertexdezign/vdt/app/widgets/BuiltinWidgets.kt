package net.vertexdezign.vdt.app.widgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Agriculture
import androidx.compose.material.icons.filled.Anchor
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Grass
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.TireRepair
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.vertexdezign.vdt.ClientMessage
import net.vertexdezign.vdt.app.components.Panel
import net.vertexdezign.vdt.app.i18n.LocalStrings
import net.vertexdezign.vdt.app.i18n.Strings
import net.vertexdezign.vdt.app.panels.AutoDrivePanel
import net.vertexdezign.vdt.app.panels.CropRotationPanel
import net.vertexdezign.vdt.app.panels.EngineTransmission
import net.vertexdezign.vdt.app.panels.FieldsSummary
import net.vertexdezign.vdt.app.panels.FinanceSummary
import net.vertexdezign.vdt.app.panels.HarvesterSettingsPanel
import net.vertexdezign.vdt.app.panels.InvoicesSummary
import net.vertexdezign.vdt.app.panels.IsoBusPanel
import net.vertexdezign.vdt.app.panels.Lighting
import net.vertexdezign.vdt.app.panels.LoaderPanel
import net.vertexdezign.vdt.app.panels.MapPanel
import net.vertexdezign.vdt.app.panels.MissionsSummary
import net.vertexdezign.vdt.app.panels.Navigation
import net.vertexdezign.vdt.app.panels.RealisticRotationPanel
import net.vertexdezign.vdt.app.panels.RigSlot
import net.vertexdezign.vdt.app.panels.RigSlotPanel
import net.vertexdezign.vdt.app.panels.TaskListPanel
import net.vertexdezign.vdt.app.panels.TirePressurePanel
import net.vertexdezign.vdt.app.panels.WeatherIcons
import net.vertexdezign.vdt.app.panels.WeatherSummary
import net.vertexdezign.vdt.app.state.LocalVdtStore
import net.vertexdezign.vdt.app.theme.VdtColors

/** The PDA map with overlays; unifies the vehicle-GPS and on-foot player heading into one widget. */
object MapWidget : Widget {
  override val id = "map"
  override fun title(strings: Strings) = strings.apps.map
  override val icon: ImageVector = Icons.Filled.Map

  // The one widget that is mostly picture: it wants area, and below roughly a third of the page the
  // overlays (vehicles, field info, the layer filter) start covering the terrain they annotate.
  override val minWidth = 248.dp
  override val minHeight = 184.dp

  /** The config key deciding whether this map carries the navigation strip. */
  const val GUIDANCE_KEY = "guidance"

  @Composable
  private fun guidanceOption() = ConfigOption(
    key = GUIDANCE_KEY,
    label = LocalStrings.current.widgets.navigationStrip,
    // "Off" first, so resolve()'s default keeps an unconfigured map exactly as it was — the strip
    // covers terrain, and a map placed as an overview never asked for it. A map placed as a run
    // screen turns it on and gets the heading where the driving happens.
    choices =
    listOf(
      ConfigOption.Choice(GUIDANCE_OFF, LocalStrings.current.widgets.off),
      ConfigOption.Choice(GUIDANCE_ON, LocalStrings.current.widgets.on),
    ),
  )

  /** The config key deciding whether this map carries the boom along its bottom edge. */
  const val SECTIONS_KEY = "sections"

  @Composable
  private fun sectionsOption() = ConfigOption(
    key = SECTIONS_KEY,
    label = LocalStrings.current.widgets.sectionBar,
    // Off first for the same reason as the navigation strip: it covers terrain, and it is only ever
    // wanted on a map placed as a run screen. Separate from that strip rather than folded into one
    // "run screen" switch — a sprayer wants the boom, and a map watched from the yard wants neither.
    choices =
    listOf(
      ConfigOption.Choice(SECTIONS_OFF, LocalStrings.current.widgets.off),
      ConfigOption.Choice(SECTIONS_ON, LocalStrings.current.widgets.on),
    ),
  )

  @Composable
  override fun configOptions(): List<ConfigOption> = listOf(guidanceOption(), sectionsOption())

  @Composable
  override fun Content(modifier: Modifier, config: WidgetConfig) {
    val store = LocalVdtStore.current
    val telemetry by store.telemetry.collectAsState()
    val sampleIntervalMs by store.sampleIntervalMs.collectAsState()
    val mapData by store.mapData.collectAsState()
    val mapVehicles by store.mapVehicles.collectAsState()
    val mapLayers by store.mapLayers.collectAsState()
    val fieldInfo by store.fieldInfo.collectAsState()
    val realisticRotation by store.realisticCropRotation.collectAsState()
    val gpsCourse by store.gpsCourse.collectAsState()
    val courseProgress by store.courseProgress.collectAsState()
    val missions by store.missions.collectAsState()
    val autoDrive by store.autoDrive.collectAsState()

    val pda = telemetry?.environment?.pda
    // In a vehicle the heading is the vehicle's GPS; on foot it's the player's. Same compass
    // convention, so the marker behaves the same either way.
    val heading = telemetry?.vehicle?.gps?.heading ?: pda?.player?.heading ?: 0
    MapPanel(
      store.mapUrl,
      pda,
      heading,
      sampleIntervalMs,
      // Scoped to this tile: zoom, filters and the ground layer are per placed map, so a page can
      // hold an overview and a zoomed-in working view side by side.
      rememberWidgetSettings(store.settings),
      modifier = modifier,
      mapData = mapData,
      mapVehicles = mapVehicles,
      fieldInfo = fieldInfo,
      realisticRotation = realisticRotation,
      mapLayerUrl = store.mapLayerUrl,
      coverageResetUrl = store.coverageResetUrl,
      mapLayers = mapLayers,
      onShowLayers = { ids -> store.onCommand(ClientMessage.SetMapLayers(ids)) },
      vehicle = telemetry?.vehicle,
      // A stored value this widget no longer offers falls back to off: the choices are fixed, so
      // anything else is a stale key rather than a preference worth honouring.
      showGuidance = guidanceOption().resolve(config) == GUIDANCE_ON,
      showSections = sectionsOption().resolve(config) == SECTIONS_ON,
      onCommand = store.onCommand,
      gpsCourse = gpsCourse,
      courseProgress = courseProgress,
      missions = missions,
      autoDrive = autoDrive,
    )
  }
}

/** [MapWidget.GUIDANCE_KEY] values. Slugs, not booleans: they are persisted in saved layouts. */
private const val GUIDANCE_OFF = "off"
private const val GUIDANCE_ON = "on"

/** [MapWidget.SECTIONS_KEY] values, persisted in saved layouts like the guidance ones. */
private const val SECTIONS_OFF = "off"
private const val SECTIONS_ON = "on"

/** Engine / transmission — needs a vehicle; shows an empty tile when on foot. */
object EngineWidget : Widget {
  override val id = "engine"
  override fun title(strings: Strings) = strings.vehicle.engineTitle
  override val icon: ImageVector = Icons.Filled.Agriculture

  @Composable
  override fun Content(modifier: Modifier, config: WidgetConfig) {
    val store = LocalVdtStore.current
    val telemetry by store.telemetry.collectAsState()
    val sampleIntervalMs by store.sampleIntervalMs.collectAsState()
    val vehicle = telemetry?.vehicle
    if (vehicle == null) {
      MissingPanel(title(LocalStrings.current), icon, modifier)
    } else {
      EngineTransmission(vehicle, sampleIntervalMs, modifier, onCommand = store.onCommand)
    }
  }
}

/**
 * One position on the rig — the vehicle itself, or its front or rear implement. Needs a vehicle.
 *
 * Which position is per-instance config, so a page places one of these per slot instead of taking a
 * fixed two-column panel: front on the left, the map in the middle, rear on the right.
 */
object RigSlotWidget : Widget {
  override val id = "rigSlot"
  override fun title(strings: Strings) = strings.widgets.rigPosition
  override val icon: ImageVector = Icons.Filled.Anchor

  // Taller than wide: the panel is a stack (name, condition, controls, load) that reads as a column
  // beside the map. It goes down to a thumb's width, where the panel stacks its controls instead of
  // rowing them — worth the extra height, because a column of these is a layout the two-column
  // panel this replaced could never have made.
  override val minWidth = 56.dp
  override val minHeight = 184.dp

  /** The config key naming the position this tile renders. */
  const val SLOT_KEY = "slot"

  // Composable, like the shortcut's: the choices are the positions' names in the reader's language.
  @Composable
  private fun slotOption() = ConfigOption(
    key = SLOT_KEY,
    label = LocalStrings.current.widgets.position,
    // Fixed choices — every rig has all three positions, whether or not something is in them — so
    // unlike the shortcut's apps these never narrow, and resolve()'s default is always meaningful.
    choices = RigSlot.entries.map { ConfigOption.Choice(it.name, it.label(LocalStrings.current)) },
  )

  @Composable
  override fun configOptions(): List<ConfigOption> = listOf(slotOption())

  @Composable
  override fun Content(modifier: Modifier, config: WidgetConfig) {
    val store = LocalVdtStore.current
    val telemetry by store.telemetry.collectAsState()
    val slot = RigSlot.entries.firstOrNull { it.name == slotOption().resolve(config) } ?: RigSlot.VEHICLE
    val vehicle = telemetry?.vehicle
    if (vehicle == null) {
      MissingPanel(slot.label(LocalStrings.current), icon, modifier)
    } else {
      // Scoped to this tile: whether the load reads merged per fill type is per placed slot.
      RigSlotPanel(slot, vehicle, rememberWidgetSettings(store.settings), modifier, onCommand = store.onCommand)
    }
  }
}

/**
 * The ISOBUS terminal for one machine on the rig — what *that* machine is, rather than the same six
 * fields any hitched thing has. Needs a vehicle.
 *
 * Its position option carries an extra choice the rig widget does not: [AUTO_SLOT], which follows
 * whatever on the rig has an ISOBUS section, the way a terminal follows whatever announced itself on
 * the bus. It is the first choice and therefore the default, because on most rigs there is exactly one
 * such machine and asking which position it sits at is a question with one answer. Naming a position
 * instead is what lets a combination rig carry two of these tiles at once.
 */
object IsoBusWidget : Widget {
  override val id = "isobus"
  override fun title(strings: Strings) = strings.apps.isobus
  override val icon: ImageVector = Icons.Filled.Memory

  // Wide rather than tall: the machine art is 2:1 and the ratio bars want width to be readable. The
  // height floor is what three of the old grid's portrait cells were — at two, the status strip and a three-ingredient
  // recipe already fill the body and the panel has nothing left to give up but the bars themselves.
  override val minWidth = 184.dp
  override val minHeight = 184.dp

  /** The config key naming the position this tile follows. */
  const val SLOT_KEY = "slot"

  /** The stored value for "follow whatever is on the bus". Not a [RigSlot], deliberately. */
  const val AUTO_SLOT = "AUTO"

  @Composable
  private fun slotOption() = ConfigOption(
    key = SLOT_KEY,
    label = LocalStrings.current.widgets.machine,
    choices =
    listOf(ConfigOption.Choice(AUTO_SLOT, LocalStrings.current.widgets.auto)) +
      RigSlot.entries.map { ConfigOption.Choice(it.name, it.label(LocalStrings.current)) },
  )

  @Composable
  override fun configOptions(): List<ConfigOption> = listOf(slotOption())

  @Composable
  override fun Content(modifier: Modifier, config: WidgetConfig) {
    val store = LocalVdtStore.current
    val telemetry by store.telemetry.collectAsState()
    // Anything that is not one of the three positions means auto — including a value this widget has
    // stopped offering, which is the fallback the option's docs leave to the widget.
    val slot = RigSlot.entries.firstOrNull { it.name == slotOption().resolve(config) }
    IsoBusPanel(telemetry?.vehicle, slot, modifier, onCommand = store.onCommand)
  }
}

/**
 * Realistic Harvesting's settings window (issue #219), as a tile beside the readouts it changes. The same
 * screen the ISOBUS panel's settings button opens; it says so where there is no such harvester.
 */
object HarvesterSettingsWidget : Widget {
  override val id = "harvesterSettings"
  override fun title(strings: Strings) = strings.harvester.title
  override val icon: ImageVector = Icons.Filled.Tune

  // It scrolls, so the floor is one part's row: its name and value, and a slider worth dragging.
  override val minWidth = 184.dp
  override val minHeight = 184.dp

  @Composable
  override fun Content(modifier: Modifier, config: WidgetConfig) {
    val store = LocalVdtStore.current
    val telemetry by store.telemetry.collectAsState()
    HarvesterSettingsPanel(telemetry?.vehicle, modifier, onCommand = store.onCommand)
  }
}

/**
 * The loader's tool: off level, height, cylinders and "set level" (issue #169). Follows the rig, not the
 * game's selection — see [LoaderPanel]. Nothing to configure: a rig has one loader.
 */
object LoaderWidget : Widget {
  override val id = "loader"
  override fun title(strings: Strings) = strings.apps.loader
  override val icon: ImageVector = Icons.Filled.Construction

  // The readouts alone fit a narrow tile; the side view joins them from 300dp wide.
  override val minWidth = 140.dp
  override val minHeight = 140.dp

  @Composable
  override fun Content(modifier: Modifier, config: WidgetConfig) {
    val store = LocalVdtStore.current
    val telemetry by store.telemetry.collectAsState()
    LoaderPanel(telemetry?.vehicle, modifier, onCommand = store.onCommand)
  }
}

/**
 * Heading, steering assist, AI helper and the guide-lines toggle — needs a vehicle.
 *
 * This is the old bottom bar's navigation cluster. It became a widget when the bar turned into shell
 * chrome: it's the status of one subsystem, so it belongs on a page you chose to put it on.
 */
object NavigationWidget : Widget {
  override val id = "navigation"
  override fun title(strings: Strings) = strings.vehicle.navigation
  override val icon: ImageVector = Icons.Filled.Explore

  // A heading and a row of status icons — it squeezes further than the readout panels do.
  override val minWidth = 120.dp
  override val minHeight = 120.dp

  @Composable
  override fun Content(modifier: Modifier, config: WidgetConfig) {
    val store = LocalVdtStore.current
    val telemetry by store.telemetry.collectAsState()
    val courseProgress by store.courseProgress.collectAsState()
    val vehicle = telemetry?.vehicle
    if (vehicle == null) {
      MissingPanel(title(LocalStrings.current), icon, modifier)
    } else {
      Navigation(vehicle, modifier, courseProgress, onCommand = store.onCommand)
    }
  }
}

/** Vehicle lighting — needs a vehicle. */
object LightingWidget : Widget {
  override val id = "lighting"
  override fun title(strings: Strings) = strings.vehicle.lighting
  override val icon: ImageVector = Icons.Filled.Lightbulb

  // A grid of toggle buttons, so it stays usable small — it just fits fewer per row.
  override val minWidth = 120.dp
  override val minHeight = 120.dp

  @Composable
  override fun Content(modifier: Modifier, config: WidgetConfig) {
    val store = LocalVdtStore.current
    val telemetry by store.telemetry.collectAsState()
    val vehicle = telemetry?.vehicle
    if (vehicle == null) {
      MissingPanel(title(LocalStrings.current), icon, modifier)
    } else {
      Lighting(vehicle, modifier, onCommand = store.onCommand)
    }
  }
}

/**
 * Variable Tire Pressure's road / field switch for the machine and its implements (issue #193); the
 * panel renders its own empty states — off the vehicle, and a rig without the system.
 */
object TirePressureWidget : Widget {
  override val id = "tirePressure"
  override fun title(strings: Strings) = strings.tirePressure.title
  override val icon: ImageVector = Icons.Filled.TireRepair

  @Composable
  override fun Content(modifier: Modifier, config: WidgetConfig) {
    val store = LocalVdtStore.current
    val telemetry by store.telemetry.collectAsState()
    TirePressurePanel(telemetry?.vehicle, modifier, store.onCommand)
  }
}

/**
 * The farm's fields that are asking for something — the overview's headline, tile-sized.
 *
 * Like the Fields app it holds no ground-layer subscription: a tile is placed on a page that may sit
 * open all session, and making the mod sweep a 512² plane for a three-line summary is not a trade
 * worth making. It reads whatever the raster last said, and falls back to the point sample the same
 * way the full screen does.
 */
object FieldsWidget : Widget {
  override val id = "fields"
  override fun title(strings: Strings) = strings.apps.fields
  override val icon: ImageVector = Icons.Filled.Grass

  @Composable
  override fun Content(modifier: Modifier, config: WidgetConfig) {
    val store = LocalVdtStore.current
    val map by store.mapData.collectAsState()
    val info by store.fieldInfo.collectAsState()
    val status by store.fieldStatus.collectAsState()
    val tasks by store.taskList.collectAsState()
    val telemetry by store.telemetry.collectAsState()
    FieldsSummary(map, info, status, tasks, telemetry?.environment?.pda?.player?.farmId, modifier)
  }
}

/** AutoDrive's controls for the machine you are in (issue #97); the panel renders its own empty states. */
object AutoDriveWidget : Widget {
  override val id = "autoDrive"
  override fun title(strings: Strings) = strings.apps.autoDrive
  override val icon: ImageVector = Icons.Filled.Route

  @Composable
  override fun Content(modifier: Modifier, config: WidgetConfig) {
    val store = LocalVdtStore.current
    val telemetry by store.telemetry.collectAsState()
    val network by store.autoDrive.collectAsState()
    AutoDrivePanel(telemetry?.vehicle, network, modifier, store.onCommand)
  }
}

/** FS25_TaskList tasks (its own channel); the panel renders its own empty state. */
object TaskListWidget : Widget {
  override val id = "tasks"
  override fun title(strings: Strings) = strings.apps.tasks
  override val icon: ImageVector = Icons.Filled.Checklist

  @Composable
  override fun Content(modifier: Modifier, config: WidgetConfig) {
    val store = LocalVdtStore.current
    val taskList by store.taskList.collectAsState()
    val calendar by store.cropCalendar.collectAsState()
    TaskListPanel(taskList, modifier, todayPeriod = calendar?.today?.period, onCommand = store.onCommand)
  }
}

/** Contract progress at a glance; the full accept/collect flow lives in the Missions app. */
object MissionsWidget : Widget {
  override val id = "missions"
  override fun title(strings: Strings) = strings.apps.missions
  override val icon: ImageVector = Icons.AutoMirrored.Filled.Assignment

  @Composable
  override fun Content(modifier: Modifier, config: WidgetConfig) {
    val missions by LocalVdtStore.current.missions.collectAsState()
    MissionsSummary(missions, modifier)
  }
}

/**
 * The farm's balance and this month's running total. The headline only — the finances table needs the
 * full page, and a tile that tried to hold it would be unreadable at any placeable size.
 */
object FinanceWidget : Widget {
  override val id = "finance"
  override fun title(strings: Strings) = strings.apps.finance
  override val icon: ImageVector = Icons.Filled.AccountBalance

  @Composable
  override fun Content(modifier: Modifier, config: WidgetConfig) {
    val finance by LocalVdtStore.current.finance.collectAsState()
    FinanceSummary(finance, modifier)
  }
}

/**
 * What this farm owes and is owed (FS25_Invoices). The glanceable half of the invoices view — a total
 * and a count, red once anything has gone overdue. The tile renders its own "not installed" state, so
 * a page that carries it survives the mod being removed.
 */
object InvoicesWidget : Widget {
  override val id = "invoices"
  override fun title(strings: Strings) = strings.finance.invoices
  override val icon: ImageVector = Icons.AutoMirrored.Filled.ReceiptLong

  @Composable
  override fun Content(modifier: Modifier, config: WidgetConfig) {
    val invoices by LocalVdtStore.current.invoices.collectAsState()
    InvoicesSummary(invoices, modifier)
  }
}

/**
 * Crop rotation, from whichever of the two rotation mods is installed: FS25_CropRotation's named plans,
 * or FS25_RealisticCropRotation's per-field rotations. Each has its own channel; with neither, the
 * classic panel renders its "not installed" state, and with both (an unusual farm) they share the tile.
 */
object CropRotationWidget : Widget {
  override val id = "cropRotation"
  override fun title(strings: Strings) = strings.apps.cropRotation
  override val icon: ImageVector = Icons.Filled.Grass

  @Composable
  override fun Content(modifier: Modifier, config: WidgetConfig) {
    val store = LocalVdtStore.current
    val cropRotation by store.cropRotation.collectAsState()
    val realistic by store.realisticCropRotation.collectAsState()
    when {
      realistic == null -> CropRotationPanel(cropRotation, modifier, onCommand = store.onCommand)

      cropRotation == null -> RealisticRotationPanel(realistic, modifier, onCommand = store.onCommand)

      else -> Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RealisticRotationPanel(realistic, Modifier.weight(1f), onCommand = store.onCommand)
        CropRotationPanel(cropRotation, Modifier.weight(1f), onCommand = store.onCommand)
      }
    }
  }
}

/**
 * The forecast at a glance: now, then the next few two-hourly steps. The glanceable half of the
 * Calendar app — the crop grid needs a full page, and a tile that tried to hold twelve periods of it
 * would be unreadable at any placeable size.
 */
object WeatherWidget : Widget {
  override val id = "weather"
  override fun title(strings: Strings) = strings.calendar.weather
  override val icon: ImageVector = WeatherIcons.PartiallyCloudy
  override val minWidth = 120.dp
  override val minHeight = 120.dp

  @Composable
  override fun Content(modifier: Modifier, config: WidgetConfig) {
    val weather by LocalVdtStore.current.weather.collectAsState()
    WeatherSummary(weather, modifier)
  }
}

/** Panel chrome with a centered "not available" message, for widgets whose data is currently absent. */
@Composable
private fun MissingPanel(title: String, icon: ImageVector, modifier: Modifier = Modifier) {
  Panel(title = title, icon = icon, modifier = modifier) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Text(LocalStrings.current.isoBus.noVehicle, color = VdtColors.DarkGray, fontSize = 12.sp)
    }
  }
}
