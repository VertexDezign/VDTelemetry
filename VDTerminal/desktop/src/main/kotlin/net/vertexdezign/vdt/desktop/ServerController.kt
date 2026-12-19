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
 * Owns the one [VdtServer] the window is about: starts it off the UI thread, stops it on quit.
 *
 * A server starts once (see [VdtServer]); a restart — Apply in the settings, later — is a new one
 * built here from new settings, which is why the window reads the server through [state] rather than
 * holding on to an instance.
 */
class ServerController(private val settings: ServerSettings) {
  private val log = LoggerFactory.getLogger(ServerController::class.java)
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  // Start and stop take turns: a quit while the server is still binding waits for the start to finish
  // and then stops what it started, rather than finding no running server and skipping its shutdown.
  private val turns = Mutex()

  // Set by stop() before it waits its turn: a start still queued behind it must not bind afterwards,
  // when nobody is left to stop it.
  @Volatile private var stopping = false

  private val stateFlow = MutableStateFlow<ServerState>(ServerState.Stopped)
  val state: StateFlow<ServerState> = stateFlow.asStateFlow()

  val dataDir get() = settings.dataDir

  /** Where the running server can be opened, or null while none runs. */
  fun addresses() = (stateFlow.value as? ServerState.Running)?.server?.addresses?.value

  fun start() {
    stateFlow.value = ServerState.Starting
    scope.launch {
      turns.withLock {
        if (stopping) return@withLock
        val server = VdtServer(settings)
        stateFlow.value =
          try {
            server.start()
            ServerState.Running(server)
          } catch (e: Exception) {
            log.error("The server did not start: {}", e.message, e)
            ServerState.Failed(e.message ?: e.toString())
          }
      }
    }
  }

  /**
   * Stops the server, if one runs — waiting for a start still under way. Blocking: called on the way
   * out, where nothing else is left to do.
   */
  fun stop() {
    stopping = true
    runBlocking {
      turns.withLock {
        (stateFlow.value as? ServerState.Running)?.server?.stop()
        stateFlow.value = ServerState.Stopped
      }
    }
  }
}
