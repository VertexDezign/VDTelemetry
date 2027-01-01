package net.vertexdezign.vdt.streamdeck

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** An event from the deck software, cut down to what the plugin reads. */
@Serializable
data class DeckEvent(
  val event: String,
  val action: String = "",
  /** Identifies one placed key; every drawing command names it. */
  val context: String = "",
  val payload: Payload = Payload(),
) {
  /** [controller] is `Keypad`, or `Infobar` on a Stream Deck Neo under OpenDeck. */
  @Serializable
  data class Payload(val controller: String = "Keypad", val settings: Settings = Settings())

  /** What `ui/machine.html` saves: [slot] is a [net.vertexdezign.vdt.control.MachineSlot.token]. */
  @Serializable
  data class Settings(val slot: String? = null)
}

/**
 * The connection to OpenDeck or Elgato's software, which starts the plugin with the port and the id to register under.
 * It lives and dies with that socket: the software starts a new process when it wants the plugin back.
 */
class DeckSocket(port: String, registerEvent: String, pluginId: String, private val onEvent: (DeckEvent) -> Unit) {
  private val json =
    Json {
      ignoreUnknownKeys = true
      coerceInputValues = true
    }
  private val socket = WebSocket("ws://127.0.0.1:$port")

  init {
    socket.onopen = {
      send(
        buildJsonObject {
          put("event", registerEvent)
          put("uuid", pluginId)
        },
      )
    }
    socket.onmessage = { message -> receive(message.data as String) }
    socket.onerror = { log("deck socket error") }
    socket.onclose = { process.exit(0) }
  }

  fun setImage(context: String, svg: String) = send(
    buildJsonObject {
      put("event", "setImage")
      put("context", context)
      putJsonObject("payload") {
        put("image", "data:image/svg+xml;charset=utf8," + encodeURIComponent(svg))
        put("target", 0)
      }
    },
  )

  /** Flashes the software's own warning mark over the key. */
  fun showAlert(context: String) = send(
    buildJsonObject {
      put("event", "showAlert")
      put("context", context)
    },
  )

  private fun receive(text: String) {
    val event =
      try {
        json.decodeFromString(DeckEvent.serializer(), text)
      } catch (e: Exception) {
        log("ignoring an unreadable deck event: ${e.message}")
        return
      }
    onEvent(event)
  }

  private fun send(message: JsonObject) = socket.send(message.toString())
}
