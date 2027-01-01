package net.vertexdezign.vdt

/**
 * How the Stream Deck plugin introduces itself to the server: the user agent of its WebSocket, where a dashboard has
 * its browser's. [software] is the program the plugin runs in, [platform] the system that runs on.
 */
data class DeckAgent(val software: String, val platform: String) {
  val userAgent get() = "$NAME ($software; $platform)"

  companion object {
    const val OPENDECK = "OpenDeck"
    const val ELGATO = "Stream Deck"

    private const val NAME = "VDTerminal-StreamDeck"

    /** Only the names above are taken over: anything on the LAN can send an agent, and this one is shown. */
    fun parse(userAgent: String?): DeckAgent? {
      val (software, platform) = userAgent?.let(FORMAT::matchEntire)?.destructured ?: return null
      return DeckAgent(software, platform)
    }

    private val FORMAT = Regex("""$NAME \(($OPENDECK|$ELGATO); (Linux|Windows|Mac)\)""")
  }
}
