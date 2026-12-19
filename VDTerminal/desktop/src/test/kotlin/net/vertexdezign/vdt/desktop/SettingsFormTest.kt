package net.vertexdezign.vdt.desktop

import net.vertexdezign.vdt.server.CloseAction
import net.vertexdezign.vdt.server.EnvVar
import net.vertexdezign.vdt.server.Environment
import net.vertexdezign.vdt.server.ServerSettings
import net.vertexdezign.vdt.server.StoredSettings
import net.vertexdezign.vdt.server.WindowSettings
import kotlin.io.path.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.createTempDirectory
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SettingsFormTest {
  private val dataDir = Path("/data")
  private val probed = Path("/home/you/Documents/My Games/FarmingSimulator2025")
  private val noEnvironment: Environment = { null }

  private fun effective(stored: StoredSettings, environment: Environment = noEnvironment) =
    ServerSettings.resolve(stored.copy(gameDir = stored.gameDir ?: probed.toString()), dataDir, environment)

  @Test
  fun anUntouchedFormWritesNothingButTheWindowsChoices() {
    val stored = StoredSettings()
    val form = SettingsForm.of(stored, effective(stored), noEnvironment)
    // The defaults stay unwritten, so a later version's better default still reaches the player.
    assertEquals(StoredSettings(), form.toStored(stored, Locks(), probed))
  }

  @Test
  fun aChangedFieldIsWrittenAndAValueWrittenBeforeStaysWritten() {
    val stored = StoredSettings(port = 3001)
    val form = SettingsForm.of(stored, effective(stored), noEnvironment).copy(httpsPort = "4443", logLevel = "DEBUG")
    val saved = form.toStored(stored, Locks(), probed)
    assertEquals(3001, saved.port, "written before, so kept although it is the default")
    assertEquals(4443, saved.httpsPort)
    assertEquals("DEBUG", saved.logLevel)
    assertNull(saved.gameDir)
  }

  @Test
  fun switchingTheSecureAddressOffIsStoredAsPortZeroAndOnAgainOffersThePort() {
    val stored = StoredSettings()
    val off = SettingsForm.of(
      stored,
      effective(stored),
      noEnvironment,
    ).copy(httpsEnabled = false).toStored(stored, Locks(), probed)
    assertEquals(0, off.httpsPort)
    val form = SettingsForm.of(off, effective(off), noEnvironment)
    assertEquals(false, form.httpsEnabled)
    assertEquals("3443", form.httpsPort)
  }

  @Test
  fun aLockedFieldShowsTheEnvironmentsValueAndKeepsTheFilesOwn() {
    val environment: Environment = mapOf(EnvVar.PORT to "5001")::get
    val stored = StoredSettings(port = 4001)
    val form = SettingsForm.of(stored, effective(stored, environment), environment)
    assertEquals("5001", form.port)
    val locks = Locks.from(environment)
    assertEquals(EnvVar.PORT, locks.port)
    assertEquals(4001, form.toStored(stored, locks, probed).port)
  }

  @Test
  fun theWindowsChoicesAreWrittenAsChosen() {
    val stored = StoredSettings()
    val form =
      SettingsForm
        .of(stored, effective(stored), noEnvironment)
        .copy(language = "de", startMinimized = true, onClose = CloseAction.Quit)
    assertEquals(
      WindowSettings(language = "de", startMinimized = true, onClose = CloseAction.Quit),
      form.toStored(stored, Locks(), probed).window,
    )
  }

  @Test
  fun refusedValues() {
    val form = SettingsForm.of(StoredSettings(), effective(StoredSettings()), noEnvironment)
    assertEquals(emptySet(), form.errors())
    assertEquals(setOf(FormError.EmptyFolder), form.copy(gameDir = " ").errors())
    assertEquals(setOf(FormError.InvalidPort), form.copy(port = "70000").errors())
    assertEquals(setOf(FormError.InvalidSecurePort), form.copy(httpsPort = "abc").errors())
    assertEquals(setOf(FormError.SamePorts), form.copy(httpsPort = "3001").errors())
    // A switched-off secure port is not checked at all.
    assertEquals(emptySet(), form.copy(httpsEnabled = false, httpsPort = "3001").errors())
  }
}

class GameFolderStatusTest {
  @Test
  fun tellsAMissingFolderFromAWrongOneFromOneTheModWritesTo() {
    val root = createTempDirectory("vdt-game")
    assertEquals(GameFolderStatus.Missing, GameFolderStatus.of(root.resolve("nope")))
    assertEquals(GameFolderStatus.NotAProfile, GameFolderStatus.of(root))

    root.resolve("modSettings").createDirectories()
    assertEquals(GameFolderStatus.NoTelemetryYet, GameFolderStatus.of(root))

    val telemetry = root.resolve("modSettings/FS25_vdTelemetry/telemetry/vdTelemetry.json")
    telemetry.parent.createDirectories()
    telemetry.writeText("{}")
    val written = assertIs<GameFolderStatus.Written>(GameFolderStatus.of(root))
    assertTrue(written.ageMs < 60_000)
  }
}
