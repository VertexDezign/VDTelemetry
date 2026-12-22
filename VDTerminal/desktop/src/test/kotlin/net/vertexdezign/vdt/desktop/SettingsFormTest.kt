package net.vertexdezign.vdt.desktop

import net.vertexdezign.vdt.server.CloseAction
import net.vertexdezign.vdt.server.EnvVar
import net.vertexdezign.vdt.server.Environment
import net.vertexdezign.vdt.server.ServerSettings
import net.vertexdezign.vdt.server.StoredSettings
import net.vertexdezign.vdt.server.ThemeChoice
import net.vertexdezign.vdt.server.WindowSettings
import kotlin.io.path.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.createTempDirectory
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SettingsFormTest {
  private val dataDir = Path("/data")

  // Absolute and normalized, as the probe and the form produce it; on Windows that adds a drive.
  private val probed = Path("/home/you/Documents/My Games/FarmingSimulator2025").toAbsolutePath().normalize()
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

  /** The game made its folder after the start: the old guess, never touched, must not be written as a choice. */
  @Test
  fun theFolderTheServerGuessedIsNotWrittenOnceAnotherOneWouldBeGuessed() {
    val stored = StoredSettings()
    val guess = Path("/guessed/at/the/start").toAbsolutePath().normalize()
    val runs = effective(stored).copy(gameDir = guess, gameDirCandidates = listOf(guess))
    val form = SettingsForm.of(stored, runs, noEnvironment).copy(language = "de")
    assertNull(form.toStored(stored, Locks(), defaultGameDir(runs)).gameDir)
  }

  @Test
  fun aPortVariableThatIsNoNumberLocksNothing() {
    assertNull(Locks.from(mapOf(EnvVar.PORT to "abc")::get).port)
    assertEquals(EnvVar.PORT, Locks.from(mapOf(EnvVar.PORT to "4000 ")::get).port)
  }

  @Test
  fun onlyOtherSettingsRestartAServerThatHasEveryListener() {
    val runs = effective(StoredSettings())
    assertFalse(restartNeeded(null, runs, ServerState.Stopped))
    assertFalse(restartNeeded(runs, runs, ServerState.Failed("port taken")))
    assertTrue(restartNeeded(runs.copy(port = 4001), runs, ServerState.Stopped))
  }

  /** The server started on the default over it (see ServerSettings.resolve); the page must save over it. */
  @Test
  fun aStoredGameFolderThatIsNoPathCanBeSavedOver() {
    val stored = StoredSettings(gameDir = "/games/FS25\u0000")
    val fallback = effective(stored).gameDir
    val form = SettingsForm.of(stored, effective(stored), noEnvironment)
    assertEquals(fallback.toString(), form.gameDir)
    assertNull(form.toStored(stored, Locks(), fallback).gameDir)
    val chosen = form.copy(gameDir = "/games").toStored(stored, Locks(), probed)
    assertEquals(folderOrNull("/games").toString(), chosen.gameDir)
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
        .copy(language = "de", theme = ThemeChoice.Light, startMinimized = true, onClose = CloseAction.Quit)
    assertEquals(
      WindowSettings(language = "de", theme = ThemeChoice.Light, startMinimized = true, onClose = CloseAction.Quit),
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
    // Unless the environment sets both: nothing on the page could change either.
    val bothLocked = Locks(port = EnvVar.PORT, httpsPort = EnvVar.HTTPS_PORT)
    assertEquals(emptySet(), form.copy(httpsPort = "3001").errors(bothLocked))
    assertEquals(setOf(FormError.SamePorts), form.copy(httpsPort = "3001").errors(Locks(port = EnvVar.PORT)))
    // A switched-off secure port is not checked at all.
    assertEquals(emptySet(), form.copy(httpsEnabled = false, httpsPort = "3001").errors())
    // Text that is no path at all is refused, not thrown while the page draws (`C:\bad|dir` on
    // Windows; a NUL is refused everywhere). A folder that merely doesn't exist yet is fine.
    assertEquals(setOf(FormError.InvalidFolder), form.copy(gameDir = "bad\u0000dir").errors())
    assertEquals(emptySet(), form.copy(gameDir = "/not/there/yet").errors())
  }

  @Test
  fun `a rollback takes back what the Apply wrote, and only that`() {
    val previous = StoredSettings(port = 3001, window = WindowSettings(language = "en", onClose = CloseAction.Ask))
    val saved = previous.copy(port = 3002, window = previous.window.copy(language = "de", theme = ThemeChoice.Dark))
    // While the restart ran, the close question remembered Keep running.
    val current = saved.copy(window = saved.window.copy(onClose = CloseAction.KeepRunning))

    val back = current.rolledBack(saved, previous)

    assertEquals(3001, back.port)
    assertEquals("en", back.window.language)
    assertEquals(ThemeChoice.System, back.window.theme)
    assertEquals(CloseAction.KeepRunning, back.window.onClose)
    assertEquals(previous, saved.rolledBack(saved, previous))
  }

  @Test
  fun `the attempt offered again keeps a close choice remembered since, and its own edits`() {
    val previous = StoredSettings(window = WindowSettings(onClose = CloseAction.Ask))
    val attempt = SettingsForm.of(
      previous,
      effective(previous),
      noEnvironment,
    ).copy(port = "3002", language = "de", theme = ThemeChoice.Dark)
    val saved = attempt.toStored(previous, Locks(), probed)
    val current = saved.copy(window = saved.window.copy(onClose = CloseAction.KeepRunning))

    val again = attempt.withLaterChoices(saved, current)

    assertEquals(CloseAction.KeepRunning, again.onClose)
    assertEquals("3002", again.port)
    assertEquals("de", again.language)
    assertEquals(ThemeChoice.Dark, again.theme)
    assertEquals(attempt, attempt.withLaterChoices(saved, saved))
  }
}

class SettingsStoreTest {
  /** A save the file refused changes nothing, in memory either: the caller can offer it again. */
  @Test
  fun aRefusedSaveChangesNothing() {
    // A data folder that is a file: the settings file inside it cannot be written.
    val notAFolder = kotlin.io.path.createTempFile("vdt-store")
    val store = SettingsStore(notAFolder, StoredSettings(port = 3001))
    assertEquals(false, store.save(StoredSettings(port = 4001)))
    assertEquals(3001, store.stored.value.port)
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
