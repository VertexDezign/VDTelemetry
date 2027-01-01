package net.vertexdezign.vdt.streamdeck

/** The deck software keeps what a plugin prints in the plugin's own log file. */
fun log(message: String) = println(message)

fun main() {
  val args = process.argv.toList()
  fun arg(name: String): String? = args.getOrNull(args.indexOf(name).takeIf { it >= 0 }?.plus(1) ?: -1)

  arg("--write-files")?.let {
    PluginFiles.write(it)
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
  Plugin(port, registerEvent, pluginId, process.env.VDT_URL as? String ?: "ws://127.0.0.1:3001/ws")
}
