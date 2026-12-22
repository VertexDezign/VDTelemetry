package net.vertexdezign.vdt.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.FileKitDialogParent
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.openFileSaver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.vertexdezign.vdt.ChannelStat
import net.vertexdezign.vdt.ChannelStatsData
import net.vertexdezign.vdt.ModFormat
import net.vertexdezign.vdt.app.theme.VdtColors
import net.vertexdezign.vdt.server.DashboardSession
import net.vertexdezign.vdt.server.ServerSettings
import org.slf4j.LoggerFactory
import java.awt.Window
import java.io.File
import java.nio.file.FileAlreadyExistsException
import java.nio.file.StandardOpenOption
import java.util.Locale
import kotlin.io.path.deleteIfExists
import kotlin.io.path.isDirectory
import kotlin.io.path.name
import kotlin.io.path.outputStream

private val log = LoggerFactory.getLogger("StatusPage")

/** What the page reads off the disk, once a second: the folder checks that are not server state. */
private data class DiskStatus(
  val gameFolder: GameFolderStatus,
  val telemetryFolderExists: Boolean,
  val commandFileAgeMs: Long?,
)

/** What the diagnostics buttons last did, said under them. */
private sealed interface ReportOutcome {
  data object Copied : ReportOutcome

  data class Saved(val path: String) : ReportOutcome

  data object Failed : ReportOutcome

  /** The clipboard refused the diagnostics. */
  data object CopyFailed : ReportOutcome

  /** The name with `.zip` added is taken by a file the dialog never asked about overwriting. */
  data class Exists(val path: String) : ReportOutcome
}

/**
 * Whether the terminal can see the game, and how fresh each file from the mod is: the game folder, the
 * mod and the command file, every channel's cadence, and the connected dashboards with how each keeps
 * its screen on. Above them, the two ways to hand all of it to whoever answers a bug report.
 */
@Composable
fun StatusPage(controller: ServerController, store: SettingsStore, parent: Window?, modifier: Modifier = Modifier) {
  val strings = LocalDesktopStrings.current
  val state by controller.state.collectAsState()
  val settings by controller.settings.collectAsState()
  val stored by store.stored.collectAsState()
  val server = (state as? ServerState.Running)?.server
  val stats by remember(server) { server?.channelStats ?: MutableStateFlow(null) }.collectAsState()
  val versions by remember(server) { server?.formatVersions ?: MutableStateFlow(emptyMap()) }.collectAsState()
  val dashboards by remember(server) { server?.dashboards ?: emptyDashboards }.collectAsState()
  val now by produceState(System.currentTimeMillis()) {
    while (true) {
      delay(1_000)
      value = System.currentTimeMillis()
    }
  }
  val disk by produceState<DiskStatus?>(null, settings) {
    while (true) {
      value = withContext(Dispatchers.IO) {
        DiskStatus(
          gameFolder = GameFolderStatus.of(settings.gameDir),
          telemetryFolderExists = settings.telemetryPath.parent.isDirectory(),
          commandFileAgeMs = fileAgeMs(settings.commandPath),
        )
      }
      delay(1_000)
    }
  }

  val scope = rememberCoroutineScope()
  var outcome by remember { mutableStateOf<ReportOutcome?>(null) }
  var saving by remember { mutableStateOf(false) }
  val language = stored.window.language ?: "system (${Locale.getDefault().toLanguageTag()})"

  suspend fun diagnostics(): String = withContext(Dispatchers.IO) {
    Diagnostics.text(DiagnosticsSnapshot.capture(controller, store, language))
  }

  Column(
    modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 28.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      PageHeading(strings.statusTitle, strings.statusIntro, Modifier.weight(1f))
      ActionButton(strings.copyDiagnostics, DesktopIcons.ContentCopy, onClick = {
        scope.launch {
          outcome = if (Platform.copy(diagnostics())) ReportOutcome.Copied else ReportOutcome.CopyFailed
        }
      })
      ActionButton(
        if (saving) strings.savingBugReport else strings.saveBugReport,
        DesktopIcons.Download,
        primary = true,
        onClick = {
          if (saving) return@ActionButton
          saving = true
          scope.launch {
            try {
              saveBugReport(diagnostics(), store, controller, parent, strings.saveBugReport)?.let {
                outcome = it
              }
            } finally {
              saving = false
            }
          }
        },
      )
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      when (val shown = outcome) {
        ReportOutcome.Copied -> StatusLine(DesktopIcons.Check, VdtColors.Green, strings.copied)

        is ReportOutcome.Saved -> StatusLine(DesktopIcons.Check, VdtColors.Green, strings.bugReportSaved(shown.path))

        ReportOutcome.Failed -> StatusLine(DesktopIcons.ErrorOutline, VdtColors.Red, strings.bugReportFailed)

        ReportOutcome.CopyFailed -> StatusLine(DesktopIcons.ErrorOutline, VdtColors.Red, strings.copyFailed)

        is ReportOutcome.Exists -> StatusLine(
          DesktopIcons.ErrorOutline,
          VdtColors.Red,
          strings.bugReportExists(shown.path),
        )

        null -> Unit
      }
      Text(strings.diagnosticsPrivacy, fontSize = 12.sp, lineHeight = 18.sp, color = VdtColors.DarkGray)
    }

    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
      GameFolderCard(settings, disk?.gameFolder, Modifier.weight(1f).fillMaxHeight())
      ModCard(
        settings,
        stats,
        versions,
        now,
        folderExists = disk?.telemetryFolderExists == true,
        modifier = Modifier.weight(1f).fillMaxHeight(),
      )
      CommandsCard(settings, disk?.commandFileAgeMs, Modifier.weight(1f).fillMaxHeight())
    }
    ChannelsCard(settings, stats, versions, now)
    DashboardsCard(dashboards, now)
  }
}

private val emptyDashboards: StateFlow<List<DashboardSession>> = MutableStateFlow(emptyList())

/**
 * Asks where to save the bug report and writes it there: the outcome to show, or null when the player
 * cancelled. Every step is logged — a save dialog that does nothing visible otherwise leaves no trace.
 */
private suspend fun saveBugReport(
  diagnostics: String,
  store: SettingsStore,
  controller: ServerController,
  parent: Window?,
  title: String,
): ReportOutcome? = try {
  val chosen =
    FileKit
      .openFileSaver(
        suggestedName = BugReport.suggestedName(),
        extension = "zip",
        dialogSettings = FileKitDialogSettings(title = title, parent = parent?.let(FileKitDialogParent::awt)),
      )?.file
  if (chosen == null) {
    log.info("Bug report: cancelled")
    null
  } else {
    // Not every platform's dialog adds the extension it was given.
    val target = if (chosen.name.endsWith(".zip", ignoreCase = true)) chosen else File(chosen.path + ".zip")
    // The dialog asked about overwriting the name it was given, not about this one: that is only ever
    // created new, never truncated, even should it appear between a check and the write.
    val options =
      if (target == chosen) emptyArray() else arrayOf(StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)
    try {
      withContext(Dispatchers.IO) {
        val stream = target.toPath().outputStream(*options)
        // Opened, so the file is this attempt's — made new, or one the dialog was told to replace. A
        // half-written zip is no report, and left behind it would only block the next try at its name.
        try {
          stream.use { out ->
            BugReport.write(out, diagnostics, store.file, DesktopLogging.logFolder(controller.dataDir))
          }
        } catch (e: Exception) {
          runCatching { target.toPath().deleteIfExists() }
          throw e
        }
      }
      log.info("Bug report saved to {}", target)
      ReportOutcome.Saved(target.path)
    } catch (_: FileAlreadyExistsException) {
      log.warn("Bug report: {} already exists; not saved over it", target)
      ReportOutcome.Exists(target.path)
    }
  }
} catch (e: CancellationException) {
  throw e // the page was left, not a failure
} catch (e: Exception) {
  log.error("Could not save the bug report", e)
  ReportOutcome.Failed
}

@Composable
private fun GameFolderCard(settings: ServerSettings, status: GameFolderStatus?, modifier: Modifier = Modifier) {
  val strings = LocalDesktopStrings.current
  Card(modifier, contentPadding = PaddingValues(16.dp), spacing = 8.dp) {
    Caption(strings.cardGameFolder)
    status?.let { FolderStatusLine(it) }
    PathText(settings.gameDir.toString())
    Spacer(Modifier.weight(1f))
    ActionButton(
      strings.openFolder,
      DesktopIcons.FolderOpen,
      onClick = { Platform.openFolder(settings.gameDir) },
      enabled = status != null && status != GameFolderStatus.Missing,
    )
  }
}

@Composable
private fun ModCard(
  settings: ServerSettings,
  stats: ChannelStatsData?,
  versions: Map<String, String>,
  nowMs: Long,
  folderExists: Boolean,
  modifier: Modifier = Modifier,
) {
  val strings = LocalDesktopStrings.current
  val telemetry = stats?.channels?.firstOrNull { it.name == settings.telemetryPath.name }
  val mismatches = formatMismatches(versions).values.toSet()
  Card(modifier, contentPadding = PaddingValues(16.dp), spacing = 8.dp) {
    Caption(strings.cardMod)
    when (val status = ModStatus.of(telemetry, nowMs)) {
      is ModStatus.Writing -> {
        StatusLine(DesktopIcons.CheckCircle, VdtColors.Green, strings.modWriting)
        Detail(strings.lastWrite(status.ageMs))
      }

      is ModStatus.Idle -> {
        StatusLine(DesktopIcons.Schedule, VdtColors.DarkGray, strings.modIdle)
        Detail(strings.lastWrite(status.ageMs))
        Detail(strings.modIdleHint)
      }

      ModStatus.NotWritten -> {
        StatusLine(DesktopIcons.HourglassTop, VdtColors.DarkGray, strings.modNotWritten)
        Detail(strings.modNotWrittenHint)
      }
    }
    versions["telemetry"]?.let { Detail(strings.formatLine(it, ModFormat.expected.getValue("telemetry"))) }
    if (ModFormat.Mismatch.ModOutdated in mismatches) {
      StatusLine(DesktopIcons.Warning, VdtColors.Amber, strings.updateTheMod)
    }
    if (ModFormat.Mismatch.TerminalOutdated in mismatches) {
      StatusLine(DesktopIcons.Warning, VdtColors.Amber, strings.updateTheTerminal)
    }
    Spacer(Modifier.weight(1f))
    ActionButton(
      strings.openTelemetryFolder,
      DesktopIcons.FolderOpen,
      onClick = { Platform.openFolder(settings.telemetryPath.parent) },
      enabled = folderExists,
    )
  }
}

@Composable
private fun CommandsCard(settings: ServerSettings, ageMs: Long?, modifier: Modifier = Modifier) {
  val strings = LocalDesktopStrings.current
  Card(modifier, contentPadding = PaddingValues(16.dp), spacing = 8.dp) {
    Caption(strings.cardCommands)
    if (ageMs != null) {
      StatusLine(DesktopIcons.Check, VdtColors.Green, strings.commandsSent(ageMs))
    } else {
      StatusLine(DesktopIcons.Schedule, VdtColors.DarkGray, strings.commandsNone)
      Detail(strings.commandsNoneHint)
    }
    PathText(settings.commandPath.toString())
  }
}

private const val CHANNEL_WEIGHT = 0.34f
private const val FORMAT_WEIGHT = 0.14f
private const val EVERY_WEIGHT = 0.14f
private const val LAST_WEIGHT = 0.16f
private const val STATE_WEIGHT = 0.22f

@Composable
private fun ChannelsCard(
  settings: ServerSettings,
  stats: ChannelStatsData?,
  versions: Map<String, String>,
  nowMs: Long,
) {
  val strings = LocalDesktopStrings.current
  Card(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 16.dp), spacing = 0.dp) {
    Row(Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
      Caption(strings.channelsCaption, Modifier.weight(1f))
      Text(strings.channelsMeasured, fontSize = 12.sp, color = VdtColors.DarkGray)
    }
    val channels = stats?.channels.orEmpty()
    if (channels.isEmpty()) {
      Detail(strings.noChannels, Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
      return@Card
    }
    TableRow {
      Heading(strings.colChannel, CHANNEL_WEIGHT)
      Heading(strings.colFormat, FORMAT_WEIGHT)
      Heading(strings.colEvery, EVERY_WEIGHT)
      Heading(strings.colLastWrite, LAST_WEIGHT)
      Heading(strings.colState, STATE_WEIGHT)
    }
    val telemetryFile = settings.telemetryPath.name
    channels.forEach { channel ->
      HorizontalDivider(color = VdtColors.TrackGray)
      ChannelRow(channel, formatKey(channel.name, telemetryFile)?.let { key -> key to versions[key] }, nowMs)
    }
  }
}

@Composable
private fun ChannelRow(channel: ChannelStat, format: Pair<String, String?>?, nowMs: Long) {
  val strings = LocalDesktopStrings.current
  TableRow {
    Box(Modifier.weight(CHANNEL_WEIGHT)) {
      Text(
        channel.name,
        fontFamily = FontFamily.Monospace,
        fontSize = 13.sp,
        color = VdtColors.TextDark,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Box(Modifier.weight(FORMAT_WEIGHT)) {
      val (key, version) = format ?: (null to null)
      when {
        key == null || version == null -> {
          Plain("\u2014")
        }

        ModFormat.check(key, version) != null -> {
          Marked(DesktopIcons.Warning, VdtColors.Amber, "$version / ${ModFormat.expected[key]}")
        }

        else -> {
          Plain(version)
        }
      }
    }
    Box(Modifier.weight(EVERY_WEIGHT)) {
      Plain(channel.meanIntervalMs?.let { strings.interval(it.toLong()) } ?: "\u2014")
    }
    Box(Modifier.weight(LAST_WEIGHT)) {
      Plain(channel.lastWriteEpochMs?.let { strings.ago((nowMs - it).coerceAtLeast(0)) } ?: "\u2014")
    }
    Box(Modifier.weight(STATE_WEIGHT)) {
      when (channel.health(nowMs)) {
        ChannelHealth.Live -> Marked(DesktopIcons.CheckCircle, VdtColors.Green, strings.healthLive)
        ChannelHealth.Quiet -> Marked(DesktopIcons.Schedule, VdtColors.DarkGray, strings.healthQuiet)
        ChannelHealth.NotWritten -> Marked(DesktopIcons.DoNotDisturbOn, VdtColors.DarkGray, strings.healthNotWritten)
      }
    }
  }
}

private const val BROWSER_WEIGHT = 0.28f
private const val ADDRESS_WEIGHT = 0.22f
private const val CONNECTED_WEIGHT = 0.16f
private const val SCREEN_WEIGHT = 0.34f

@Composable
private fun DashboardsCard(dashboards: List<DashboardSession>, nowMs: Long) {
  val strings = LocalDesktopStrings.current
  Card(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 16.dp), spacing = 0.dp) {
    Caption(strings.dashboardsCaption, Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp))
    if (dashboards.isEmpty()) {
      Detail(strings.noDashboards, Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
      return@Card
    }
    TableRow {
      Heading(strings.colBrowser, BROWSER_WEIGHT)
      Heading(strings.colAddress, ADDRESS_WEIGHT)
      Heading(strings.colConnected, CONNECTED_WEIGHT)
      Heading(strings.colScreen, SCREEN_WEIGHT)
    }
    dashboards.forEach { dashboard ->
      HorizontalDivider(color = VdtColors.TrackGray)
      DashboardRow(dashboard, nowMs)
    }
  }
}

@Composable
private fun DashboardRow(dashboard: DashboardSession, nowMs: Long) {
  val strings = LocalDesktopStrings.current
  TableRow {
    Box(Modifier.weight(BROWSER_WEIGHT)) { Plain(dashboard.browser ?: strings.unknownBrowser, bold = true) }
    Box(Modifier.weight(ADDRESS_WEIGHT)) {
      if (isLoopback(dashboard.address)) Plain(strings.thisPc) else Plain(dashboard.address, mono = true)
    }
    Box(Modifier.weight(CONNECTED_WEIGHT)) {
      Plain(strings.duration((nowMs - dashboard.connectedAtEpochMs).coerceAtLeast(0)))
    }
    Column(Modifier.weight(SCREEN_WEIGHT), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      when (ScreenOn.of(dashboard.wakeLock)) {
        ScreenOn.NotReported -> Marked(DesktopIcons.HourglassTop, VdtColors.DarkGray, strings.screenNotReported)

        ScreenOn.Off -> Marked(DesktopIcons.DoNotDisturbOn, VdtColors.DarkGray, strings.screenOff)

        ScreenOn.Held -> Marked(DesktopIcons.CheckCircle, VdtColors.Green, strings.screenHeld)

        ScreenOn.VideoPlaying -> Marked(DesktopIcons.Check, VdtColors.DarkGray, strings.screenVideo)

        ScreenOn.VideoMuted -> Marked(DesktopIcons.Warning, VdtColors.Amber, strings.screenVideoMuted)

        ScreenOn.NotHeld -> {
          Marked(DesktopIcons.ErrorOutline, VdtColors.Red, strings.screenNotHeld)
          dashboard.wakeLock?.error?.let { Text(it, fontSize = 11.sp, color = VdtColors.DarkGray, maxLines = 2) }
        }
      }
    }
  }
}

// --- The page's small pieces ---------------------------------------------------------------------

@Composable
private fun TableRow(content: @Composable RowScope.() -> Unit) {
  Row(
    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 9.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    content = content,
  )
}

@Composable
private fun RowScope.Heading(text: String, weight: Float) {
  Caption(text, Modifier.weight(weight))
}

@Composable
private fun Plain(text: String, mono: Boolean = false, bold: Boolean = false) {
  Text(
    text,
    fontSize = 13.sp,
    fontFamily = if (mono) FontFamily.Monospace else null,
    fontWeight = if (bold) FontWeight.SemiBold else null,
    color = VdtColors.TextDark,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
  )
}

/** A table cell's state: an icon and a word, the colour only reinforcing them. */
@Composable
private fun Marked(icon: ImageVector, tint: Color, text: String) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = tint, maxLines = 1)
  }
}

@Composable
private fun Detail(text: String, modifier: Modifier = Modifier) {
  Text(text, modifier, fontSize = 13.sp, lineHeight = 19.sp, color = VdtColors.TextDark)
}

@Composable
private fun PathText(path: String) {
  Text(path, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 18.sp, color = VdtColors.DarkGray)
}
