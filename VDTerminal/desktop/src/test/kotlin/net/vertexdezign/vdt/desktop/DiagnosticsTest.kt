package net.vertexdezign.vdt.desktop

import net.vertexdezign.vdt.ChannelStat
import net.vertexdezign.vdt.ChannelStatsData
import net.vertexdezign.vdt.ModFormat
import net.vertexdezign.vdt.WakeLockReport
import net.vertexdezign.vdt.WakeLockRoute
import net.vertexdezign.vdt.server.DashboardSession
import net.vertexdezign.vdt.server.ServerAddresses
import net.vertexdezign.vdt.server.ServerSettings
import java.io.ByteArrayOutputStream
import java.nio.file.Path
import java.time.ZoneOffset
import java.util.zip.ZipInputStream
import kotlin.io.path.createDirectories
import kotlin.io.path.createTempDirectory
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class DiagnosticsTest {
  // As the platform writes it, so the tilde test holds on Windows too.
  private val home = Path.of("/home/you").toString()
  private val sep = java.io.File.separator
  private val gameDir = Path.of("/home/you/.local/share/FarmingSimulator2025")
  private val telemetry = gameDir.resolve("modSettings/FS25_vdTelemetry/telemetry/vdTelemetry.json")

  private val settings =
    ServerSettings(
      port = 3001,
      httpsPort = 3443,
      gameDir = gameDir,
      telemetryPath = telemetry,
      commandPath = gameDir.resolve("modSettings/FS25_vdTelemetry/commands/commands.xml"),
      dataDir = Path.of("/home/you/.local/share/VDTerminal"),
      debounceMs = 40,
      updateCheck = true,
    )

  private val now = 1_765_000_000_000L

  private fun snapshot() = DiagnosticsSnapshot(
    nowMs = now,
    version = "1.4.0",
    os = "Linux 7.3 (amd64)",
    java = "25.0.1 (Eclipse Adoptium)",
    desktop = "Hyprland",
    trayAvailable = true,
    language = "de",
    logLevel = "INFO",
    settings = settings,
    settingsFile = settings.dataDir.resolve("settings.yml"),
    envSet = listOf("VDT_PORT"),
    server = "running",
    addresses = ServerAddresses.of(3001, 3443, listOf("192.168.1.10")),
    gameFolder = GameFolderStatus.Written(400),
    commandFileAgeMs = null,
    formatVersions = mapOf("telemetry" to (ModFormat.expected.getValue("telemetry") - 1).toString()),
    channels =
    ChannelStatsData(
      serverNowEpochMs = now,
      channels = listOf(
        ChannelStat("vdTelemetry.json", 12, now - 100, 100, 100.0, 90, 110),
        ChannelStat("map.json", 0),
      ),
    ),
    dashboards =
    listOf(
      DashboardSession(
        id = 1,
        address = "192.168.1.20",
        browser = "Chrome 143 on Android",
        connectedAtEpochMs = now - 180_000,
        wakeLock = WakeLockReport(WakeLockRoute.ScreenApi, wanted = true, held = false, error = "NotAllowedError"),
      ),
    ),
  )

  @Test
  fun `the text says what runs, where it looks, and what it sees`() {
    val text = Diagnostics.text(snapshot(), home = home, zone = ZoneOffset.UTC)
    assertContains(text, "Version:        1.4.0")
    assertContains(text, "Env variables:  VDT_PORT")
    assertContains(text, "Game folder:    ~$sep.local")
    assertContains(text, "telemetry written 400 ms ago")
    assertContains(text, "commands.xml")
    assertContains(text, "not present")
    assertContains(text, "http://192.168.1.10:3001/")
    assertContains(text, "mod outdated")
    assertContains(text, "map.json")
    assertContains(text, "never")
    assertContains(text, "Dashboards (1)")
    assertContains(text, "Chrome 143 on Android  connected 3 min  screen: screen API, not held: NotAllowedError")
  }

  @Test
  fun `the home folder becomes a tilde, and only at a folder boundary`() {
    assertEquals("~/x", Diagnostics.tidy("/home/you/x", "/home/you"))
    assertEquals("~/x", Diagnostics.tidy("/home/you/x", "/home/you/"))
    assertEquals("~", Diagnostics.tidy("/home/you", "/home/you"))
    assertEquals("/home/young/x", Diagnostics.tidy("/home/young/x", "/home/you"))
    assertEquals("~\\Documents", Diagnostics.tidy("C:\\Users\\you\\Documents", "C:\\Users\\you"))
    assertEquals("/x", Diagnostics.tidy("/x", null))
    // A Windows path written with forward slashes, and the home inside a longer message.
    assertEquals("~/Documents", Diagnostics.tidy("C:/Users/you/Documents", "C:\\Users\\you"))
    assertEquals(
      "Could not read ~\\x.p12: denied",
      HomeRedaction("C:\\Users\\you").apply("Could not read C:\\Users\\you\\x.p12: denied"),
    )
    assertFalse(Diagnostics.text(snapshot(), home = home, zone = ZoneOffset.UTC).contains(home))
  }

  @Test
  fun `the bug report holds the text, the settings and the two newest logs`() {
    val dir = createTempDirectory("bugreport")
    val settingsFile = dir.resolve("settings.yml").apply { writeText("port: 3001\n") }
    val logs = dir.resolve("logs").createDirectories()
    listOf("vdterminal.log", "vdterminal.1.log", "vdterminal.2.log").forEach { logs.resolve(it).writeText(it) }

    val out = ByteArrayOutputStream()
    BugReport.write(out, "diagnostics", settingsFile, logs)

    val entries = mutableMapOf<String, String>()
    ZipInputStream(out.toByteArray().inputStream()).use { zip ->
      generateSequence { zip.nextEntry }.forEach { entries[it.name] = zip.readBytes().decodeToString() }
    }
    assertEquals(
      mapOf(
        "diagnostics.txt" to "diagnostics",
        "settings.yml" to "port: 3001\n",
        "logs/vdterminal.log" to "vdterminal.log",
        "logs/vdterminal.1.log" to "vdterminal.1.log",
      ),
      entries,
    )
  }

  @Test
  fun `the settings and the logs go in with the home folder written as a tilde`() {
    val dir = createTempDirectory("bugreport")
    val settingsFile =
      dir.resolve("settings.yml").apply { writeText("gameDir: \"C:\\\\Users\\\\you\\\\Documents\"\n") }
    val logs = dir.resolve("logs").createDirectories()
    logs.resolve("vdterminal.log").writeText("Watching c:\\users\\you\\x\r\nkept: C:\\Users\\young\r\n")

    val out = ByteArrayOutputStream()
    BugReport.write(out, "diagnostics", settingsFile, logs, home = "C:\\Users\\you")

    val entries = mutableMapOf<String, String>()
    ZipInputStream(out.toByteArray().inputStream()).use { zip ->
      generateSequence { zip.nextEntry }.forEach { entries[it.name] = zip.readBytes().decodeToString() }
    }
    assertEquals("gameDir: \"~\\\\Documents\"\n", entries["settings.yml"])
    assertEquals("Watching ~\\x\r\nkept: C:\\Users\\young\r\n", entries["logs/vdterminal.log"])
  }

  @Test
  fun `the report's name carries the moment`() {
    assertEquals("vdterminal-report-20251206-055320", BugReport.suggestedName(1_765_000_400_000L, ZoneOffset.UTC))
  }
}
