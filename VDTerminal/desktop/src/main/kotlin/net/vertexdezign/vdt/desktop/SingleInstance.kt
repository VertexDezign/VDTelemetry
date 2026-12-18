package net.vertexdezign.vdt.desktop

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import org.slf4j.LoggerFactory
import java.io.Closeable
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import kotlin.concurrent.thread
import kotlin.io.path.createDirectories
import kotlin.io.path.readText
import kotlin.io.path.writeText

/**
 * One running VDTerminal per user, and a way for a second start to reach it.
 *
 * Starting the program twice is the most natural thing in the world — the window was closed to the
 * tray, and the player double-clicks the launcher again. Without this the second copy would fail on
 * the port the first holds, with a message about ports. Instead it signals the first, which brings its
 * window forward, and leaves.
 *
 * Two parts: an OS file lock in the data folder decides who is first (released by the OS if the
 * process dies, so a crash never leaves a stale claim), and a loopback socket, whose port the first
 * copy writes beside the lock, carries the "show yourself" from the second. Loopback only, and the only
 * word it understands is [SHOW]: anything that can reach it can at most bring a window forward.
 */
class SingleInstance private constructor(private val lock: FileLock?, private val listener: ServerSocket) : Closeable {
  private val requests = Channel<Unit>(Channel.CONFLATED)

  /** Emits each time another start asked this copy to show its window. */
  val showRequests: Flow<Unit> = requests.receiveAsFlow()

  init {
    thread(name = "vdt-single-instance", isDaemon = true) {
      while (!listener.isClosed) {
        runCatching {
          listener.accept().use { socket ->
            socket.soTimeout = HANDSHAKE_TIMEOUT_MS
            val word = socket.getInputStream().bufferedReader().readLine()
            if (word == SHOW) requests.trySend(Unit)
          }
        }
      }
    }
  }

  override fun close() {
    runCatching { listener.close() }
    runCatching { lock?.release() }
    runCatching { lock?.channel()?.close() }
  }

  companion object {
    private val log = LoggerFactory.getLogger(SingleInstance::class.java)

    private const val LOCK_FILE = "desktop.lock"
    private const val PORT_FILE = "desktop.port"
    internal const val SHOW = "show"
    private const val HANDSHAKE_TIMEOUT_MS = 2000

    /**
     * Claims [dataDir] for this process, or — when another copy holds it — asks that one to show its
     * window and returns null.
     *
     * A folder that can't be locked at all (read-only, a filesystem without locks) is not a reason to
     * refuse to start: the claim is a convenience, so it is then skipped and this copy runs anyway.
     */
    fun acquire(dataDir: Path): SingleInstance? {
      val lock =
        try {
          dataDir.createDirectories()
          val channel = FileChannel.open(
            dataDir.resolve(LOCK_FILE),
            StandardOpenOption.CREATE,
            StandardOpenOption.WRITE,
          )
          // Null when another process holds it; this JVM already holding it throws instead, which
          // means the same thing.
          val held = runCatching {
            channel.tryLock()
          }.getOrElse { if (it is OverlappingFileLockException) null else throw it }
          held ?: run {
            channel.close()
            askRunningToShow(dataDir)
            return null
          }
        } catch (e: Exception) {
          log.warn("Could not claim {} for this copy of VDTerminal; not checking for another one", dataDir, e)
          null
        }
      val listener = ServerSocket(0, 4, InetAddress.getLoopbackAddress())
      // Written only by the copy that holds the lock, so a second one never overwrites the first's port.
      if (lock != null) {
        runCatching { dataDir.resolve(PORT_FILE).writeText(listener.localPort.toString()) }
          .onFailure { log.warn("Could not write {}; a second start will not find this window", PORT_FILE, it) }
      }
      return SingleInstance(lock, listener)
    }

    /** Best effort: a copy that holds the lock but can't be reached still means this one must not start. */
    private fun askRunningToShow(dataDir: Path) {
      runCatching {
        val port = dataDir.resolve(PORT_FILE).readText().trim().toInt()
        Socket().use { socket ->
          socket.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), port), HANDSHAKE_TIMEOUT_MS)
          socket.getOutputStream().write("$SHOW\n".toByteArray())
        }
      }.onFailure { log.warn("Another VDTerminal holds {} but did not answer", dataDir, it) }
    }
  }
}
