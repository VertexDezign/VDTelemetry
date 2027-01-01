package net.vertexdezign.vdt.streamdeck

import net.vertexdezign.vdt.control.MachineSlot
import net.vertexdezign.vdt.control.StateWord
import net.vertexdezign.vdt.control.SwitchName

/** The words on the keys, short enough for one. They follow the game's language, as the dashboard does. */
interface DeckWords {
  val offline: String

  /** On the key that steps through the views. */
  val view: String

  /** Said where the game has no name for what a tank holds: no vehicle, or an empty tank. */
  val fuel: String
  val fillLevel: String
  fun state(word: StateWord): String

  /** What the key is for, where the glyph does not say it: a padlock could be anything. Null where it does. */
  fun function(name: SwitchName): String?
  fun slot(slot: MachineSlot): String

  companion object {
    /** [language] is the game's code ("en", "de", ...); anything without words of its own reads English. */
    fun of(language: String?): DeckWords = if (language == "de") German else English
  }
}

private object English : DeckWords {
  override val offline = "Offline"
  override val view = "View"
  override val fuel = "Fuel"
  override val fillLevel = "Fill level"

  override fun state(word: StateWord) = when (word) {
    StateWord.ON -> "On"
    StateWord.OFF -> "Off"
    StateWord.LOWERED -> "Lowered"
    StateWord.RAISED -> "Raised"
    StateWord.FOLDED -> "Folded"
    StateWord.UNFOLDED -> "Unfolded"
    StateWord.ROAD -> "Road"
    StateWord.FIELD -> "Field"
    StateWord.MIXED -> "Mixed"
    StateWord.OPEN -> "Open"
    StateWord.CLOSED -> "Closed"
    StateWord.MOVING -> "Moving"
    StateWord.SWATH -> "Swath"
    StateWord.CHOP -> "Chop"
    StateWord.UNLOAD -> "Unload"
    StateWord.UNLOADING -> "Unloading"
    StateWord.NOT_READY -> "Not ready"
    StateWord.WRAPPING -> "Wrapping"
    StateWord.DROP_BALE -> "Drop bale"
    StateWord.DROP_UNFINISHED -> "Unfinished"
    StateWord.CLOSE_TAILGATE -> "Close"
    StateWord.TIP_PLATFORM -> "Tip bale"
  }

  override fun function(name: SwitchName) = when (name) {
    SwitchName.NEXT_MACHINE -> "Machine"
    SwitchName.COVER -> "Cover"
    SwitchName.PIPE -> "Pipe"
    SwitchName.TIP_SIDE -> "Tip side"
    SwitchName.WORK_MODE -> "Mode"
    SwitchName.AUTO_DROP -> "Auto drop"
    SwitchName.BALE_SIZE -> "Bale size"
    else -> null
  }

  override fun slot(slot: MachineSlot) = when (slot) {
    MachineSlot.VEHICLE -> "Vehicle"
    MachineSlot.FRONT -> "Front"
    MachineSlot.REAR -> "Rear"
    MachineSlot.BOTH -> "Both"
    MachineSlot.SELECTED -> "Selected"
  }
}

private object German : DeckWords {
  override val offline = "Offline"
  override val view = "Ansicht"
  override val fuel = "Kraftstoff"
  override val fillLevel = "Füllstand"

  override fun state(word: StateWord) = when (word) {
    StateWord.ON -> "An"
    StateWord.OFF -> "Aus"
    StateWord.LOWERED -> "Abgesenkt"
    StateWord.RAISED -> "Angehoben"
    StateWord.FOLDED -> "Eingeklappt"
    StateWord.UNFOLDED -> "Ausgeklappt"
    StateWord.ROAD -> "Strasse"
    StateWord.FIELD -> "Feld"
    StateWord.MIXED -> "Gemischt"
    StateWord.OPEN -> "Offen"
    StateWord.CLOSED -> "Zu"
    StateWord.MOVING -> "Bewegt sich"
    StateWord.SWATH -> "Schwad"
    StateWord.CHOP -> "Häckseln"
    StateWord.UNLOAD -> "Entladen"
    StateWord.UNLOADING -> "Entlädt"
    StateWord.NOT_READY -> "Nicht bereit"
    StateWord.WRAPPING -> "Wickelt"
    StateWord.DROP_BALE -> "Ablegen"
    StateWord.DROP_UNFINISHED -> "Unfertig"
    StateWord.CLOSE_TAILGATE -> "Klappe zu"
    StateWord.TIP_PLATFORM -> "Kippen"
  }

  override fun function(name: SwitchName) = when (name) {
    SwitchName.NEXT_MACHINE -> "Maschine"
    SwitchName.COVER -> "Abdeckung"
    SwitchName.PIPE -> "Rohr"
    SwitchName.TIP_SIDE -> "Kippseite"
    SwitchName.WORK_MODE -> "Modus"
    SwitchName.AUTO_DROP -> "Auto-Ablage"
    SwitchName.BALE_SIZE -> "Ballengrösse"
    else -> null
  }

  override fun slot(slot: MachineSlot) = when (slot) {
    MachineSlot.VEHICLE -> "Fahrzeug"
    MachineSlot.FRONT -> "Vorne"
    MachineSlot.REAR -> "Hinten"
    MachineSlot.BOTH -> "Beide"
    MachineSlot.SELECTED -> "Ausgewählt"
  }
}
