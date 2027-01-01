package net.vertexdezign.vdt.streamdeck

/** Where an action can be placed. [id] is the deck software's name for it, in the manifest and in its events. */
enum class Controller(val id: String) {
  KEY("Keypad"),

  /** The Stream Deck Neo's infobar under OpenDeck, which takes an image as a key does. */
  OPENDECK_INFOBAR("Infobar"),

  /** The same in Elgato's software from 7.6 on, smaller, and drawn through a layout (`layouts/infobar.json`). */
  ELGATO_INFOBAR("Neo"),
  ;

  companion object {
    fun of(id: String): Controller = entries.firstOrNull { it.id == id } ?: KEY
  }
}
