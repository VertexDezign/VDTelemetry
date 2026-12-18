package net.vertexdezign.vdt.desktop

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.LoggerContext
import ch.qos.logback.classic.encoder.PatternLayoutEncoder
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.classic.spi.ThrowableProxyUtil
import ch.qos.logback.core.AppenderBase
import ch.qos.logback.core.rolling.FixedWindowRollingPolicy
import ch.qos.logback.core.rolling.RollingFileAppender
import ch.qos.logback.core.rolling.SizeBasedTriggeringPolicy
import ch.qos.logback.core.util.FileSize
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.slf4j.LoggerFactory
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import java.time.Instant
import kotlin.io.path.createDirectories

/** One line of the log as the Logs page shows it. */
data class LogLine(
  val seq: Long,
  val time: Instant,
  val level: Level,
  val logger: String,
  /** The message, and — for a line that carries an exception — the stack trace under it. */
  val message: String,
)

/**
 * The last [capacity] log lines, kept in memory for the Logs page.
 *
 * The console window this replaces lost everything the moment it was closed, and a closed window is
 * exactly how this app spends most of its time. The file beside it (see [DesktopLogging]) keeps more,
 * for a bug report; this is what the window can scroll through without reading a file.
 */
class LogBuffer(private val capacity: Int = 5000) : AppenderBase<ILoggingEvent>() {
  private val lines = ArrayDeque<LogLine>()
  private var seq = 0L

  // A version number rather than the list itself: copying 5000 lines into a new list on every line
  // logged would be the busiest thing this program does with the log at DEBUG.
  private val versionState = MutableStateFlow(0L)

  /** Moves on every line appended; read [snapshot] when it does. */
  val version: StateFlow<Long> = versionState.asStateFlow()

  @Synchronized
  fun snapshot(): List<LogLine> = lines.toList()

  @Synchronized
  override fun append(event: ILoggingEvent) {
    val throwable = event.throwableProxy?.let { "\n" + ThrowableProxyUtil.asString(it) }.orEmpty()
    lines.addLast(
      LogLine(
        seq = seq++,
        time = Instant.ofEpochMilli(event.timeStamp),
        level = event.level,
        logger = event.loggerName.substringAfterLast('.'),
        message = event.formattedMessage + throwable,
      ),
    )
    while (lines.size > capacity) lines.removeFirst()
    versionState.value = seq
  }
}

/**
 * Where the desktop app's log goes, besides the console the server's `logback.xml` already writes to:
 * the in-memory [LogBuffer] the Logs page shows, and a rolling file under the data folder that outlives
 * the process — the one place a log survives for a bug report now that there is no console window.
 *
 * Added in code rather than in a second `logback.xml`: the server's is on the same classpath, and of
 * two files under one name only the first found is read.
 */
object DesktopLogging {
  /** Five files of 5 MB: days of normal use, and still small enough to attach to an issue. */
  private const val FILE_COUNT = 5
  private const val FILE_SIZE = "5MB"

  fun logFolder(dataDir: Path): Path = dataDir.resolve("logs")

  fun install(dataDir: Path): LogBuffer {
    val context = LoggerFactory.getILoggerFactory() as LoggerContext
    val root = context.getLogger(Logger.ROOT_LOGGER_NAME)

    val buffer = LogBuffer().apply {
      this.context = context
      name = "WINDOW"
      start()
    }
    root.addAppender(buffer)

    runCatching { root.addAppender(fileAppender(context, logFolder(dataDir))) }
      .onFailure { LoggerFactory.getLogger("VDTerminal").warn("No log file this time: {}", it.toString()) }
    return buffer
  }

  private fun fileAppender(context: LoggerContext, folder: Path): RollingFileAppender<ILoggingEvent> {
    ownerOnly(folder)
    val file = folder.resolve("vdterminal.log").toString()
    val appender = RollingFileAppender<ILoggingEvent>()
    appender.context = context
    appender.name = "FILE"
    appender.file = file

    val rolling = FixedWindowRollingPolicy()
    rolling.context = context
    rolling.setParent(appender)
    rolling.fileNamePattern = folder.resolve("vdterminal.%i.log").toString()
    rolling.minIndex = 1
    rolling.maxIndex = FILE_COUNT - 1
    rolling.start()

    val trigger = SizeBasedTriggeringPolicy<ILoggingEvent>()
    trigger.context = context
    trigger.maxFileSize = FileSize.valueOf(FILE_SIZE)
    trigger.start()

    val encoder = PatternLayoutEncoder()
    encoder.context = context
    encoder.pattern = "%d{yyyy-MM-dd HH:mm:ss.SSS} [%thread] %-5level %logger{24} - %msg%n"
    encoder.charset = Charsets.UTF_8
    encoder.start()

    appender.rollingPolicy = rolling
    appender.triggeringPolicy = trigger
    appender.encoder = encoder
    appender.start()
    // Logback reports a file it could not open on its own status channel and returns normally, so a
    // folder that is a file, or one without write access, would otherwise pass for a working log.
    check(appender.isStarted) { "could not open $file" }
    return appender
  }

  /**
   * The log folder readable by its owner only, where the file system has such permissions (not on
   * Windows, where the folder lives in the user's own profile anyway). The log carries folder paths,
   * LAN addresses and the commands the dashboards sent — nothing for other accounts on the machine.
   *
   * A folder whose permissions can't be set (another account's, under a shared `VDT_DATA_DIR`) throws,
   * and so gets no log file: [install] warns and keeps the window's log only.
   */
  private fun ownerOnly(folder: Path) {
    folder.createDirectories()
    if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
      Files.setPosixFilePermissions(folder, PosixFilePermissions.fromString("rwx------"))
    }
  }
}
