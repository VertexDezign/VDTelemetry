package net.vertexdezign.vdt.streamdeck

/** The deck software keeps what a plugin prints in the plugin's own log file. */
fun log(message: String) = println(message)

fun main() {
  val args = process.argv.toList()
  fun arg(name: String): String? = args.getOrNull(args.indexOf(name).takeIf { it >= 0 }?.plus(1) ?: -1)

  val packing = args.indexOf("--write-files")
  if (packing >= 0) {
    PluginFiles.write(folder = args[packing + 1], version = args[packing + 2])
    return
  }
  // Without it there is no connection to draw a message on a key with; the log is the only place to say it.
  if (jsTypeOf(js("globalThis.WebSocket")) == "undefined") {
    log("This plugin needs Node.js 22 or newer. Installed is ${process.version}.")
    process.exit(1)
    return
  }
  val port = arg("-port")
  val pluginId = arg("-pluginUUID")
  val registerEvent = arg("-registerEvent")
  if (port == null || pluginId == null || registerEvent == null) {
    log("This is a Stream Deck plugin: install it in OpenDeck or the Stream Deck software.")
    process.exit(1)
    return
  }
  Plugin(port, registerEvent, pluginId)
}
