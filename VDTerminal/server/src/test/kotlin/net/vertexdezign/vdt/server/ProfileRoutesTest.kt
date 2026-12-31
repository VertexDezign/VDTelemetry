package net.vertexdezign.vdt.server

import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.routing.routing
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import net.vertexdezign.vdt.NewProfile
import net.vertexdezign.vdt.Profile
import net.vertexdezign.vdt.ProfileContent
import net.vertexdezign.vdt.ProfileInfo
import net.vertexdezign.vdt.ProfileJson
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals

class ProfileRoutesTest {
  private val store = ProfileStore(createTempDirectory("vdt-profiles"))
  private val inUse = mutableListOf<Pair<String?, String?>>()

  private fun content(page: String) = ProfileContent(JsonArray(listOf(JsonPrimitive(page))), JsonArray(emptyList()))

  private fun test(block: suspend ApplicationTestBuilder.() -> Unit) = testApplication {
    routing { profileRoutes(store) { _, page, profile -> inUse += page to profile } }
    block()
  }

  private suspend fun HttpResponse.info() = ProfileJson.decodeFromString<ProfileInfo>(bodyAsText())

  @Test
  fun `a dashboard saves its layout, reads it back and saves over it`() = test {
    val made = client.post("/api/profiles") {
      setBody(ProfileJson.encodeToString(NewProfile("Tablet", content("a"))))
    }.info()
    assertEquals("Tablet", made.name)

    val read = ProfileJson.decodeFromString<Profile>(client.get("/api/profiles/${made.id}").bodyAsText())
    assertEquals(content("a"), read.content)

    val saved = client.put("/api/profiles/${made.id}?base=1") { setBody(ProfileJson.encodeToString(content("b"))) }
    assertEquals(2, saved.info().revision)
  }

  @Test
  fun `a save against an old revision answers with the one that is there`() = test {
    val id = store.create("Tablet", content("a")).id
    store.save(id, 1, content("b"))
    val late = client.put("/api/profiles/$id?base=1") { setBody(ProfileJson.encodeToString(content("c"))) }
    assertEquals(HttpStatusCode.Conflict, late.status)
    assertEquals(2, late.info().revision)
    assertEquals(content("b"), store.get(id)?.content)
  }

  @Test
  fun `what can't be used is refused`() = test {
    val id = store.create("Tablet", content("a")).id
    val body = ProfileJson.encodeToString(content("b"))
    assertEquals(HttpStatusCode.NotFound, client.get("/api/profiles/nothing").status)
    assertEquals(HttpStatusCode.NotFound, client.put("/api/profiles/nothing?base=1") { setBody(body) }.status)
    assertEquals(HttpStatusCode.BadRequest, client.put("/api/profiles/$id") { setBody(body) }.status)
    assertEquals(HttpStatusCode.BadRequest, client.put("/api/profiles/$id?base=1") { setBody("{}") }.status)
    val huge = client.put("/api/profiles/$id?base=1") { setBody("x".repeat(MAX_PROFILE_BYTES + 1)) }
    assertEquals(HttpStatusCode.PayloadTooLarge, huge.status)
    // Short enough to be sent, too long as a file.
    val room = MAX_PROFILE_BYTES - ProfileJson.encodeToString(content("")).length
    val nearly = ProfileJson.encodeToString(content("x".repeat(room)))
    assertEquals(MAX_PROFILE_BYTES, nearly.length)
    assertEquals(HttpStatusCode.PayloadTooLarge, client.put("/api/profiles/$id?base=1") { setBody(nearly) }.status)
    assertEquals(1, store.get(id)?.revision)
  }

  @Test
  fun `the profile in use is passed on with its page`() = test {
    client.post("/api/profile-in-use?page=abc") { setBody("""{"profile":"p1"}""") }
    client.post("/api/profile-in-use?page=abc") { setBody("""{"profile":null}""") }
    assertEquals(listOf<Pair<String?, String?>>("abc" to "p1", "abc" to null), inUse)
  }
}
