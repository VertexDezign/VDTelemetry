package net.vertexdezign.vdt.app.profiles

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.withTimeout
import net.vertexdezign.vdt.NewProfile
import net.vertexdezign.vdt.Profile
import net.vertexdezign.vdt.ProfileContent
import net.vertexdezign.vdt.ProfileInUse
import net.vertexdezign.vdt.ProfileInfo
import net.vertexdezign.vdt.ProfileJson
import kotlin.time.Duration.Companion.seconds

/** What the server made of a save, see [ProfileApi.save]. */
sealed interface SaveOutcome {
  data class Saved(val info: ProfileInfo) : SaveOutcome

  /** Another device saved in between; [current] is what is there now. */
  data class Conflict(val current: ProfileInfo) : SaveOutcome

  /** The profile is gone. */
  data object Missing : SaveOutcome
}

/** The server's saved layouts, as [ProfileSync] needs them. Every call throws when it got no usable answer. */
interface ProfileApi {
  /** The profile, or null when it is gone. */
  suspend fun load(id: String): Profile?

  suspend fun save(id: String, baseRevision: Long, content: ProfileContent): SaveOutcome

  suspend fun create(name: String, content: ProfileContent): ProfileInfo
}

/** [ProfileApi] over the server's `/api/profiles`, at [origin] (`http://192.168.1.42:3001`). */
class HttpProfileApi(private val origin: String) : ProfileApi {
  private val client = HttpClient()

  override suspend fun load(id: String): Profile? = withTimeout(TIMEOUT) {
    val response = client.get("$origin/api/profiles/$id")
    if (response.status == HttpStatusCode.NotFound) return@withTimeout null
    check(response.status.isSuccess()) { "Loading a profile: ${response.status}" }
    ProfileJson.decodeFromString<Profile>(response.bodyAsText())
  }

  override suspend fun save(id: String, baseRevision: Long, content: ProfileContent): SaveOutcome =
    withTimeout(TIMEOUT) {
      val response = client.put("$origin/api/profiles/$id?base=$baseRevision") {
        contentType(ContentType.Application.Json)
        setBody(ProfileJson.encodeToString(content))
      }
      when {
        response.status.isSuccess() -> SaveOutcome.Saved(ProfileJson.decodeFromString(response.bodyAsText()))

        response.status == HttpStatusCode.Conflict ->
          SaveOutcome.Conflict(ProfileJson.decodeFromString(response.bodyAsText()))

        response.status == HttpStatusCode.NotFound -> SaveOutcome.Missing

        else -> error("Saving a profile: ${response.status}")
      }
    }

  override suspend fun create(name: String, content: ProfileContent): ProfileInfo = withTimeout(TIMEOUT) {
    val response = client.post("$origin/api/profiles") {
      contentType(ContentType.Application.Json)
      setBody(ProfileJson.encodeToString(NewProfile(name, content)))
    }
    check(response.status.isSuccess()) { "Adding a profile: ${response.status}" }
    ProfileJson.decodeFromString(response.bodyAsText())
  }

  /** Tells the server which profile this [page] uses, for the desktop app's list. Best-effort. */
  suspend fun reportInUse(page: String, profile: String?) {
    runCatching {
      withTimeout(TIMEOUT) {
        client.post("$origin/api/profile-in-use?page=$page") {
          contentType(ContentType.Application.Json)
          setBody(ProfileJson.encodeToString(ProfileInUse(profile)))
        }
      }
    }
  }

  private companion object {
    val TIMEOUT = 10.seconds
  }
}
