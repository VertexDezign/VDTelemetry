package net.vertexdezign.vdt.server

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.createDirectories
import kotlin.io.path.notExists
import kotlin.io.path.readText
import kotlin.io.path.writeText

/**
 * What the player chose, as `settings.yml` holds it. Every server field is nullable: unset means
 * "the default" — the probed game folder, the usual ports — so a file written by one version does
 * not pin a default the next version improves on.
 *
 * Environment variables still win over all of it ([ServerSettings.resolve]).
 */
@Serializable
data class StoredSettings(
  /** The FS25 profile folder, the one with `modSettings/` in it. */
  val gameDir: String? = null,
  val port: Int? = null,
  /** The HTTPS listener's port; 0 switches it off. */
  val httpsPort: Int? = null,
  val updateCheck: Boolean? = null,
  /** `DEBUG`, `INFO` or `WARN`; see [LogLevels]. */
  val logLevel: String? = null,
  /** The desktop app's own choices. The headless server reads past them. */
  val window: WindowSettings = WindowSettings(),
)

/** The desktop window's choices, in the same file so there is one place to look. */
@Serializable
data class WindowSettings(
  /** `en` or `de`; unset follows the system. */
  val language: String? = null,
  val theme: ThemeChoice = ThemeChoice.System,
  val startMinimized: Boolean = false,
  val onClose: CloseAction = CloseAction.Ask,
)

/** The window's palette. The dashboards choose their own, each on its device. */
@Serializable
enum class ThemeChoice {
  /** Light or dark as the system is. */
  @SerialName("system")
  System,

  @SerialName("light")
  Light,

  @SerialName("dark")
  Dark,
}

/** What closing the window does. */
@Serializable
enum class CloseAction {
  /** Ask, with the answer offered to be remembered. */
  @SerialName("ask")
  Ask,

  /** Hide the window; the server keeps running. */
  @SerialName("keepRunning")
  KeepRunning,

  /** Stop VDTerminal. */
  @SerialName("quit")
  Quit,
}

/**
 * `settings.yml` in the data folder ([Config.dataDir]) — YAML, so it reads and edits by hand too.
 *
 * Reading never fails the start: a missing file is the defaults, and one that doesn't parse is
 * logged and set aside as `settings.yml.broken` — kept for whoever wants to see what went wrong, but
 * not read again and not overwritten by the next save. When it can't be moved (a folder that can be
 * read but not written), saves are refused until it can: the next save tries again first. Unknown keys
 * are skipped, so a file from a newer version still loads.
 */
object SettingsFile {
  private val log = LoggerFactory.getLogger(SettingsFile::class.java)

  const val FILE_NAME = "settings.yml"

  private const val HEADER =
    "# VDTerminal's settings. The desktop app's Settings page writes this file; it can be edited by\n" +
      "# hand while VDTerminal is not running. An environment variable (VDT_PORT, VDT_GAME_DIR, ...)\n" +
      "# wins over the value here. A key left out takes its default.\n"

  private val yaml =
    Yaml(
      configuration =
      YamlConfiguration(
        // Defaults are written too: a file that shows `startMinimized: false` says what can be set.
        encodeDefaults = true,
        strictMode = false,
      ),
    )

  fun path(dataDir: Path): Path = dataDir.resolve(FILE_NAME)

  // Unreadable files that could not be set aside: the only copy of what someone wrote, so a save must
  // not replace them until they are moved.
  private val unpreserved: MutableSet<Path> = java.util.concurrent.ConcurrentHashMap.newKeySet()

  fun read(dataDir: Path): StoredSettings {
    val file = path(dataDir)
    // notExists, not !exists: a file whose existence can't be told (no permission on the folder) is read
    // and, failing that, kept from being overwritten, rather than taken for absent.
    if (file.notExists()) return StoredSettings()
    return try {
      val text = file.readText()
      if (text.isBlank()) StoredSettings() else yaml.decodeFromString(StoredSettings.serializer(), text)
    } catch (e: Exception) {
      log.warn("{} could not be read ({}); using the defaults", file, e.message)
      if (!setAside(file)) unpreserved.add(file.toAbsolutePath())
      StoredSettings()
    }
  }

  /**
   * Moves an unreadable file out of the way, so the next save cannot overwrite the only copy of what
   * someone wrote: to `settings.yml.broken`, or — when that name is taken by something that can't be
   * replaced, a folder say — to one with the time in it. False when neither move worked.
   */
  private fun setAside(file: Path): Boolean {
    val names = listOf("$FILE_NAME.broken", "$FILE_NAME.broken-${System.currentTimeMillis()}")
    for (name in names) {
      val target = file.resolveSibling(name)
      if (runCatching { Files.move(file, target, StandardCopyOption.REPLACE_EXISTING) }.isSuccess) {
        log.warn("Kept it as {}", target)
        return true
      }
    }
    log.error("Could not set {} aside; it stays where it is, and settings are not saved over it", file)
    return false
  }

  /** Writes [settings] whole, through a temporary file, so a crash mid-write leaves the old one. */
  fun write(dataDir: Path, settings: StoredSettings) {
    dataDir.createDirectories()
    val file = path(dataDir)
    val key = file.toAbsolutePath()
    if (key in unpreserved && !file.notExists() && !setAside(file)) {
      throw java.io.IOException("$file could not be read nor set aside; not replacing the only copy of it")
    }
    val tmp = file.resolveSibling("$FILE_NAME.tmp")
    tmp.writeText(HEADER + yaml.encodeToString(StoredSettings.serializer(), settings) + "\n")
    Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    // Only now: the unreadable one is out of the way and a good one in its place.
    unpreserved.remove(key)
  }
}
