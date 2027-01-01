package net.vertexdezign.vdt.streamdeck

import net.vertexdezign.vdt.DeckAgent

/**
 * Who the terminal lists this plugin as. Neither program names itself, and OpenDeck reports a version of Elgato's, so
 * [pluginId] has to tell: OpenDeck registers a plugin under its folder's name, Elgato's software under an id of its own.
 */
fun deckAgent(pluginId: String, nodePlatform: String) = DeckAgent(
  software = if (pluginId.endsWith(".sdPlugin")) DeckAgent.OPENDECK else DeckAgent.ELGATO,
  platform = when (nodePlatform) {
    "win32" -> "Windows"
    "darwin" -> "Mac"
    else -> "Linux"
  },
)
