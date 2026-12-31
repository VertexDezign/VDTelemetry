package net.vertexdezign.vdt.server

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import net.vertexdezign.vdt.MAX_PROFILE_NAME
import net.vertexdezign.vdt.PROFILE_FORMAT
import net.vertexdezign.vdt.Profile
import net.vertexdezign.vdt.ProfileContent
import net.vertexdezign.vdt.ProfileInfo
import net.vertexdezign.vdt.ProfileJson
import org.slf4j.LoggerFactory
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteIfExists
import kotlin.io.path.exists
import kotlin.io.path.extension
import kotlin.io.path.fileSize
import kotlin.io.path.getLastModifiedTime
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.nameWithoutExtension
import kotlin.io.path.readText
import kotlin.io.path.writeBytes
import kotlin.random.Random

/** The largest profile taken, from a device or a file. A real one is a few kilobytes. */
const val MAX_PROFILE_BYTES = 1024 * 1024

/** Anything on the LAN can save a profile, so there is an end to how many are kept. */
private const val MAX_PROFILES = 100

/** A profile that would be longer as a file than one is read back, see [MAX_PROFILE_BYTES]. */
class ProfileTooLargeException : IOException("The profile is larger than $MAX_PROFILE_BYTES bytes")

/** What became of a device's save, see [ProfileStore.save]. */
sealed interface SaveResult {
  data class Saved(val info: ProfileInfo) : SaveResult

  /** Someone else saved in between; [current] is what is there now. Nothing was written. */
  data class Conflict(val current: ProfileInfo) : SaveResult

  data object Missing : SaveResult
}

/** Why a file is not a profile this terminal can take, see [ProfileStore.import]. */
enum class ImportProblem { NotAProfile, TooNew }

sealed interface ImportResult {
  data class Imported(val info: ProfileInfo) : ImportResult

  data class Refused(val problem: ImportProblem) : ImportResult
}

/**
 * The dashboards' saved layouts, one JSON file each in `<dataDir>/profiles/`.
 *
 * The file's name is the profile's id and the name the player gave it is inside, so a rename moves
 * nothing and any name will do. The files are read once, at the start: one copied in by hand — how a
 * headless terminal imports — is picked up by the next, and given an id if its file name is no use as
 * one. A file that can't be read is left where it is and not listed.
 *
 * Saves are optimistic: see [save]. A rename is not a save and leaves the revision alone, or every
 * device on the profile would be told its layout changed.
 */
class ProfileStore(dataDir: Path, private val now: () -> Long = System::currentTimeMillis) {
  private val log = LoggerFactory.getLogger("Profiles")
  private val folder = dataDir.resolve("profiles")

  private class Entry(val profile: Profile, val savedAt: Long)

  // Everything below is touched only while holding the lock (the @Synchronized functions).
  private val entries = LinkedHashMap<String, Entry>()
  private val state = MutableStateFlow<List<ProfileInfo>>(emptyList())

  /** Every profile, by name. */
  val profiles: StateFlow<List<ProfileInfo>> = state.asStateFlow()

  init {
    load()
    publish()
  }

  @Synchronized
  fun get(id: String): Profile? = entries[id]?.profile

  /** Adds a profile called [name] — or `name (2)`, when that one is taken. Throws when it can't be written. */
  @Synchronized
  fun create(name: String, content: ProfileContent): ProfileInfo {
    if (entries.size >= MAX_PROFILES) throw IOException("There are already $MAX_PROFILES profiles")
    val id = freshId()
    val info = put(id, Profile(name = freeName(name), content = content))
    log.info("Profile \"{}\" added", info.name)
    return info
  }

  /**
   * Writes [content] over the profile, if [baseRevision] is still the one there: two devices can use one
   * profile, and the slower must not undo the faster without anyone being asked. Throws when the file
   * can't be written, with the old one still in place.
   */
  @Synchronized
  fun save(id: String, baseRevision: Long, content: ProfileContent): SaveResult {
    val entry = entries[id] ?: return SaveResult.Missing
    if (entry.profile.revision != baseRevision) return SaveResult.Conflict(infoOf(id, entry))
    val next = entry.profile.copy(format = PROFILE_FORMAT, revision = baseRevision + 1, content = content)
    return SaveResult.Saved(put(id, next))
  }

  /** Renames the profile; false when it is gone or [name] is blank. */
  @Synchronized
  fun rename(id: String, name: String): Boolean {
    val entry = entries[id] ?: return false
    if (cleanName(name) == null) return false
    write(id, entry.profile.copy(name = freeName(name, except = id)), entry.savedAt)
    return true
  }

  /** A copy under a name of its own, or null when the original is gone. */
  @Synchronized
  fun duplicate(id: String): ProfileInfo? = entries[id]?.let { create(it.profile.name, it.profile.content) }

  /** Deletes the profile. Devices using it keep the layout they have, as one of their own. */
  @Synchronized
  fun delete(id: String) {
    val entry = entries[id] ?: return
    file(id).deleteIfExists()
    entries.remove(id)
    log.info("Profile \"{}\" deleted", entry.profile.name)
    publish()
  }

  /** The profile as a file to share, or null when it is gone. Its revision starts over with whoever takes it. */
  @Synchronized
  fun export(id: String): String? = entries[id]?.let { ProfileJson.encodeToString(it.profile.copy(revision = 1)) }

  /** Adds the profile in [text]. Always as a new one: a friend's "Tablet" must not replace the player's. */
  fun import(text: String): ImportResult {
    val profile = read(text) ?: return ImportResult.Refused(ImportProblem.NotAProfile)
    if (profile.format > PROFILE_FORMAT) return ImportResult.Refused(ImportProblem.TooNew)
    return ImportResult.Imported(create(profile.name, profile.content))
  }

  private fun read(text: String): Profile? =
    runCatching { ProfileJson.decodeFromString<Profile>(text) }.getOrNull()?.takeIf { it.format >= 1 }

  private fun load() {
    if (!folder.isDirectory()) return
    val files =
      try {
        folder.listDirectoryEntries().filter { it.isRegularFile() && it.extension == "json" }.sorted()
      } catch (e: IOException) {
        log.error("The profiles in {} can't be read", folder, e)
        return
      }
    for (file in files) {
      try {
        val profile = if (file.fileSize() <= MAX_PROFILE_BYTES) read(file.readText()) else null
        when {
          profile == null -> log.warn("{} is not a profile; leaving it alone", file)

          profile.format > PROFILE_FORMAT -> log.warn("{} is from a newer VDTerminal; leaving it alone", file)

          else -> {
            val id = file.nameWithoutExtension.takeIf(ID::matches) ?: adopt(file)
            val named = profile.copy(name = freeName(profile.name))
            entries[id] = Entry(named, file(id).getLastModifiedTime().toMillis())
          }
        }
      } catch (e: IOException) {
        log.warn("{} can't be read; leaving it alone", file, e)
      }
    }
  }

  /** Gives a file copied in under a name that is no id ("Hans' tablet.json") one, returning it. */
  private fun adopt(file: Path): String {
    val id = freshId()
    Files.move(file, file(id))
    log.info("Took in {} as {}", file.fileName, file(id).fileName)
    return id
  }

  private fun put(id: String, profile: Profile): ProfileInfo {
    write(id, profile, now())
    return infoOf(id, entries.getValue(id))
  }

  /** The file first, through a temporary one, so what is listed is what the next start will find. */
  private fun write(id: String, profile: Profile, savedAt: Long) {
    // Measured as written: name, indentation and all make it longer than what was sent.
    val bytes = ProfileJson.encodeToString(profile).encodeToByteArray()
    if (bytes.size > MAX_PROFILE_BYTES) throw ProfileTooLargeException()
    folder.createDirectories()
    val target = file(id)
    val tmp = target.resolveSibling("$id.json.tmp")
    try {
      tmp.writeBytes(bytes)
      Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    } finally {
      tmp.deleteIfExists()
    }
    entries[id] = Entry(profile, savedAt)
    publish()
  }

  private fun publish() {
    state.value =
      entries.map { (id, entry) -> infoOf(id, entry) }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
  }

  private fun infoOf(id: String, entry: Entry) =
    ProfileInfo(id, entry.profile.name, entry.profile.revision, entry.savedAt)

  /** Only ever called with an id this store made or [ID] let through, so it can't leave the folder. */
  private fun file(id: String): Path = folder.resolve("$id.json")

  private fun freshId(): String {
    while (true) {
      val id = "profile-" + Random.nextLong(0, Long.MAX_VALUE).toString(36)
      if (id !in entries && !file(id).exists()) return id
    }
  }

  private fun cleanName(name: String): String? = name.map {
    if (it.isISOControl()) ' ' else it
  }.joinToString("").trim().take(MAX_PROFILE_NAME).trim().ifEmpty { null }

  /** [name] made presentable, and told apart from every other profile's: they are picked by name. */
  private fun freeName(name: String, except: String? = null): String {
    val taken = entries.filterKeys { it != except }.values.mapTo(mutableSetOf()) { it.profile.name.lowercase() }
    // "Tablet (2)" copied again is "Tablet (3)", not "Tablet (2) (2)".
    val wanted = cleanName(name) ?: UNNAMED
    if (wanted.lowercase() !in taken) return wanted
    val base = wanted.replace(COUNTER, "").ifEmpty { UNNAMED }
    return generateSequence(2) { it + 1 }
      .map { n -> " ($n)".let { base.take(MAX_PROFILE_NAME - it.length).trimEnd() + it } }
      .first { it.lowercase() !in taken }
  }

  private companion object {
    val ID = Regex("[A-Za-z0-9_-]{1,64}")
    val COUNTER = Regex(""" \(\d+\)$""")
    const val UNNAMED = "Profile"
  }
}
