package net.vertexdezign.vdt.streamdeck

import net.vertexdezign.vdt.control.MachineSlot
import net.vertexdezign.vdt.control.StateWord

/** The words on the keys, short enough for one. They follow the game's language, as the dashboard does. */
interface DeckWords {
  val offline: String

  /** On the key that steps through the views. */
  val view: String

  /** Said where the game has no name for what a tank holds: no vehicle, or an empty tank. */
  val fuel: String
  val fillLevel: String
  fun state(word: StateWord): String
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
  }

  override fun slot(slot: MachineSlot) = when (slot) {
    MachineSlot.VEHICLE -> "Vehicle"
    MachineSlot.FRONT -> "Front"
    MachineSlot.REAR -> "Rear"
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
  }

  override fun slot(slot: MachineSlot) = when (slot) {
    MachineSlot.VEHICLE -> "Fahrzeug"
    MachineSlot.FRONT -> "Vorne"
    MachineSlot.REAR -> "Hinten"
    MachineSlot.SELECTED -> "Ausgewählt"
  }
}
