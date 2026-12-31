package net.vertexdezign.vdt

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray

/**
 * The format [Profile] files are written in. Bumped when an older terminal could no longer read
 * [ProfileContent] for what it is — the pages' own storage key moving on (`vdt.pages.v3`), say. A file
 * from a newer format is refused rather than half read; a new widget needs no bump, since the app turns
 * a widget it doesn't know into empty space.
 */
const val PROFILE_FORMAT = 1

/** The longest name a profile keeps; it has to fit a menu row on a phone. */
const val MAX_PROFILE_NAME = 40

/**
 * How profiles are written, on the wire and on disk alike — an exported profile is the same file the
 * server keeps. Defaults are written out, so [Profile.format] is always there to be checked.
 */
val ProfileJson: Json = Json {
  ignoreUnknownKeys = true
  encodeDefaults = true
  prettyPrint = true
}

/**
 * What a dashboard's layout is made of: its pages, the pinned screens in the bottom bar and each
 * tile's view state (a map's zoom and filters).
 *
 * What is *not* here is as deliberate. Theme, size, language and number style answer to the device and
 * the room it is in, so two devices on one profile keep their own.
 *
 * [pages] and [favourites] are the app's own stored lists, carried as they are: the page model lives in
 * the app, and nothing on the server has any business understanding it.
 */
@Serializable
data class ProfileContent(
  val pages: JsonArray,
  val favourites: JsonArray,
  /** Tile view state by `<instance id>.<setting>`, as the strings the browser's storage holds. */
  val widgets: Map<String, String> = emptyMap(),
)

/** One saved layout: `<dataDir>/profiles/<id>.json`, and what Export writes. */
@Serializable
data class Profile(
  val format: Int = PROFILE_FORMAT,
  val name: String,
  /** Counts the saves. A device saves against the revision it last saw, and is refused if that is old. */
  val revision: Long = 1,
  val content: ProfileContent,
)

/** A profile as the lists show it. */
@Serializable
data class ProfileInfo(val id: String, val name: String, val revision: Long, val savedAtEpochMs: Long)

/** A dashboard's layout saved as a new profile: the body of `POST /api/profiles`. */
@Serializable
data class NewProfile(val name: String, val content: ProfileContent)

/**
 * Which profile a dashboard uses, as it tells the server — `POST /api/profile-in-use`; null for a
 * layout of its own. Over HTTP rather than the WebSocket for [WakeLockReport]'s reason: it is about the
 * browser, and every [ClientMessage] ends up in front of the mod.
 */
@Serializable
data class ProfileInUse(val profile: String? = null)
