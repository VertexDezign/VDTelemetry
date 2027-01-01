package net.vertexdezign.vdt.streamdeck

import kotlinx.serialization.json.Json
import net.vertexdezign.vdt.ClientMessage
import net.vertexdezign.vdt.DeckAgent
import net.vertexdezign.vdt.ServerMessage

/**
 * The connection to VDTerminal, retried for as long as the plugin runs: the game and the terminal come and go. There is
 * none until [connectTo] says where.
 */
class TerminalSocket(
  private val agent: DeckAgent,
  private val onMessage: (ServerMessage) -> Unit,
  private val onLost: () -> Unit,
) {
  private val json =
    Json {
      ignoreUnknownKeys = true
      coerceInputValues = true
    }
  private var url: String? = null

  /** The socket in use, open or not. One replaced by another address may still report, and is then ignored. */
  private var current: WebSocket? = null
  private var isOpen = false
  private var isFailureLogged = false

  /** [address] as the player typed it, see [terminalUrl]. */
  fun connectTo(address: String?) {
    val next = terminalUrl(address)
    if (next == null) log("\"$address\" is not an address")
    if (next == url && current != null) return
    val previous = current
    current = null
    url = next
    isFailureLogged = false
    previous?.close()
    lost()
    connect()
  }

  private fun connect() {
    val target = url ?: return
    val next =
      try {
        WebSocket(target, WebSocketOptions(agent.userAgent))
      } catch (e: Throwable) {
        log("$target is not an address: ${e.message}")
        return
      }
    current = next
    next.onopen = {
      if (next === current) {
        log("connected to $target")
        isOpen = true
        isFailureLogged = false
      }
    }
    next.onmessage = { message -> if (next === current) receive(message.data as String) }
    // A refused connection reports here and then closes, so the retry is left to onclose.
    next.onerror = {}
    next.onclose = {
      if (next === current) {
        if (isOpen) {
          log("lost $target")
        } else if (!isFailureLogged) {
          log("no answer from $target, trying again every ${RETRY_MS / 1000} s")
          isFailureLogged = true
        }
        lost()
        setTimeout({ if (next === current) connect() }, RETRY_MS)
      }
    }
  }

  private fun lost() {
    isOpen = false
    onLost()
  }

  /** False when there is no connection to send it over. */
  fun send(message: ClientMessage): Boolean {
    val open = current?.takeIf { isOpen } ?: return false
    open.send(json.encodeToString(ClientMessage.serializer(), message))
    return true
  }

  private fun receive(text: String) {
    // Every channel arrives here, the map among them; only what the keys read is worth decoding.
    if (READ.none(text::startsWith)) return
    val message =
      try {
        json.decodeFromString(ServerMessage.serializer(), text)
      } catch (e: Exception) {
        log("ignoring an unreadable message: ${e.message}")
        return
      }
    onMessage(message)
  }

  private companion object {
    const val RETRY_MS = 2000

    /** kotlinx.serialization writes the discriminator first. */
    val READ = listOf("""{"type":"telemetry"""", """{"type":"autoDrive"""")
  }
}
