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
class SingleInstance private constructor(
  private val lock: FileLock?,
  private val listener: ServerSocket,
  /**
   * Whether a second start can find this copy: it holds the claim and wrote its port beside it. When
   * not, starting VDTerminal again brings no window back — so on a desktop without a tray, a closed
   * window would be out of reach, and closing must not hide it (see `DesktopApp`).
   */
  val reachable: Boolean,
) : Closeable {
  private val requests = Channel<Unit>(Channel.CONFLATED)

  /** Emits each time another start asked this copy to show its window. */
  val showRequests: Flow<Unit> = requests.receiveAsFlow()

  init {
    thread(name = "vdt-single-instance", isDaemon = true) {
      while (!listener.isClosed) {
        runCatching {
          listener.accept().use { socket ->
            if (readWord(socket) == SHOW) requests.trySend(Unit)
          }
        }
      }
    }
  }

  /**
   * The one word a second start sends, read within one deadline for the whole of it and no longer than
   * [MAX_WORD_BYTES] — a timeout per read alone would let a peer that trickles a byte at a time hold
   * the only reader indefinitely. Null when the deadline passes first.
   */
  private fun readWord(socket: Socket): String? {
    val deadline = System.nanoTime() + HANDSHAKE_TIMEOUT_MS * 1_000_000L
    val input = socket.getInputStream()
    val word = StringBuilder()
    while (word.length < MAX_WORD_BYTES) {
      val leftMs = (deadline - System.nanoTime()) / 1_000_000L
      if (leftMs <= 0) return null
      socket.soTimeout = leftMs.toInt()
      val byte = input.read()
      if (byte == -1 || byte == '\n'.code) break
      word.append(byte.toChar())
    }
    return word.toString()
  }

  /**
   * No longer answers a second start, while still holding the claim: for a copy on its way out, whose
   * window is gone. A start in that time waits for the claim (see [acquire]) instead of leaving.
   */
  fun stopListening() {
    runCatching { listener.close() }
  }

  override fun close() {
    stopListening()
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
     * How long a start waits for a copy that holds the claim but does not answer: one that is quitting,
     * which stopping its server can stretch to several seconds, or one that has only just started.
     */
    private const val CLAIM_WAIT_MS = 10_000L
    private const val CLAIM_RETRY_MS = 200L

    /** Longer than any word this listener understands; anything past it is not one. */
    private const val MAX_WORD_BYTES = 16

    /**
     * Claims [dataDir] for this process, or — when another copy holds it — asks that one to show its
     * window and returns null. One that holds it without answering is waited for, up to [waitMs].
     *
     * A folder that can't be locked at all (read-only, a filesystem without locks) is not a reason to
     * refuse to start: the claim is a convenience, so it is then skipped and this copy runs anyway. Only
     * when the first look says so, though: once another copy was seen holding the claim, a later look that
     * fails does not mean it has gone, and two copies would write the same log and settings.
     *
     * [claim] is [tryClaim], except in a test.
     */
    fun acquire(
      dataDir: Path,
      waitMs: Long = CLAIM_WAIT_MS,
      claim: (Path) -> FileLock? = ::tryClaim,
    ): SingleInstance? {
      val lock =
        try {
          dataDir.createDirectories()
          val deadline = System.nanoTime() + waitMs * 1_000_000L
          var held = claim(dataDir)
          while (held == null) {
            val asked = askRunningToShow(dataDir)
            if (asked.isSuccess) return null
            if (System.nanoTime() >= deadline) {
              log.warn("Another VDTerminal holds {} but did not answer", dataDir, asked.exceptionOrNull())
              return null
            }
            Thread.sleep(CLAIM_RETRY_MS)
            held = runCatching { claim(dataDir) }
              .onFailure { log.debug("Could not look at the claim on {} again", dataDir, it) }
              .getOrNull()
          }
          held
        } catch (e: Exception) {
          log.warn("Could not claim {} for this copy of VDTerminal; not checking for another one", dataDir, e)
          null
        }
      val listener = ServerSocket(0, 4, InetAddress.getLoopbackAddress())
      // Written only by the copy that holds the lock, so a second one never overwrites the first's port.
      val published =
        lock != null &&
          runCatching { dataDir.resolve(PORT_FILE).writeText(listener.localPort.toString()) }
            .onFailure { log.warn("Could not write {}; a second start will not find this window", PORT_FILE, it) }
            .isSuccess
      return SingleInstance(lock, listener, reachable = published)
    }

    /** The claim on [dataDir], or null while another copy holds it. Throws when it can't be locked at all. */
    private fun tryClaim(dataDir: Path): FileLock? {
      val channel = FileChannel.open(
        dataDir.resolve(LOCK_FILE),
        StandardOpenOption.CREATE,
        StandardOpenOption.WRITE,
      )
      // Null when another process holds it; this JVM already holding it throws instead, which
      // means the same thing. Any other failure lets go of the file before it is reported.
      val held = runCatching {
        channel.tryLock()
      }.getOrElse {
        if (it is OverlappingFileLockException) {
          null
        } else {
          channel.close()
          throw it
        }
      }
      if (held == null) channel.close()
      return held
    }

    /** Asks the copy that holds the claim to show its window; a failure when it could not be reached. */
    private fun askRunningToShow(dataDir: Path): Result<Unit> = runCatching {
      val port = dataDir.resolve(PORT_FILE).readText().trim().toInt()
      Socket().use { socket ->
        socket.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), port), HANDSHAKE_TIMEOUT_MS)
        socket.getOutputStream().write("$SHOW\n".toByteArray())
      }
    }
  }
}
