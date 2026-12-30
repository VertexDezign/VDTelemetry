package net.vertexdezign.vdt.desktop

import kotlinx.coroutines.CancellationException
import net.vertexdezign.vdt.server.ImportProblem
import net.vertexdezign.vdt.server.ImportResult
import net.vertexdezign.vdt.server.MAX_PROFILE_BYTES
import net.vertexdezign.vdt.server.ProfileStore
import org.slf4j.LoggerFactory
import java.io.File
import java.nio.file.FileAlreadyExistsException
import java.nio.file.StandardOpenOption
import kotlin.io.path.writeText

private val log = LoggerFactory.getLogger("Profiles")

/** What came of something done on the Profiles page, for the line that says so. */
internal sealed interface ProfileOutcome {
  data class Exported(val path: String) : ProfileOutcome

  /** The dialog's name lacked the extension, and with it the file is one the player was not asked about. */
  data class Exists(val path: String) : ProfileOutcome

  data class Imported(val name: String) : ProfileOutcome

  data object NotAProfile : ProfileOutcome

  data object TooNew : ProfileOutcome

  data object Failed : ProfileOutcome
}

/** Profiles as files a player shares: the same JSON the server keeps, see [ProfileStore.export]. */
internal object ProfileFiles {
  const val EXTENSION = "json"

  /** [name] as a file name any system takes, without the extension: `Tablet: links` is `Tablet_ links`. */
  fun suggestedName(name: String): String = name.map {
    if (it.isISOControl() ||
      it in "\\/:*?\"<>|"
    ) {
      '_'
    } else {
      it
    }
  }.joinToString("").trim(' ', '.').ifEmpty { "Profile" }

  /** Writes the profile [id] to the file [chosen] in the save dialog, which not every platform gives its extension. */
  fun export(store: ProfileStore, id: String, chosen: File): ProfileOutcome {
    val text = store.export(id) ?: return ProfileOutcome.Failed
    val named = chosen.name.endsWith(".$EXTENSION", ignoreCase = true)
    val target = if (named) chosen else File("${chosen.path}.$EXTENSION")
    return try {
      // The dialog asked about replacing the name it was given; any other name is only created new.
      if (named) {
        target.writeText(
          text,
        )
      } else {
        target.toPath().writeText(text, options = arrayOf(StandardOpenOption.CREATE_NEW))
      }
      log.info("Profile exported to {}", target)
      ProfileOutcome.Exported(target.path)
    } catch (_: FileAlreadyExistsException) {
      ProfileOutcome.Exists(target.path)
    }
  }

  fun import(store: ProfileStore, file: File): ProfileOutcome {
    // Any file can be picked, a savegame's gigabyte included.
    if (file.length() > MAX_PROFILE_BYTES) return ProfileOutcome.NotAProfile
    return when (val result = store.import(file.readText())) {
      is ImportResult.Imported -> ProfileOutcome.Imported(result.info.name)

      is ImportResult.Refused -> when (result.problem) {
        ImportProblem.NotAProfile -> ProfileOutcome.NotAProfile
        ImportProblem.TooNew -> ProfileOutcome.TooNew
      }
    }
  }
}

/** Runs [work]; one that fails, a dialog that can't be shown included, is logged and said, never thrown. */
internal suspend fun guarded(work: suspend () -> ProfileOutcome?): ProfileOutcome? = try {
  work()
} catch (e: CancellationException) {
  throw e // the page was left, not a failure
} catch (e: Exception) {
  log.error("Something on the Profiles page failed", e)
  ProfileOutcome.Failed
}
