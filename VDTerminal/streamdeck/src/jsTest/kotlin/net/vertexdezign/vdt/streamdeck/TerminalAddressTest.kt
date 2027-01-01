package net.vertexdezign.vdt.streamdeck

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TerminalAddressTest {
  @Test
  fun nothingTypedIsThisPc() {
    for (address in listOf(null, "", "  ")) assertEquals("ws://127.0.0.1:3001/ws", terminalUrl(address))
  }

  @Test
  fun theAddressOffTheConnectPageWorksAsItIs() {
    assertEquals("ws://192.168.1.42:3001/ws", terminalUrl("http://192.168.1.42:3001"))
    assertEquals("ws://192.168.1.42:4000/ws", terminalUrl(" http://192.168.1.42:4000/ "))
    assertEquals("ws://[fe80::1]:3001/ws", terminalUrl("http://[fe80::1]:3001"))
  }

  @Test
  fun aBareNameGetsTheUsualPort() {
    assertEquals("ws://gaming-pc:3001/ws", terminalUrl("Gaming-PC"))
    assertEquals("ws://192.168.1.42:4000/ws", terminalUrl("192.168.1.42:4000"))
  }

  @Test
  fun httpsStaysEncrypted() {
    assertEquals("wss://farm.example/ws", terminalUrl("https://farm.example"))
    assertEquals("wss://192.168.1.42:3443/ws", terminalUrl("https://192.168.1.42:3443"))
  }

  @Test
  fun whatIsNoAddressIsTurnedDown() {
    for (address in listOf(
      "my pc",
      "http://",
      "ftp://pc",
      "pc:port",
      "me@pc",
    )) {
      assertNull(terminalUrl(address), address)
    }
  }
}
