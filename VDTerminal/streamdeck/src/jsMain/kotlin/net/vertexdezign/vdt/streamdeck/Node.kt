package net.vertexdezign.vdt.streamdeck

/** The parts of Node this plugin uses. `WebSocket` is a global from Node 22 on. */
external class WebSocket(url: String, options: WebSocketOptions = definedExternally) {
  var onopen: (() -> Unit)?
  var onmessage: ((MessageEvent) -> Unit)?
  var onclose: (() -> Unit)?
  var onerror: (() -> Unit)?

  fun send(data: String)

  fun close()
}

/** Node's own addition: a browser lets nobody set a header. */
external interface WebSocketOptions {
  var headers: dynamic
}

fun WebSocketOptions(userAgent: String): WebSocketOptions {
  val options = js("({headers: {}})").unsafeCast<WebSocketOptions>()
  options.headers["User-Agent"] = userAgent
  return options
}

external interface MessageEvent {
  val data: dynamic
}

external interface Process {
  val argv: Array<String>

  /** As in `v24.1.0`. */
  val version: String

  /** `linux`, `win32` or `darwin`. */
  val platform: String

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
