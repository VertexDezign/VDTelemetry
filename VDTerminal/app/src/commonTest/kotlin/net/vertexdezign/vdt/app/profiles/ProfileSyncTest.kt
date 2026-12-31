package net.vertexdezign.vdt.app.profiles

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import net.vertexdezign.vdt.Profile
import net.vertexdezign.vdt.ProfileContent
import net.vertexdezign.vdt.ProfileInfo
import net.vertexdezign.vdt.ServerMessage
import net.vertexdezign.vdt.app.pages.PageStore
import net.vertexdezign.vdt.app.state.Favourite
import net.vertexdezign.vdt.app.state.FavouritesStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The server's side, in memory, with the ways it can fail to answer. */
private class FakeApi : ProfileApi {
  val stored = mutableMapOf<String, Profile>()
  var away = false

  /** The next save is written, but its answer gets lost on the way. */
  var loseAnswer = false

  /** Runs once, while the next load's answer is on its way. */
  var duringLoad: (() -> Unit)? = null

  /** Runs once, before the next save fails or is looked at. */
  var beforeSave: (() -> Unit)? = null

  /** Loads get no answer, though saves do. */
  var loadsFail = false

  /** Runs once, while the answer to the next save or new profile is on its way. */
  var duringWrite: (() -> Unit)? = null

  private fun written() = duringWrite?.also { duringWrite = null }?.invoke()

  private fun info(id: String) = stored.getValue(id).let { ProfileInfo(id, it.name, it.revision, 0) }

  fun list() = ServerMessage.Profiles(stored.keys.map(::info))

  /** Another device's save. */
  fun saveElsewhere(id: String, content: ProfileContent) {
    stored[id] = stored.getValue(id).let { it.copy(revision = it.revision + 1, content = content) }
  }

  override suspend fun load(id: String): Profile? {
    if (away || loadsFail) error("away")
    duringLoad?.also { duringLoad = null }?.invoke()
    return stored[id]
  }

  override suspend fun save(id: String, baseRevision: Long, content: ProfileContent): SaveOutcome {
    beforeSave?.also { beforeSave = null }?.invoke()
    if (away) error("away")
    val there = stored[id] ?: return SaveOutcome.Missing
    if (there.revision != baseRevision) return SaveOutcome.Conflict(info(id))
    saveElsewhere(id, content)
    if (loseAnswer) {
      loseAnswer = false
      error("lost")
    }
    written()
    return SaveOutcome.Saved(info(id))
  }

  override suspend fun create(name: String, content: ProfileContent): ProfileInfo {
    if (away) error("away")
    val id = "p${stored.size + 1}"
    stored[id] = Profile(name = name, content = content)
    written()
    return info(id)
  }
}

/** One browser: its storage outlives [open], which is the page being loaded. */
@OptIn(ExperimentalCoroutinesApi::class)
private class Device(private val test: TestScope, private val api: FakeApi) {
  val settings = MapSettings()
  lateinit var pages: PageStore
  lateinit var favourites: FavouritesStore
  lateinit var sync: ProfileSync
  private lateinit var messages: Channel<ServerMessage>

  init {
    open()
  }

  fun open() {
    pages = PageStore(settings)
    favourites = FavouritesStore(settings)
    messages = Channel(Channel.UNLIMITED)
    sync = ProfileSync(test.backgroundScope, settings, pages, favourites, api, { "Saved layout" })
    sync.start(messages.receiveAsFlow())
    test.runCurrent()
  }

  fun receive(message: ServerMessage = api.list()) {
    messages.trySend(message)
    test.runCurrent()
  }

  /** A change to the layout, and the pause after which it is saved. */
  fun edit(title: String) {
    rename(title)
    settle()
  }

  fun rename(title: String) {
    pages.update(pages.pages.value.first().copy(title = title))
    test.runCurrent()
  }

  fun settle() {
    test.advanceTimeBy(3_000)
    test.runCurrent()
  }

  val title get() = pages.pages.value.first().title
}

private fun FakeApi.titleOf(id: String) = stored.getValue(id).content.pages.first().toString()

class ProfileSyncTest {
  private val api = FakeApi()

  private fun test(block: suspend TestScope.() -> Unit) = runTest { block() }

  /** A device whose layout "One" was saved as the profile `p1`. */
  private suspend fun TestScope.linked(): Device = Device(this, api).apply {
    receive()
    rename("One")
    sync.saveAsNew("Tablet")
    receive()
  }

  /** What another device on the profile would save: this one's layout with the first page renamed. */
  private fun TestScope.elsewhere(title: String): ProfileContent {
    val other = Device(this, FakeApi())
    other.rename(title)
    return ProfileContent(other.pages.export(), other.favourites.export())
  }

  @Test
  fun aDeviceWithoutAProfileKeepsToItself() = test {
    val device = Device(this, api)
    device.receive()
    device.edit("Mine")
    assertTrue(api.stored.isEmpty())
    assertNull(device.sync.inUse.value)
  }

  @Test
  fun anEditIsSavedAfterAPause() = test {
    val device = linked()
    assertEquals("p1", device.sync.inUse.value)
    device.rename("Two")
    assertEquals(1, api.stored.getValue("p1").revision)
    device.settle()
    assertEquals(2, api.stored.getValue("p1").revision)
    assertTrue("Two" in api.titleOf("p1"))
    // Its own save, come back in the list, is no news.
    device.receive()
    assertNull(device.sync.notice.value)
  }

  @Test
  fun aPinIsAnEditAndAZoomIsNot() = test {
    val device = linked()
    device.settings.putString("vdt.widget.veh-map.zoom", "2.0")
    device.settle()
    assertEquals(1, api.stored.getValue("p1").revision)
    device.favourites.toggle(Favourite(Favourite.Kind.App, "map"))
    device.settle()
    assertEquals(2, api.stored.getValue("p1").revision)
    // The zoom goes along with it.
    assertEquals("2.0", api.stored.getValue("p1").content.widgets["veh-map.zoom"])
  }

  @Test
  fun aNewerVersionIsTakenOnOpeningAndOfferedAfterwards() = test {
    val device = linked()
    api.saveElsewhere("p1", elsewhere("Two"))
    device.open()
    device.receive()
    assertEquals("Two", device.title)
    assertNull(device.sync.notice.value)

    api.saveElsewhere("p1", elsewhere("Three"))
    device.receive()
    assertEquals("Two", device.title)
    assertEquals(ProfileNotice.Changed("Tablet"), device.sync.notice.value)
    device.sync.takeTheirs()
    assertEquals("Three", device.title)
    assertNull(device.sync.notice.value)
    // Taking it is not a change to be saved again.
    device.settle()
    assertEquals(3, api.stored.getValue("p1").revision)
  }

  @Test
  fun aDismissedVersionIsNotOfferedAgain() = test {
    val device = linked()
    api.saveElsewhere("p1", elsewhere("Two"))
    device.receive()
    device.sync.dismiss()
    device.receive()
    assertNull(device.sync.notice.value)
    api.saveElsewhere("p1", elsewhere("Three"))
    device.receive()
    assertIs<ProfileNotice.Changed>(device.sync.notice.value)
  }

  @Test
  fun aNewerVersionLeavesThisDevicesZoomAlone() = test {
    val device = linked()
    device.settings.putString("vdt.widget.veh-map.zoom", "2.0")
    val theirs = elsewhere("Two").copy(widgets = mapOf("veh-map.zoom" to "4.0", "farm-map.zoom" to "3.0"))
    api.saveElsewhere("p1", theirs)
    device.receive()
    device.sync.takeTheirs()
    assertEquals("2.0", device.settings.getStringOrNull("vdt.widget.veh-map.zoom"))
    assertEquals("3.0", device.settings.getStringOrNull("vdt.widget.farm-map.zoom"))
  }

  @Test
  fun changedOnBothSidesTheUserDecides() = test {
    val device = linked()
    api.saveElsewhere("p1", elsewhere("Theirs"))
    device.edit("Mine")
    assertEquals(ProfileNotice.Conflict("Tablet"), device.sync.notice.value)
    assertTrue("Theirs" in api.titleOf("p1"))

    device.sync.keepMine()
    assertTrue("Mine" in api.titleOf("p1"))
    assertNull(device.sync.notice.value)

    api.saveElsewhere("p1", elsewhere("Theirs"))
    device.edit("Mine again")
    device.sync.takeTheirs()
    assertEquals("Theirs", device.title)
    assertNull(device.sync.notice.value)
  }

  @Test
  fun anEditMadeWhileTheServerWasAwayIsSavedWhenItIsBack() = test {
    val device = linked()
    api.away = true
    device.edit("Two")
    assertEquals(ProfileNotice.NotSaved("away"), device.sync.notice.value)
    // Even by the page opened next.
    api.away = false
    device.open()
    device.receive()
    assertEquals("Two", device.title)
    assertTrue("Two" in api.titleOf("p1"))
    assertNull(device.sync.notice.value)
  }

  @Test
  fun aSaveWhoseAnswerWasLostIsNotTakenForSomeoneElses() = test {
    val device = linked()
    api.loseAnswer = true
    device.edit("Two")
    device.edit("Three")
    assertNull(device.sync.notice.value)
    assertTrue("Three" in api.titleOf("p1"))
    assertEquals(3, api.stored.getValue("p1").revision)
  }

  @Test
  fun aLayoutThatIsNowhereElseIsSavedBeforeAnotherTakesItsPlace() = test {
    linked()
    val phone = Device(this, api)
    phone.receive()
    phone.rename("Phone")
    // As the desktop app asks for it.
    phone.receive(ServerMessage.UseProfile("p1"))
    assertEquals("One", phone.title)
    assertEquals("p1", phone.sync.inUse.value)
    assertEquals("Saved layout", api.stored.getValue("p2").name)
    assertTrue("Phone" in api.titleOf("p2"))
  }

  @Test
  fun theStarterPagesAreNotWorthSaving() = test {
    linked()
    val phone = Device(this, api)
    phone.receive()
    phone.sync.use("p1")
    assertEquals("One", phone.title)
    assertEquals(setOf("p1"), api.stored.keys)
  }

  @Test
  fun aLayoutThatCanNotBeSavedStays() = test {
    linked()
    val phone = Device(this, api)
    phone.receive()
    phone.rename("Phone")
    api.away = true
    phone.sync.use("p1")
    assertEquals("Phone", phone.title)
    assertNull(phone.sync.inUse.value)
    assertEquals(ProfileNotice.NotSaved("away"), phone.sync.notice.value)
  }

  @Test
  fun aDeviceThatStoppedFollowingComesBackWithoutLeavingACopy() = test {
    val device = linked()
    device.receive(ServerMessage.UseProfile(null))
    assertNull(device.sync.inUse.value)
    device.sync.use("p1")
    assertEquals("p1", device.sync.inUse.value)
    assertEquals(setOf("p1"), api.stored.keys)

    // Changed in between it is a layout of its own, and worth one.
    device.sync.stopFollowing()
    device.edit("Mine")
    assertEquals(1, api.stored.getValue("p1").revision)
    device.sync.use("p1")
    assertEquals("One", device.title)
    assertTrue("Mine" in api.titleOf("p2"))
  }

  @Test
  fun aDeletedProfileLeavesTheLayoutToTheDevice() = test {
    val device = linked()
    api.stored.clear()
    device.receive()
    device.edit("Two")
    assertEquals("Two", device.title)
    assertNull(device.sync.notice.value)
    assertTrue(api.stored.isEmpty())
  }

  @Test
  fun anEditMadeWhileAProfileLoadsIsKept() = test {
    val device = linked()
    api.saveElsewhere("p1", elsewhere("Theirs"))
    device.receive()
    api.duringLoad = { device.pages.update(device.pages.pages.value.first().copy(title = "Mine")) }
    device.sync.takeTheirs()
    assertEquals("Mine", device.title)
    device.settle()
    assertIs<ProfileNotice.Conflict>(device.sync.notice.value)
  }

  @Test
  fun aPageFromBeforeAnUpdateNoLongerSaves() = test {
    val device = Device(this, api)
    device.receive(api.list().copy(terminal = "1.0"))
    device.sync.saveAsNew("Tablet")
    device.receive(api.list().copy(terminal = "1.1"))
    assertEquals(ProfileNotice.Outdated, device.sync.notice.value)
    device.edit("Two")
    assertEquals(1, api.stored.getValue("p1").revision)

    // Loaded anew it saves what was held back.
    device.open()
    device.receive(api.list().copy(terminal = "1.1"))
    assertTrue("Two" in api.titleOf("p1"))
    assertNull(device.sync.notice.value)
  }

  @Test
  fun takingALayoutCountsAGeneration() = test {
    val device = linked()
    val before = device.sync.generation.value
    device.edit("Two")
    assertEquals(before, device.sync.generation.value)
    api.saveElsewhere("p1", elsewhere("Three"))
    device.receive()
    device.sync.takeTheirs()
    assertNotEquals(before, device.sync.generation.value)
    assertFalse(device.settings.keys.isEmpty())
  }

  @Test
  fun tryingAgainDoesWhatFailed() = test {
    val device = linked()
    api.away = true
    device.edit("Two")
    device.sync.retry()
    // Still away: said again, not swallowed.
    assertEquals(ProfileNotice.NotSaved("away"), device.sync.notice.value)
    api.away = false
    device.sync.retry()
    assertNull(device.sync.notice.value)
    assertTrue("Two" in api.titleOf("p1"))

    // Not only a save: a new profile, and a change to another one.
    val phone = Device(this, api)
    phone.receive()
    phone.rename("Phone")
    api.away = true
    phone.sync.saveAsNew("Phone")
    api.away = false
    phone.sync.retry()
    assertEquals("Phone", api.stored.getValue("p2").name)

    val other = Device(this, api)
    other.receive()
    other.rename("Other")
    api.away = true
    other.sync.use("p1")
    api.away = false
    other.sync.retry()
    assertEquals("p1", other.sync.inUse.value)
  }

  @Test
  fun keepingMineTriedAgainDoesNotAskAgain() = test {
    val device = linked()
    api.saveElsewhere("p1", elsewhere("Theirs"))
    device.edit("Mine")
    api.away = true
    device.sync.keepMine()
    assertEquals(ProfileNotice.NotSaved("away"), device.sync.notice.value)
    api.away = false
    device.sync.retry()
    assertNull(device.sync.notice.value)
    assertTrue("Mine" in api.titleOf("p1"))
  }

  @Test
  fun keepingMineIsNoDecisionAboutALaterVersion() = test {
    val device = linked()
    api.saveElsewhere("p1", elsewhere("Theirs"))
    device.edit("Mine")
    api.away = true
    device.sync.keepMine()
    api.away = false
    api.saveElsewhere("p1", elsewhere("Theirs again"))
    device.sync.retry()
    assertEquals(ProfileNotice.Conflict("Tablet"), device.sync.notice.value)
    assertTrue("Theirs again" in api.titleOf("p1"))
  }

  @Test
  fun aLostAnswerIsAboutItsOwnProfileOnly() = test {
    val device = linked()
    api.loseAnswer = true
    device.edit("Two")
    val lost = api.stored.getValue("p1").content
    device.rename("Three")
    device.sync.saveAsNew("Other")
    // Someone else happens to save to the new one what was lost on the way to the old.
    api.saveElsewhere("p2", lost)
    device.edit("Four")
    assertEquals(ProfileNotice.Conflict("Other"), device.sync.notice.value)
    assertTrue("Two" in api.titleOf("p2"))
  }

  @Test
  fun anEditMadeWhileTheLayoutIsSecuredIsKept() = test {
    // On a profile, and on a layout of its own.
    val device = linked()
    val phone = Device(this, api)
    phone.receive()
    phone.rename("Phone")
    phone.sync.saveAsNew("Phone")
    phone.rename("Phone 2")
    api.duringWrite = { phone.rename("Phone 3") }
    phone.sync.use("p1")
    assertEquals("Phone 3", phone.title)
    assertIs<ProfileNotice.NotLoaded>(phone.sync.notice.value)
    phone.settle()
    assertTrue("Phone 3" in api.titleOf("p2"))

    device.sync.stopFollowing()
    device.rename("Mine")
    api.duringWrite = { device.rename("Mine 2") }
    device.sync.use("p2")
    assertEquals("Mine 2", device.title)
    assertIs<ProfileNotice.NotLoaded>(device.sync.notice.value)
  }

  @Test
  fun aProfileWithPinsItCanNotReadIsNotTakenHalf() = test {
    val device = linked()
    val pins = JsonArray(listOf(JsonObject(mapOf("kind" to JsonPrimitive("Future"), "id" to JsonPrimitive("x")))))
    api.saveElsewhere("p1", elsewhere("Theirs").copy(favourites = pins))
    device.receive()
    device.sync.takeTheirs()
    assertEquals("One", device.title)
    assertIs<ProfileNotice.NotLoaded>(device.sync.notice.value)
  }

  @Test
  fun aLostAnswerIsRememberedPastAFailedSave() = test {
    val device = linked()
    api.loseAnswer = true
    device.edit("Two")
    api.away = true
    device.edit("Three")
    device.sync.retry()
    api.away = false
    device.sync.retry()
    assertNull(device.sync.notice.value)
    assertTrue("Three" in api.titleOf("p1"))
  }

  @Test
  fun aConflictIsOnlyOneOnceTheOtherVersionWasSeen() = test {
    val device = linked()
    api.loseAnswer = true
    device.edit("Two")
    api.loadsFail = true
    device.edit("Three")
    assertEquals(ProfileNotice.NotSaved("away"), device.sync.notice.value)
    api.loadsFail = false
    device.sync.retry()
    assertNull(device.sync.notice.value)
    assertTrue("Three" in api.titleOf("p1"))
  }

  @Test
  fun anEditThatIsInTheCopyDoesNotStopTheSwitch() = test {
    val device = linked()
    val phone = Device(this, api)
    phone.receive()
    phone.rename("Phone")
    phone.sync.saveAsNew("Phone")
    // The save meets a conflict, and the layout changes before a copy of it is made instead.
    api.saveElsewhere("p2", elsewhere("Theirs"))
    phone.rename("Phone 2")
    api.beforeSave = { phone.rename("Phone 3") }
    phone.sync.use("p1")
    assertEquals(device.title, phone.title)
    assertEquals("p1", phone.sync.inUse.value)
    assertTrue("Phone 3" in api.titleOf("p3"))
  }

  @Test
  fun aLostAnswerFoundIsRememberedWhenTheNextSaveFails() = test {
    val device = linked()
    api.loseAnswer = true
    device.edit("Two")
    // The save meets "Two", knows it for its own, and the server goes away before "Three" is written.
    api.duringLoad = { api.away = true }
    device.edit("Three")
    assertEquals(ProfileNotice.NotSaved("away"), device.sync.notice.value)
    api.away = false
    // Even by the page opened next.
    device.open()
    device.receive()
    assertNull(device.sync.notice.value)
    assertTrue("Three" in api.titleOf("p1"))
  }
}
