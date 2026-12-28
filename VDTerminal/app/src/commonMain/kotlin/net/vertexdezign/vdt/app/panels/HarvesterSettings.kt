package net.vertexdezign.vdt.app.panels

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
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
import net.vertexdezign.vdt.app.components.ConfirmDialog
import net.vertexdezign.vdt.app.components.Panel
import net.vertexdezign.vdt.app.components.SearchField
import net.vertexdezign.vdt.app.components.ToolButton
import net.vertexdezign.vdt.app.components.ViewTab
import net.vertexdezign.vdt.app.i18n.LocalStrings
import net.vertexdezign.vdt.app.i18n.Numbers
import net.vertexdezign.vdt.app.theme.VdtColors
import net.vertexdezign.vdt.model.HarvesterCalibration
import net.vertexdezign.vdt.model.HarvesterDiagnosis
import net.vertexdezign.vdt.model.HarvesterParameter
import net.vertexdezign.vdt.model.HarvesterProfile
import net.vertexdezign.vdt.model.HarvesterSection
import net.vertexdezign.vdt.model.RealisticHarvesting
import net.vertexdezign.vdt.model.Vehicle
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** The first electronics package that loads and saves profiles, and the one that tunes itself. */
private const val TIER_PROFILES = 2
private const val TIER_AUTO = 4

/** How long a setting just sent is shown before the game's own answer is believed again. */
private const val ECHO_MS = 2_000L

private const val PARAMETER_MAX = 100

/** The mod's own bounds and step for the target engine load. */
private const val LOAD_MIN = 70
private const val LOAD_STEP = 5

private val TRACK_HEIGHT = 8.dp
private val SLIDER_HEIGHT = 36.dp

/** The dialog at its largest: every part of a combine without scrolling, and sliders still in one hand's reach. */
private val DIALOG_WIDTH = 640.dp
private val DIALOG_HEIGHT = 720.dp

/** Where a part stands against the range the mod would have it in. */
internal enum class Fit { LOW, IDEAL, HIGH }

/** Null without an ideal: a mechanical machine, or one that has not met a crop. */
internal fun fitOf(parameter: HarvesterParameter, value: Int): Fit? {
  val optimal = parameter.optimal ?: return null
  return when {
    abs(value - optimal) <= (parameter.tolerance ?: 0.0) -> Fit.IDEAL
    value < optimal -> Fit.LOW
    else -> Fit.HIGH
  }
}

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
    Box(
      Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClick = onDismiss).padding(12.dp),
      contentAlignment = Alignment.Center,
    ) {
      Panel(
        title = s.title,
        icon = Icons.Filled.Tune,
        // Swallows taps on the card, so they don't fall through to the dismissal behind it.
        modifier = Modifier
          .widthIn(max = DIALOG_WIDTH)
          .heightIn(max = DIALOG_HEIGHT)
          .clickable(interactionSource = null, indication = null) {},
        headerActions = { ToolButton(Icons.Filled.Close, s.close, onClick = onDismiss) },
      ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Readouts(harvesting)
          HarvesterSettings(harvesting, target, onCommand, Modifier.weight(1f).fillMaxWidth())
        }
      }
    }
  }
}

/** What a change of the settings shows up in. The clog is here because its alert is behind the dialog. */
@Composable
private fun Readouts(harvesting: RealisticHarvesting) {
  val s = LocalStrings.current.combine
  val numbers = LocalStrings.current.numbers
  FlowRow(
    horizontalArrangement = Arrangement.spacedBy(24.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
    itemVerticalAlignment = Alignment.CenterVertically,
  ) {
    harvesting.loss?.let { Figure(s.loss, "${numbers.fixed(it, 1)}%", null) }
    harvesting.load?.let { Figure(s.engine, "${(it * 100).roundToInt()}%", null) }
    harvesting.throughput?.let { Figure(s.throughput, "${numbers.fixed(it.toFloat(), 2)} t/h", null) }
    ClogChip(harvesting.clog)
  }
}

/**
 * Realistic Harvesting's settings window (Shift+K) on the terminal: each part with the range the mod would
 * have it in, auto-tune and reset, the crop, and the saved profiles.
 *
 * The electronics tier decides here what it decides there: the ideal range is absent from the export below
 * tier 2, profiles are loaded and saved from tier 2, and auto-tune is offered at tier 4. The mod asks again.
 */
@Composable
internal fun HarvesterSettings(
  harvesting: RealisticHarvesting,
  target: ControlTarget?,
  onCommand: (ClientMessage) -> Unit,
  modifier: Modifier = Modifier,
) {
  val calibration = harvesting.calibration ?: return
  val s = LocalStrings.current.harvester
  val tier = harvesting.tier ?: 1
  var profilesOpen by remember { mutableStateOf(false) }
  // Per machine: an edit in flight or a question left open must not land on the next harvester.
  key(calibration.machine) {
    var confirmReset by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<HarvesterProfile?>(null) }

    Box(modifier) {
      Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          ViewTab(s.settings, active = !profilesOpen, onClick = { profilesOpen = false })
          ViewTab(s.profiles, active = profilesOpen, onClick = { profilesOpen = true })
        }
        if (target == null) Hint(s.selectHarvester)
        Column(
          Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (profilesOpen) {
            Profiles(calibration, tier, target, onCommand, onDelete = { deleting = it })
          } else {
            CropRow(calibration, tier, target, onCommand, onReset = { confirmReset = true })
            Parts(s.separation, calibration, HarvesterSection.SEPARATION, calibration.separation, target, onCommand)
            Parts(s.cleaning, calibration, HarvesterSection.CLEANING, calibration.cleaning, target, onCommand)
            harvesting.targetLoad?.let { load ->
              SectionTitle(s.performance, null)
              TargetLoad((load * 100).roundToInt(), target, onCommand)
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

/** The crop the machine is set for, between the mod's two arrows, and what sets every part at once. */
@Composable
private fun CropRow(
  calibration: HarvesterCalibration,
  tier: Int,
  target: ControlTarget?,
  onCommand: (ClientMessage) -> Unit,
  onReset: () -> Unit,
) {
  val s = LocalStrings.current.harvester
  val tune = { action: HarvesterAction -> target?.let { onCommand(ClientMessage.TuneHarvester(it, action)) } }
  FlowRow(
    Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    itemVerticalAlignment = Alignment.CenterVertically,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
      )
      ToolButton(
        Icons.AutoMirrored.Filled.KeyboardArrowRight,
        s.nextCrop,
        onClick = { val _ = tune(HarvesterAction.NEXT_CROP) },
        enabled = target != null,
      )
    }
    // Both work on the crop's own settings, and the mod ignores them without one.
    val ready = target != null && calibration.crop != null
    Row {
      if (tier >= TIER_AUTO) {
        Action(Icons.Filled.AutoFixHigh, s.auto, ready, onClick = { val _ = tune(HarvesterAction.AUTO) })
      }
      Action(Icons.Filled.RestartAlt, s.reset, ready, onClick = onReset)
    }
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

/** A section's parts under its title and what the mod makes of them. */
@Composable
private fun Parts(
  title: String,
  calibration: HarvesterCalibration,
  section: HarvesterSection,
  diagnosis: HarvesterDiagnosis?,
  target: ControlTarget?,
  onCommand: (ClientMessage) -> Unit,
) {
  val parts = calibration.parameters.filter { (it.section ?: HarvesterSection.SEPARATION) == section }
  if (parts.isEmpty()) return
  val numbers = LocalStrings.current.numbers
  SectionTitle(title, diagnosis)
  for (part in parts) {
    SettingRow(
      name = part.name.ifEmpty { part.id },
      key = part.id,
      value = part.value.roundToInt(),
      range = 0..PARAMETER_MAX,
      enabled = target != null,
      label = { settingLabel(numbers, part, it) },
      step = { value, direction -> stepped(part, value, direction) },
      onSet = { value -> target?.let { onCommand(ClientMessage.SetHarvesterParameter(it, part.id, value)) } },
      ideal = part.optimal?.let { it - (part.tolerance ?: 0.0)..it + (part.tolerance ?: 0.0) },
      fit = { fitOf(part, it) },
    )
  }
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
private fun SectionTitle(title: String, diagnosis: HarvesterDiagnosis?) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(title.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = VdtColors.DarkGray, maxLines = 1)
    if (diagnosis != null && diagnosis.text.isNotEmpty()) {
      val fine = diagnosis.severity == 0
      val ink = if (fine) VdtColors.AccentText else VdtColors.TextDark
      Icon(
        if (fine) Icons.Filled.Check else Icons.Filled.Warning,
        contentDescription = null,
        tint = ink,
        modifier = Modifier.size(12.dp),
      )
      Text(
        diagnosis.text,
        fontSize = 10.sp,
        // Badly off is bold rather than another colour.
        fontWeight = if (diagnosis.severity >= 2) FontWeight.Bold else FontWeight.Normal,
        color = ink,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

/**
 * One setting: its name and value, whether it is where the mod would have it, and a slider between a minus
 * and a plus.
 *
 * A drag is sent when it ends, not as it moves: the command channel is a file the mod polls, and the parts
 * in between are nothing anyone asked for. What was sent is shown until the game answers — or for
 * [ECHO_MS], after which the game's word stands, so a refused command does not stay on the screen. A press
 * steps from what is shown, so tapping faster than the game answers still counts every tap.
 *
 * [ideal] is drawn on the track as a band with an edge at either end; that a part is inside it is said in a
 * word and a mark beside the value, never by the band alone.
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
  ideal: ClosedFloatingPointRange<Double>? = null,
  fit: (Int) -> Fit? = { null },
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
      fit(shown)?.let { FitMark(it) }
      Text(label(shown), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = VdtColors.TextDark, maxLines = 1)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      ToolButton(
        Icons.Filled.Remove,
        s.lower(name),
        onClick = { set(step(shown, -1)) },
        enabled = enabled && shown > range.first,
      )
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
            if (ideal != null) {
              val from = x(ideal.start)
              val to = x(ideal.endInclusive)
              val line = 2.dp.toPx()
              for (at in listOf(from, to)) {
                drawRect(edge, Offset((at - line / 2).coerceIn(0f, size.width - line), 0f), Size(line, size.height))
              }
              drawRect(edge, Offset(from, size.height - line), Size(to - from, line))
            }
          }
        },
        modifier = Modifier.weight(1f).height(SLIDER_HEIGHT).semantics {
          contentDescription = name
          stateDescription = label(shown)
        },
      )
      ToolButton(
        Icons.Filled.Add,
        s.raise(name),
        onClick = { set(step(shown, 1)) },
        enabled = enabled && shown < range.last,
      )
    }
  }
}

/** Inside the ideal range, or which way out of it — an arrow for where the part stands, and the word. */
@Composable
private fun FitMark(fit: Fit) {
  val s = LocalStrings.current.harvester
  val (icon, word) = when (fit) {
    Fit.LOW -> Icons.Filled.ArrowDownward to s.tooLow
    Fit.IDEAL -> Icons.Filled.Check to s.ideal
    Fit.HIGH -> Icons.Filled.ArrowUpward to s.tooHigh
  }
  val ink = if (fit == Fit.IDEAL) VdtColors.AccentText else VdtColors.TextDark
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
    Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(12.dp))
    Text(word, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ink, maxLines = 1)
  }
}

/** The player's saved profiles, the ones for the machine's crop first, and a line to save another. */
@Composable
private fun Profiles(
  calibration: HarvesterCalibration,
  tier: Int,
  target: ControlTarget?,
  onCommand: (ClientMessage) -> Unit,
  onDelete: (HarvesterProfile) -> Unit,
) {
  val s = LocalStrings.current.harvester
  val allowed = tier >= TIER_PROFILES
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (!allowed) Hint(s.needsSensors)

    if (allowed && calibration.crop != null) {
      val name = remember(calibration.crop) { TextFieldState(calibration.crop.orEmpty()) }
      val trimmed = name.text.trim().toString()
      // As the mod matches them: the name in any case, for the same crop.
      val exists = calibration.profiles.any {
        it.crop == calibration.crop && it.name.equals(trimmed, ignoreCase = true)
      }
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SearchField(name, s.profileName, Modifier.weight(1f))
        Action(null, if (exists) s.overwrite else s.save, target != null && trimmed.isNotEmpty(), onClick = {
          target?.let { onCommand(ClientMessage.SaveHarvesterProfile(it, trimmed)) }
        })
      }
    }

    if (calibration.profiles.isEmpty()) Hint(s.noProfiles)
    for (profile in calibration.profiles.sortedByDescending { it.crop == calibration.crop }) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(Modifier.weight(1f)) {
          Text(
            profile.name,
            fontSize = 13.sp,
            color = VdtColors.TextDark,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          profile.crop?.let { Text(it, fontSize = 10.sp, color = VdtColors.DarkGray, maxLines = 1) }
        }
        if (profile.active) {
          Icon(
            Icons.Filled.Check,
            contentDescription = null,
            tint = VdtColors.AccentText,
            modifier = Modifier.size(12.dp),
          )
          Text(s.active, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = VdtColors.AccentText)
        }
        Action(null, s.load, allowed && target != null && !profile.active, onClick = {
          target?.let { onCommand(ClientMessage.LoadHarvesterProfile(it, profile.id)) }
        })
        ToolButton(Icons.Filled.Delete, s.delete(profile.name), onClick = { onDelete(profile) }, tint = VdtColors.Red)
      }
    }
  }
}

@Composable
private fun Hint(text: String) {
  Text(text, fontSize = 12.sp, color = VdtColors.DarkGray)
}
