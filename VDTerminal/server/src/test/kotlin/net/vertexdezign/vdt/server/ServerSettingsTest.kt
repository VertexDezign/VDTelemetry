package net.vertexdezign.vdt.server

import kotlin.io.path.Path
import kotlin.io.path.createTempDirectory
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Environment over `settings.yml` over the defaults, setting by setting. */
class ServerSettingsTest {
  private val dataDir = Path("/data")
  private val noEnvironment: Environment = { null }

  private fun environment(vararg pairs: Pair<String, String>): Environment = pairs.toMap()::get

  @Test
  fun nothingSetIsTheDefaults() {
    val settings = ServerSettings.resolve(StoredSettings(), dataDir, noEnvironment)
    assertEquals(3001, settings.port)
    assertEquals(3443, settings.httpsPort)
    assertEquals(Config.probedGameDir(noEnvironment), settings.gameDir)
    assertTrue(settings.updateCheck)
  }

  @Test
  fun theFileOverridesTheDefaults() {
    val stored = StoredSettings(gameDir = "/games/FS25", port = 4001, httpsPort = 4443, updateCheck = false)
    val settings = ServerSettings.resolve(stored, dataDir, noEnvironment)
    assertEquals(4001, settings.port)
    assertEquals(4443, settings.httpsPort)
    assertEquals(Path("/games/FS25"), settings.gameDir)
    assertFalse(settings.updateCheck)
    // Every path the server reads follows the chosen game folder.
    assertEquals(Path("/games/FS25/modSettings/FS25_vdTelemetry/telemetry/vdTelemetry.json"), settings.telemetryPath)
    assertEquals(Path("/games/FS25/modSettings/FS25_vdTelemetry/commands/commands.xml"), settings.commandPath)
  }

  @Test
  fun theEnvironmentOverridesTheFile() {
    val stored = StoredSettings(gameDir = "/games/FS25", port = 4001, httpsPort = 4443, updateCheck = true)
    val environment =
      environment(
        EnvVar.GAME_DIR to "/elsewhere/FS25",
        EnvVar.PORT to "5001",
        EnvVar.HTTPS_PORT to "0",
        EnvVar.UPDATE_CHECK to "off",
      )
    val settings = ServerSettings.resolve(stored, dataDir, environment)
    assertEquals(5001, settings.port)
    assertNull(settings.httpsPort, "0 switches the HTTPS listener off")
    assertEquals(Path("/elsewhere/FS25"), settings.gameDir)
    assertFalse(settings.updateCheck)
  }

  @Test
  fun aStoredZeroSwitchesHttpsOffAndABlankVariableCountsAsUnset() {
    val stored = StoredSettings(httpsPort = 0, port = 4001)
    val settings = ServerSettings.resolve(stored, dataDir, environment(EnvVar.PORT to " "))
    assertNull(settings.httpsPort)
    assertEquals(4001, settings.port)
  }

  @Test
  fun vdtFileStillOverridesTheTelemetryFileAlone() {
    val stored = StoredSettings(gameDir = "/games/FS25")
    val settings = ServerSettings.resolve(
      stored,
      dataDir,
      environment(EnvVar.FILE to "/tmp/telemetry/vdTelemetry.json"),
    )
    assertEquals(Path("/games/FS25"), settings.gameDir)
    assertEquals(Path("/tmp/telemetry/vdTelemetry.json"), settings.telemetryPath)
    assertEquals(Path("/tmp/commands/commands.xml"), settings.commandPath)
  }
}

class SettingsFileTest {
  @Test
  fun noFileIsTheDefaults() {
    assertEquals(StoredSettings(), SettingsFile.read(createTempDirectory("vdt-settings")))
  }

  @Test
  fun whatIsWrittenIsReadBack() {
    val dir = createTempDirectory("vdt-settings")
    val settings =
      StoredSettings(
        gameDir = "D:\\Games\\FarmingSimulator2025",
        port = 3002,
        httpsPort = 0,
        updateCheck = false,
        logLevel = "DEBUG",
        window = WindowSettings(language = "de", startMinimized = true, onClose = CloseAction.KeepRunning),
      )
    SettingsFile.write(dir, settings)
    assertEquals(settings, SettingsFile.read(dir))
    // Readable by a person: YAML, with the header saying what wins over it.
    val text = SettingsFile.path(dir).readText()
    assertTrue(text.startsWith("# VDTerminal's settings."), text)
    assertTrue("onClose: \"keepRunning\"" in text || "onClose: keepRunning" in text, text)
  }

  @Test
  fun aHandWrittenFileWithUnknownAndMissingKeysLoads() {
    val dir = createTempDirectory("vdt-settings")
    SettingsFile.path(dir).writeText("port: 3005\nsomethingNew: 1\nwindow:\n  language: en\n")
    val settings = SettingsFile.read(dir)
    assertEquals(3005, settings.port)
    assertNull(settings.gameDir)
    assertEquals("en", settings.window.language)
    assertEquals(CloseAction.Ask, settings.window.onClose)
  }

  @Test
  fun aBrokenFileIsSetAsideAndTheDefaultsUsed() {
    val dir = createTempDirectory("vdt-settings")
    SettingsFile.path(dir).writeText("port: [not, a, number\n")
    assertEquals(StoredSettings(), SettingsFile.read(dir))
    assertTrue(dir.resolve("settings.yml.broken").toFile().exists())
    assertFalse(SettingsFile.path(dir).toFile().exists())
  }
}
