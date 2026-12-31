package net.vertexdezign.vdt.server

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import net.vertexdezign.vdt.MAX_PROFILE_NAME
import net.vertexdezign.vdt.PROFILE_FORMAT
import net.vertexdezign.vdt.ProfileContent
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.createTempDirectory
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProfileStoreTest {
  private val dir: Path = createTempDirectory("vdt-profiles")
  private val folder = dir.resolve("profiles")

  private fun content(page: String) =
    ProfileContent(JsonArray(listOf(JsonPrimitive(page))), JsonArray(emptyList()), mapOf("veh-map.zoom" to "1.5"))

  private fun ProfileStore.names() = profiles.value.map { it.name }

  @Test
  fun `a profile is there after a restart`() {
    val info = ProfileStore(dir, now = { 5_000 }).create("Tablet", content("a"))
    assertEquals(1, info.revision)
    assertEquals(5_000, info.savedAtEpochMs)

    val again = ProfileStore(dir)
    assertEquals(listOf("Tablet"), again.names())
    assertEquals(content("a"), again.get(info.id)?.content)
  }

  @Test
  fun `a save counts the revision up, and an old one is refused`() {
    val store = ProfileStore(dir)
    val id = store.create("Tablet", content("a")).id

    assertEquals(2, assertIs<SaveResult.Saved>(store.save(id, 1, content("b"))).info.revision)
    assertEquals(2, assertIs<SaveResult.Conflict>(store.save(id, 1, content("c"))).current.revision)

    assertEquals(content("b"), store.get(id)?.content)
    assertIs<SaveResult.Missing>(store.save("nothing", 1, content("c")))
  }

  @Test
  fun `what would not be read back is not written`() {
    val store = ProfileStore(dir)
    val id = store.create("Tablet", content("a")).id
    // Fits as it is sent, but no longer once it is a file.
    val huge = content("x".repeat(MAX_PROFILE_BYTES - 100))
    assertFailsWith<ProfileTooLargeException> { store.save(id, 1, huge) }
    assertFailsWith<ProfileTooLargeException> { store.create("Phone", huge) }
    assertEquals(1, store.profiles.value.single().revision)
    assertEquals(content("a"), ProfileStore(dir).get(id)?.content)
  }

  @Test
  fun `a rename is no new revision`() {
    val store = ProfileStore(dir)
    val id = store.create("Tablet", content("a")).id
    assertTrue(store.rename(id, "  Cab  "))
    assertFalse(store.rename(id, " \n "))
    assertEquals("Cab" to 1L, store.profiles.value.single().let { it.name to it.revision })
    // Its own name is not one that is taken.
    assertTrue(store.rename(id, "cab"))
    assertEquals(listOf("cab"), store.names())
  }

  @Test
  fun `names are told apart and kept short`() {
    val store = ProfileStore(dir)
    val first = store.create("Tablet", content("a"))
    val second = store.duplicate(first.id)
    assertEquals("Tablet (2)", second?.name)
    assertEquals("Tablet (3)", store.duplicate(second!!.id)?.name)
    store.create("x".repeat(100), content("a"))
    val long = store.create("x".repeat(100), content("a")).name
    assertEquals(MAX_PROFILE_NAME, long.length)
    assertTrue(long.endsWith(" (2)"))
  }

  @Test
  fun `deleting takes the file along`() {
    val store = ProfileStore(dir)
    val id = store.create("Tablet", content("a")).id
    store.delete(id)
    assertEquals(emptyList(), store.names())
    assertNull(store.get(id))
    assertEquals(emptyList(), folder.listDirectoryEntries())
  }

  @Test
  fun `an exported profile comes back as a new one`() {
    val store = ProfileStore(dir)
    val id = store.create("Tablet", content("a")).id
    store.save(id, 1, content("b"))

    val imported = assertIs<ImportResult.Imported>(store.import(store.export(id)!!)).info

    assertEquals("Tablet (2)", imported.name)
    assertEquals(1, imported.revision)
    assertEquals(content("b"), store.get(imported.id)?.content)
  }

  @Test
  fun `what is no profile is refused`() {
    val store = ProfileStore(dir)
    fun problem(text: String) = assertIs<ImportResult.Refused>(store.import(text)).problem
    assertEquals(ImportProblem.NotAProfile, problem("not json"))
    assertEquals(ImportProblem.NotAProfile, problem("""{"name":"x"}"""))
    val newer = """{"format":${PROFILE_FORMAT + 1},"name":"x","content":{"pages":[],"favourites":[]}}"""
    assertEquals(ImportProblem.TooNew, problem(newer))
    assertEquals(emptyList(), store.names())
  }

  @Test
  fun `a file copied in by hand is taken in, and a broken one left alone`() {
    folder.createDirectories()
    val text = """{"format":1,"name":"Hans","content":{"pages":[],"favourites":[]}}"""
    folder.resolve("Hans' tablet.json").writeText(text)
    folder.resolve("broken.json").writeText("{")

    val store = ProfileStore(dir)

    assertEquals(listOf("Hans"), store.names())
    val id = store.profiles.value.single().id
    assertEquals(setOf("$id.json", "broken.json"), folder.listDirectoryEntries().mapTo(mutableSetOf()) { it.name })
    assertEquals("{", folder.resolve("broken.json").readText())
    assertEquals(listOf(id), ProfileStore(dir).profiles.value.map { it.id })
  }

  @Test
  fun `an id is never a way out of the folder`() {
    dir.resolve("secret.json").writeText("""{"format":1,"name":"x","content":{"pages":[],"favourites":[]}}""")
    val store = ProfileStore(dir)
    assertNull(store.get("../secret"))
    store.delete("../secret")
    assertTrue(dir.resolve("secret.json").exists())
  }
}
