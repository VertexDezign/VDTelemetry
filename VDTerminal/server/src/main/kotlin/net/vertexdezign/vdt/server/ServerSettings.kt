package net.vertexdezign.vdt.server

import java.nio.file.Path

/**
 * Everything one [VdtServer] runs with, resolved once before it starts.
 *
 * Immutable on purpose: a setting that changes means a new server, not a running one that
 * reconfigures itself — the watchers are built on these folders, the listeners bound to these ports,
 * and a server half-moved from one game folder to another would be worse than one restarted. The
 * desktop app's Apply is exactly that: stop the running server, start one built from the new settings.
 *
 * [fromEnvironment] is where they come from today, via [Config]: the `VDT_*` environment variables,
 * else the probed or built-in defaults.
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
  /** Where the terminal keeps what it makes for itself (the HTTPS certificate). */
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
    fun fromEnvironment(): ServerSettings = ServerSettings(
      port = Config.port,
      httpsPort = Config.httpsPort,
      gameDir = Config.gameDir(),
      gameDirCandidates =
      if (System.getenv("VDT_GAME_DIR").isNullOrBlank()) Config.gameDirCandidatesChecked else emptyList(),
      telemetryPath = Config.telemetryPath(),
      commandPath = Config.commandPath(),
      dataDir = Config.dataDir(),
      debounceMs = Config.debounceMs(),
      updateCheck = Config.updateCheck,
    )
  }
}
