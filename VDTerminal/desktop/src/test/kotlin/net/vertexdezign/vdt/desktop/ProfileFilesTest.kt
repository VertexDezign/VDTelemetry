package net.vertexdezign.vdt.desktop

import net.vertexdezign.vdt.server.ProfileStore
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals

class ProfileFilesTest {
  private val dir: File = createTempDirectory("vdt-profile-files").toFile()
  private val store = ProfileStore(dir.toPath())
  private val id = store
    .also { it.import("""{"format":1,"name":"Tablet","content":{"pages":[],"favourites":[]}}""") }
    .profiles.value.single().id

  @Test
  fun aNameBecomesAFileNameAnySystemTakes() {
    assertEquals("Tablet_ links_rechts", ProfileFiles.suggestedName("Tablet: links/rechts"))
    assertEquals("Profile", ProfileFiles.suggestedName("..."))
  }

  @Test
  fun anExportedFileImports() {
    val file = File(dir, "shared.json")
    assertEquals(ProfileOutcome.Exported(file.path), ProfileFiles.export(store, id, file))
    assertEquals(ProfileOutcome.Imported("Tablet (2)"), ProfileFiles.import(store, file))
  }

  @Test
  fun aFileTheDialogDidNotAskAboutIsNotReplaced() {
    val there = File(dir, "shared.json").apply { writeText("mine") }
    assertEquals(ProfileOutcome.Exists(there.path), ProfileFiles.export(store, id, File(dir, "shared")))
    assertEquals("mine", there.readText())
    // Named in full, the dialog has asked.
    assertEquals(ProfileOutcome.Exported(there.path), ProfileFiles.export(store, id, there))
  }

  @Test
  fun anyOtherFileIsRefused() {
    assertEquals(ProfileOutcome.NotAProfile, ProfileFiles.import(store, File(dir, "a.json").apply { writeText("[]") }))
  }
}
