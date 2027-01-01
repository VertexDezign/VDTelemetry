package net.vertexdezign.vdt.desktop

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.LoggerContext
import net.vertexdezign.vdt.ChannelStatsData
import net.vertexdezign.vdt.ModFormat
import net.vertexdezign.vdt.WakeLockRoute
import net.vertexdezign.vdt.server.DashboardSession
import net.vertexdezign.vdt.server.EnvVar
import net.vertexdezign.vdt.server.Environment
import net.vertexdezign.vdt.server.ServerAddresses
import net.vertexdezign.vdt.server.ServerSettings
import net.vertexdezign.vdt.server.TerminalVersion
import org.slf4j.LoggerFactory
import java.io.OutputStream
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.name
import kotlin.io.path.readText

/**
 * Everything the diagnostics text says, captured at one moment — so the text itself is a pure function
 * of it and can be tested without a server.
 */
data class DiagnosticsSnapshot(
  val nowMs: Long,
  val version: String?,
  val os: String,
  val java: String,
  val desktop: String?,
  val trayAvailable: Boolean,
  val language: String,
  val logLevel: String?,
  val settings: ServerSettings,
  val settingsFile: Path,
  /** The `VDT_*` variables that are set — names only; their values are already in [settings]. */
  val envSet: List<String>,
  val server: String,
  val addresses: ServerAddresses?,
  val gameFolder: GameFolderStatus,
  val commandFileAgeMs: Long?,
  val formatVersions: Map<String, String>,
  val channels: ChannelStatsData?,
  val dashboards: List<DashboardSession>,
) {
  companion object {
    /** The live values, now. Reads a few files, so not on the UI thread. */
    fun capture(
      controller: ServerController,
      store: SettingsStore,
      language: String,
      environment: Environment = System::getenv,
    ): DiagnosticsSnapshot {
      val settings = controller.settings.value
      val state = controller.state.value
      val server = (state as? ServerState.Running)?.server
      return DiagnosticsSnapshot(
        nowMs = System.currentTimeMillis(),
        version = TerminalVersion.raw,
        os = "${System.getProperty("os.name")} ${System.getProperty("os.version")} (${System.getProperty("os.arch")})",
        java = "${System.getProperty("java.runtime.version")} (${System.getProperty("java.vendor")})",
        desktop = environment("XDG_CURRENT_DESKTOP")?.takeIf { it.isNotBlank() },
        trayAvailable = Platform.trayAvailable(),
        language = language,
        logLevel = runCatching {
          (LoggerFactory.getILoggerFactory() as LoggerContext).getLogger(Logger.ROOT_LOGGER_NAME).level?.toString()
        }.getOrNull(),
        settings = settings,
        settingsFile = store.file,
        envSet = ENV_VARS.filter { !environment(it).isNullOrBlank() },
        server = when (state) {
          is ServerState.Running -> "running"
          ServerState.Starting -> "starting"
          ServerState.Stopped -> "stopped"
          is ServerState.Failed -> "failed: ${state.reason}"
        },
        addresses = server?.addresses?.value,
        gameFolder = GameFolderStatus.of(settings.gameDir),
        commandFileAgeMs = fileAgeMs(settings.commandPath),
        formatVersions = server?.formatVersions?.value.orEmpty(),
        channels = server?.channelStats?.value,
        dashboards = server?.dashboards?.value.orEmpty(),
      )
    }

    private val ENV_VARS =
      listOf(
        EnvVar.PORT,
        EnvVar.HTTPS_PORT,
        EnvVar.GAME_DIR,
        EnvVar.FILE,
        EnvVar.COMMAND_FILE,
        EnvVar.DATA_DIR,
        EnvVar.DEBOUNCE_MS,
        EnvVar.UPDATE_CHECK,
        EnvVar.LOG_LEVEL,
      )
  }
}

/**
 * The text a player pastes into a bug report: what runs where, what the terminal sees, and what it is
 * connected to.
 *
 * Always English, whatever the window's language — it is read by whoever answers the report. The home
 * folder is written `~`, which keeps the player's account name out of a public issue; what remains is
 * folder paths and this PC's LAN addresses, which the page says before anything is copied or saved.
 */
object Diagnostics {
  private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss xxx")

  fun text(
    s: DiagnosticsSnapshot,
    home: String? = System.getProperty("user.home"),
    zone: ZoneId = ZoneId.systemDefault(),
  ): String {
    fun p(path: Path): String = tidy(path.toString(), home)
    val out = StringBuilder()
    fun line(text: String = "") = out.append(text).append('\n')

    line("VDTerminal diagnostics, ${stamp.format(Instant.ofEpochMilli(s.nowMs).atZone(zone))}")
    line()
    line("Version:        ${s.version ?: "development build"}")
    line("OS:             ${s.os}")
    line("Java:           ${s.java}")
    s.desktop?.let { line("Desktop:        $it") }
    line("Tray:           ${if (s.trayAvailable) "available" else "none found"}")
    line("Language:       ${s.language}")
    line("Log detail:     ${s.logLevel ?: "unknown"}")
    line()
    line("Server:         ${s.server}")
    s.addresses?.let { a ->
      line("Port:           ${a.port}, secure ${a.securePort ?: "off"}")
      line("Addresses:      ${(listOf(a.local) + a.lan + a.secure).joinToString(", ")}")
    }
    line()
    line("Settings file:  ${p(s.settingsFile)}${if (s.settingsFile.exists()) "" else " (not written yet)"}")
    line("Data folder:    ${p(s.settings.dataDir)}")
    line("Env variables:  ${s.envSet.ifEmpty { listOf("none") }.joinToString(", ")}")
    line("Game folder:    ${p(s.settings.gameDir)}")
    line("                ${describe(s.gameFolder)}")
    if (s.settings.gameDirCandidates.isNotEmpty()) {
      line("Looked in:")
      s.settings.gameDirCandidates.forEach { line("  ${if (it.isDirectory()) "found  " else "missing"} ${p(it)}") }
    }
    line("Telemetry file: ${p(s.settings.telemetryPath)}")
    line("Command file:   ${p(s.settings.commandPath)}")
    line("                ${s.commandFileAgeMs?.let { "written ${age(it)} ago" } ?: "not present"}")
    line("Debounce:       ${s.settings.debounceMs} ms")
    line("Update check:   ${if (s.settings.updateCheck) "on" else "off"}")
    line()
    line("Channels (format; writes this session; mean interval; last write)")
    val channels = s.channels?.channels.orEmpty()
    if (channels.isEmpty()) line("  none")
    val telemetryFile = s.settings.telemetryPath.name
    val nowMs = s.channels?.serverNowEpochMs ?: s.nowMs
    channels.forEach { c ->
      val key = formatKey(c.name, telemetryFile)
      val version = key?.let { s.formatVersions[it] }
      val format =
        when {
          version == null -> "-"
          else -> version + mismatchNote(key, version)
        }
      val every = c.meanIntervalMs?.let { "every ${age(it.toLong())}" } ?: "-"
      val last = c.lastWriteEpochMs?.let { "${age((nowMs - it).coerceAtLeast(0))} ago" } ?: "never"
      line("  ${c.name.padEnd(32)} ${format.padEnd(24)} ${c.writes.toString().padStart(6)}  ${every.padEnd(14)} $last")
    }
    line()
    line("Dashboards (${s.dashboards.size})")
    s.dashboards.forEach { d ->
      val since = age((s.nowMs - d.connectedAtEpochMs).coerceAtLeast(0))
      line("  ${d.address}  ${d.browser ?: "unknown browser"}  connected $since  screen: ${screen(d)}")
    }
    // Over the whole text too, not only the paths it formats: an error message (the server's failure,
    // a browser's) can carry a path of its own.
    return HomeRedaction(home).apply(out.toString())
  }

  /** [path] with the home folder written `~`, so the account name stays out of a public report. */
  internal fun tidy(path: String, home: String?): String = HomeRedaction(home).apply(path)

  private fun mismatchNote(key: String, version: String): String = when (ModFormat.check(key, version)) {
    ModFormat.Mismatch.ModOutdated -> " (reads ${ModFormat.expected[key]}: mod outdated)"
    ModFormat.Mismatch.TerminalOutdated -> " (reads ${ModFormat.expected[key]}: terminal outdated)"
    null -> ""
  }

  private fun describe(status: GameFolderStatus): String = when (status) {
    GameFolderStatus.Missing -> "no such folder"
    GameFolderStatus.NotAProfile -> "no modSettings in it"
    GameFolderStatus.NoTelemetryYet -> "profile, but no telemetry file"
    is GameFolderStatus.Written -> "telemetry written ${age(status.ageMs)} ago"
  }

  private fun screen(d: DashboardSession): String {
    if (d.isStreamDeck) return "not needed"
    val report = d.wakeLock ?: return "not reported"
    val route = if (report.route == WakeLockRoute.ScreenApi) "screen API" else "video"
    val state =
      when (ScreenOn.of(report)) {
        ScreenOn.NotReported -> "not reported"
        ScreenOn.Off -> "switched off"
        ScreenOn.Held -> "held"
        ScreenOn.VideoPlaying -> "playing"
        ScreenOn.VideoMuted -> "playing muted"
        ScreenOn.NotHeld -> "not held" + (report.error?.let { ": $it" } ?: "")
      }
    return "$route, $state"
  }

  /** A duration the way the report reads it: `120 ms`, `4.2 s`, `3 min`, `2 h`. */
  internal fun age(ms: Long): String = when {
    ms < 1_000 -> "$ms ms"
    ms < 60_000 -> "%.1f s".format(java.util.Locale.ROOT, ms / 1000.0)
    ms < 3_600_000 -> "${ms / 60_000} min"
    else -> "${ms / 3_600_000} h"
  }
}

/**
 * The zip "Save bug report" writes: the diagnostics text, `settings.yml` as it is on disk, and the two
 * newest log files (the current one and the one rolled before it — up to 10 MB, a few hundred KB
 * zipped). The older rolled logs stay out; whatever went wrong is almost always in the newest.
 */
object BugReport {
  /** The log files that go in, newest first. */
  internal fun logFiles(logFolder: Path): List<Path> =
    listOf("vdterminal.log", "vdterminal.1.log").map(logFolder::resolve).filter { it.exists() }

  /**
   * The settings file and the logs go in with the home folder written `~`, like the diagnostics: both
   * carry paths (the game folder, the telemetry file), and a path under the home folder names the
   * account.
   */
  fun write(
    out: OutputStream,
    diagnostics: String,
    settingsFile: Path,
    logFolder: Path,
    home: String? = System.getProperty("user.home"),
  ) {
    val redaction = HomeRedaction(home)
    ZipOutputStream(out).use { zip ->
      zip.putNextEntry(ZipEntry("diagnostics.txt"))
      zip.write(diagnostics.toByteArray(Charsets.UTF_8))
      zip.closeEntry()
      val files = listOf(settingsFile).filter { it.exists() } + logFiles(logFolder)
      files.forEach { file ->
        val name = if (file == settingsFile) file.name else "logs/${file.name}"
        zip.putNextEntry(ZipEntry(name))
        // Whole, a few MB at most (the log rolls at 5): a line-wise copy would change its line ends.
        zip.write(redaction.apply(file.readText(Charsets.UTF_8)).toByteArray(Charsets.UTF_8))
        zip.closeEntry()
      }
    }
  }

  /** A name for the zip, with the moment in it so two reports don't overwrite each other. */
  fun suggestedName(nowMs: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String =
    "vdterminal-report-" +
      DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").format(Instant.ofEpochMilli(nowMs).atZone(zone))
}

/**
 * Writes the home folder `~` wherever it stands in a text — a path in a log line, in `settings.yml` —
 * but only where it ends: `/home/bob` is no prefix of `/home/bobby`. Case is ignored, as Windows
 * ignores it; a Windows path is matched with forward slashes too, and with the doubled backslashes a
 * quoted YAML string escapes it with. Best effort: the account name written some other way stays.
 */
internal class HomeRedaction(home: String?) {
  private val patterns =
    home
      ?.trimEnd('/', '\\')
      ?.takeIf { it.isNotEmpty() }
      ?.let { root ->
        // Either separator (a hand-edited `C:/Users/you` works on Windows too), each also doubled.
        listOf(root, root.replace('\\', '/'), root.replace('/', '\\'))
          .flatMap { listOf(it, it.replace("\\", "\\\\")) }
          .distinct()
      }
      ?.map { Regex(Regex.escape(it) + "(?![\\w.-])", RegexOption.IGNORE_CASE) }
      .orEmpty()

  fun apply(text: String): String = patterns.fold(text) { acc, regex -> regex.replace(acc, "~") }
}
