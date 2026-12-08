package net.vertexdezign.vdt.server

import net.vertexdezign.vdt.UpdateCheck
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdateCheckerTest {
  private fun v(text: String) = SemVer.parse(text)!!

  private fun release(tag: String, prerelease: Boolean = false, draft: Boolean = false) =
    GitHubRelease(tag, "https://github.com/VertexDezign/VDTelemetry/releases/tag/$tag", draft, prerelease)

  @Test
  fun versionsSortAsSemverSays() {
    val ordered =
      listOf(
        "0.9.0",
        "1.0.0-alpha",
        "1.0.0-alpha.1",
        "1.0.0-beta",
        "1.0.0-beta.2",
        "1.0.0-beta.10",
        "1.0.0-rc.1",
        "1.0.0",
        "1.0.1",
        "1.2.0",
        "10.0.0",
      ).map(::v)
    assertEquals(ordered, ordered.shuffled().sorted())
  }

  @Test
  fun readsTheTagsTheReleaseWorkflowWrites() {
    assertEquals("1.0.0-beta.2", SemVer.parse("v1.0.0-beta.2").toString())
    assertEquals("1.0.0", SemVer.parse("v1.0.0").toString())
    assertEquals(v("1.0.0"), SemVer.parse("1.0.0+build.5"))
    assertNull(SemVer.parse("nightly"))
    assertNull(SemVer.parse("v1.0"))
    assertNull(SemVer.parse("1.0.0-"))
  }

  @Test
  fun aBetaHearsOfTheNextBetaAndOfTheRelease() {
    val releases = listOf(release("v1.0.0-beta.1", true), release("v1.0.0-beta.2", true))
    assertEquals("1.0.0-beta.2", UpdateChecker.newerRelease(v("1.0.0-beta.1"), releases)?.first.toString())
    val withFinal = releases + release("v1.0.0")
    assertEquals("1.0.0", UpdateChecker.newerRelease(v("1.0.0-beta.2"), withFinal)?.first.toString())
  }

  /** Someone on a full release chose stable, and is not sent onto the next beta. */
  @Test
  fun aReleaseHearsOnlyOfReleases() {
    val releases = listOf(release("v1.0.0"), release("v1.1.0-beta.1", true))
    assertNull(UpdateChecker.newerRelease(v("1.0.0"), releases))
    assertEquals("1.1.0", UpdateChecker.newerRelease(v("1.0.0"), releases + release("v1.1.0"))?.first.toString())
  }

  @Test
  fun draftsAndOddTagsNeverCount() {
    val releases = listOf(release("v2.0.0", draft = true), release("latest"), release("v1.0.0"))
    assertNull(UpdateChecker.newerRelease(v("1.0.0"), releases))
  }

  @Test
  fun anAnswerIsUpToDateOrNamesTheRelease() {
    val body =
      """[{"tag_name":"v1.0.1","html_url":"https://example/v1.0.1","draft":false,"prerelease":false,"assets":[]},
         {"tag_name":"v1.0.0","html_url":"https://example/v1.0.0","draft":false,"prerelease":false}]"""
    assertEquals(
      UpdateCheck("1.0.0", "1.0.1", "https://example/v1.0.1"),
      UpdateChecker(v("1.0.0")) { body }.check(),
    )
    assertEquals(UpdateCheck("1.0.1"), UpdateChecker(v("1.0.1")) { body }.check())
  }

  /** No network, a rate limit, an answer we don't understand: no outcome, and no exception. */
  @Test
  fun aFailedCheckIsNoAnswer() {
    assertNull(UpdateChecker(v("1.0.0")) { error("offline") }.check())
    assertNull(UpdateChecker(v("1.0.0")) { """{"message":"API rate limit exceeded"}""" }.check())
  }

  /** Run from the classes folder, as the tests are, there is no manifest version: no check. */
  @Test
  fun aBuildWithoutAReleaseVersionIsNotChecked() {
    assertTrue(TerminalVersion.released == null)
  }
}
