package net.vertexdezign.vdt.streamdeck

import net.vertexdezign.vdt.DeckAgent
import kotlin.test.Test
import kotlin.test.assertEquals

class DeckSoftwareTest {
  @Test
  fun tellsTheProgramsApartByTheIdTheyRegisterUnder() {
    assertEquals(DeckAgent("OpenDeck", "Linux"), deckAgent("$PLUGIN_ID.sdPlugin", "linux"))
    assertEquals(DeckAgent("Stream Deck", "Windows"), deckAgent("5B8E2C4F0A1D", "win32"))
  }

  @Test
  fun theTerminalReadsWhatThePluginSends() {
    for (id in listOf("$PLUGIN_ID.sdPlugin", "5B8E2C4F0A1D")) {
      for (platform in listOf("linux", "win32", "darwin")) {
        val agent = deckAgent(id, platform)
        assertEquals(agent, DeckAgent.parse(agent.userAgent))
      }
    }
  }
}
