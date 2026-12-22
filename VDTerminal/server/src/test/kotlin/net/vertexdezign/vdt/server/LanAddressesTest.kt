package net.vertexdezign.vdt.server

import java.net.Inet4Address
import java.net.InetAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LanAddressesTest {
  private fun ip(text: String) = InetAddress.getByName(text) as Inet4Address

  private val docker = LanCandidate(ip("172.17.0.1"), "docker0")
  private val home = LanCandidate(ip("192.168.1.20"), "enp5s0")
  private val second = LanCandidate(ip("10.0.0.5"), "enp6s0")
  private val vpn = LanCandidate(ip("10.8.0.2"), "tun0", pointToPoint = true)

  private fun order(vararg candidates: LanCandidate, outward: LanCandidate? = null) =
    LanAddresses.ranked(candidates.toList(), outward?.address)

  @Test
  fun dockersAddressComesAfterTheRealOne() {
    assertEquals(listOf(home.address, docker.address), order(docker, home, outward = home))
    // Without a router to tell by, too.
    assertEquals(listOf(home.address, docker.address), order(docker, home))
  }

  @Test
  fun ofTwoRealNetworksTheOneWithTheRouterComesFirst() {
    assertEquals(listOf(home.address, second.address), order(second, home, outward = home))
    assertEquals(listOf(second.address, home.address), order(second, home), "else the system's order")
  }

  @Test
  fun aVpnThatTakesAllTrafficIsStillNotTheTabletsNetwork() {
    assertEquals(listOf(home.address, vpn.address), order(vpn, home, outward = vpn))
  }

  /** Hyper-V's external switch moves the PC's own address to a virtual adapter: the way out finds it. */
  @Test
  fun amongVirtualAdaptersTheWayOutComesFirst() {
    val wsl = LanCandidate(ip("172.20.0.1"), "ethernet_32770", "Hyper-V Virtual Ethernet Adapter")
    val bridged = LanCandidate(ip("192.168.1.30"), "ethernet_32771", "Hyper-V Virtual Ethernet Adapter #2")
    assertEquals(listOf(bridged.address, wsl.address), order(wsl, bridged, outward = bridged))
  }

  @Test
  fun tellsVirtualAdaptersFromRealOnes() {
    listOf("docker0", "br-1a2b3c4d5e6f", "virbr0", "vboxnet0", "wg0", "tailscale0").forEach {
      assertTrue(LanCandidate(home.address, it).isVirtual, it)
    }
    listOf("eth0", "enp5s0", "wlan0", "wlp3s0", "br0", "en0").forEach {
      assertFalse(LanCandidate(home.address, it).isVirtual, it)
    }
    listOf("VirtualBox Host-Only Ethernet Adapter", "TAP-Windows Adapter V9", "WireGuard Tunnel").forEach {
      assertTrue(LanCandidate(home.address, "ethernet_32769", it).isVirtual, it)
    }
    listOf("Intel(R) Wi-Fi 6 AX200 160MHz", "Realtek PCIe GbE Family Controller").forEach {
      assertFalse(LanCandidate(home.address, "wireless_32768", it).isVirtual, it)
    }
  }
}
