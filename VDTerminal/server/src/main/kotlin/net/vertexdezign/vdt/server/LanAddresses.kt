package net.vertexdezign.vdt.server

import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.util.Collections

/** One IPv4 address of this PC, with what tells a real network adapter from a made-up one. */
internal data class LanCandidate(
  val address: Inet4Address,
  /** The interface's name: `eth0`, `docker0`, `ethernet_32769`. */
  val name: String,
  /** What Windows calls the adapter (`Hyper-V Virtual Ethernet Adapter`); the name again elsewhere. */
  val displayName: String = name,
  val pointToPoint: Boolean = false,
) {
  /** Docker, a VM host or a VPN: networks the tablet in the cab is hardly ever on. */
  val isVirtual: Boolean
    get() = pointToPoint ||
      VIRTUAL_NAMES.any { name.startsWith(it, ignoreCase = true) } ||
      VIRTUAL_WORDS.any { displayName.contains(it, ignoreCase = true) }

  private companion object {
    // `br-` is Docker's; a plain `br0` is often the real adapter behind a bridge, so it is not here.
    val VIRTUAL_NAMES =
      listOf(
        "docker", "br-", "veth", "virbr", "vmnet", "vboxnet", "podman", "cni", "flannel", "lxc", "lxdbr", "waydroid",
        "tun", "tap", "utun", "wg", "tailscale", "zt",
      )
    val VIRTUAL_WORDS =
      listOf(
        "virtual", "hyper-v", "vmware", "docker", "wsl", "vpn", "tunnel", "tap-", "wireguard", "tailscale", "zerotier",
      )
  }
}

internal object LanAddresses {
  /**
   * Where [outwardAddress] pretends to go: an address reserved for documentation, so nobody's. Nothing is
   * sent there anyway.
   */
  private const val ELSEWHERE = "192.0.2.1"

  /**
   * The addresses this server can be opened on from another device, the likeliest first — the one the QR
   * code shows until the player picks another.
   *
   * Site-local IPv4 only — the whole point is the tablet in the cab, and `localhost` is already
   * printed beside these. Best-effort: an interface enumeration that throws costs us the hint, not
   * the startup.
   */
  fun find(): List<Inet4Address> = runCatching {
    val candidates =
      Collections
        .list(NetworkInterface.getNetworkInterfaces())
        .filter { it.isUp && !it.isLoopback }
        .flatMap { nic ->
          Collections
            .list(nic.inetAddresses)
            .filterIsInstance<Inet4Address>()
            .filter { it.isSiteLocalAddress }
            .map { LanCandidate(it, nic.name, nic.displayName ?: nic.name, nic.isPointToPoint) }
        }
    ranked(candidates, outwardAddress())
  }.getOrDefault(emptyList())

  /**
   * [candidates] by how likely the tablet can reach them. A virtual adapter comes after every real one,
   * even when it is the way out ([outward]): a VPN that takes all traffic is that too. Among equals the
   * way out comes first — the home network is where the router is — and else the system's order stays.
   */
  fun ranked(candidates: List<LanCandidate>, outward: InetAddress?): List<Inet4Address> =
    candidates.sortedWith(compareBy({ it.isVirtual }, { it.address != outward })).map { it.address }

  /**
   * The address this PC uses towards the router, or null without one. Connecting a UDP socket only looks
   * up the route; no packet leaves.
   */
  private fun outwardAddress(): InetAddress? = runCatching {
    DatagramSocket().use { socket ->
      socket.connect(InetSocketAddress(ELSEWHERE, 9))
      socket.localAddress
    }
  }.getOrNull()
}
