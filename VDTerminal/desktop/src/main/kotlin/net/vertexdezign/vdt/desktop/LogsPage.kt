package net.vertexdezign.vdt.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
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
  val query = rememberTextFieldState()
  val text = query.text.toString()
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
      Segmented(
        options = listOf(
          LevelFilter.All to strings.levelAll,
          LevelFilter.Warnings to strings.levelWarnings,
          LevelFilter.Errors to strings.levelErrors,
        ),
        selected = filter,
        onSelect = { filter = it },
      )
      FilterField(query, Modifier.weight(1f).widthIn(min = 220.dp))
      Row(
        // toggleable, not selectable: a checkbox is read out as ticked or not, rather than selected.
        Modifier.toggleable(value = follow, role = Role.Checkbox, onValueChange = { follow = it }),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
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

/**
 * The text filter, as tall as the switch beside it. Not Material's text field: that one is made for a
 * label floating inside it, and squeezed to a button's height it cuts its own text off.
 */
@Composable
private fun FilterField(query: TextFieldState, modifier: Modifier = Modifier) {
  val strings = LocalDesktopStrings.current
  val shape = RoundedCornerShape(6.dp)
  val interactions = remember { MutableInteractionSource() }
  val focused by interactions.collectIsFocusedAsState()
  BasicTextField(
    state = query,
    // The placeholder goes with the first letter; the name stays for a screen reader.
    modifier = modifier.semantics { contentDescription = strings.filterLines },
    lineLimits = TextFieldLineLimits.SingleLine,
    textStyle = LocalTextStyle.current.merge(TextStyle(fontSize = 13.sp, color = VdtColors.TextDark)),
    cursorBrush = SolidColor(VdtColors.TextDark),
    interactionSource = interactions,
    decorator = { input ->
      Row(
        Modifier
          .fillMaxWidth()
          .height(36.dp)
          .clip(shape)
          .background(VdtColors.Surface)
          .border(if (focused) 2.dp else 1.dp, if (focused) VdtColors.Green else VdtColors.PanelBorder, shape)
          .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          DesktopIcons.Search,
          contentDescription = null,
          tint = VdtColors.DarkGray,
          modifier = Modifier.size(16.dp),
        )
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
          if (query.text.isEmpty()) {
            Text(
              strings.filterLines,
              fontSize = 13.sp,
              color = VdtColors.DarkGray,
              maxLines = 1,
            )
          }
          input()
        }
      }
    },
  )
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
