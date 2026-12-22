package net.vertexdezign.vdt.server

import org.slf4j.LoggerFactory
import java.nio.file.InvalidPathException
import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.io.path.isDirectory

/** Reads one environment variable; [System.getenv] in the program, a map in the tests. */
typealias Environment = (String) -> String?

/**
 * The environment variables the terminal reads. Each one wins over `settings.yml` (see
 * [ServerSettings.resolve]) — they are what a `start.bat` or a service unit sets, and the desktop
 * app shows a field one of them sets as locked, naming it.
 */
object EnvVar {
  const val PORT = "VDT_PORT"
  const val HTTPS_PORT = "VDT_HTTPS_PORT"
  const val GAME_DIR = "VDT_GAME_DIR"
  const val FILE = "VDT_FILE"
  const val COMMAND_FILE = "VDT_COMMAND_FILE"
  const val DATA_DIR = "VDT_DATA_DIR"
  const val DEBOUNCE_MS = "VDT_DEBOUNCE_MS"
  const val UPDATE_CHECK = "VDT_UPDATE_CHECK"

  /** Read by `logback.xml` itself, at startup; see [LogLevels]. */
  const val LOG_LEVEL = "VDT_LOG_LEVEL"
}

/**
 * Where things are: the OS-specific guesses and derivations behind [ServerSettings]. Ports
 * `paths.go`.
 *
 * The mod writes JSON into `modSettings/<MOD_DIR>/telemetry/vdTelemetry.json` (it can only manage
 * files under its own modSettings folder).
 */
object Config {
  private val log = LoggerFactory.getLogger(Config::class.java)

  /** The mod's folder name under modSettings/ (matches the packaged zip `FS25_vdTelemetry`). */
  const val MOD_DIR = "FS25_vdTelemetry"

  /** The folder the mod writes its channel files into, inside its modSettings folder. */
  private const val TELEMETRY_DIR = "telemetry"

  /** The folder the mod polls for `commands.xml`, a sibling of [TELEMETRY_DIR]. */
  private const val COMMANDS_DIR = "commands"

  /** Steam's app id for FS25, which names the Proton prefix. */
  private const val STEAM_APP_ID = "2300320"

  /** The profile folder's place inside Documents. */
  private val GAME_TAIL = arrayOf("My Games", "FarmingSimulator2025")

  /**
   * The profile folder's tail below the user folder, identical on Windows and inside a Proton prefix
   * — for a Documents folder nobody has moved, which on Windows keeps this English name on disk
   * whatever language Explorer shows it in.
   */
  private val PROFILE_TAIL = arrayOf("Documents", *GAME_TAIL)

  const val DEFAULT_PORT = 3001
  const val DEFAULT_HTTPS_PORT = 3443
  private const val DEFAULT_DEBOUNCE_MS = 40L

  /** [name]'s value, or null when unset or blank — a blank variable is how a script unsets one. */
  fun env(name: String, environment: Environment = System::getenv): String? =
    environment(name)?.takeIf { it.isNotBlank() }

  /**
   * [name]'s value as a whole number, or null when unset or not one. Trimmed: `set VDT_PORT=4000 && …` in
   * a batch file puts the space into the value.
   */
  fun envInt(name: String, environment: Environment = System::getenv): Int? =
    env(name, environment)?.trim()?.toIntOrNull()

  /**
   * Where the terminal keeps what it makes for itself — `settings.yml`, the HTTPS certificate, the
   * desktop app's log. The user's own application-data folder rather than anything near the game:
   * the certificate belongs to this terminal, and has to survive a game reinstall or a mod folder
   * being cleared, or every tablet would be shown the warning again. `VDT_DATA_DIR` overrides it;
   * it cannot come from `settings.yml`, which lives in it.
   */
  fun dataDir(environment: Environment = System::getenv): Path {
    // Resolved before anything starts, so a value that isn't a path at all (`C:\bad|dir`) falls back to
    // the default with a warning: it only ever cost the HTTPS certificate, never the plain listener.
    env(EnvVar.DATA_DIR, environment)?.let {
      try {
        return Path(it).toAbsolutePath().normalize()
      } catch (e: InvalidPathException) {
        log.warn("VDT_DATA_DIR is not a usable path ({}), using the default instead", e.message)
      }
    }
    val home = System.getProperty("user.home")
    val os = System.getProperty("os.name").lowercase()
    if (os.contains("win")) {
      env("APPDATA", environment)?.let { return Path(it, "VDTerminal") }
      return Path(home, "AppData", "Roaming", "VDTerminal")
    }
    env("XDG_CONFIG_HOME", environment)?.let { return Path(it, "VDTerminal") }
    return Path(home, ".config", "VDTerminal")
  }

  /**
   * Where the game profile might be, best guess first.
   *
   * There is more than one candidate per OS because the profile folder moves for reasons the user
   * never chose: Windows redirects `Documents` into OneDrive on a great many machines, and a Steam
   * library or a Flatpak install puts the Proton prefix somewhere other than `~/.steam`. Guessing
   * one path and stopping meant an empty dashboard with nothing on screen to explain it, so we look
   * at each candidate and take the first that is actually there.
   *
   * On Windows the first candidate is not a guess: [WindowsDocuments] asks Windows where Documents
   * is, which is the only answer once OneDrive has moved it — it then carries its *localized* name on
   * disk (`OneDrive\Documentos`, #224). The guesses after it only matter if that call fails.
   *
   * None of this replaces choosing the folder (the desktop app's Settings, or `VDT_GAME_DIR`): a
   * second Steam library on another drive is unguessable. The desktop app lists these, so the player
   * can see where it looked.
   */
  fun gameDirCandidates(environment: Environment = System::getenv): List<Path> {
    val home = System.getProperty("user.home")
    val os = System.getProperty("os.name").lowercase()
    return if (os.contains("win")) {
      buildList {
        WindowsDocuments.lookup()?.let { add(Path(it.toString(), *GAME_TAIL)) }
        add(Path(home, *PROFILE_TAIL))
        add(Path(home, "OneDrive", *PROFILE_TAIL))
        // OneDrive names its own root in the environment, which covers a business tenant that
        // parks it outside the user profile entirely.
        env("OneDrive", environment)?.let { add(Path(it, *PROFILE_TAIL)) }
        env("OneDriveCommercial", environment)?.let { add(Path(it, *PROFILE_TAIL)) }
      }.distinct()
    } else {
      // Linux: the Steam / Proton prefix for FS25, wherever Steam itself was installed from.
      val prefixTail =
        arrayOf("steamapps", "compatdata", STEAM_APP_ID, "pfx", "drive_c", "users", "steamuser", *PROFILE_TAIL)
      // The three Flatpak entries are one install seen three ways: inside its sandbox Steam writes
      // to `~/.local/share/Steam` or `~/.steam/steam`, and which of those survives as a real
      // directory outside it (rather than as a symlink into `data/`) depends on the Flatpak
      // version that created it. Cheaper to look at all three than to guess.
      val flatpak = arrayOf(".var", "app", "com.valvesoftware.Steam")
      listOf(
        Path(home, ".steam", "steam", *prefixTail),
        Path(home, ".local", "share", "Steam", *prefixTail),
        Path(home, *flatpak, "data", "Steam", *prefixTail),
        Path(home, *flatpak, ".local", "share", "Steam", *prefixTail),
        Path(home, *flatpak, ".steam", "steam", *prefixTail),
      )
    }
  }

  /** The first [gameDirCandidates] that exists, else the first one — the guess when nothing is set. */
  fun probedGameDir(environment: Environment = System::getenv): Path {
    val candidates = gameDirCandidates(environment).distinct()
    return candidates.firstOrNull { it.isDirectory() } ?: candidates.first()
  }

  /** The mod's own folder in [gameDir]: `modSettings/FS25_vdTelemetry`. */
  fun modFolder(gameDir: Path): Path = gameDir.resolve("modSettings").resolve(MOD_DIR)

  /** Where the mod writes its telemetry in [gameDir]. */
  fun telemetryPathIn(gameDir: Path): Path = modFolder(gameDir).resolve(TELEMETRY_DIR).resolve("vdTelemetry.json")

  /**
   * `<mod>/telemetry/vdTelemetry.json` -> `<mod>/commands/commands.xml`: step out of the folder the
   * mod writes channels into, into the one it polls.
   *
   * The step out is conditional on that folder actually being there, because a `VDT_FILE` that isn't
   * in the mod layout used to be treated as though it were: a plain `.../vdTelemetry.json` put the
   * commands one level above the folder the user named, and a bare filename threw on the missing
   * grandparent. Both fail in the direction nobody notices — telemetry still flows, so the dashboard
   * looks alive while every button press lands somewhere the mod never reads. Off the layout we now
   * write beside the telemetry file instead, which is at least a folder the user pointed at, and say
   * so. Matched case-insensitively so a Windows path that differs only in case still counts.
   */
  internal fun commandPathFor(telemetry: Path): Path {
    val file = telemetry.toAbsolutePath().normalize()
    // No parent means the filesystem root itself — degenerate, but not a reason to throw.
    val dir = file.parent ?: file
    val modDir = dir.takeIf { it.fileName?.toString().equals(TELEMETRY_DIR, ignoreCase = true) }?.parent
    if (modDir == null) {
      log.warn(
        "Telemetry file {} is not inside a '{}' folder, so the mod's command folder can't be derived from it. " +
          "Writing commands to {} — if that isn't where the mod polls, set VDT_COMMAND_FILE.",
        file,
        TELEMETRY_DIR,
        dir.resolve(COMMANDS_DIR),
      )
    }
    return (modDir ?: dir).resolve(COMMANDS_DIR).resolve("commands.xml")
  }

  /**
   * Debounce window (ms) coalescing the burst of filesystem events from a single mod write. Kept a
   * small constant — it only needs to cover one file save, not the write interval — so it stays
   * below the mod's interval (default 100 ms) and doesn't throttle the stream. Override with
   * `VDT_DEBOUNCE_MS`; not a setting, as nobody but a developer has reason to touch it.
   */
  fun debounceMs(environment: Environment = System::getenv): Long =
    env(EnvVar.DEBOUNCE_MS, environment)?.toLongOrNull()?.takeIf { it >= 0 } ?: DEFAULT_DEBOUNCE_MS
}
