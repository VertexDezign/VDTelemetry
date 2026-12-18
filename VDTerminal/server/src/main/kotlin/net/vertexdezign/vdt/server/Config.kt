package net.vertexdezign.vdt.server

import org.slf4j.LoggerFactory
import java.nio.file.InvalidPathException
import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.io.path.isDirectory

/**
 * Runtime configuration. Ports `paths.go`: env overrides, OS-specific default game dir.
 *
 * The mod writes JSON into `modSettings/<MOD_DIR>/telemetry/vdTelemetry.json` (it can only manage
 * files under its own modSettings folder). Override the full path with `VDT_FILE`.
 */
object Config {
  private val log = LoggerFactory.getLogger(Config::class.java)

  /** The mod's folder name under modSettings/ (matches the packaged zip `FS25_vdTelemetry`). */
  private const val MOD_DIR = "FS25_vdTelemetry"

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

  val port: Int
    get() = System.getenv("VDT_PORT")?.toIntOrNull() ?: 3001

  /**
   * Whether to ask GitHub for a newer release (see [UpdateChecker]). On unless `VDT_UPDATE_CHECK` says
   * otherwise (`off`, `false`, `0`, `no`): the check tells GitHub this PC's address once a day, which
   * someone may reasonably not want.
   */
  val updateCheck: Boolean
    get() = System.getenv("VDT_UPDATE_CHECK")?.trim()?.lowercase() !in setOf("off", "false", "0", "no")

  /**
   * The HTTPS listener's port, or null for none (`VDT_HTTPS_PORT=0`). It exists for the tablet's
   * wake lock — see [TlsCertificate] — and runs beside [port], which stays plain HTTP: the PC opens
   * the dashboard at `localhost`, which is already a secure context, and a certificate warning there
   * would buy nothing.
   */
  val httpsPort: Int?
    get() = (System.getenv("VDT_HTTPS_PORT")?.toIntOrNull() ?: 3443).takeIf { it > 0 }

  /**
   * Where the terminal keeps what it makes for itself — so far only the HTTPS certificate. The
   * user's own application-data folder rather than anything near the game: the certificate belongs to
   * this terminal, and has to survive a game reinstall or a mod folder being cleared, or every
   * tablet would be shown the warning again. `VDT_DATA_DIR` overrides it.
   */
  fun dataDir(): Path {
    // Resolved before anything starts, so a value that isn't a path at all (`C:\bad|dir`) falls back to
    // the default with a warning: it only ever cost the HTTPS certificate, never the plain listener.
    System.getenv("VDT_DATA_DIR")?.takeIf { it.isNotBlank() }?.let {
      try {
        return Path(it).toAbsolutePath().normalize()
      } catch (e: InvalidPathException) {
        log.warn("VDT_DATA_DIR is not a usable path ({}), using the default instead", e.message)
      }
    }
    val home = System.getProperty("user.home")
    val os = System.getProperty("os.name").lowercase()
    if (os.contains("win")) {
      System.getenv("APPDATA")?.takeIf { it.isNotBlank() }?.let { return Path(it, "VDTerminal") }
      return Path(home, "AppData", "Roaming", "VDTerminal")
    }
    System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() }?.let { return Path(it, "VDTerminal") }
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
   * None of this replaces `VDT_GAME_DIR`: a second Steam library on another drive is unguessable,
   * and that is what the override is for.
   */
  private fun gameDirCandidates(): List<Path> {
    val home = System.getProperty("user.home")
    val os = System.getProperty("os.name").lowercase()
    return if (os.contains("win")) {
      buildList {
        WindowsDocuments.lookup()?.let { add(Path(it.toString(), *GAME_TAIL)) }
        add(Path(home, *PROFILE_TAIL))
        add(Path(home, "OneDrive", *PROFILE_TAIL))
        // OneDrive names its own root in the environment, which covers a business tenant that
        // parks it outside the user profile entirely.
        System.getenv("OneDrive")?.takeIf { it.isNotBlank() }?.let { add(Path(it, *PROFILE_TAIL)) }
        System.getenv("OneDriveCommercial")?.takeIf { it.isNotBlank() }?.let { add(Path(it, *PROFILE_TAIL)) }
      }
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

  /**
   * Resolved once: [gameDir] is called per map-image request, and the answer cannot change while
   * the server runs — the game writes its profile folder on first launch, long before anyone starts
   * a terminal against it.
   */
  private val probed: Pair<Path, List<Path>> by lazy {
    val candidates = gameDirCandidates().distinct()
    (candidates.firstOrNull { it.isDirectory() } ?: candidates.first()) to candidates
  }

  /** Every folder the game directory was looked for in, for the "not found" warning. */
  val gameDirCandidatesChecked: List<Path>
    get() = probed.second

  fun gameDir(): Path {
    System.getenv("VDT_GAME_DIR")?.takeIf { it.isNotBlank() }?.let { return Path(it) }
    return probed.first
  }

  /**
   * The telemetry file to watch. Absolute and normalized, because the watchers are built from its
   * *folder* — `telemetryPath().parent`, plus that parent's `mapLayers/` — and a relative
   * `VDT_FILE=vdTelemetry.json` (or a relative `VDT_GAME_DIR`) has no parent at all to take. Both
   * env vars are a user's free text, so neither can be assumed absolute.
   */
  fun telemetryPath(): Path {
    val configured =
      System.getenv("VDT_FILE")?.takeIf { it.isNotBlank() }?.let { Path(it) }
        ?: gameDir()
          .resolve("modSettings")
          .resolve(MOD_DIR)
          .resolve(TELEMETRY_DIR)
          .resolve("vdTelemetry.json")
    return configured.toAbsolutePath().normalize()
  }

  /**
   * The app -> mod command file the server writes. A sibling of the telemetry file's `telemetry/`
   * folder: `modSettings/<MOD_DIR>/commands/commands.xml`. Derived from [telemetryPath] so a single
   * `VDT_FILE` override moves both; override the command file directly with `VDT_COMMAND_FILE`.
   */
  fun commandPath(): Path {
    System.getenv("VDT_COMMAND_FILE")?.takeIf { it.isNotBlank() }?.let { return Path(it) }
    return commandPathFor(telemetryPath())
  }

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
   * `VDT_DEBOUNCE_MS`.
   */
  fun debounceMs(): Long = System.getenv("VDT_DEBOUNCE_MS")?.toLongOrNull()?.takeIf { it >= 0 } ?: 40L
}
