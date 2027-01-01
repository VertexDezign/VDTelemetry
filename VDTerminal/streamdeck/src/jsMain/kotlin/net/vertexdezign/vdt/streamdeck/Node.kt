package net.vertexdezign.vdt.streamdeck

/** The parts of Node this plugin uses. `WebSocket` is a global from Node 22 on. */
external class WebSocket(url: String) {
  var onopen: (() -> Unit)?
  var onmessage: ((MessageEvent) -> Unit)?
  var onclose: (() -> Unit)?
  var onerror: (() -> Unit)?

  fun send(data: String)
}

external interface MessageEvent {
  val data: dynamic
}

external interface Process {
  val argv: Array<String>
  val env: dynamic

  fun exit(code: Int)
}

external val process: Process

external fun encodeURIComponent(text: String): String

external fun setTimeout(block: () -> Unit, ms: Int)
