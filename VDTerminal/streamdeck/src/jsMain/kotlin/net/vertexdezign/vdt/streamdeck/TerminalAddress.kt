package net.vertexdezign.vdt.streamdeck

private const val DEFAULT_PORT = 3001
private const val DEFAULT_URL = "ws://127.0.0.1:$DEFAULT_PORT/ws"

// Every bracket is escaped: JavaScript's regular expressions insist on it.
private val ADDRESS = Regex("""(?:(http|https|ws|wss)://)?(\[[0-9a-f:.]+\]|[^\s:/?#@\[\]]+)(?::(\d{1,5}))?(?:/\S*)?""")

/**
 * Where VDTerminal listens, from what the player typed: an address off its Connect page, or just the PC's name or
 * number. Nothing typed is this PC. Null when it is no address at all.
 *
 * VDTerminal's own https address cannot work, since Node refuses a certificate it made itself. One behind a proxy with a
 * real certificate does, which is why https is tried rather than turned down.
 */
fun terminalUrl(address: String?): String? {
  val typed = address?.trim()?.lowercase().orEmpty()
  if (typed.isEmpty()) return DEFAULT_URL
  val (scheme, host, port) = ADDRESS.matchEntire(typed)?.destructured ?: return null
  val secure = scheme == "https" || scheme == "wss"
  return when {
    port.isNotEmpty() -> "${if (secure) "wss" else "ws"}://$host:$port/ws"
    secure -> "wss://$host/ws"
    else -> "ws://$host:$DEFAULT_PORT/ws"
  }
}
