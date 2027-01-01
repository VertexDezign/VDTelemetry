package net.vertexdezign.vdt.streamdeck

import kotlinx.serialization.json.Json
import net.vertexdezign.vdt.ClientMessage
import net.vertexdezign.vdt.ServerMessage
import net.vertexdezign.vdt.model.VdtData

/** The connection to VDTerminal, retried for as long as the plugin runs: the game and the terminal come and go. */
class TerminalSocket(private val url: String, private val onTelemetry: (VdtData?) -> Unit) {
  private val json =
    Json {
      ignoreUnknownKeys = true
      coerceInputValues = true
    }
  private var socket: WebSocket? = null

  fun connect() {
    val next = WebSocket(url)
    next.onopen = {
      log("connected to $url")
      socket = next
    }
    next.onmessage = { message -> receive(message.data as String) }
    // A refused connection reports here and then closes, so the retry is left to onclose.
    next.onerror = {}
    next.onclose = {
      if (socket != null) log("lost $url")
      socket = null
      onTelemetry(null)
      setTimeout(::connect, RETRY_MS)
    }
  }

  /** False when there is no connection to send it over. */
  fun send(message: ClientMessage): Boolean {
    val open = socket ?: return false
    open.send(json.encodeToString(ClientMessage.serializer(), message))
    return true
  }

  private fun receive(text: String) {
    // Every channel arrives here, the map among them; only the telemetry is worth decoding.
    if (!text.startsWith(TELEMETRY_PREFIX)) return
    val message =
      try {
        json.decodeFromString(ServerMessage.serializer(), text)
      } catch (e: Exception) {
        log("ignoring unreadable telemetry: ${e.message}")
        return
      }
    if (message is ServerMessage.Telemetry) onTelemetry(message.data)
  }

  private companion object {
    const val RETRY_MS = 2000

    /** kotlinx.serialization writes the discriminator first. */
    const val TELEMETRY_PREFIX = """{"type":"telemetry""""
  }
}
