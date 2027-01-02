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
  /**
   * [controller] is a [Controller.id]. [userDesiredState] comes only from a multi-action in Elgato's software, whose user
   * chose the state it is to end in: 0 off, 1 on.
   */
  @Serializable
  data class Payload(
    val controller: String = "Keypad",
    val settings: Settings = Settings(),
    val userDesiredState: Int? = null,
  )

  /**
   * What is saved with a placed key. The pages in `ui/` write [slot], a [net.vertexdezign.vdt.control.MachineSlot.token],
   * and [view], the [DisplayView.id] a display is fixed to. [current] is written by the plugin: the view a display that
   * is not fixed was last stepped to.
   *
   * [address] is not a key's: it arrives on its own as the plugin's global settings, see [terminalUrl].
   */
  @Serializable
  data class Settings(
    val slot: String? = null,
    val view: String? = null,
    val current: String? = null,
    val address: String? = null,
  )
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
      // Answered with didReceiveGlobalSettings, empty ones included.
      send(
        buildJsonObject {
          put("event", "getGlobalSettings")
          put("context", pluginId)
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

  /** Which of a key's two states it is in, and so which of the user's own pictures it shows; see [DeckAction.states]. */
  fun setState(context: String, on: Boolean) = send(
    buildJsonObject {
      put("event", "setState")
      put("context", context)
      putJsonObject("payload") { put("state", if (on) 1 else 0) }
    },
  )

  /** Has Elgato's software draw an infobar with the plugin's own layout, which is one image across all of it. */
  fun setInfobarLayout(context: String) = send(
    buildJsonObject {
      put("event", "setFeedbackLayout")
      put("context", context)
      putJsonObject("payload") { put("layout", "layouts/infobar.json") }
    },
  )

  /** Fills that layout's image. */
  fun setInfobarImage(context: String, svg: String) = send(
    buildJsonObject {
      put("event", "setFeedback")
      put("context", context)
      // In base64, the one form of SVG data URL Elgato documents for a layout.
      putJsonObject("payload") { put("image", "data:image/svg+xml;base64," + Buffer.from(svg).toString("base64")) }
    },
  )

  fun setSettings(context: String, settings: DeckEvent.Settings) = send(
    buildJsonObject {
      put("event", "setSettings")
      put("context", context)
      put("payload", json.encodeToJsonElement(DeckEvent.Settings.serializer(), settings))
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
