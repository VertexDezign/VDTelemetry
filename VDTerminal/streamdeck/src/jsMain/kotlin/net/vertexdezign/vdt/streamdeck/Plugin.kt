package net.vertexdezign.vdt.streamdeck

import net.vertexdezign.vdt.ServerMessage
import net.vertexdezign.vdt.control.SwitchName
import net.vertexdezign.vdt.control.SwitchState
import net.vertexdezign.vdt.control.VehicleSwitch
import net.vertexdezign.vdt.model.AutoDriveData
import net.vertexdezign.vdt.model.VdtData

/** One placed key or infobar. [drawn] and [shownOn] are the last image and state sent, so neither is sent again. */
private class Tile(val action: DeckAction, val controller: Controller, settings: DeckEvent.Settings) {
  val switch: VehicleSwitch? =
    when (action) {
      is SwitchAction -> action.switch
      is MachineAction -> action.switchFor(settings.slot)
      DisplayAction, NextViewAction -> null
    }

  /** The view a display is fixed to, null on one that is stepped. */
  val fixedView: DisplayView? = settings.view?.let(DisplayView::byId)

  /** The view a display that is not fixed is at. */
  var steppedView: DisplayView = settings.current?.let(DisplayView::byId) ?: DisplayView.Speed

  var drawn: String? = null
  var shownOn: Boolean? = null
  var press: Press? = null

  val isStepped get() = action == DisplayAction && fixedView == null
}

/**
 * A press the game has not answered yet, and what the switch showed at the time. [wanted] is the state asked for, where
 * one was.
 */
private class Press(val shown: SwitchState, val wanted: Boolean?) {
  /** Compared with what a press would send, too: a pipe sent on while it still travels keeps its word. */
  fun isAnsweredBy(now: SwitchState?) = if (wanted == null) now != shown else now?.isAt(wanted) == true
}

/** Ties the two connections together: telemetry redraws the keys, a key press becomes a command. */
class Plugin(port: String, registerEvent: String, pluginId: String) {
  private val tiles = mutableMapOf<String, Tile>()
  private var data: VdtData? = null
  private var autoDrive: AutoDriveData? = null
  private val deck = DeckSocket(port, registerEvent, pluginId, ::onDeckEvent)
  private val terminal = TerminalSocket(deckAgent(pluginId, process.platform), ::onTerminalMessage, ::onTerminalLost)

  private fun onTerminalMessage(message: ServerMessage) {
    when (message) {
      is ServerMessage.Telemetry -> data = message.data
      is ServerMessage.AutoDrive -> autoDrive = message.data
      else -> return
    }
    for ((context, tile) in tiles) {
      val press = tile.press
      if (press != null && press.isAnsweredBy(stateOf(tile))) {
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
      // Once after the start, and whenever the address is edited.
      "didReceiveGlobalSettings" -> terminal.connectTo(event.payload.settings.address)

      // The settings arrive again whenever they are edited, and may point the key at another machine.
      "willAppear", "didReceiveSettings" -> {
        val action = DeckActions.byUuid(event.action) ?: return
        val tile = Tile(action, Controller.of(event.payload.controller), event.payload.settings)
        tiles[event.context] = tile
        // Asked for anew each time it appears: the software does not remember it.
        if (tile.controller == Controller.ELGATO_INFOBAR) deck.setInfobarLayout(event.context)
        draw(event.context, tile)
      }

      "willDisappear" -> tiles.remove(event.context)

      "keyDown" -> {
        val wanted = event.payload.userDesiredState?.let { it == 1 }
        tiles[event.context]?.let { press(event.context, it, wanted) }
      }
    }
  }

  /**
   * Sends the state wanted, not a toggle, and leaves the key as it is until the game reports the change. A press that
   * cannot be sent, or that the game does not act on, gets the deck software's warning mark.
   *
   * [wanted] is the state a multi-action asks for. A switch already there is left alone, unless an earlier press is
   * still on its way and would take it elsewhere.
   */
  private fun press(context: String, tile: Tile, wanted: Boolean?) {
    val switch = tile.switch ?: return step(context, tile)
    val state = stateOf(tile)
    val target = wanted.takeIf { tile.action.states != null }
    if (target != null && state?.isAt(target) == true && tile.press == null) return
    val commands = if (target != null) state?.commandsTo(target) else state?.commands
    if (state == null || commands.isNullOrEmpty() || !commands.all(terminal::send)) {
      deck.showAlert(context)
      return
    }
    val press = Press(state, target)
    tile.press = press
    // A machine that folds through a middle position can report the change late, so its silence proves nothing.
    if (switch.name == SwitchName.FOLD) return
    setTimeout({
      // A tile replaced by new settings no longer sees the answer, so it cannot say there was none.
      if (tile.press === press && tiles[context] === tile) {
        tile.press = null
        log("${switch.id} did not change")
        deck.showAlert(context)
      }
    }, ANSWER_MS)
  }

  /** A display steps itself, the "Next view" key every display that is not fixed to a view. */
  private fun step(context: String, pressed: Tile) {
    val displays = if (pressed.action == NextViewAction) tiles else mapOf(context to pressed)
    val stepped = displays.filterValues { it.isStepped }
    if (stepped.isEmpty() && pressed.action == NextViewAction) deck.showAlert(context)
    for ((display, tile) in stepped) {
      tile.steppedView = tile.steppedView.next(data)
      deck.setSettings(display, DeckEvent.Settings(current = tile.steppedView.id))
      draw(display, tile)
    }
  }

  private fun stateOf(tile: Tile): SwitchState? = tile.switch?.stateOf(data?.vehicle, autoDrive)

  private fun draw(context: String, tile: Tile) {
    val image = image(tile)
    if (image != tile.drawn) {
      tile.drawn = image
      if (tile.controller == Controller.ELGATO_INFOBAR) {
        deck.setInfobarImage(context, image)
      } else {
        deck.setImage(context, image)
      }
    }
    if (tile.action.states == null) return
    // After the image, which both states share: a key with a picture for one of them would flash the old one.
    val on = stateOf(tile)?.on == true
    if (on != tile.shownOn) {
      tile.shownOn = on
      deck.setState(context, on)
    }
  }

  private fun image(tile: Tile): String {
    val now = data
    val words = DeckWords.of(now?.environment?.language)
    val switch = tile.switch
    return when {
      tile.action == NextViewAction -> KeyArt.nextView(words)
      switch == null -> display(now, tile, words)
      now == null -> KeyArt.switchOffline(switch, words)
      else -> KeyArt.switch(switch, stateOf(tile), words)
    }
  }

  private fun display(now: VdtData?, tile: Tile, words: DeckWords): String {
    val infobar = when (tile.controller) {
      Controller.KEY -> null
      Controller.OPENDECK_INFOBAR -> InfobarSize.OPENDECK
      Controller.ELGATO_INFOBAR -> InfobarSize.ELGATO
    }
    if (now == null) return infobar?.let { KeyArt.offlineInfobar(words, it) } ?: KeyArt.offlineKey(words)
    return when (val view = tile.fixedView ?: tile.steppedView) {
      DisplayView.Speed -> {
        val speed = speedReading(now)
        infobar?.let { KeyArt.speedInfobar(speed, words, it) } ?: KeyArt.speedKey(speed, words)
      }

      DisplayView.Fuel, is DisplayView.Fill -> {
        val level = levelReading(now, view, words)
        infobar?.let { KeyArt.levelInfobar(level, it) } ?: KeyArt.levelKey(level)
      }
    }
  }

  private companion object {
    /** Well past the 0.2 s a press takes to come back, and past a starter motor turning. */
    const val ANSWER_MS = 2000
  }
}
