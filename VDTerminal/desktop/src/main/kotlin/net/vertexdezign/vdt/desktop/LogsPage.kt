package net.vertexdezign.vdt.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.qos.logback.classic.Level
import net.vertexdezign.vdt.app.theme.VdtColors
import java.nio.file.Path
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** How many lines the window keeps; the file keeps more. Matches [LogBuffer]'s default. */
private const val WINDOW_CAPACITY = 5000

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm:ss.SSS").withZone(ZoneId.systemDefault())

/** Which lines to show, by level. */
enum class LevelFilter(val minimum: Level) { All(Level.TRACE), Warnings(Level.WARN), Errors(Level.ERROR) }

/** The lines [filter] and [text] let through. Text matches the message and the logger, ignoring case. */
internal fun List<LogLine>.filtered(filter: LevelFilter, text: String): List<LogLine> = filter { line ->
  line.level.isGreaterOrEqual(filter.minimum) &&
    (text.isBlank() || line.message.contains(text, ignoreCase = true) || line.logger.contains(text, ignoreCase = true))
}

/** One line as plain text, the way it is copied: the same shape as the log file. */
internal fun LogLine.asText(): String = "${timeFormat.format(time)} ${level.toString().padEnd(5)} $logger - $message"

/** What the server is saying, in the window: everything the console window used to show. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogsPage(log: LogBuffer, logFolder: Path, modifier: Modifier = Modifier) {
  val strings = LocalDesktopStrings.current
  val version by log.version.collectAsState()
  var filter by rememberSaveable { mutableStateOf(LevelFilter.All) }
  var text by rememberSaveable { mutableStateOf("") }
  var follow by rememberSaveable { mutableStateOf(true) }
  val all = remember(version) { log.snapshot() }
  val shown = remember(all, filter, text) { all.filtered(filter, text) }
  val listState = rememberLazyListState()

  // Keyed by the newest line too: once the window holds its full count, a new line replaces the oldest
  // and the size stays the same.
  LaunchedEffect(shown.size, shown.lastOrNull()?.seq, follow) {
    if (follow && shown.isNotEmpty()) listState.scrollToItem(shown.lastIndex)
  }

  Column(
    modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 28.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    FlowRow(
      Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      itemVerticalAlignment = Alignment.Bottom,
    ) {
      PageHeading(strings.logsTitle, strings.logsIntro, Modifier.weight(1f).widthIn(min = 280.dp))
      ActionButton(strings.openLogFolder, DesktopIcons.FolderOpen, onClick = { Platform.openOwnFolder(logFolder) })
      ActionButton(strings.copyLog, DesktopIcons.ContentCopy, onClick = {
        Platform.copy(shown.joinToString("\n") { it.asText() })
      })
    }

    FlowRow(
      Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      itemVerticalAlignment = Alignment.CenterVertically,
    ) {
      LevelSwitch(filter, onFilter = { filter = it })
      OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        placeholder = { Text(strings.filterLines, fontSize = 13.sp) },
        leadingIcon = { Icon(DesktopIcons.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
        singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
        colors = OutlinedTextFieldDefaults.colors(
          focusedContainerColor = VdtColors.Surface,
          unfocusedContainerColor = VdtColors.Surface,
          unfocusedBorderColor = VdtColors.PanelBorder,
        ),
        modifier = Modifier.weight(1f).widthIn(min = 220.dp),
      )
      Row(
        // toggleable, not selectable: a checkbox is read out as ticked or not, rather than selected.
        Modifier.toggleable(value = follow, role = Role.Checkbox, onValueChange = { follow = it }),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Checkbox(
          checked = follow,
          onCheckedChange = null,
          colors = CheckboxDefaults.colors(checkedColor = VdtColors.Green, checkmarkColor = VdtColors.OnFill),
        )
        Text(strings.followNewLines, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = VdtColors.TextDark)
      }
    }

    val shape = RoundedCornerShape(10.dp)
    SelectionContainer(
      Modifier
        .weight(1f)
        .fillMaxWidth()
        .clip(shape)
        .background(VdtColors.Surface)
        .border(1.dp, VdtColors.PanelBorder, shape),
    ) {
      LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().horizontalScroll(rememberScrollState()).padding(vertical = 10.dp),
      ) {
        items(shown, key = { it.seq }) { line -> LogRow(line) }
      }
    }

    Text(strings.logCount(shown.size, all.size, WINDOW_CAPACITY), fontSize = 12.sp, color = VdtColors.DarkGray)
  }
}

/** All / Warnings / Errors. The chosen one is dark and bold, not merely another colour. */
@Composable
private fun LevelSwitch(filter: LevelFilter, onFilter: (LevelFilter) -> Unit) {
  val strings = LocalDesktopStrings.current
  val shape = RoundedCornerShape(6.dp)
  Row(Modifier.clip(shape).border(1.dp, VdtColors.PanelBorder, shape).background(VdtColors.Surface).selectableGroup()) {
    LevelFilter.entries.forEach { option ->
      val selected = option == filter
      val label =
        when (option) {
          LevelFilter.All -> strings.levelAll
          LevelFilter.Warnings -> strings.levelWarnings
          LevelFilter.Errors -> strings.levelErrors
        }
      Text(
        label,
        fontSize = 13.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        color = if (selected) VdtColors.Surface else VdtColors.TextDark,
        modifier = Modifier
          .height(36.dp)
          .background(if (selected) VdtColors.TextDark else VdtColors.Surface)
          .selectable(selected = selected, role = Role.RadioButton, onClick = { onFilter(option) })
          .padding(horizontal = 14.dp, vertical = 9.dp),
      )
    }
  }
}

/**
 * One line. A warning or an error says so in its level word, set bold — the colour only reinforces
 * it (the design rules: hue never carries a state on its own).
 */
@Composable
private fun LogRow(line: LogLine) {
  val levelColor =
    when {
      line.level.isGreaterOrEqual(Level.ERROR) -> VdtColors.Red
      line.level.isGreaterOrEqual(Level.WARN) -> VdtColors.Amber
      else -> VdtColors.DarkGray
    }
  val loud = line.level.isGreaterOrEqual(Level.WARN)
  Row(Modifier.padding(horizontal = 16.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(timeFormat.format(line.time), fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = VdtColors.DarkGray)
    Text(
      line.level.toString().padEnd(5),
      fontFamily = FontFamily.Monospace,
      fontSize = 12.sp,
      fontWeight = if (loud) FontWeight.Bold else FontWeight.Normal,
      color = levelColor,
    )
    Text(line.logger, fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = VdtColors.DarkGray)
    Text(
      line.message,
      fontFamily = FontFamily.Monospace,
      fontSize = 12.sp,
      fontWeight = if (loud) FontWeight.Medium else FontWeight.Normal,
      color = VdtColors.TextDark,
      softWrap = false,
    )
  }
}
