package net.vertexdezign.vdt.server

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/**
 * What the update check found: this terminal's [current] version and, when GitHub has a newer
 * release this terminal should move to, that one's [latest] tag and the [url] of its release page.
 * [latest] null means up to date. Shown by the desktop window and logged by the headless server; the
 * dashboard no longer hears of it, since the window is the one place an update is installed from.
 */
data class UpdateCheck(val current: String, val latest: String? = null, val url: String? = null)

/**
 * Asks GitHub whether a newer VDTerminal has been released.
 *
 * The repository is public, so the unauthenticated API does: 60 requests an hour per address, of
 * which this spends one at startup and one a day. `/releases` rather than `/releases/latest`, which
 * leaves out prereleases — and a beta user is exactly the one who wants to hear about the next beta.
 *
 * It is the terminal's own check and nothing else. The mod ships through ModHub, which tells players
 * about mod updates itself, and a mod and terminal that disagree are already caught by the
 * MOD OUTDATED / TERMINAL OUTDATED alerts.
 *
 * Every failure — no network, a rate limit, GitHub down, an answer in a shape we don't know — is a
 * debug line and a null: an update notice is a courtesy, and a terminal that complains about its
 * own courtesies in the console would be worse than one that stays quiet.
 */
class UpdateChecker(private val current: SemVer, private val fetchReleases: () -> String = ::fetchFromGitHub) {
  private val log = LoggerFactory.getLogger(UpdateChecker::class.java)

  /** The outcome, or null when GitHub couldn't be asked or understood. */
  fun check(): UpdateCheck? = runCatching {
    val releases = json.decodeFromString(ListSerializer(GitHubRelease.serializer()), fetchReleases())
    newerRelease(current, releases)
      ?.let { (version, release) -> UpdateCheck(current.toString(), version.toString(), release.htmlUrl) }
      ?: UpdateCheck(current.toString())
  }.onFailure {
    log.debug("Update check failed: {}", it.toString())
  }.getOrNull()

  companion object {
    const val RELEASES_URL = "https://api.github.com/repos/VertexDezign/VDTelemetry/releases?per_page=30"

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * The newest release [current] should move to, or null when it is the newest.
     *
     * A full release is offered only full releases: someone who chose stable is not sent onto a beta.
     * A beta is offered both, so it hears about the next beta and about the release it leads to.
     * Drafts never count (the API hides them from anonymous callers anyway), nor does a tag that
     * isn't a version.
     */
    internal fun newerRelease(current: SemVer, releases: List<GitHubRelease>): Pair<SemVer, GitHubRelease>? = releases
      .asSequence()
      .filter { !it.draft }
      .mapNotNull { release -> SemVer.parse(release.tagName)?.let { it to release } }
      .filter { (version, _) -> current.isPrerelease || !version.isPrerelease }
      .maxByOrNull { it.first }
      ?.takeIf { it.first > current }

    private fun fetchFromGitHub(): String {
      val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()
      val request =
        HttpRequest
          .newBuilder(URI(RELEASES_URL))
          .timeout(Duration.ofSeconds(15))
          // GitHub refuses a request without one. The program's name and nothing about whoever runs it.
          .header("User-Agent", "VDTerminal")
          .header("Accept", "application/vnd.github+json")
          .GET()
          .build()
      val response = client.send(request, HttpResponse.BodyHandlers.ofString())
      check(response.statusCode() == 200) { "GitHub answered ${response.statusCode()}" }
      return response.body()
    }
  }
}

/** A day: a session left running over a weekend still hears about Monday's release. */
private val CHECK_INTERVAL = Duration.ofDays(1)

/**
 * Runs the check now and then daily, into [into] — which stays null until a check has answered, and
 * keeps its last answer through a failed one. Nothing at all for a build with no release version (a
 * local or dev build) or with the check switched off ([enabled], see [ServerSettings.updateCheck]). Says so in
 * the console when it finds a newer release, once per release rather than once a day.
 */
fun CoroutineScope.launchUpdateChecks(into: MutableStateFlow<UpdateCheck?>, enabled: Boolean) {
  val log = LoggerFactory.getLogger(UpdateChecker::class.java)
  if (!enabled) {
    log.info("Update check switched off (settings or VDT_UPDATE_CHECK)")
    return
  }
  val current = TerminalVersion.released
  if (current == null) {
    log.debug("Not a release build ({}), so no update check", TerminalVersion.raw ?: "no version")
    return
  }
  val checker = UpdateChecker(current)
  launch(Dispatchers.IO) {
    var announced: String? = null
    while (isActive) {
      val answer = checker.check()
      // The request can't be interrupted, so a stop that gave up waiting for it may have come and
      // gone meanwhile; a stopped server has no one to tell.
      if (!isActive) break
      answer?.let { result ->
        into.value = result
        if (result.latest != null && result.latest != announced) {
          announced = result.latest
          log.info(
            "A newer VDTerminal is out: {} (this is {}). Download: {}",
            result.latest,
            result.current,
            result.url,
          )
        }
      }
      delay(CHECK_INTERVAL.toMillis())
    }
  }
}

/** The part of a GitHub release this reads. */
@Serializable
internal data class GitHubRelease(
  @SerialName("tag_name") val tagName: String,
  @SerialName("html_url") val htmlUrl: String,
  val draft: Boolean = false,
  val prerelease: Boolean = false,
)

/**
 * A version as the release workflow writes it: `MAJOR.MINOR.PATCH` with an optional prerelease
 * (`1.0.0-beta.2`), a leading `v` accepted, ordered by the semver rules — a prerelease sorts before
 * its release, and its dot-separated parts compare numerically where both are numbers, so `beta.10`
 * is after `beta.9`. Build metadata (`+…`) is ignored, as semver says.
 */
class SemVer private constructor(private val core: List<Int>, private val pre: List<String>) : Comparable<SemVer> {
  val isPrerelease: Boolean get() = pre.isNotEmpty()

  override fun compareTo(other: SemVer): Int {
    for (i in 0..2) core[i].compareTo(other.core[i]).let { if (it != 0) return it }
    // A release is after every prerelease of itself.
    if (pre.isEmpty() != other.pre.isEmpty()) return if (pre.isEmpty()) 1 else -1
    if (pre.isEmpty()) return 0
    for (i in 0 until minOf(pre.size, other.pre.size)) {
      comparePart(pre[i], other.pre[i]).let { if (it != 0) return it }
    }
    return pre.size.compareTo(other.pre.size)
  }

  private fun comparePart(a: String, b: String): Int {
    val na = a.toIntOrNull()
    val nb = b.toIntOrNull()
    return when {
      na != null && nb != null -> na.compareTo(nb)

      na != null -> -1

      // numbers sort before words
      nb != null -> 1

      else -> a.compareTo(b)
    }
  }

  override fun equals(other: Any?) = other is SemVer && compareTo(other) == 0

  override fun hashCode() = 31 * core.hashCode() + pre.hashCode()

  override fun toString() = core.joinToString(".") + if (pre.isEmpty()) "" else "-" + pre.joinToString(".")

  companion object {
    private val shape =
      Regex("""^v?(\d+)\.(\d+)\.(\d+)(?:-([0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*))?(?:\+[0-9A-Za-z.-]+)?$""")

    fun parse(text: String): SemVer? {
      val match = shape.matchEntire(text.trim()) ?: return null
      val (major, minor, patch, pre) = match.destructured
      val core = listOf(major, minor, patch).map { it.toIntOrNull() ?: return null }
      return SemVer(core, if (pre.isEmpty()) emptyList() else pre.split('.'))
    }
  }
}

/**
 * This terminal's version, from its jar's manifest, where the build writes the release tag. Null when
 * there is none to read — run from the classes folder (`:server:run`, the tests) — and the version a
 * local build gets, `0.0.0-dev`, is no version to compare either: neither is checked.
 */
object TerminalVersion {
  val raw: String? by lazy { TerminalVersion::class.java.`package`?.implementationVersion }

  val released: SemVer? get() = raw?.takeUnless { "-dev" in it }?.let(SemVer::parse)
}
