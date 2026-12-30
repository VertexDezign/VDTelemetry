package net.vertexdezign.vdt.app.profiles

import com.russhwolf.settings.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import net.vertexdezign.vdt.PROFILE_FORMAT
import net.vertexdezign.vdt.ProfileContent
import net.vertexdezign.vdt.ProfileInfo
import net.vertexdezign.vdt.ServerMessage
import net.vertexdezign.vdt.app.pages.Page
import net.vertexdezign.vdt.app.pages.PageStore
import net.vertexdezign.vdt.app.state.Favourite
import net.vertexdezign.vdt.app.state.FavouritesStore
import net.vertexdezign.vdt.app.widgets.WidgetSettings
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** The profile this device's layout is a copy of. */
@Serializable
data class ProfileLink(
  val id: String,
  /** The revision the copy was taken from, or last saved as. */
  val revision: Long,
  /** Whether the layout was changed here since. */
  val dirty: Boolean = false,
  /**
   * Whether the device still follows the profile. One that stopped keeps the link: while it is not
   * [dirty] its layout is known to be safe in the profile, and changing away from it loses nothing.
   */
  val following: Boolean = true,
)

/** Something about the profile the user has to know, or decide. */
sealed interface ProfileNotice {
  /** Another device changed the layout. Offered, not taken: tiles must not move under a driver's thumb. */
  data class Changed(val name: String) : ProfileNotice

  /** Both this device and another changed it; one of the two has to give way. */
  data class Conflict(val name: String) : ProfileNotice

  /**
   * The change could not be saved on the server; it is still on this device. [reason] is technical and
   * shown as it is: without it neither the user nor a bug report has anything to go by.
   */
  data class NotSaved(val reason: String?) : ProfileNotice

  data class NotLoaded(val reason: String?) : ProfileNotice

  /** The server was updated under this open page, which therefore no longer saves (see [ProfileSync]). */
  data object Outdated : ProfileNotice
}

/**
 * Keeps this device's layout — pages, pins, tile view state — in step with a profile on the server.
 *
 * The browser's storage stays what the app runs on; a profile is a copy that is saved to a moment after
 * every change to a page or pin, and loaded from when it is newer. The first list the server sends after
 * the page opened is acted on at once, since nobody is using the layout yet; from then on a newer version
 * is only offered ([ProfileNotice.Changed]).
 *
 * View state is a passenger. A pinch writes a zoom on every frame, so it never causes a save, and a newer
 * version of the profile in use doesn't touch the zoom this device has (see [WidgetSettings.restore]).
 *
 * **Nothing the user arranged is ever dropped unasked.** A layout that exists only on this device is saved
 * as a profile of its own before another takes its place — which matters most when the change comes from
 * the desktop app, to a phone nobody is looking at.
 *
 * A page left open across an update of the server stops saving: a widget it doesn't know is empty space
 * to it (see [PageStore]), and saved, would be empty space for every device on the profile.
 */
class ProfileSync(
  private val scope: CoroutineScope,
  private val settings: Settings,
  private val pages: PageStore,
  private val favourites: FavouritesStore,
  private val api: ProfileApi,
  /** What a layout saved to make room for another is called, in the device's language. */
  private val ownLayoutName: () -> String,
  private val saveDelay: Duration = 2.seconds,
) {
  /** What a save is about: a change to either is one, a change to view state is not. */
  private data class Layout(val pages: List<Page>, val favourites: List<Favourite>)

  private class Unanswered(val id: String, val content: ProfileContent)

  private val json = Json { ignoreUnknownKeys = true }

  private var linked: ProfileLink? =
    settings.getStringOrNull(KEY)?.let { runCatching { json.decodeFromString<ProfileLink>(it) }.getOrNull() }

  private val _inUse = MutableStateFlow(followed(linked))

  /** The id of the profile this device follows, or null for a layout of its own. */
  val inUse: StateFlow<String?> = _inUse.asStateFlow()

  private val _profiles = MutableStateFlow<List<ProfileInfo>>(emptyList())
  val profiles: StateFlow<List<ProfileInfo>> = _profiles.asStateFlow()

  private val _notice = MutableStateFlow<ProfileNotice?>(null)
  val notice: StateFlow<ProfileNotice?> = _notice.asStateFlow()

  private val _generation = MutableStateFlow(0)

  /** Counts the layouts taken from a profile. Widgets read their view state once, so each is a fresh start. */
  val generation: StateFlow<Int> = _generation.asStateFlow()

  // One exchange with the server at a time: a list that arrives while a save is under way is looked at
  // when its answer is in, or this device's own save would be taken for somebody else's.
  private val exchange = Mutex()

  /** The layout as the profile has it, or null when it is not known: changed before this page opened. */
  private var synced: Layout? = if (linked?.dirty == false) layout() else null
  private var pendingSave: Job? = null

  /** Whether the server's list has come, and been acted on once. */
  private var listed = false
  private var settled = false

  private var terminal: String? = null
  private var outdated = false
  private var dismissedRevision = -1L

  /** Why the last request got no usable answer, for the notice about it. */
  private var failure: String? = null

  /** What the user asked for that could not be saved, for [retry]; null when it was an ordinary save. */
  private var refused: (suspend () -> Unit)? = null

  /**
   * The saves that got no answer since the last that did; the pages and pins of one, found on the server,
   * are no one else's change. All of them: the one that arrived need not be the latest.
   */
  private var unanswered: List<Unanswered> = emptyList()

  fun start(messages: Flow<ServerMessage>) {
    scope.launch { merge(pages.pages.map { }, favourites.favourites.map { }).collect { onEdit() } }
    scope.launch {
      messages.collect { message ->
        when (message) {
          is ServerMessage.Profiles -> onList(message)
          is ServerMessage.UseProfile -> message.profile?.let { use(it) } ?: stopFollowing()
          else -> Unit
        }
      }
    }
  }

  /** Changes to the profile [id]; this device's layout is saved first if it is nowhere else. */
  suspend fun use(id: String): Unit = exchange.withLock {
    if (followed(linked) == id) return@withLock
    refused = null
    when {
      !secureLayout() -> refused = { use(id) }

      // Changed while it was being saved: what is on the server is not what loading would replace.
      synced != null && layout() != synced -> _notice.value = ProfileNotice.NotLoaded(null)

      else -> load(id, keepViewState = false)
    }
  }

  /** Keeps the layout as it is, but as this device's own: no longer saved to, or updated from, the profile. */
  suspend fun stopFollowing(): Unit = exchange.withLock {
    val link = linked?.takeIf { it.following } ?: return@withLock
    if (link.dirty && !outdated && listing(link.id) != null) save(link)
    linked?.let { setLink(it.copy(following = false)) }
    _notice.value = null
  }

  /** Saves this device's layout as a new profile called [name], and follows it. */
  suspend fun saveAsNew(name: String): Unit = exchange.withLock {
    if (create(name, following = true)) {
      refused = null
      _notice.value = null
    } else {
      refused = { saveAsNew(name) }
      _notice.value = ProfileNotice.NotSaved(failure)
    }
  }

  /** The answer to [ProfileNotice.Changed], and to a [ProfileNotice.Conflict] that the other device wins. */
  suspend fun takeTheirs(): Unit = exchange.withLock {
    followed(linked)?.let { load(it, keepViewState = true) }
  }

  /** The answer to a [ProfileNotice.Conflict] that this device wins. */
  suspend fun keepMine(): Unit = exchange.withLock {
    val link = linked?.takeIf { it.following } ?: return@withLock
    listing(link.id)?.let { saveOver(link, it.revision) }
  }

  /**
   * The answer to [ProfileNotice.NotSaved]: does again what failed. The notice goes away for a moment
   * first, or one that comes straight back would look like a button that does nothing.
   */
  suspend fun retry() {
    val again = refused
    _notice.value = null
    delay(RETRY_PAUSE)
    if (again != null) again() else settle()
  }

  fun dismiss() {
    refused = null
    if (_notice.value is ProfileNotice.Changed) {
      dismissedRevision = linked?.let { listing(it.id) }?.revision ?: -1L
    }
    _notice.value = null
  }

  private fun onEdit() {
    val link = linked ?: return
    val dirty = layout() != synced
    // Stored at once, before the save it announces: a page closed in between saves when it is next opened.
    if (dirty != link.dirty) setLink(link.copy(dirty = dirty))
    pendingSave?.cancel()
    if (!dirty || !link.following) return
    pendingSave = scope.launch {
      delay(saveDelay)
      // In a job of its own: the next edit cancels this one, and must not cut off a save on its way.
      scope.launch { settle() }
    }
  }

  private suspend fun onList(message: ServerMessage.Profiles) {
    if (!listed) terminal = message.terminal
    if (message.terminal != terminal) outdated = true
    exchange.withLock {
      _profiles.value = message.data
      listed = true
    }
    settle()
  }

  /** Brings the layout and the profile together: saves what was changed here, takes or offers what is newer. */
  private suspend fun settle(): Unit = exchange.withLock {
    if (!listed) return@withLock
    val firstTime = !settled
    settled = true
    val link = linked?.takeIf { it.following }
    val info = link?.let { listing(it.id) }
    when {
      // No profile, or one deleted on the PC: the layout is this device's own.
      link == null || info == null -> _notice.value = null

      outdated -> _notice.value = ProfileNotice.Outdated

      link.dirty -> save(link)

      info.revision == link.revision -> _notice.value = null

      firstTime -> load(info.id, keepViewState = true)

      info.revision > link.revision && info.revision > dismissedRevision ->
        _notice.value = ProfileNotice.Changed(info.name)
    }
  }

  /**
   * Saves over [revision], which is known not to need asking about. Remembered before it is saved: tried
   * again, by the next page even, it goes over that version and no later one.
   */
  private suspend fun saveOver(link: ProfileLink, revision: Long): Boolean {
    val mine = link.copy(revision = revision, dirty = true)
    synced = null
    setLink(mine)
    return save(mine)
  }

  /** Saves over [link]'s revision. False when it was not saved, with the notice saying why. */
  private suspend fun save(link: ProfileLink): Boolean {
    val layout = layout()
    val content = content()
    val lost = unanswered.filter { it.id == link.id && !it.content.sameLayout(content) }
    refused = null
    unanswered = lost + Unanswered(link.id, content)
    val outcome = answered { api.save(link.id, link.revision, content) }
    if (outcome == null) {
      _notice.value = ProfileNotice.NotSaved(failure)
      return false
    }
    return when (outcome) {
      is SaveOutcome.Saved -> {
        saved(outcome.info, layout)
        true
      }

      is SaveOutcome.Conflict -> {
        list(outcome.current)
        val theirs = answered { api.load(link.id) }
        if (theirs == null) {
          // Whose change it is can't be told yet.
          _notice.value = ProfileNotice.NotSaved(failure)
          return false
        }
        unanswered = emptyList()
        when {
          theirs.content.sameLayout(content) -> {
            saved(outcome.current.copy(revision = theirs.revision), layout)
            true
          }

          // This device's own earlier save, whose answer never came: carry on from there.
          lost.any { theirs.content.sameLayout(it.content) } ->
            saveOver(link, theirs.revision)

          else -> {
            _notice.value = ProfileNotice.Conflict(outcome.current.name)
            false
          }
        }
      }

      SaveOutcome.Missing -> {
        // Deleted a moment ago; the list saying so is on its way.
        _notice.value = null
        false
      }
    }
  }

  private fun saved(info: ProfileInfo, layout: Layout) {
    list(info)
    synced = layout
    unanswered = emptyList()
    // Changed again while it was on its way: still dirty, and that edit has its own save coming.
    setLink(ProfileLink(info.id, info.revision, dirty = layout() != layout))
    _notice.value = null
  }

  private suspend fun load(id: String, keepViewState: Boolean): Boolean {
    val before = layout()
    val profile = answered { api.load(id) }?.takeIf { it.format <= PROFILE_FORMAT }
    // Both or neither: pages with pins that were not theirs would be saved to the profile as such.
    val newPages = profile?.let { pages.read(it.content.pages) }
    val newPins = profile?.let { favourites.read(it.content.favourites) }
    // Changed while the answer was on its way: that edit stays, and has its own save coming.
    if (newPages == null || newPins == null || layout() != before) {
      _notice.value = ProfileNotice.NotLoaded(failure)
      return false
    }
    pages.replaceAll(newPages)
    favourites.replaceAll(newPins)
    WidgetSettings.restore(settings, profile.content.widgets, keepOwn = keepViewState)
    synced = layout()
    unanswered = emptyList()
    pendingSave?.cancel()
    setLink(ProfileLink(id, profile.revision))
    _notice.value = null
    _generation.value++
    return true
  }

  /** Makes sure this device's layout is on the server; false when it is not, and must stay where it is. */
  private suspend fun secureLayout(): Boolean {
    val link = linked
    val safe =
      when {
        link == null -> !pages.customized && !favourites.customized
        listing(link.id) == null -> false
        !link.dirty -> true
        else -> link.following && !outdated && save(link)
      }
    if (safe || create(ownLayoutName(), following = false)) return true
    _notice.value = ProfileNotice.NotSaved(failure)
    return false
  }

  private suspend fun create(name: String, following: Boolean): Boolean {
    val layout = layout()
    val info = answered { api.create(name, content()) } ?: return false
    list(info)
    synced = layout
    setLink(ProfileLink(info.id, info.revision, dirty = layout() != layout, following = following))
    return true
  }

  /** [call]'s answer, or null when there was none: the server is away, or refused. */
  private suspend fun <T : Any> answered(call: suspend () -> T?): T? = try {
    failure = null
    call()
  } catch (e: TimeoutCancellationException) {
    println("VDT: profile request timed out: $e")
    failure = "timeout"
    null
  } catch (e: CancellationException) {
    throw e
  } catch (e: Throwable) {
    // Throwable: a failed fetch in the browser is a JS error, not an Exception.
    println("VDT: profile request failed: $e")
    failure = e.message ?: e.toString()
    null
  }

  private fun layout() = Layout(pages.pages.value, favourites.favourites.value)

  private fun content() = ProfileContent(pages.export(), favourites.export(), WidgetSettings.export(settings))

  private fun ProfileContent.sameLayout(other: ProfileContent) = pages == other.pages && favourites == other.favourites

  private fun listing(id: String): ProfileInfo? = _profiles.value.firstOrNull { it.id == id }

  /** Notes what an answer said about a profile, ahead of the list that will say it too. */
  private fun list(info: ProfileInfo) {
    val known = _profiles.value
    _profiles.value =
      if (known.any { it.id == info.id }) known.map { if (it.id == info.id) info else it } else known + info
  }

  private fun setLink(link: ProfileLink) {
    linked = link
    _inUse.value = followed(link)
    settings.putString(KEY, json.encodeToString(link))
  }

  companion object {
    const val KEY = "vdt.profile"
    private val RETRY_PAUSE = 500.milliseconds

    private fun followed(link: ProfileLink?): String? = link?.takeIf { it.following }?.id
  }
}
