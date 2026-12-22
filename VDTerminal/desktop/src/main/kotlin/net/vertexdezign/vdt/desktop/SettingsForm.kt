package net.vertexdezign.vdt.desktop

import net.vertexdezign.vdt.server.CloseAction
import net.vertexdezign.vdt.server.Config
import net.vertexdezign.vdt.server.EnvVar
import net.vertexdezign.vdt.server.Environment
import net.vertexdezign.vdt.server.LogLevels
import net.vertexdezign.vdt.server.ServerSettings
import net.vertexdezign.vdt.server.StoredSettings
import net.vertexdezign.vdt.server.ThemeChoice
import net.vertexdezign.vdt.server.WindowSettings
import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.io.path.exists
import kotlin.io.path.getLastModifiedTime
import kotlin.io.path.isDirectory

/**
 * The settings an environment variable decides, each named by its variable — the page shows those
 * fields locked, saying which variable to remove to change them here.
 */
data class Locks(
  val gameDir: String? = null,
  val port: String? = null,
  val httpsPort: String? = null,
  val updateCheck: String? = null,
  val logLevel: String? = null,
) {
  companion object {
    fun from(environment: Environment = System::getenv): Locks {
      fun lock(name: String) = name.takeIf { Config.env(it, environment) != null }

      // A port that is no number is passed over (see ServerSettings.resolve), so it decides nothing.
      fun lockPort(name: String) = name.takeIf { Config.envInt(it, environment) != null }
      return Locks(
        gameDir = lock(EnvVar.GAME_DIR),
        port = lockPort(EnvVar.PORT),
        httpsPort = lockPort(EnvVar.HTTPS_PORT),
        updateCheck = lock(EnvVar.UPDATE_CHECK),
        logLevel = lock(EnvVar.LOG_LEVEL),
      )
    }
  }
}

/** A field the form can refuse. */
enum class FormError { EmptyFolder, InvalidFolder, InvalidPort, InvalidSecurePort, SamePorts }

/**
 * [text] as a folder path, or null when it is not one at all — `C:\bad|dir` on Windows. A path that
 * merely does not exist yet is fine: the status line says so.
 */
internal fun folderOrNull(text: String): Path? =
  runCatching { Path(text.trim()).toAbsolutePath().normalize() }.getOrNull()

/**
 * The Settings page's fields as the player edits them: text where they type, the rest as chosen.
 *
 * Built from what the server runs with ([of]) — so a field shows the value in force, including one an
 * environment variable sets — and turned back into `settings.yml` with [toStored], which writes a
 * server setting only when it differs from its default or was written before. A default the player
 * never touched stays unwritten, and the next version's better default still reaches them.
 */
data class SettingsForm(
  val gameDir: String,
  val port: String,
  val httpsEnabled: Boolean,
  val httpsPort: String,
  val updateCheck: Boolean,
  val logLevel: String,
  /** `en`, `de`, or null for the system's language. */
  val language: String?,
  val theme: ThemeChoice,
  val startMinimized: Boolean,
  val onClose: CloseAction,
) {
  /**
   * What stops this form from being saved; empty when it can be. Two ports set alike by the
   * environment ([locks]) are not the form's to refuse: nothing on it could change them.
   */
  fun errors(locks: Locks = Locks()): Set<FormError> = buildSet {
    if (gameDir.isBlank()) {
      add(FormError.EmptyFolder)
    } else if (folderOrNull(gameDir) == null) {
      add(FormError.InvalidFolder)
    }
    val plain = port.toPortOrNull()
    val secure = httpsPort.toPortOrNull()
    if (plain == null) add(FormError.InvalidPort)
    if (httpsEnabled && secure == null) add(FormError.InvalidSecurePort)
    val bothLocked = locks.port != null && locks.httpsPort != null
    if (httpsEnabled && plain != null && plain == secure && !bothLocked) add(FormError.SamePorts)
  }

  /**
   * This form as `settings.yml`, over [previous]: a locked field keeps what the file had (the
   * environment decides it anyway), and an untouched default stays unwritten.
   */
  fun toStored(previous: StoredSettings, locks: Locks, probedGameDir: Path): StoredSettings {
    fun <T> keepDefault(value: T, default: T, before: T?): T? = if (value == default && before == null) null else value

    // Only called on a form without errors (see errors()), so the folder parses.
    val folder = checkNotNull(folderOrNull(gameDir)) { "not a folder: $gameDir" }
    return StoredSettings(
      gameDir =
      if (locks.gameDir != null) {
        previous.gameDir
      } else {
        keepDefault(folder, probedGameDir, previous.gameDir?.let(::folderOrNull))?.toString()
      },
      port =
      if (locks.port != null) {
        previous.port
      } else {
        keepDefault(port.trim().toInt(), Config.DEFAULT_PORT, previous.port)
      },
      httpsPort =
      when {
        locks.httpsPort != null -> previous.httpsPort

        !httpsEnabled -> 0

        else -> {
          val before = previous.httpsPort?.takeIf { it > 0 }
          keepDefault(httpsPort.trim().toInt(), Config.DEFAULT_HTTPS_PORT, before)
        }
      },
      updateCheck =
      if (locks.updateCheck != null) {
        previous.updateCheck
      } else {
        keepDefault(updateCheck, true, previous.updateCheck)
      },
      logLevel =
      if (locks.logLevel != null) {
        previous.logLevel
      } else {
        keepDefault(logLevel, LogLevels.DEFAULT, previous.logLevel)
      },
      window =
      WindowSettings(language = language, theme = theme, startMinimized = startMinimized, onClose = onClose),
    )
  }

  companion object {
    fun of(
      stored: StoredSettings,
      effective: ServerSettings,
      environment: Environment = System::getenv,
    ): SettingsForm = SettingsForm(
      gameDir = effective.gameDir.toString(),
      port = effective.port.toString(),
      httpsEnabled = effective.httpsPort != null,
      // Switched off, the field still offers the port it would use when switched back on.
      httpsPort = (effective.httpsPort ?: stored.httpsPort?.takeIf { it > 0 } ?: Config.DEFAULT_HTTPS_PORT).toString(),
      updateCheck = effective.updateCheck,
      logLevel =
      (Config.env(EnvVar.LOG_LEVEL, environment) ?: stored.logLevel)
        ?.uppercase()
        ?.takeIf { it in LogLevels.offered } ?: LogLevels.DEFAULT,
      language = stored.window.language,
      theme = stored.window.theme,
      startMinimized = stored.window.startMinimized,
      onClose = stored.window.onClose,
    )

    private fun String.toPortOrNull(): Int? = trim().toIntOrNull()?.takeIf { it in 1..65535 }
  }
}

/**
 * The game folder the form takes for the default: the one the running server ([runs]) guessed, when it
 * guessed. Not a fresh guess — the game may have made its folder since, and the old guess, untouched in
 * the form, would then look chosen and be written to `settings.yml` for good.
 */
internal fun defaultGameDir(runs: ServerSettings): Path =
  if (runs.gameDirCandidates.isNotEmpty()) runs.gameDir else Config.probedGameDir()

/** What a chosen game folder holds, as far as VDTerminal is concerned. */
sealed interface GameFolderStatus {
  /** No such folder. */
  data object Missing : GameFolderStatus

  /** A folder, but not an FS25 profile: there is no `modSettings` in it. */
  data object NotAProfile : GameFolderStatus

  /** The profile, but the mod has not written here yet — the export is off, or the game not run. */
  data object NoTelemetryYet : GameFolderStatus

  /** The mod writes here; its last write was [ageMs] ago. */
  data class Written(val ageMs: Long) : GameFolderStatus

  companion object {
    fun of(folder: Path, nowMs: Long = System.currentTimeMillis()): GameFolderStatus = runCatching {
      when {
        !folder.isDirectory() -> Missing

        !folder.resolve("modSettings").isDirectory() -> NotAProfile

        else -> {
          val telemetry = Config.telemetryPathIn(folder)
          if (telemetry.exists()) {
            Written((nowMs - telemetry.getLastModifiedTime().toMillis()).coerceAtLeast(0))
          } else {
            NoTelemetryYet
          }
        }
      }
    }.getOrDefault(Missing)
  }
}

/**
 * These settings with what an Apply wrote ([saved]) taken back to what was there before it
 * ([previous]) — field by field, so a field saved since by something else (the close question's
 * "Remember my choice") keeps its newer value instead of being rolled back with the rest.
 */
fun StoredSettings.rolledBack(saved: StoredSettings, previous: StoredSettings): StoredSettings {
  fun <T> back(now: T, wrote: T, before: T): T = if (now == wrote) before else now
  // copy(), not a constructor: a field added later is kept rather than silently reset.
  return copy(
    gameDir = back(gameDir, saved.gameDir, previous.gameDir),
    port = back(port, saved.port, previous.port),
    httpsPort = back(httpsPort, saved.httpsPort, previous.httpsPort),
    updateCheck = back(updateCheck, saved.updateCheck, previous.updateCheck),
    logLevel = back(logLevel, saved.logLevel, previous.logLevel),
    window =
    window.copy(
      language = back(window.language, saved.window.language, previous.window.language),
      theme = back(window.theme, saved.window.theme, previous.window.theme),
      startMinimized = back(window.startMinimized, saved.window.startMinimized, previous.window.startMinimized),
      onClose = back(window.onClose, saved.window.onClose, previous.window.onClose),
    ),
  )
}

/**
 * This form with the window choices that were saved since [saved] was — by the close question, while
 * a restart ran — taken from [current]. The fields the player typed stay as they are.
 */
fun SettingsForm.withLaterChoices(saved: StoredSettings, current: StoredSettings): SettingsForm {
  fun <T> later(form: T, wrote: T, now: T): T = if (now != wrote) now else form
  return copy(
    language = later(language, saved.window.language, current.window.language),
    theme = later(theme, saved.window.theme, current.window.theme),
    startMinimized = later(startMinimized, saved.window.startMinimized, current.window.startMinimized),
    onClose = later(onClose, saved.window.onClose, current.window.onClose),
  )
}
