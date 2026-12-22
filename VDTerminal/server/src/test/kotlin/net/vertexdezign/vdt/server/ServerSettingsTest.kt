package net.vertexdezign.vdt.server

import java.nio.file.attribute.PosixFilePermissions
import kotlin.io.path.Path
import kotlin.io.path.createTempDirectory
import kotlin.io.path.getPosixFilePermissions
import kotlin.io.path.readText
import kotlin.io.path.setPosixFilePermissions
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Environment over `settings.yml` over the defaults, setting by setting. */
class ServerSettingsTest {
  private val dataDir = Path("/data")
  private val noEnvironment: Environment = { null }

  /** [path] as resolve() makes it: absolute, normalized — on Windows that adds the current drive. */
  private fun abs(path: String) = Path(path).toAbsolutePath().normalize()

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
    assertEquals(abs("/games/FS25"), settings.gameDir)
    assertFalse(settings.updateCheck)
    // Every path the server reads follows the chosen game folder.
    assertEquals(abs("/games/FS25/modSettings/FS25_vdTelemetry/telemetry/vdTelemetry.json"), settings.telemetryPath)
    assertEquals(abs("/games/FS25/modSettings/FS25_vdTelemetry/commands/commands.xml"), settings.commandPath)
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
    assertEquals(abs("/elsewhere/FS25"), settings.gameDir)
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
  fun storedValuesThatCannotBeUsedFallBackToTheDefaults() {
    val stored = StoredSettings(port = 0, httpsPort = 70_000, gameDir = "/games/FS25\u0000")
    val settings = ServerSettings.resolve(stored, dataDir, noEnvironment)
    assertEquals(3001, settings.port)
    assertEquals(3443, settings.httpsPort)
    assertEquals(Config.probedGameDir(noEnvironment), settings.gameDir)
  }

  /** `set VDT_PORT=5001 && VDTerminal.exe` in a batch file: the space is part of the value. */
  @Test
  fun aPortVariableWithATrailingSpaceStillCounts() {
    val environment = environment(EnvVar.PORT to "5001 ", EnvVar.HTTPS_PORT to "0 ")
    val settings = ServerSettings.resolve(StoredSettings(), dataDir, environment)
    assertEquals(5001, settings.port)
    assertNull(settings.httpsPort)
  }

  @Test
  fun theEnvironmentIsTakenAsItIs() {
    assertFailsWith<IllegalArgumentException> {
      ServerSettings.resolve(StoredSettings(), dataDir, environment(EnvVar.PORT to "70000"))
    }
  }

  @Test
  fun vdtFileStillOverridesTheTelemetryFileAlone() {
    val stored = StoredSettings(gameDir = "/games/FS25")
    val settings = ServerSettings.resolve(
      stored,
      dataDir,
      environment(EnvVar.FILE to "/tmp/telemetry/vdTelemetry.json"),
    )
    assertEquals(abs("/games/FS25"), settings.gameDir)
    assertEquals(abs("/tmp/telemetry/vdTelemetry.json"), settings.telemetryPath)
    assertEquals(abs("/tmp/commands/commands.xml"), settings.commandPath)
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
        window =
        WindowSettings(
          language = "de",
          theme = ThemeChoice.Light,
          startMinimized = true,
          onClose = CloseAction.KeepRunning,
        ),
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
    assertEquals(ThemeChoice.System, settings.window.theme, "a file from before the theme could be chosen")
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

  /** When the usual name is taken by something that can't be replaced, a dated name keeps the copy. */
  @Test
  fun aBrokenFileStillGetsSetAsideWhenTheUsualNameIsTaken() {
    val dir = createTempDirectory("vdt-settings")
    val blocked = dir.resolve("settings.yml.broken").also { it.toFile().mkdirs() }
    blocked.resolve("something").writeText("x")
    SettingsFile.path(dir).writeText("port: [not, a, number\n")
    assertEquals(StoredSettings(), SettingsFile.read(dir))
    assertFalse(SettingsFile.path(dir).toFile().exists())
    val kept = dir.toFile().listFiles().orEmpty().filter { it.name.startsWith("settings.yml.broken-") }
    assertEquals(1, kept.size)
    assertEquals("port: [not, a, number\n", kept.single().readText())
  }

  /**
   * A broken file in a folder that could not be written when it was read is not saved over later: the
   * save sets it aside first. (POSIX only — the folder is made read-only through its permissions.)
   */
  @Test
  fun aBrokenFileThatCouldNotBeSetAsideIsKeptByTheNextSave() {
    val dir = createTempDirectory("vdt-settings")
    if (!dir.fileSystem.supportedFileAttributeViews().contains("posix")) return
    SettingsFile.path(dir).writeText("port: [not, a, number\n")
    val writable = dir.getPosixFilePermissions()
    dir.setPosixFilePermissions(PosixFilePermissions.fromString("r-xr-xr-x"))
    try {
      assertEquals(StoredSettings(), SettingsFile.read(dir))
    } finally {
      dir.setPosixFilePermissions(writable)
    }

    SettingsFile.write(dir, StoredSettings(port = 3002))

    assertEquals("port: [not, a, number\n", dir.resolve("settings.yml.broken").readText())
    assertEquals(3002, SettingsFile.read(dir).port)
  }
}
