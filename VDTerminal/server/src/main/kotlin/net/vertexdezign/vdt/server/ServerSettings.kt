package net.vertexdezign.vdt.server

import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.io.path.isDirectory

/**
 * Everything one [VdtServer] runs with, resolved once before it starts.
 *
 * Immutable on purpose: a setting that changes means a new server, not a running one that
 * reconfigures itself — the watchers are built on these folders, the listeners bound to these ports,
 * and a server half-moved from one game folder to another would be worse than one restarted. The
 * desktop app's Apply is exactly that: stop the running server, start one built from the new settings.
 */
data class ServerSettings(
  /** The plain-HTTP listener: the dashboard, the API and the WebSocket. */
  val port: Int,
  /** The self-signed HTTPS listener for a tablet's wake lock, or null for none — see [TlsCertificate]. */
  val httpsPort: Int?,
  /** The FS25 profile folder: the map image and brand logos are resolved against it. */
  val gameDir: Path,
  /**
   * Every folder [gameDir] was looked for in, best guess first, for the "not found" warning. Empty when
   * the game folder was named outright rather than probed for: listing guesses nobody made would only
   * mislead.
   */
  val gameDirCandidates: List<Path> = emptyList(),
  /** The telemetry file. Absolute and normalized; its folder is where every other channel is read. */
  val telemetryPath: Path,
  /** Where app -> mod commands are written. */
  val commandPath: Path,
  /** Where the terminal keeps what it makes for itself (settings, the HTTPS certificate). */
  val dataDir: Path,
  /** File-watch debounce, see [Config.debounceMs]. */
  val debounceMs: Long,
  /** Whether to ask GitHub for a newer release, see [UpdateChecker]. */
  val updateCheck: Boolean,
) {
  // Port 0 would bind somewhere Netty picks, while every address this server hands out — the console,
  // the QR code, /api/https-port, the desktop app — says 0. A tablet needs an address that holds.
  init {
    require(port in 1..65535) { "Port $port is not a port the dashboard can be opened on (VDT_PORT)" }
    require(httpsPort == null || httpsPort in 1..65535) {
      "HTTPS port $httpsPort is not a port the dashboard can be opened on (VDT_HTTPS_PORT; 0 switches it off)"
    }
  }

  companion object {
    private val OFF = setOf("off", "false", "0", "no")

    /** From `settings.yml` in the data folder, under the environment — what the program starts with. */
    fun load(environment: Environment = System::getenv): ServerSettings {
      val dataDir = Config.dataDir(environment)
      return resolve(SettingsFile.read(dataDir), dataDir, environment)
    }

    /**
     * [stored] under [environment]: for every setting, the environment variable when it is set, else
     * the stored value, else the default.
     *
     * Paths are made absolute and normalized: the watchers are built from the telemetry file's
     * *folder*, and a relative `VDT_FILE=vdTelemetry.json` (or a relative game folder) has no parent
     * to take. Both are a user's free text, so neither can be assumed absolute.
     */
    fun resolve(stored: StoredSettings, dataDir: Path, environment: Environment = System::getenv): ServerSettings {
      fun env(name: String) = Config.env(name, environment)

      val named = env(EnvVar.GAME_DIR) ?: stored.gameDir?.takeIf { it.isNotBlank() }
      // Probed only when nothing names the folder; the candidates then go along for the warning.
      val candidates = if (named == null) Config.gameDirCandidates(environment).distinct() else emptyList()
      val gameDir =
        named?.let { Path(it).toAbsolutePath().normalize() }
          ?: candidates.firstOrNull { it.isDirectory() }
          ?: candidates.first()
      val telemetryPath =
        (env(EnvVar.FILE)?.let { Path(it) } ?: Config.telemetryPathIn(gameDir)).toAbsolutePath().normalize()
      val httpsPort = env(EnvVar.HTTPS_PORT)?.toIntOrNull() ?: stored.httpsPort ?: Config.DEFAULT_HTTPS_PORT
      return ServerSettings(
        port = env(EnvVar.PORT)?.toIntOrNull() ?: stored.port ?: Config.DEFAULT_PORT,
        // 0 (or anything not a port) is "no HTTPS listener".
        httpsPort = httpsPort.takeIf { it > 0 },
        gameDir = gameDir,
        gameDirCandidates = candidates,
        telemetryPath = telemetryPath,
        commandPath = env(EnvVar.COMMAND_FILE)?.let { Path(it) } ?: Config.commandPathFor(telemetryPath),
        dataDir = dataDir,
        debounceMs = Config.debounceMs(environment),
        // The check tells GitHub this PC's address once a day, which someone may reasonably not want.
        updateCheck = env(EnvVar.UPDATE_CHECK)?.let { it.trim().lowercase() !in OFF } ?: stored.updateCheck ?: true,
      )
    }
  }
}
