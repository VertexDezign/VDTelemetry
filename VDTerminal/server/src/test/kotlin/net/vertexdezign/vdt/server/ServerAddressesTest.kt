package net.vertexdezign.vdt.server

import kotlin.test.Test
import kotlin.test.assertEquals

class ServerAddressesTest {
  @Test
  fun aTabletIsGivenTheSecureAddressWhenThereIsOne() {
    val addresses = ServerAddresses.of(port = 3001, httpsPort = 3443, lanHosts = listOf("192.168.1.20"))
    assertEquals("http://localhost:3001/", addresses.local)
    assertEquals(listOf("http://192.168.1.20:3001/"), addresses.lan)
    assertEquals(listOf("https://192.168.1.20:3443/"), addresses.forTablets)
  }

  @Test
  fun withoutTheHttpsListenerATabletIsGivenThePlainOne() {
    val addresses = ServerAddresses.of(port = 3001, httpsPort = null, lanHosts = listOf("192.168.1.20", "10.0.0.5"))
    assertEquals(emptyList(), addresses.secure)
    assertEquals(listOf("http://192.168.1.20:3001/", "http://10.0.0.5:3001/"), addresses.forTablets)
  }
}
