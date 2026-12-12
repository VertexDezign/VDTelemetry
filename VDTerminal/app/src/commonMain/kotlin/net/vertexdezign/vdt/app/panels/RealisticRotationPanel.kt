package net.vertexdezign.vdt.app.panels

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Grass
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.vertexdezign.vdt.ClientMessage
import net.vertexdezign.vdt.app.components.ActionIcon
import net.vertexdezign.vdt.app.components.Centered
import net.vertexdezign.vdt.app.components.ListDetail
import net.vertexdezign.vdt.app.components.Panel
import net.vertexdezign.vdt.app.i18n.LocalStrings
import net.vertexdezign.vdt.app.i18n.Strings
import net.vertexdezign.vdt.app.theme.VdtColors
import net.vertexdezign.vdt.model.RcrCrop
import net.vertexdezign.vdt.model.RcrField
import net.vertexdezign.vdt.model.RcrTreatment
import net.vertexdezign.vdt.model.RealisticCropRotationData

/** The plan is four years wide in the mod, always; an empty year ends the cycle. */
private const val PLAN_YEARS = 4

/**
 * The Crop Rotation app's view of FS25_RealisticCropRotation: the farm's fields grouped by the plan
 * they follow, and for the one picked its advice, its plan (editable), its history, its diseases and
 * treatments, and the nitrogen its legumes hand on.
 *
 * Edits go through [onCommand] to the mod's own plan event (see `RealisticCropRotationControl.lua`),
 * which validates the crop and syncs it; the panel only redraws when the channel comes back with the
 * change, so what it shows is always what the mod accepted. Without a catalogue (a mod whose menu page
 * could not be read) the plan renders read-only.
 */
@Composable
fun RealisticRotationPanel(
  data: RealisticCropRotationData?,
  modifier: Modifier = Modifier,
  onCommand: (ClientMessage) -> Unit = {},
) {
  val strings = LocalStrings.current
  val s = strings.realisticRotation
  Panel(title = s.title, icon = Icons.Filled.Grass, modifier = modifier) {
    when {
      data == null -> Centered(strings.rotation.notInstalled)
      data.fields.isEmpty() -> Centered(s.noFields)
      else -> RotationMasterDetail(data, onCommand)
    }
  }
}

@Composable
private fun RotationMasterDetail(data: RealisticCropRotationData, onCommand: (ClientMessage) -> Unit) {
  val strings = LocalStrings.current
  val s = strings.realisticRotation
  // By id, so the pick survives the channel's refreshes and falls back when a field is sold.
  var selectedId by remember { mutableStateOf<Int?>(null) }
  val currentId = selectedId.takeIf { id -> data.fields.any { it.id == id } } ?: data.fields.first().id
  val groups = remember(data) { rotationGroups(data) }
  var detailOpen by remember { mutableStateOf(false) }

  ListDetail(
    listWidth = 260.dp,
    detailOpen = detailOpen,
    backLabel = s.fieldsTitle,
    onBack = { detailOpen = false },
    list = { listModifier ->
      Column(listModifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        groups.forEach { group ->
          GroupHeader(groupTitle(strings, group))
          group.fields.forEach { field ->
            OwnedRow(
              name = field.name,
              subtitle = fieldSubtitle(strings, field),
              selected = field.id == currentId,
              onClick = {
                selectedId = field.id
                detailOpen = true
              },
            )
          }
        }
      }
    },
  ) {
    val field = data.field(currentId)
    // Keyed by the field, so what the detail remembers for one field (an open clear dialog, a crop menu)
    // goes with it when the selection falls back to another, while a refresh of the same field keeps it.
    if (field != null) key(field.id) { FieldDetail(field, data, onCommand) } else Centered(strings.common.selectEntry)
  }
}

/** A group's header: the plan as a sequence ("Wheat › Canola › Fallow") and its grade, or "Not planned". */
private fun groupTitle(strings: Strings, group: RotationGroup): String {
  val s = strings.realisticRotation
  if (!group.planned) return s.unplanned
  val sequence = group.lead.plan.filterNot { it.isEmpty }.joinToString(" › ") { cropTitle(strings, it) }
  return "$sequence  ·  ${gradeLabel(strings, group.lead)}"
}

/** A field's line under its name: an outbreak when there is one, else what stands on it, and the area. */
private fun fieldSubtitle(strings: Strings, field: RcrField): String {
  val s = strings.realisticRotation
  val state = field.outbreaks.maxByOrNull { it.severity }?.let { s.outbreakShort(it.title.ifBlank { it.group }) }
    ?: currentLine(strings, field)
  val area = field.areaHa?.let { s.hectares(strings.numbers.fixed(it, 2)) }
  return listOfNotNull(state, area).joinToString("  ·  ")
}

private fun currentLine(strings: Strings, field: RcrField): String {
  val s = strings.realisticRotation
  val crop = field.crop
  return when {
    crop != null -> cropTitle(strings, crop)
    field.fallowYear -> s.fallowYear
    else -> s.bare
  }
}

private fun cropTitle(strings: Strings, crop: RcrCrop): String =
  if (crop.isFallow) strings.realisticRotation.family(RcrCrop.FAMILY_FALLOW) else crop.title.ifBlank { crop.name }

// ---- Field detail ---------------------------------------------------------------------------------

@Composable
private fun FieldDetail(field: RcrField, data: RealisticCropRotationData, onCommand: (ClientMessage) -> Unit) {
  val strings = LocalStrings.current
  val s = strings.realisticRotation
  Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(field.name, color = VdtColors.TextDark, fontSize = 15.sp, fontWeight = FontWeight.Bold)
      val crop = field.crop
      val now = when {
        crop != null && !crop.isFallow -> "${cropTitle(strings, crop)} (${s.family(crop.family)})"
        else -> currentLine(strings, field)
      }
      val area = field.areaHa?.let { "  ·  " + s.hectares(strings.numbers.fixed(it, 2)) }.orEmpty()
      Text("${s.now}: $now$area", color = VdtColors.DarkGray, fontSize = 11.sp)
    }

    AdviceCard(adviceFor(strings, field))
    PlanSection(field, data, onCommand)
    HistorySection(field)
    DiseaseSection(field)
    NitrogenSection(field)
  }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
  Text(
    text.uppercase(),
    color = VdtColors.DarkGray,
    fontSize = 10.sp,
    fontWeight = FontWeight.Bold,
    modifier = modifier,
  )
}

@Composable
private fun Line(label: String, value: String, valueColor: Color = VdtColors.TextDark) {
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(label, color = VdtColors.DarkGray, fontSize = 12.sp, modifier = Modifier.width(110.dp))
    Text(value, color = valueColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
  }
}

/**
 * The advice, with an icon and a title word per tone — an exclamation in a circle for an outbreak, a
 * triangle for a conflict, a tick for on-plan, an i otherwise — so the tone never rests on the card's
 * colour alone.
 */
@Composable
private fun AdviceCard(advice: Advice) {
  val (icon: ImageVector, tint: Color) = when (advice.tone) {
    AdviceTone.Danger -> Icons.Filled.Error to VdtColors.Red
    AdviceTone.Warning -> Icons.Filled.Warning to VdtColors.Amber
    AdviceTone.Ready -> Icons.Filled.CheckCircle to VdtColors.Green
    AdviceTone.Neutral -> Icons.Filled.Info to VdtColors.DarkGray
  }
  Row(
    Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(4.dp))
      .border(1.dp, tint, RoundedCornerShape(4.dp))
      .padding(10.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(advice.title, color = VdtColors.TextDark, fontSize = 13.sp, fontWeight = FontWeight.Bold)
      Text(advice.text, color = VdtColors.TextDark, fontSize = 12.sp)
    }
  }
}

// ---- Plan ------------------------------------------------------------------------------------------

@Composable
private fun PlanSection(field: RcrField, data: RealisticCropRotationData, onCommand: (ClientMessage) -> Unit) {
  val strings = LocalStrings.current
  val s = strings.realisticRotation
  val editable = data.crops.isNotEmpty()
  var confirmClear by remember { mutableStateOf(false) }
  val planned = field.plan.any { !it.isEmpty } || field.coverPlan.any { !it.isEmpty }

  Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      SectionTitle(s.plan, Modifier.weight(1f))
      Text(gradeLabel(strings, field), color = VdtColors.TextDark, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
      if (editable && planned) {
        ActionIcon(Icons.Filled.Delete, s.clearPlan, VdtColors.DarkGray, onClick = { confirmClear = true })
      }
    }
    for (year in 1..PLAN_YEARS) {
      val main = field.plan.getOrNull(year - 1) ?: RcrCrop()
      val cover = field.coverPlan.getOrNull(year - 1) ?: RcrCrop()
      Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          s.year(year),
          color = VdtColors.DarkGray,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.width(52.dp),
        )
        CropPicker(
          selected = main,
          options = data.crops,
          editable = editable,
          main = true,
          modifier = Modifier.weight(1.3f),
          onSelect = { onCommand(ClientMessage.SetRealisticRotationSlot(field.id, year, it)) },
        )
        CropPicker(
          selected = cover,
          options = data.coverCrops,
          editable = editable && data.coverCrops.isNotEmpty(),
          main = false,
          modifier = Modifier.weight(1f),
          onSelect = { onCommand(ClientMessage.SetRealisticRotationSlot(field.id, year, it, cover = true)) },
        )
      }
    }
    field.plannedResidue?.let { Text(s.plannedResidue(it), color = VdtColors.DarkGray, fontSize = 11.sp) }
  }

  if (confirmClear) {
    AlertDialog(
      onDismissRequest = { confirmClear = false },
      title = { Text(s.clearTitle) },
      text = { Text(s.clearText(field.name)) },
      confirmButton = {
        TextButton(onClick = {
          onCommand(ClientMessage.ClearRealisticRotation(field.id))
          confirmClear = false
        }) { Text(s.clearPlan) }
      },
      dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(strings.common.cancel) } },
    )
  }
}

/**
 * One plan slot: the crop, and a menu of the mod's catalogue to change it. "None" clears the slot. The
 * cover column is quieter, as on the mod's calendar, where the cover crop rides under the main one.
 */
@Composable
private fun CropPicker(
  selected: RcrCrop,
  options: List<RcrCrop>,
  editable: Boolean,
  main: Boolean,
  onSelect: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalStrings.current
  val s = strings.realisticRotation
  val label = if (selected.isEmpty) s.none else cropTitle(strings, selected)
  val colour = if (selected.isEmpty) {
    VdtColors.TextDisabled
  } else if (main) {
    VdtColors.TextDark
  } else {
    VdtColors.DarkGray
  }
  val size = if (main) 13.sp else 11.sp
  val weight = if (main) FontWeight.SemiBold else FontWeight.Normal

  if (!editable) {
    Text(
      label,
      modifier,
      color = colour,
      fontSize = size,
      fontWeight = weight,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    return
  }

  var expanded by remember { mutableStateOf(false) }
  Box(modifier) {
    Row(Modifier.fillMaxWidth().clickable { expanded = true }, verticalAlignment = Alignment.CenterVertically) {
      Text(
        label,
        color = colour,
        fontSize = size,
        fontWeight = weight,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f, fill = false),
      )
      Icon(Icons.Filled.ArrowDropDown, s.change, tint = VdtColors.DarkGray, modifier = Modifier.size(14.dp))
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      DropdownMenuItem(
        text = { Text(s.none, fontSize = 13.sp, color = VdtColors.DarkGray) },
        onClick = {
          if (!selected.isEmpty) onSelect("")
          expanded = false
        },
      )
      options.forEach { option ->
        DropdownMenuItem(
          text = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
              Text(
                cropTitle(strings, option),
                fontSize = 13.sp,
                fontWeight = if (option.name ==
                  selected.name
                ) {
                  FontWeight.Bold
                } else {
                  FontWeight.Normal
                },
              )
              if (main && !option.isFallow) Text(s.family(option.family), fontSize = 11.sp, color = VdtColors.DarkGray)
            }
          },
          onClick = {
            if (option.name != selected.name) onSelect(option.name)
            expanded = false
          },
        )
      }
    }
  }
}

// ---- History, disease, nitrogen ---------------------------------------------------------------------

@Composable
private fun HistorySection(field: RcrField) {
  val strings = LocalStrings.current
  val s = strings.realisticRotation
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    SectionTitle(s.history)
    if (field.history.isEmpty()) {
      Text(s.noHistory, color = VdtColors.DarkGray, fontSize = 11.sp)
    }
    // Newest first, numbered back in time: 1 is the last crop off the field.
    field.history.forEachIndexed { i, crop ->
      Line(
        "${i + 1}.",
        if (crop.isFallow) cropTitle(strings, crop) else "${cropTitle(strings, crop)} (${s.family(crop.family)})",
      )
    }
  }
}

@Composable
private fun DiseaseSection(field: RcrField) {
  val strings = LocalStrings.current
  val s = strings.realisticRotation
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    SectionTitle(s.diseases)
    if (field.outbreaks.isEmpty()) Line(s.diseases, s.noOutbreak, VdtColors.DarkGray)
    field.outbreaks.forEach { outbreak ->
      Line(outbreak.title.ifBlank { outbreak.group }, s.severity(outbreak.severity), VdtColors.Red)
    }
    field.risk?.let { risk ->
      val behind = risk.title?.let { " ($it)" }.orEmpty()
      Line(s.riskTitle, s.risk(risk.band) + behind)
    }
    field.treatment?.let { TreatmentLines(it) }
  }
}

@Composable
private fun TreatmentLines(treatment: RcrTreatment) {
  val s = LocalStrings.current.realisticRotation
  if (treatment.fungicide > 0) Line(s.fungicide, "${s.covered(treatment.fungicide)}, ${s.untilHarvest}")
  if (treatment.nematicide > 0) {
    val left = treatment.nematicidePeriods?.let { ", " + s.periodsLeft(it) }.orEmpty()
    Line(s.nematicide, s.covered(treatment.nematicide) + left)
  }
}

@Composable
private fun NitrogenSection(field: RcrField) {
  val s = LocalStrings.current.realisticRotation
  val residue = field.residue ?: return
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    SectionTitle(s.nitrogen)
    Text(s.residue(residue.next, residue.after), color = VdtColors.TextDark, fontSize = 12.sp)
  }
}
