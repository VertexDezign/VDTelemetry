package net.vertexdezign.vdt.server

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.plugins.origin
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.io.readByteArray
import kotlinx.serialization.KSerializer
import net.vertexdezign.vdt.NewProfile
import net.vertexdezign.vdt.ProfileContent
import net.vertexdezign.vdt.ProfileInUse
import net.vertexdezign.vdt.ProfileInfo
import net.vertexdezign.vdt.ProfileJson
import org.slf4j.LoggerFactory
import java.io.IOException

private val log = LoggerFactory.getLogger("Profiles")

/**
 * What a dashboard needs of the saved layouts: read one, add its own, save its changes. The list comes
 * over the WebSocket ([net.vertexdezign.vdt.ServerMessage.Profiles]), and renaming, deleting and sharing
 * are the desktop app's, on [ProfileStore] directly.
 *
 * [onInUse] is told which profile a page says it uses (`?page=`, see [DashboardSessions]).
 */
fun Route.profileRoutes(
  store: ProfileStore,
  onInUse: (address: String, page: String?, profile: String?) -> Unit = { _, _, _ -> },
) {
  get("/api/profiles/{id}") {
    val profile = store.get(call.parameters["id"].orEmpty())
    if (profile ==
      null
    ) {
      call.respond(HttpStatusCode.NotFound)
    } else {
      call.respondText(ProfileJson.encodeToString(profile), ContentType.Application.Json)
    }
  }

  post("/api/profiles") {
    val wanted = call.receiveBounded(NewProfile.serializer()) ?: return@post
    call.writing { call.respondInfo(store.create(wanted.name, wanted.content)) }
  }

  // `?base=` is the revision the device last saw. 409 answers with the one that is there instead, which
  // is what the device saves against if its user decides to keep their own.
  put("/api/profiles/{id}") {
    val base = call.request.queryParameters["base"]?.toLongOrNull()
    if (base == null) {
      call.respond(HttpStatusCode.BadRequest)
      return@put
    }
    val content = call.receiveBounded(ProfileContent.serializer()) ?: return@put
    call.writing {
      when (val result = store.save(call.parameters["id"].orEmpty(), base, content)) {
        is SaveResult.Saved -> call.respondInfo(result.info)
        is SaveResult.Conflict -> call.respondInfo(result.current, HttpStatusCode.Conflict)
        SaveResult.Missing -> call.respond(HttpStatusCode.NotFound)
      }
    }
  }

  post("/api/profile-in-use") {
    val report = call.receiveBounded(ProfileInUse.serializer()) ?: return@post
    // Shown in the desktop app only by looking it up, so an id that names nothing shows as nothing.
    onInUse(
      call.request.origin.remoteAddress,
      pageId(call.request.queryParameters["page"]),
      report.profile?.take(MAX_ID),
    )
    call.respond(HttpStatusCode.NoContent)
  }
}

private const val MAX_ID = 64

private suspend fun ApplicationCall.respondInfo(info: ProfileInfo, status: HttpStatusCode = HttpStatusCode.OK) =
  respondText(ProfileJson.encodeToString(info), ContentType.Application.Json, status)

/**
 * The body as a [T], or null with the refusal already answered. Read no further than a profile can be
 * long: anything on the LAN can post here (see [wakeLockLogRoute]).
 */
private suspend fun <T> ApplicationCall.receiveBounded(serializer: KSerializer<T>): T? {
  val body = receiveChannel().readBuffer(MAX_PROFILE_BYTES + 1L).readByteArray()
  if (body.size > MAX_PROFILE_BYTES) {
    respond(HttpStatusCode.PayloadTooLarge)
    return null
  }
  val value = runCatching { ProfileJson.decodeFromString(serializer, body.decodeToString()) }.getOrNull()
  if (value == null) respond(HttpStatusCode.BadRequest)
  return value
}

/** Runs a write off the event loop; a disk that refuses it is a 500 the device says it could not save on. */
private suspend fun ApplicationCall.writing(block: suspend () -> Unit) {
  try {
    withContext(Dispatchers.IO) { block() }
  } catch (_: ProfileTooLargeException) {
    respond(HttpStatusCode.PayloadTooLarge)
  } catch (e: IOException) {
    log.error("A profile could not be written", e)
    respond(HttpStatusCode.InternalServerError)
  }
}
