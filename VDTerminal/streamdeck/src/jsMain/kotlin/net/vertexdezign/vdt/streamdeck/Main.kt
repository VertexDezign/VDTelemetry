package net.vertexdezign.vdt.streamdeck

import net.vertexdezign.vdt.ClientMessage
import net.vertexdezign.vdt.LightTarget
import net.vertexdezign.vdt.model.VdtData
import kotlin.time.TimeSource

private const val BEACON = "net.vertexdezign.vdterminal.beacon"
private const val SPEED = "net.vertexdezign.vdterminal.speed"

/** The deck software keeps what a plugin prints in the plugin's own log file. */
fun log(message: String) = println(message)

fun main() {
  val args = process.argv.toList()
  fun arg(name: String): String? = args.getOrNull(args.indexOf(name).takeIf { it >= 0 }?.plus(1) ?: -1)
  val port = arg("-port")
  val pluginId = arg("-pluginUUID")
  val registerEvent = arg("-registerEvent")
  if (port == null || pluginId == null || registerEvent == null) {
    log("This is a Stream Deck plugin: install it in OpenDeck or the Stream Deck software.")
    process.exit(1)
    return
  }
  Plugin(port, registerEvent, pluginId, process.env.VDT_URL as? String ?: "ws://127.0.0.1:3001/ws")
}

/** One placed key or infobar. [drawn] is the last image sent, so an unchanged one is not sent again. */
private class Tile(val action: String, val controller: String) {
  var drawn: String? = null
}

private class Plugin(port: String, registerEvent: String, pluginId: String, terminalUrl: String) {
  private val tiles = mutableMapOf<String, Tile>()
  private var data: VdtData? = null
  private var pressed: Pair<Boolean, TimeSource.Monotonic.ValueTimeMark>? = null
  private val deck = DeckSocket(port, registerEvent, pluginId, ::onDeckEvent)
  private val terminal =
    TerminalSocket(terminalUrl) {
      data = it
      logRoundTrip()
      tiles.keys.forEach(::draw)
    }

  init {
    terminal.connect()
  }

  private fun onDeckEvent(event: DeckEvent) {
    when (event.event) {
      "willAppear" -> {
        tiles[event.context] = Tile(event.action, event.payload.controller)
        log("${event.action} placed on ${event.payload.controller}")
        draw(event.context)
      }

      "willDisappear" -> tiles.remove(event.context)

      "keyDown" -> if (event.action == BEACON) toggleBeacon(event.context)
    }
  }

  /** Sends the state wanted, not a toggle; the key changes once the game reports it. */
  private fun toggleBeacon(context: String) {
    val on =
      when (beaconState(data)) {
        BeaconState.ON -> false
        BeaconState.OFF -> true
        BeaconState.NONE, BeaconState.OFFLINE -> null
      }
    if (on == null || !terminal.send(ClientMessage.SetLight(LightTarget.BEACON, on))) {
      deck.showAlert(context)
      return
    }
    pressed = on to TimeSource.Monotonic.markNow()
  }

  /** How long a key press takes to come back from the game: what this first version is here to find out. */
  private fun logRoundTrip() {
    val (wanted, since) = pressed ?: return
    if (data?.vehicle?.lights?.beaconLight != wanted) return
    log("beacon ${if (wanted) "on" else "off"} after ${since.elapsedNow().inWholeMilliseconds} ms")
    pressed = null
  }

  private fun draw(context: String) {
    val tile = tiles[context] ?: return
    val image =
      when (tile.action) {
        BEACON -> KeyArt.beacon(beaconState(data))

        SPEED ->
          speedReading(data).let { if (tile.controller == "Infobar") KeyArt.speedInfobar(it) else KeyArt.speedKey(it) }

        else -> return
      }
    if (image == tile.drawn) return
    tile.drawn = image
    deck.setImage(context, image)
  }
}
