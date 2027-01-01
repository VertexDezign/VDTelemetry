package net.vertexdezign.vdt.streamdeck

/** The parts of Node this plugin uses. `WebSocket` is a global from Node 22 on. */
external class WebSocket(url: String) {
  var onopen: (() -> Unit)?
  var onmessage: ((MessageEvent) -> Unit)?
  var onclose: (() -> Unit)?
  var onerror: (() -> Unit)?

  fun send(data: String)

  fun close()
}

external interface MessageEvent {
  val data: dynamic
}

external interface Process {
  val argv: Array<String>

  /** As in `v24.1.0`. */
  val version: String

  fun exit(code: Int)
}

external val process: Process

external class Buffer {
  fun toString(encoding: String): String

  companion object {
    fun from(text: String): Buffer
  }
}

external fun encodeURIComponent(text: String): String

external fun setTimeout(block: () -> Unit, ms: Int)

/** Used only while the plugin is packed, see [PluginFiles]. */
@JsModule("fs")
external object Fs {
  fun mkdirSync(path: String, options: MkdirOptions)

  fun writeFileSync(path: String, text: String)
}

external interface MkdirOptions {
  var recursive: Boolean
}

fun MkdirOptions(recursive: Boolean): MkdirOptions {
  val options = js("({})").unsafeCast<MkdirOptions>()
  options.recursive = recursive
  return options
}
