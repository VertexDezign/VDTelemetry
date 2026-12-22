package net.vertexdezign.vdt.server

/**
 * Where a running [VdtServer] can be opened: on this PC, from another device on the LAN, and — when the
 * HTTPS listener is up — from another device that wants to keep its screen on.
 *
 * Every URL ends in `/`, the form a browser and a QR code both take as is.
 */
data class ServerAddresses(
  /** The plain-HTTP listener's port. */
  val port: Int,
  /** The HTTPS listener's port, or null when there is none. */
  val securePort: Int?,
  /** This PC: `http://localhost:<port>/`. */
  val local: String,
  /** Another device, plain HTTP: one per site-local IPv4 address, the likeliest first. */
  val lan: List<String>,
  /** Another device over the self-signed HTTPS listener; empty when there is none. */
  val secure: List<String>,
) {
  /**
   * The addresses to give a tablet: the secure ones when there are any — that is the address that can
   * keep a tablet's screen on — else the plain ones. What the QR codes show; the first is the
   * best guess (see [LanAddresses]).
   */
  val forTablets: List<String> get() = secure.ifEmpty { lan }

  companion object {
    fun of(port: Int, httpsPort: Int?, lanHosts: List<String>): ServerAddresses = ServerAddresses(
      port = port,
      securePort = httpsPort,
      local = "http://localhost:$port/",
      lan = lanHosts.map { "http://$it:$port/" },
      secure = if (httpsPort == null) emptyList() else lanHosts.map { "https://$it:$httpsPort/" },
    )
  }
}
