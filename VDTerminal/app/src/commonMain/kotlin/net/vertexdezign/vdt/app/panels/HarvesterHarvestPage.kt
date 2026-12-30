package net.vertexdezign.vdt.app.panels

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.vertexdezign.vdt.ClientMessage
import net.vertexdezign.vdt.ControlTarget
import net.vertexdezign.vdt.HarvesterAssist
import net.vertexdezign.vdt.app.components.ViewTab
import net.vertexdezign.vdt.app.i18n.LocalStrings
import net.vertexdezign.vdt.app.theme.VdtColors
import net.vertexdezign.vdt.model.ClogState
import net.vertexdezign.vdt.model.HarvesterCalibration
import net.vertexdezign.vdt.model.HarvesterParameter
import net.vertexdezign.vdt.model.HarvesterStrategy
import net.vertexdezign.vdt.model.RealisticHarvesting
import kotlin.math.roundToInt

/** The letter the mod's window puts behind the total loss. */
internal fun lossGrade(percent: Double): String = when {
  percent <= 0.6 -> "A"
  percent <= 1.5 -> "B"
  percent <= 3.0 -> "C"
  else -> "D"
}

/** The limits are the mod's window's, as are those of [clogLevel]. */
internal fun loadLevel(percent: Int): LossLevel = when {
  percent >= 98 -> LossLevel.BAD
  percent >= 90 -> LossLevel.HIGH
  else -> LossLevel.FINE
}

internal fun clogLevel(percent: Double): LossLevel = when {
  percent >= 65 -> LossLevel.BAD
  percent >= 35 -> LossLevel.HIGH
  else -> LossLevel.FINE
}

@Composable
internal fun levelColor(level: LossLevel): Color = when (level) {
  LossLevel.FINE -> VdtColors.Green
  LossLevel.HIGH -> VdtColors.Amber
  LossLevel.BAD -> VdtColors.Red
}

/**
 * The first page of the mod's window, laid out as there: what is harvested and what the machine is set to on
 * the left, how it runs and what it does by itself on the right. [onChange] leads to the settings.
 */
@Composable
internal fun HarvestPage(
  rig: CombineRig,
  harvesting: RealisticHarvesting,
  calibration: HarvesterCalibration,
  wide: Boolean,
  target: ControlTarget?,
  onCommand: (ClientMessage) -> Unit,
  onChange: () -> Unit,
) {
  val job = @Composable { Job(calibration, target, onCommand) }
  val settings = @Composable { CurrentSettings(rig, harvesting, calibration, target, onCommand, onChange) }
  val engine = @Composable { EngineMonitor(harvesting, calibration) }
  val assists = @Composable { Assists(rig, harvesting, calibration, target, onCommand) }
  if (wide) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        job()
        settings()
      }
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        engine()
        assists()
      }
    }
  } else {
    // What changes while driving first; the settings are a page of their own as well.
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      engine()
      assists()
      job()
      settings()
    }
  }
}

@Composable
private fun Job(calibration: HarvesterCalibration, target: ControlTarget?, onCommand: (ClientMessage) -> Unit) {
  val s = LocalStrings.current.harvester
  val numbers = LocalStrings.current.numbers
  HarvesterCard(Modifier.fillMaxWidth()) {
    val machine = listOfNotNull(
      calibration.width?.let { "${numbers.fixed(it, 1)} m" },
      calibration.engine?.let { s.horsepower(numbers.fixed(it, 0)) },
    )
    if (calibration.field != null || machine.isNotEmpty()) {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        val style = figureStyle(13.sp, VdtColors.TextDark, FontWeight.Bold)
        Text(calibration.field?.let(s::field).orEmpty(), style = style, maxLines = 1)
        Text(machine.joinToString(" · "), style = style, maxLines = 1)
      }
    }
    CropPicker(calibration, target, onCommand, Modifier.fillMaxWidth())
  }
}

/** The parts to read, not to move: a thumb on its way to the target load must not land on the rotor. */
@Composable
private fun CurrentSettings(
  rig: CombineRig,
  harvesting: RealisticHarvesting,
  calibration: HarvesterCalibration,
  target: ControlTarget?,
  onCommand: (ClientMessage) -> Unit,
  onChange: () -> Unit,
) {
  val s = LocalStrings.current.harvester
  HarvesterCard(Modifier.fillMaxWidth()) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(Modifier.weight(1f)) { HarvesterTitle(s.currentSettings) }
      ViewTab(s.change, active = false, onClick = onChange)
    }
    HorizontalDivider(color = VdtColors.PanelBorder)
    for (part in calibration.partsInOrder) PartLine(part, advised = calibration.advice != null)
    if (rig.harvest?.swathAvailable == true) {
      HorizontalDivider(color = VdtColors.PanelBorder)
      Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { HarvesterTitle(LocalStrings.current.combine.straw) }
        Box(Modifier.weight(2f)) { StrawControl(rig.harvest, target, onCommand, compact = true) }
      }
    }
    // What leaves no straw has the state of its soil or crop in that place, as in the mod's window.
    val condition = harvesting.systems?.condition
    if (!calibration.threshes && condition != null) {
      HorizontalDivider(color = VdtColors.PanelBorder)
      Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { HarvesterTitle(harvesting.systems?.power?.processName.orEmpty()) }
        val moisture = harvesting.moisture?.let { "${LocalStrings.current.numbers.fixed(it, 1)}%" }
        LevelMark(
          listOfNotNull(harvesting.systems?.conditionName, moisture).joinToString(" · "),
          conditionLevel(condition),
        )
      }
    }
  }
}

@Composable
private fun PartLine(part: HarvesterParameter, advised: Boolean) {
  val shape = RoundedCornerShape(4.dp)
  Row(
    Modifier.fillMaxWidth().padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Icon(
      HarvesterIcons.of(part),
      contentDescription = null,
      tint = VdtColors.TextDark,
      modifier = Modifier.size(22.dp),
    )
    Text(
      part.name.ifEmpty { part.id },
      fontSize = 13.sp,
      lineHeight = 18.sp,
      color = VdtColors.TextDark,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    Text(
      settingLabel(LocalStrings.current.numbers, part, part.value.roundToInt()),
      fontSize = 13.sp,
      lineHeight = 18.sp,
      fontWeight = FontWeight.Bold,
      color = VdtColors.TextDark,
      textAlign = TextAlign.Center,
      maxLines = 1,
      modifier = Modifier
        .width(88.dp)
        .clip(shape)
        .background(VdtColors.TrackGray)
        .border(1.dp, VdtColors.PanelBorder, shape)
        .padding(vertical = 4.dp),
    )
    // Below tier 3 the mod says nothing about a part, and neither does a check here.
    Box(Modifier.width(if (advised) 76.dp else 0.dp)) {
      val advice = part.advice
      when {
        advice != null -> AdviceMark(advice)

        advised ->
          Icon(
            Icons.Filled.Check,
            contentDescription = null,
            tint = VdtColors.AccentText,
            modifier = Modifier.size(14.dp),
          )
      }
    }
  }
}

/** The engine load against its target, the speed, and what comes of them. */
@Composable
private fun EngineMonitor(harvesting: RealisticHarvesting, calibration: HarvesterCalibration) {
  val s = LocalStrings.current.harvester
  val combine = LocalStrings.current.combine
  val numbers = LocalStrings.current.numbers
  HarvesterCard(Modifier.fillMaxWidth()) {
    val load = harvesting.load ?: 0.0
    val percent = (load * 100).roundToInt()
    val level = loadLevel(percent)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      HarvesterTitle(combine.engine)
      HarvesterTitle(s.speedOfMax)
    }
    Row(
      Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("$percent%", style = figureStyle(34.sp, VdtColors.TextDark, FontWeight.Black), maxLines = 1)
        WarningSign(level, 20.dp)
      }
      val speed = listOf(harvesting.speedLimit, calibration.maxSpeed)
        .joinToString(" / ") { kmh -> kmh?.let { numbers.fixed(it, 1).removeSuffix("${numbers.decimalMark}0") } ?: "-" }
      Text(speed, style = figureStyle(20.sp, VdtColors.TextDark, FontWeight.Bold), maxLines = 1)
    }
    LevelTrack(load, levelColor(level), listOfNotNull(harvesting.targetLoad), 10.dp)
    val results = listOfNotNull(
      harvesting.yield?.let { combine.yield to "${numbers.fixed(it, 1)} t/ha" },
      harvesting.throughput?.let { combine.throughput to "${numbers.fixed(it, 1)} t/h" },
      harvesting.loss?.let { combine.loss to "${numbers.fixed(it, 1)}% [${lossGrade(it)}]" },
    )
    if (results.isNotEmpty()) {
      Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        for ((name, value) in results) Figure(name, value, null, compact = true)
      }
    }
  }
}

/** What the machine steers by, what the top package does by itself, and the feeder. */
@Composable
private fun Assists(
  rig: CombineRig,
  harvesting: RealisticHarvesting,
  calibration: HarvesterCalibration,
  target: ControlTarget?,
  onCommand: (ClientMessage) -> Unit,
) {
  val s = LocalStrings.current.harvester
  val numbers = LocalStrings.current.numbers
  HarvesterCard(Modifier.fillMaxWidth()) {
    harvesting.targetLoad?.let { TargetLoad((it * 100).roundToInt(), target, onCommand) }
    val assists = listOfNotNull(
      calibration.autoTrim?.let { Triple(HarvesterAssist.AUTO_TRIM, it, s.autoTrim(it, calibration.trimming == true)) },
      calibration.antiSlug?.let { Triple(HarvesterAssist.ANTI_SLUG, it, s.antiSlug(it)) },
    )
    if (assists.isNotEmpty()) {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((assist, on, label) in assists) {
          Choice(label, on, target != null, Role.Switch, modifier = Modifier.weight(1f), onClick = {
            target?.let { onCommand(ClientMessage.SetHarvesterAssist(it, assist, !on)) }
          })
        }
      }
    }
    calibration.strategy?.let { current ->
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (strategy in HarvesterStrategy.entries) {
          Choice(
            s.strategy(strategy),
            strategy == current,
            target != null,
            Role.RadioButton,
            modifier = Modifier.weight(1f),
            onClick = { target?.let { onCommand(ClientMessage.SetHarvesterStrategy(it, strategy)) } },
          )
        }
      }
    }
    calibration.clogging?.let { clogging ->
      HorizontalDivider(Modifier.padding(vertical = 2.dp), color = VdtColors.PanelBorder)
      val clog = harvesting.clog
      val level = clogLevel(clogging.level)
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
          HarvesterTitle(
            listOfNotNull(
              s.clogging,
              clogging.relief?.let {
                s.slowedBy(it.roundToInt())
              },
            ).joinToString(" · "),
          )
        }
        // A percentage does not say that the clutch has let go.
        val stage = clog?.takeIf { it.reversing || it.state == ClogState.SLIPPING || it.state == ClogState.JAMMED }
        LevelMark(
          stage?.let { clogLabel(LocalStrings.current, it) } ?: "${numbers.fixed(clogging.level, 0)}%",
          if (stage?.state == ClogState.JAMMED) LossLevel.BAD else level,
        )
      }
      LevelTrack(clogging.level / 100, levelColor(level))
      val reversing = clog?.reversing == true
      Choice(
        if (reversing) s.stopReversing else s.reverseFeeder,
        reversing,
        target != null && (reversing || clogging.canReverse),
        Role.Switch,
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        onClick = { target?.let { onCommand(ClientMessage.SetHarvesterReversing(it, !reversing)) } },
      )
    }
    val done = listOfNotNull(
      rig.tank?.let { s.tank(it.fillLevelPercentage) },
      calibration.area?.let { "${numbers.fixed(it, 2)} ha" },
    )
    if (done.isNotEmpty()) {
      HorizontalDivider(Modifier.padding(vertical = 2.dp), color = VdtColors.PanelBorder)
      Text(done.joinToString(" · "), style = figureStyle(13.sp, VdtColors.TextDark, FontWeight.Bold), maxLines = 1)
    }
  }
}
