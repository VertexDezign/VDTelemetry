package net.vertexdezign.vdt.app.panels

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Grass
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import net.vertexdezign.vdt.ClientMessage
import net.vertexdezign.vdt.ControlTarget
import net.vertexdezign.vdt.HarvesterAction
import net.vertexdezign.vdt.HarvesterAssist
import net.vertexdezign.vdt.app.components.ConfirmDialog
import net.vertexdezign.vdt.app.components.Panel
import net.vertexdezign.vdt.app.components.SearchField
import net.vertexdezign.vdt.app.components.ToolButton
import net.vertexdezign.vdt.app.components.ViewTab
import net.vertexdezign.vdt.app.i18n.LocalStrings
import net.vertexdezign.vdt.app.i18n.Numbers
import net.vertexdezign.vdt.app.theme.VdtColors
import net.vertexdezign.vdt.model.HarvesterAdvice
import net.vertexdezign.vdt.model.HarvesterCalibration
import net.vertexdezign.vdt.model.HarvesterLosses
import net.vertexdezign.vdt.model.HarvesterParameter
import net.vertexdezign.vdt.model.HarvesterProfile
import net.vertexdezign.vdt.model.HarvesterQuality
import net.vertexdezign.vdt.model.HarvesterSection
import net.vertexdezign.vdt.model.HarvesterStrategy
import net.vertexdezign.vdt.model.RealisticHarvesting
import net.vertexdezign.vdt.model.Vehicle
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** The electronics package that tunes itself. */
private const val TIER_AUTO = 4

/** How long a setting just sent is shown before the game's own answer is believed again. */
private const val ECHO_MS = 2_000L

private const val PARAMETER_MAX = 100

/** The mod's own bounds and step for the target engine load. */
private const val LOAD_MIN = 70
private const val LOAD_STEP = 5

private val TRACK_HEIGHT = 8.dp
private val SLIDER_HEIGHT = 36.dp

/** The dialog at its largest: everything about a combine in view at once on a tablet held sideways. */
private val DIALOG_WIDTH = 1000.dp
private val DIALOG_HEIGHT = 560.dp

/** As one column it scrolls anyway, so it takes more of the height. */
private val DIALOG_HEIGHT_NARROW = 720.dp

/** From here on the parts stand as cards beside the loss monitor, as in the mod's own window. */
private val WIDE_FROM = 680.dp
private val MONITOR_WIDTH = 232.dp

/** The most cards side by side: a combine's three cleaning parts. */
private const val CARDS_PER_ROW = 3

/** Where a loss bar is full, in percent of the crop. The mod's window's own scale. */
private const val LOSS_BAR_MAX = 3.0

/** The window's pages, named and ordered as the mod's own. */
private enum class Page { HARVEST, SETTINGS, PROFILES }

/** How a figure on the settings stands: the mod's window turns amber at [HIGH] and red at [BAD]. */
internal enum class LossLevel { FINE, HIGH, BAD }

/** Percent of the crop lost in one section. The limits are the mod's window's. */
internal fun lossLevel(percent: Double): LossLevel = when {
  percent >= 1.5 -> LossLevel.BAD
  percent >= 0.45 -> LossLevel.HIGH
  else -> LossLevel.FINE
}

internal fun tailingsLevel(percent: Double): LossLevel = when {
  percent >= 58 -> LossLevel.BAD
  percent >= 28 -> LossLevel.HIGH
  else -> LossLevel.FINE
}

/** The factory setting as the mod's window prints it, or null where the part already reads the same. */
internal fun factoryLabel(numbers: Numbers, parameter: HarvesterParameter, value: Int): String? =
  parameter.base?.let { settingLabel(numbers, parameter, it.roundToInt()) }
    ?.takeIf { it != settingLabel(numbers, parameter, value) }

/** The part's setting as the mod's window prints it: the physical value on its step, else percent. */
internal fun settingLabel(numbers: Numbers, parameter: HarvesterParameter, value: Int): String {
  val min = parameter.min
  val max = parameter.max
  if (min == null || max == null) return "$value%"
  val step = parameter.step?.takeIf { it > 0 } ?: 1.0
  val physical = floor((min + (max - min) * value / PARAMETER_MAX) / step + 0.5) * step
  return "${numbers.integer(physical.roundToInt())} ${parameter.unit.orEmpty()}".trim()
}

/**
 * One press of the mod's own minus or plus: to the next physical step, and always at least one percent,
 * since on a narrow range a step is less than the scale can say.
 */
internal fun stepped(parameter: HarvesterParameter, value: Int, direction: Int): Int {
  val min = parameter.min
  val max = parameter.max
  val step = parameter.step
  val next =
    if (min == null || max == null || step == null || step <= 0 || max <= min) {
      value + direction
    } else {
      val steps = (min + (max - min) * value / PARAMETER_MAX) / step
      val nearest = floor(steps + 0.5)
      val onStep = abs(steps - nearest) * step <= 0.01
      val wanted = when {
        onStep -> nearest + direction
        direction > 0 -> ceil(steps)
        else -> floor(steps)
      }
      val percent = ((wanted * step - min) / (max - min) * PARAMETER_MAX).roundToInt()
      if (percent == value) value + direction else percent
    }
  return next.coerceIn(0, PARAMETER_MAX)
}

/** The harvester on the rig and how a command names it — null for one that neither place nor selection reaches. */
internal fun harvesterOn(vehicle: Vehicle): Pair<RealisticHarvesting, ControlTarget?>? {
  val nodes = layoutRig(vehicle)
  val rig = combineRigOf(if (nodes.isEmpty()) rigMachines(vehicle) else nodes.map { it.machine }) ?: return null
  val harvesting = rig.harvest?.realisticHarvesting?.takeIf { it.calibration != null } ?: return null
  val machine = rig.combine ?: return null
  val target =
    if (nodes.isEmpty()) {
      ControlTarget.VEHICLE.takeIf { machine.position.isEmpty() }
    } else {
      nodes.firstOrNull { it.machine === machine }?.let(::controlTargetOf)
    }
  return harvesting to target
}

/** [HarvesterSettings] as a tile of its own, finding its harvester on the rig. */
@Composable
fun HarvesterSettingsPanel(vehicle: Vehicle?, modifier: Modifier = Modifier, onCommand: (ClientMessage) -> Unit = {}) {
  val s = LocalStrings.current.harvester
  val found = vehicle?.let(::harvesterOn)
  Panel(title = s.title, icon = Icons.Filled.Tune, modifier = modifier) {
    if (found == null) {
      Hint(if (vehicle == null) s.notInVehicle else s.noHarvester)
    } else {
      HarvesterSettings(found.first, found.second, onCommand, Modifier.fillMaxSize())
    }
  }
}

/**
 * [HarvesterSettings] over the whole screen, whatever share of it the ISOBUS tile has. It stays open while
 * parts are changed; the cross or a tap beside it closes it.
 *
 * It covers the combine screen, so it carries the readouts a change is judged by.
 */
@Composable
internal fun HarvesterSettingsDialog(
  harvesting: RealisticHarvesting,
  target: ControlTarget?,
  onCommand: (ClientMessage) -> Unit,
  onDismiss: () -> Unit,
) {
  val s = LocalStrings.current.harvester
  Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    BoxWithConstraints(
      Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClick = onDismiss).padding(12.dp),
      contentAlignment = Alignment.Center,
    ) {
      Panel(
        title = s.title,
        icon = Icons.Filled.Tune,
        // Swallows taps on the card, so they don't fall through to the dismissal behind it.
        modifier = Modifier
          .widthIn(max = DIALOG_WIDTH)
          .heightIn(max = if (maxWidth >= WIDE_FROM) DIALOG_HEIGHT else DIALOG_HEIGHT_NARROW)
          .clickable(interactionSource = null, indication = null) {},
        headerActions = { ToolButton(Icons.Filled.Close, s.close, onClick = onDismiss) },
      ) {
        HarvesterSettings(harvesting, target, onCommand, Modifier.fillMaxSize(), readouts = true)
      }
    }
  }
}

/** What a change of the settings shows up in. The clog is here because its alert is behind the dialog. */
@Composable
private fun Readouts(harvesting: RealisticHarvesting, withLoss: Boolean, modifier: Modifier = Modifier) {
  val s = LocalStrings.current.combine
  val numbers = LocalStrings.current.numbers
  FlowRow(
    modifier,
    horizontalArrangement = Arrangement.spacedBy(24.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
    itemVerticalAlignment = Alignment.Top,
  ) {
    harvesting.loss?.takeIf { withLoss }?.let { Figure(s.loss, "${numbers.fixed(it, 1)}%", null) }
    harvesting.load?.let { Figure(s.engine, "${(it * 100).roundToInt()}%", null) }
    harvesting.throughput?.let { Figure(s.throughput, "${numbers.fixed(it.toFloat(), 2)} t/h", null) }
    MoistureFigure(harvesting)
    ClogChip(harvesting.clog)
  }
}

/**
 * Realistic Harvesting's settings window (Shift+K) on the terminal: each part against its factory setting and
 * the advisor's word on it, what is lost and how good the crop is, the crop, the profiles, and what the machine
 * does by itself.
 *
 * The electronics tier decides here what it decides there, mostly by what is absent from the export: losses and
 * quality below tier 2, the advice below 3, strategy and assists below 4. Auto-tune is offered at tier 4.
 *
 * Its pages are that window's, less the systems page, whose figures are not exported. With the room for it, the
 * settings are laid out as they are there: the loss monitor on the left, a card per part beside
 * it. Below [WIDE_FROM] everything is one column. [readouts] adds the figures a change is judged by.
 */
@Composable
internal fun HarvesterSettings(
  harvesting: RealisticHarvesting,
  target: ControlTarget?,
  onCommand: (ClientMessage) -> Unit,
  modifier: Modifier = Modifier,
  readouts: Boolean = false,
) {
  val calibration = harvesting.calibration ?: return
  val s = LocalStrings.current.harvester
  var page by remember { mutableStateOf(Page.SETTINGS) }
  // Per machine: an edit in flight or a question left open must not land on the next harvester.
  key(calibration.machine) {
    var confirmReset by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<HarvesterProfile?>(null) }

    BoxWithConstraints(modifier) {
      val wide = maxWidth >= WIDE_FROM
      Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val tabs = @Composable {
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((of, label) in listOf(
              Page.HARVEST to s.harvest,
              Page.SETTINGS to s.settings,
              Page.PROFILES to s.profiles,
            )) {
              ViewTab(label, active = page == of, onClick = { page = of })
            }
          }
        }
        // The harvest page is these figures itself.
        val figures = readouts && page != Page.HARVEST
        if (wide) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            tabs()
            // The settings have the loss in their monitor.
            if (figures) Readouts(harvesting, withLoss = page != Page.SETTINGS, Modifier.weight(1f))
          }
        } else {
          if (figures) Readouts(harvesting, withLoss = true)
          tabs()
        }
        if (target == null) Hint(s.selectHarvester)
        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
          when (page) {
            Page.HARVEST -> HarvestPage(harvesting, calibration, wide, target, onCommand)

            Page.PROFILES ->
              Profiles(calibration, if (wide) 2 else 1, target, onCommand, onDelete = { deleting = it })

            Page.SETTINGS ->
              if (wide) {
                WideSettings(harvesting, calibration, target, onCommand, onReset = { confirmReset = true })
              } else {
                NarrowSettings(harvesting, calibration, target, onCommand, onReset = { confirmReset = true })
              }
          }
        }
      }
      if (confirmReset) {
        ConfirmDialog(
          title = s.resetTitle,
          message = s.resetMessage,
          confirmLabel = s.reset,
          onConfirm = {
            confirmReset = false
            target?.let { onCommand(ClientMessage.TuneHarvester(it, HarvesterAction.RESET)) }
          },
          onDismiss = { confirmReset = false },
        )
      }
      deleting?.let { profile ->
        ConfirmDialog(
          title = s.deleteTitle,
          message = s.deleteMessage(profile.name),
          confirmLabel = s.deleteConfirm,
          onConfirm = {
            deleting = null
            onCommand(ClientMessage.DeleteHarvesterProfile(profile.id))
          },
          onDismiss = { deleting = null },
        )
      }
    }
  }
}

@Composable
private fun NarrowSettings(
  harvesting: RealisticHarvesting,
  calibration: HarvesterCalibration,
  target: ControlTarget?,
  onCommand: (ClientMessage) -> Unit,
  onReset: () -> Unit,
) {
  val s = LocalStrings.current.harvester
  val numbers = LocalStrings.current.numbers
  val losses = calibration.losses
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    FlowRow(
      Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      itemVerticalAlignment = Alignment.CenterVertically,
    ) {
      CropPicker(calibration, target, onCommand)
      TuneActions(harvesting, calibration, target, onCommand, onReset)
    }
    Advice(calibration)
    Parts(s.separation, calibration, HarvesterSection.SEPARATION, target, onCommand) {
      losses?.let { LevelMark(s.lossOf(numbers.fixed(it.separation, 2)), lossLevel(it.separation)) }
    }
    Parts(s.cleaning, calibration, HarvesterSection.CLEANING, target, onCommand) {
      losses?.let { LevelMark(s.lossOf(numbers.fixed(it.cleaning, 2)), lossLevel(it.cleaning)) }
      losses?.tailings?.let { LevelMark("${s.tailings} ${numbers.fixed(it, 0)}%", tailingsLevel(it)) }
    }
    calibration.quality?.let { Quality(it) }
  }
}

@Composable
private fun WideSettings(
  harvesting: RealisticHarvesting,
  calibration: HarvesterCalibration,
  target: ControlTarget?,
  onCommand: (ClientMessage) -> Unit,
  onReset: () -> Unit,
) {
  val s = LocalStrings.current.harvester
  Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Column(Modifier.width(MONITOR_WIDTH), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Card(Modifier.fillMaxWidth()) {
        CropPicker(calibration, target, onCommand, Modifier.fillMaxWidth())
        TuneActions(harvesting, calibration, target, onCommand, onReset)
      }
      calibration.losses?.let { LossMonitor(harvesting.loss, it) }
      calibration.quality?.let { Card(Modifier.fillMaxWidth()) { Quality(it) } }
      Advice(calibration)
    }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      PartCards(s.separation, calibration, HarvesterSection.SEPARATION, target, onCommand)
      PartCards(s.cleaning, calibration, HarvesterSection.CLEANING, target, onCommand)
    }
  }
}

/** How the harvest runs, and what the machine makes of it by itself. */
@Composable
private fun HarvestPage(
  harvesting: RealisticHarvesting,
  calibration: HarvesterCalibration,
  wide: Boolean,
  target: ControlTarget?,
  onCommand: (ClientMessage) -> Unit,
) {
  val controls = @Composable { modifier: Modifier ->
    harvesting.targetLoad?.let { load ->
      Card(modifier) {
        TargetLoad((load * 100).roundToInt(), target, onCommand)
        Assists(calibration, target, onCommand)
      }
    }
  }
  if (wide) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      HarvestMonitor(harvesting, Modifier.weight(1f))
      controls(Modifier.weight(1f))
    }
  } else {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      HarvestMonitor(harvesting, Modifier.fillMaxWidth())
      controls(Modifier.fillMaxWidth())
    }
  }
}

/** The engine load against its target, and under it what comes of it. */
@Composable
private fun HarvestMonitor(harvesting: RealisticHarvesting, modifier: Modifier = Modifier) {
  val s = LocalStrings.current.combine
  val numbers = LocalStrings.current.numbers
  Card(modifier) {
    harvesting.load?.let { load ->
      TotalLine(s.engine, "${(load * 100).roundToInt()}%")
      val track = VdtColors.TrackGray
      val fill = VdtColors.Green
      val edge = VdtColors.TextDark
      Canvas(Modifier.fillMaxWidth().height(TRACK_HEIGHT * 2)) {
        val bar = TRACK_HEIGHT.toPx()
        val top = (size.height - bar) / 2
        val corner = CornerRadius(bar / 2)
        drawRoundRect(track, Offset(0f, top), Size(size.width, bar), corner)
        drawRoundRect(fill, Offset(0f, top), Size(size.width * load.coerceIn(0.0, 1.0).toFloat(), bar), corner)
        harvesting.targetLoad?.let { target ->
          val line = 2.dp.toPx()
          val x = size.width * target.coerceIn(0.0, 1.0).toFloat()
          drawRect(edge, Offset((x - line / 2).coerceAtMost(size.width - line), 0f), Size(line, size.height))
        }
      }
    }
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(24.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      itemVerticalAlignment = Alignment.Top,
    ) {
      harvesting.yield?.let { Figure(s.yield, "${numbers.fixed(it.toFloat(), 2)} t/ha", null) }
      harvesting.throughput?.let { Figure(s.throughput, "${numbers.fixed(it.toFloat(), 2)} t/h", null) }
      harvesting.loss?.let { Figure(s.loss, "${numbers.fixed(it, 1)}%", null) }
      MoistureFigure(harvesting)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      ClogChip(harvesting.clog)
      harvesting.speedLimit?.let {
        Chip(Icons.Filled.Speed, s.limit(numbers.fixed(it.toFloat(), 2)), VdtColors.DarkGray)
      }
      harvesting.weeds?.let { Chip(Icons.Filled.Grass, s.weeds(it.roundToInt()), VdtColors.DarkGray) }
    }
  }
}

@Composable
private fun MoistureFigure(harvesting: RealisticHarvesting) {
  val moisture = harvesting.moisture ?: return
  val s = LocalStrings.current.combine
  val numbers = LocalStrings.current.numbers
  val from = harvesting.moistureMin
  val to = harvesting.moistureLimit
  val best = if (from != null && to != null) "${numbers.fixed(from, 1)}-${numbers.fixed(to, 1)}%" else null
  Figure(s.moistureTitle, "${numbers.fixed(moisture, 1)}%", best?.let(s::bestMoisture))
}

/** A card's title, and the figure the card is about. */
@Composable
private fun TotalLine(title: String, value: String?) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.weight(1f)) { SectionTitle(title) }
    value?.let {
      Text(it, fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, color = VdtColors.TextDark)
    }
  }
}

@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
  val shape = RoundedCornerShape(8.dp)
  Column(
    modifier
      .clip(shape)
      .background(VdtColors.Surface)
      .border(1.dp, VdtColors.PanelBorder, shape)
      .padding(horizontal = 10.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
    content = content,
  )
}

/** What the machine loses in all, and where. */
@Composable
private fun LossMonitor(total: Double?, losses: HarvesterLosses) {
  val s = LocalStrings.current.harvester
  val numbers = LocalStrings.current.numbers
  Card(Modifier.fillMaxWidth()) {
    TotalLine(LocalStrings.current.combine.loss, total?.let { "${numbers.fixed(it, 1)}%" })
    LossBar(s.separation, losses.separation, 2, LOSS_BAR_MAX, lossLevel(losses.separation))
    LossBar(s.cleaning, losses.cleaning, 2, LOSS_BAR_MAX, lossLevel(losses.cleaning))
    losses.tailings?.let { LossBar(s.tailings, it, 0, 100.0, tailingsLevel(it)) }
  }
}

/** A figure over its bar. Past its limit it gains a warning sign, so the bar's colour only repeats it. */
@Composable
private fun LossBar(name: String, percent: Double, decimals: Int, full: Double, level: LossLevel) {
  val fill = when (level) {
    LossLevel.FINE -> VdtColors.Green
    LossLevel.HIGH -> VdtColors.Amber
    LossLevel.BAD -> VdtColors.Red
  }
  val shape = RoundedCornerShape(3.dp)
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(
        name,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = VdtColors.TextDark,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      LevelMark("${LocalStrings.current.numbers.fixed(percent, decimals)}%", level)
    }
    Box(Modifier.fillMaxWidth().height(6.dp).clip(shape).background(VdtColors.TrackGray)) {
      Box(Modifier.fillMaxWidth((percent / full).coerceIn(0.0, 1.0).toFloat()).height(6.dp).background(fill, shape))
    }
  }
}

/** The crop the machine is set for, between the mod's two arrows. */
@Composable
private fun CropPicker(
  calibration: HarvesterCalibration,
  target: ControlTarget?,
  onCommand: (ClientMessage) -> Unit,
  modifier: Modifier = Modifier,
) {
  val s = LocalStrings.current.harvester
  val tune = { action: HarvesterAction -> target?.let { onCommand(ClientMessage.TuneHarvester(it, action)) } }
  Row(
    modifier,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
  ) {
    ToolButton(
      Icons.AutoMirrored.Filled.KeyboardArrowLeft,
      s.previousCrop,
      onClick = { val _ = tune(HarvesterAction.PREVIOUS_CROP) },
      enabled = target != null,
    )
    Text(
      calibration.crop ?: s.noCrop,
      fontSize = 14.sp,
      fontWeight = FontWeight.Bold,
      color = if (calibration.crop == null) VdtColors.DarkGray else VdtColors.TextDark,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f, fill = false),
    )
    ToolButton(
      Icons.AutoMirrored.Filled.KeyboardArrowRight,
      s.nextCrop,
      onClick = { val _ = tune(HarvesterAction.NEXT_CROP) },
      enabled = target != null,
    )
  }
}

/** What sets every part at once. Both work on the crop's own settings, and the mod ignores them without one. */
@Composable
private fun TuneActions(
  harvesting: RealisticHarvesting,
  calibration: HarvesterCalibration,
  target: ControlTarget?,
  onCommand: (ClientMessage) -> Unit,
  onReset: () -> Unit,
) {
  val s = LocalStrings.current.harvester
  val ready = target != null && calibration.crop != null
  Row {
    if ((harvesting.tier ?: 1) >= TIER_AUTO) {
      Action(Icons.Filled.AutoFixHigh, s.auto, ready, onClick = {
        target?.let { onCommand(ClientMessage.TuneHarvester(it, HarvesterAction.AUTO)) }
      })
    }
    Action(Icons.Filled.RestartAlt, s.reset, ready, onClick = onReset)
  }
}

@Composable
private fun Action(icon: ImageVector?, label: String, enabled: Boolean, onClick: () -> Unit) {
  TextButton(
    onClick = onClick,
    enabled = enabled,
    colors = ButtonDefaults.textButtonColors(
      contentColor = VdtColors.AccentText,
      disabledContentColor = VdtColors.TextDisabled,
    ),
  ) {
    if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
    Text(" $label", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
  }
}

/** A section's parts under its title, and beside that what the section loses. */
@Composable
private fun Parts(
  title: String,
  calibration: HarvesterCalibration,
  section: HarvesterSection,
  target: ControlTarget?,
  onCommand: (ClientMessage) -> Unit,
  marks: @Composable () -> Unit,
) {
  val parts = calibration.partsOf(section)
  if (parts.isEmpty()) return
  SectionTitle(title, marks)
  for (part in parts) Part(part, target, onCommand)
}

/** A section's parts as cards side by side, each as wide as its neighbour. */
@Composable
private fun PartCards(
  title: String,
  calibration: HarvesterCalibration,
  section: HarvesterSection,
  target: ControlTarget?,
  onCommand: (ClientMessage) -> Unit,
) {
  val parts = calibration.partsOf(section)
  if (parts.isEmpty()) return
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    SectionTitle(title)
    for (row in parts.chunked(CARDS_PER_ROW)) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (part in row) Card(Modifier.weight(1f)) { Part(part, target, onCommand, card = true) }
      }
    }
  }
}

private fun HarvesterCalibration.partsOf(section: HarvesterSection): List<HarvesterParameter> =
  parameters.filter { (it.section ?: HarvesterSection.SEPARATION) == section }

@Composable
private fun Part(
  part: HarvesterParameter,
  target: ControlTarget?,
  onCommand: (ClientMessage) -> Unit,
  card: Boolean = false,
) {
  val numbers = LocalStrings.current.numbers
  SettingRow(
    name = part.name.ifEmpty { part.id },
    key = part.id,
    value = part.value.roundToInt(),
    range = 0..PARAMETER_MAX,
    enabled = target != null,
    label = { settingLabel(numbers, part, it) },
    step = { value, direction -> stepped(part, value, direction) },
    onSet = { value -> target?.let { onCommand(ClientMessage.SetHarvesterParameter(it, part.id, value)) } },
    base = part.base,
    baseLabel = { factoryLabel(numbers, part, it) },
    advice = part.advice,
    card = card,
  )
}

@Composable
private fun TargetLoad(value: Int, target: ControlTarget?, onCommand: (ClientMessage) -> Unit) {
  val parameter = ClientMessage.SetHarvesterParameter.TARGET_ENGINE_LOAD
  SettingRow(
    name = LocalStrings.current.harvester.targetLoad,
    key = parameter,
    value = value,
    range = LOAD_MIN..PARAMETER_MAX,
    enabled = target != null,
    label = { "$it%" },
    step = { from, direction ->
      val next = if (direction > 0) (from / LOAD_STEP + 1) * LOAD_STEP else (from - 1) / LOAD_STEP * LOAD_STEP
      next.coerceIn(LOAD_MIN, PARAMETER_MAX)
    },
    onSet = { percent -> target?.let { onCommand(ClientMessage.SetHarvesterParameter(it, parameter, percent)) } },
  )
}

@Composable
private fun SectionTitle(title: String, marks: @Composable () -> Unit = {}) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(title.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = VdtColors.DarkGray, maxLines = 1)
    marks()
  }
}

/**
 * One setting: its name and value, its factory setting where that is another, which way the mod would move it,
 * and a slider between a minus and a plus.
 *
 * A drag is sent when it ends, not as it moves: the command channel is a file the mod polls, and the parts
 * in between are nothing anyone asked for. What was sent is shown until the game answers — or for
 * [ECHO_MS], after which the game's word stands, so a refused command does not stay on the screen. A press
 * steps from what is shown, so tapping faster than the game answers still counts every tap.
 *
 * [base] is a line across the track, and [baseLabel] the same in figures. In a [card] the slider has the full
 * width, below the value between its buttons.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingRow(
  name: String,
  key: String,
  value: Int,
  range: IntRange,
  enabled: Boolean,
  label: (Int) -> String,
  step: (value: Int, direction: Int) -> Int,
  onSet: (Int) -> Unit,
  modifier: Modifier = Modifier,
  base: Double? = null,
  baseLabel: (Int) -> String? = { null },
  advice: HarvesterAdvice? = null,
  card: Boolean = false,
) {
  val s = LocalStrings.current.harvester
  var dragging by remember(key) { mutableStateOf<Int?>(null) }
  var sent by remember(key) { mutableStateOf<Int?>(null) }
  // Counts the sends, so sending the same value again waits its full time too.
  var sends by remember(key) { mutableIntStateOf(0) }
  LaunchedEffect(sent, value) {
    if (sent == value) sent = null
  }
  // Apart from the above, so a value on its way to what was sent does not extend the wait.
  LaunchedEffect(sends) {
    if (sent != null) {
      delay(ECHO_MS)
      sent = null
    }
  }
  val shown = (dragging ?: sent ?: value).coerceIn(range)
  val set = { next: Int ->
    if (next != shown || dragging != null) {
      sent = next
      sends++
      onSet(next)
    }
  }

  val minus = @Composable {
    ToolButton(
      Icons.Filled.Remove,
      s.lower(name),
      onClick = { set(step(shown, -1)) },
      enabled = enabled && shown > range.first,
    )
  }
  val plus = @Composable {
    ToolButton(
      Icons.Filled.Add,
      s.raise(name),
      onClick = { set(step(shown, 1)) },
      enabled = enabled && shown < range.last,
    )
  }
  val slider = @Composable { at: Modifier ->
    val track = VdtColors.TrackGray
    val fill = if (enabled) VdtColors.Green else VdtColors.TextDisabled
    val edge = VdtColors.TextDark
    Slider(
      value = shown.toFloat(),
      onValueChange = { dragging = it.roundToInt() },
      onValueChangeFinished = {
        dragging?.let { set(it) }
        dragging = null
      },
      valueRange = range.first.toFloat()..range.last.toFloat(),
      enabled = enabled,
      colors = SliderDefaults.colors(thumbColor = fill, disabledThumbColor = fill),
      // The slot is as long as the thumb's travel, so a share of it is where the thumb's middle stands.
      track = {
        Canvas(Modifier.fillMaxWidth().height(TRACK_HEIGHT * 2)) {
          fun x(at: Double) =
            ((at - range.first) / (range.last - range.first)).coerceIn(0.0, 1.0).toFloat() * size.width

          val bar = TRACK_HEIGHT.toPx()
          val top = (size.height - bar) / 2
          val corner = CornerRadius(bar / 2)
          drawRoundRect(track, Offset(0f, top), Size(size.width, bar), corner)
          drawRoundRect(fill, Offset(0f, top), Size(x(shown.toDouble()), bar), corner)
          if (base != null) {
            val line = 2.dp.toPx()
            drawRect(edge, Offset((x(base) - line / 2).coerceIn(0f, size.width - line), 0f), Size(line, size.height))
          }
        }
      },
      modifier = at.height(SLIDER_HEIGHT).semantics {
        contentDescription = name
        stateDescription = label(shown)
      },
    )
  }
  val factory = baseLabel(shown)?.let(s::factory)

  Column(modifier.fillMaxWidth()) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(
        name,
        fontSize = 12.sp,
        color = VdtColors.TextDark,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      advice?.let { AdviceMark(it) }
      if (!card) {
        factory?.let { Text(it, fontSize = 10.sp, color = VdtColors.DarkGray, maxLines = 1) }
        Text(label(shown), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = VdtColors.TextDark, maxLines = 1)
      }
    }
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(if (card) 4.dp else 8.dp),
    ) {
      minus()
      if (card) {
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            label(shown),
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Bold,
            color = VdtColors.TextDark,
            maxLines = 1,
          )
          // Its line is kept when there is nothing to say, so the card does not jump under the finger.
          Text(factory.orEmpty(), fontSize = 10.sp, lineHeight = 14.sp, color = VdtColors.DarkGray, maxLines = 1)
        }
      } else {
        slider(Modifier.weight(1f))
      }
      plus()
    }
    if (card) slider(Modifier.fillMaxWidth())
  }
}

/** Which way the mod's advisor would move the part: an arrow and the word. */
@Composable
private fun AdviceMark(advice: HarvesterAdvice) {
  val s = LocalStrings.current.harvester
  val (icon, word) = when (advice) {
    HarvesterAdvice.RAISE -> Icons.Filled.ArrowUpward to s.raiseIt
    HarvesterAdvice.LOWER -> Icons.Filled.ArrowDownward to s.lowerIt
  }
  Mark(icon, word, VdtColors.TextDark, bold = true)
}

@Composable
private fun Mark(icon: ImageVector, text: String, ink: Color, modifier: Modifier = Modifier, bold: Boolean = false) {
  Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
    Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(12.dp))
    Text(
      text,
      fontSize = 10.sp,
      fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
      color = ink,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

/** A figure with its verdict: a check while it is fine, a warning past it, and bold when it is bad. */
@Composable
private fun LevelMark(text: String, level: LossLevel) {
  if (level == LossLevel.FINE) {
    Mark(Icons.Filled.Check, text, VdtColors.AccentText)
  } else {
    Mark(Icons.Filled.Warning, text, VdtColors.TextDark, bold = level == LossLevel.BAD)
  }
}

/** What to change first in the mod's words, or that nothing needs changing. */
@Composable
private fun Advice(calibration: HarvesterCalibration) {
  val text = calibration.advice ?: return
  if (calibration.parameters.all { it.advice == null }) {
    Mark(Icons.Filled.Check, text, VdtColors.AccentText)
  } else {
    Mark(Icons.Filled.Build, text, VdtColors.TextDark, bold = true)
  }
}

@Composable
private fun Quality(quality: HarvesterQuality) {
  val s = LocalStrings.current.harvester
  val numbers = LocalStrings.current.numbers
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    SectionTitle(s.quality)
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
      itemVerticalAlignment = Alignment.CenterVertically,
    ) {
      Text(s.grade(quality.grade), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = VdtColors.TextDark)
      quality.priceChange?.takeIf { it != 0 }?.let {
        Text(s.price(numbers.integer(it.toLong(), withSign = true)), fontSize = 12.sp, color = VdtColors.TextDark)
      }
      for ((name, percent) in listOf(
        quality.impurityName to quality.impurity,
        quality.damageName to quality.damage,
      )) {
        Text("$name ${numbers.fixed(percent, 1)}%", fontSize = 12.sp, color = VdtColors.TextDark)
      }
      if (quality.damp) Mark(Icons.Filled.Warning, s.dampCrop, VdtColors.TextDark, bold = true)
    }
  }
}

/** What the top electronics package does by itself; nothing below it. */
@Composable
private fun Assists(calibration: HarvesterCalibration, target: ControlTarget?, onCommand: (ClientMessage) -> Unit) {
  val current = calibration.strategy ?: return
  val s = LocalStrings.current.harvester
  val set = { assist: HarvesterAssist, on: Boolean ->
    target?.let { onCommand(ClientMessage.SetHarvesterAssist(it, assist, on)) }
  }
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      for (strategy in HarvesterStrategy.entries) {
        Choice(s.strategy(strategy), strategy == current, target != null, Role.RadioButton) {
          target?.let { onCommand(ClientMessage.SetHarvesterStrategy(it, strategy)) }
        }
      }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      calibration.autoTrim?.let { on ->
        Choice(s.autoTrim(on, calibration.trimming == true), on, target != null, Role.Switch) {
          val _ = set(HarvesterAssist.AUTO_TRIM, !on)
        }
      }
      calibration.antiSlug?.let { on ->
        Choice(s.antiSlug(on), on, target != null, Role.Switch) { val _ = set(HarvesterAssist.ANTI_SLUG, !on) }
      }
    }
  }
}

/** One of several, or a thing that is on: filled and checked when it is. */
@Composable
private fun Choice(label: String, selected: Boolean, enabled: Boolean, role: Role, onClick: () -> Unit) {
  val shape = RoundedCornerShape(6.dp)
  val ink = when {
    selected -> VdtColors.OnFill
    enabled -> VdtColors.TextDark
    else -> VdtColors.TextDisabled
  }
  Row(
    Modifier
      .clip(shape)
      .background(if (selected) VdtColors.Green else VdtColors.Surface)
      .border(1.dp, VdtColors.PanelBorder, shape)
      .selectable(selected = selected, enabled = enabled, role = role, onClick = onClick)
      .padding(horizontal = 12.dp, vertical = 9.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = ink, modifier = Modifier.size(12.dp))
    Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ink, maxLines = 1)
  }
}

/** The player's saved profiles, the ones for the machine's crop first, a line to save another, and the mod's own. */
@Composable
private fun Profiles(
  calibration: HarvesterCalibration,
  columns: Int,
  target: ControlTarget?,
  onCommand: (ClientMessage) -> Unit,
  onDelete: (HarvesterProfile) -> Unit,
) {
  val s = LocalStrings.current.harvester
  val (factory, own) = calibration.profiles.partition { it.factory }
  val save = { name: String -> target?.let { onCommand(ClientMessage.SaveHarvesterProfile(it, name)) } }
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (!calibration.canSave) Hint(s.needsSensors)

    if (calibration.canSave && calibration.crop != null) {
      val name = remember(calibration.crop) { TextFieldState(calibration.crop.orEmpty()) }
      val trimmed = name.text.trim().toString()
      // As the mod matches them: the name in any case, for the same crop.
      val exists = own.any { it.crop == calibration.crop && it.name.equals(trimmed, ignoreCase = true) }
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SearchField(name, s.profileName, Modifier.weight(1f))
        Action(null, if (exists) s.overwrite else s.save, target != null && trimmed.isNotEmpty(), onClick = {
          val _ = save(trimmed)
        })
      }
    }

    if (own.isEmpty()) Hint(s.noProfiles)
    ProfileGrid(own.sortedByDescending { it.crop == calibration.crop }, columns) { profile ->
      ProfileRow(profile, target, onCommand) {
        // The mod would save this crop's settings under another crop's profile; here they stay apart.
        if (calibration.canSave && calibration.crop != null && profile.crop == calibration.crop) {
          Action(null, s.overwrite, target != null && !profile.active, onClick = { val _ = save(profile.name) })
        }
        ToolButton(Icons.Filled.Delete, s.delete(profile.name), onClick = { onDelete(profile) }, tint = VdtColors.Red)
      }
    }
    if (factory.isNotEmpty()) {
      SectionTitle(s.factoryProfiles)
      ProfileGrid(factory.sortedByDescending { it.crop == calibration.crop }, columns) { profile ->
        ProfileRow(profile, target, onCommand)
      }
    }
  }
}

@Composable
private fun ProfileGrid(
  profiles: List<HarvesterProfile>,
  columns: Int,
  content: @Composable (HarvesterProfile) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    for (row in profiles.chunked(columns)) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (profile in row) Card(Modifier.weight(1f)) { content(profile) }
        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
      }
    }
  }
}

@Composable
private fun ProfileRow(
  profile: HarvesterProfile,
  target: ControlTarget?,
  onCommand: (ClientMessage) -> Unit,
  actions: @Composable () -> Unit = {},
) {
  val s = LocalStrings.current.harvester
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Column(Modifier.weight(1f)) {
      Text(profile.name, fontSize = 13.sp, color = VdtColors.TextDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
      profile.crop?.takeIf { it != profile.name }?.let {
        Text(it, fontSize = 10.sp, color = VdtColors.DarkGray, maxLines = 1)
      }
    }
    if (profile.active) Mark(Icons.Filled.Check, s.active, VdtColors.AccentText, bold = true)
    Action(null, s.load, target != null && !profile.active, onClick = {
      target?.let { onCommand(ClientMessage.LoadHarvesterProfile(it, profile.id)) }
    })
    actions()
  }
}

@Composable
private fun Hint(text: String) {
  Text(text, fontSize = 12.sp, color = VdtColors.DarkGray)
}
