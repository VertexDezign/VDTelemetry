package net.vertexdezign.vdt.streamdeck

import net.vertexdezign.vdt.ServerMessage
import net.vertexdezign.vdt.control.SwitchName
import net.vertexdezign.vdt.control.SwitchState
import net.vertexdezign.vdt.control.VehicleSwitch
import net.vertexdezign.vdt.model.AutoDriveData
import net.vertexdezign.vdt.model.VdtData
import kotlin.time.TimeSource

/** One placed key or infobar. [drawn] is the last image sent, so an unchanged one is not sent again. */
private class Tile(val action: DeckAction, val controller: String, settings: DeckEvent.Settings) {
  val switch: VehicleSwitch? =
    when (action) {
      is SwitchAction -> action.switch
      is MachineAction -> action.switchFor(settings.slot)
      SpeedAction -> null
    }
  var drawn: String? = null
  var press: Press? = null
}

/** A press the game has not answered yet, and what the switch showed at the time. */
private class Press(val shown: SwitchState) {
  val since = TimeSource.Monotonic.markNow()

  fun isAnsweredBy(now: SwitchState?) = now?.word != shown.word || now.icon != shown.icon
}

/** Ties the two connections together: telemetry redraws the keys, a key press becomes a command. */
class Plugin(port: String, registerEvent: String, pluginId: String, terminalUrl: String) {
  private val tiles = mutableMapOf<String, Tile>()
  private var data: VdtData? = null
  private var autoDrive: AutoDriveData? = null
  private val deck = DeckSocket(port, registerEvent, pluginId, ::onDeckEvent)
  private val terminal = TerminalSocket(terminalUrl, ::onTerminalMessage, ::onTerminalLost)

  init {
    terminal.connect()
  }

  private fun onTerminalMessage(message: ServerMessage) {
    when (message) {
      is ServerMessage.Telemetry -> data = message.data
      is ServerMessage.AutoDrive -> autoDrive = message.data
      else -> return
    }
    for ((context, tile) in tiles) {
      val press = tile.press
      if (press != null && press.isAnsweredBy(stateOf(tile))) {
        log("${tile.switch?.id} changed after ${press.since.elapsedNow().inWholeMilliseconds} ms")
        tile.press = null
      }
      draw(context, tile)
    }
  }

  private fun onTerminalLost() {
    data = null
    autoDrive = null
    for ((context, tile) in tiles) {
      tile.press = null
      draw(context, tile)
    }
  }

  private fun onDeckEvent(event: DeckEvent) {
    when (event.event) {
      // The settings arrive again whenever they are edited, and may point the key at another machine.
      "willAppear", "didReceiveSettings" -> {
        val action = DeckActions.byUuid(event.action) ?: return
        val tile = Tile(action, event.payload.controller, event.payload.settings)
        tiles[event.context] = tile
        draw(event.context, tile)
      }

      "willDisappear" -> tiles.remove(event.context)

      "keyDown" -> tiles[event.context]?.let { press(event.context, it) }
    }
  }

  /**
   * Sends the state wanted, not a toggle, and leaves the key as it is until the game reports the change. A press that
   * cannot be sent, or that the game does not act on, gets the deck software's warning mark.
   */
  private fun press(context: String, tile: Tile) {
    val switch = tile.switch ?: return
    val state = stateOf(tile)
    val command = state?.command
    if (command == null || !terminal.send(command)) {
      deck.showAlert(context)
      return
    }
    val press = Press(state)
    tile.press = press
    // A machine that folds through a middle position can report the change late, so its silence proves nothing.
    if (switch.name == SwitchName.FOLD) return
    setTimeout({
      if (tile.press === press) {
        tile.press = null
        log("${switch.id} did not change")
        deck.showAlert(context)
      }
    }, ANSWER_MS)
  }

  private fun stateOf(tile: Tile): SwitchState? = tile.switch?.stateOf(data?.vehicle, autoDrive)

  private fun draw(context: String, tile: Tile) {
    val image = image(tile)
    if (image == tile.drawn) return
    tile.drawn = image
    deck.setImage(context, image)
  }

  private fun image(tile: Tile): String {
    val words = DeckWords.of(data?.environment?.language)
    val switch = tile.switch
    return when {
      switch == null ->
        speedReading(data).let {
          if (tile.controller == "Infobar") KeyArt.speedInfobar(it, words) else KeyArt.speedKey(it, words)
        }

      data == null -> KeyArt.switchOffline(switch.icon, switch.slot, words)

      else -> KeyArt.switch(switch.icon, stateOf(tile), switch.slot, words)
    }
  }

  private companion object {
    /** Well past the 0.2 s a press takes to come back, and past a starter motor turning. */
    const val ANSWER_MS = 2000
  }
}
