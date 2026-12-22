package net.vertexdezign.vdt.desktop

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import net.vertexdezign.vdt.server.ServerSettings
import net.vertexdezign.vdt.server.VdtServer
import org.slf4j.LoggerFactory

/** Where the in-process server is in its life, as the window shows it. */
sealed interface ServerState {
  data object Starting : ServerState

  data class Running(val server: VdtServer) : ServerState

  /** It could not start; [reason] is said to the player as it is. */
  data class Failed(val reason: String) : ServerState

  data object Stopped : ServerState
}

/**
 * Owns the one [VdtServer] the window is about: starts it off the UI thread, restarts it with new
 * settings, stops it on quit.
 *
 * A server starts once (see [VdtServer]); a restart is a new one built from the new settings, which is
 * why the window reads the server through [state] rather than holding on to an instance. Start,
 * restart and stop take turns: a restart asked for while a start is still binding waits for it.
 *
 * The server this controller started is held in [current], apart from [state]: the state says what
 * the window shows (and a restart shows Starting at once), while [current] is what has to be stopped.
 * Reading the server back out of the state once let a restart lose the old one — still listening,
 * still writing commands — the moment it showed Starting.
 */
class ServerController(initial: ServerSettings) {
  private val log = LoggerFactory.getLogger(ServerController::class.java)
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val turns = Mutex()

  // Set by stop() before it waits its turn: a start or restart still queued behind it must not bind
  // afterwards, when nobody is left to stop it.
  @Volatile
  var stopping = false
    private set

  // Touched only while holding [turns].
  private var current: VdtServer? = null

  private val stateFlow = MutableStateFlow<ServerState>(ServerState.Stopped)
  val state: StateFlow<ServerState> = stateFlow.asStateFlow()

  private val settingsFlow = MutableStateFlow(initial)

  /** What the current (or next) server runs with. */
  val settings: StateFlow<ServerSettings> = settingsFlow.asStateFlow()

  val dataDir get() = settingsFlow.value.dataDir

  /** Where the running server can be opened, or null while none runs. */
  fun addresses() = (stateFlow.value as? ServerState.Running)?.server?.addresses?.value

  fun start() {
    stateFlow.value = ServerState.Starting
    scope.launch { turns.withLock { startNow() } }
  }

  /**
   * Stops the running server and starts one with [settings]. The dashboards lose their connection
   * for a moment and reconnect by themselves; what the server derives itself (the coverage trail, the
   * course progress) starts over.
   */
  fun restart(settings: ServerSettings) {
    stateFlow.value = ServerState.Starting
    scope.launch { restartAndWait(settings) }
  }

  /** [restart], returning once the new server is up or has failed: [ServerState.Running] or not. */
  suspend fun restartAndWait(settings: ServerSettings): ServerState = withContext(Dispatchers.IO) {
    stateFlow.value = ServerState.Starting
    turns.withLock {
      log.info("Restarting the server with new settings")
      stopNow()
      settingsFlow.value = settings
      startNow()
      stateFlow.value
    }
  }

  /** Stops the server, if one runs. Blocking: called on the way out, where nothing else is left to do. */
  fun stop() {
    stopping = true
    runBlocking { turns.withLock { stopNow() } }
  }

  private fun startNow() {
    if (stopping) return
    stateFlow.value = ServerState.Starting
    val server = VdtServer(settingsFlow.value)
    stateFlow.value =
      try {
        server.start()
        current = server
        ServerState.Running(server)
      } catch (e: Exception) {
        log.error("The server did not start: {}", e.message, e)
        ServerState.Failed(e.message ?: e.toString())
      }
  }

  private fun stopNow() {
    current?.stop()
    current = null
    stateFlow.value = ServerState.Stopped
  }
}
