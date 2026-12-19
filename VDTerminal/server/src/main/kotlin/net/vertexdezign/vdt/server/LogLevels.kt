package net.vertexdezign.vdt.server

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.LoggerContext
import org.slf4j.LoggerFactory

/**
 * How much the log says, chosen in `settings.yml` and changed at runtime — no restart, so the level
 * can be turned up just before reproducing a problem.
 *
 * `VDT_LOG_LEVEL` still wins: `logback.xml` reads it at startup, and a stored level is then not
 * applied at all. Only the root level moves; the loggers `logback.xml` pins on their own (the map
 * image path at DEBUG, Netty at WARN) keep theirs.
 */
object LogLevels {
  /** The levels offered, quietest last. */
  val offered = listOf("DEBUG", "INFO", "WARN")

  const val DEFAULT = "INFO"

  /** Sets the root level to [name] unless `VDT_LOG_LEVEL` is set; an unknown name is the default. */
  fun apply(name: String?, environment: Environment = System::getenv) {
    if (Config.env(EnvVar.LOG_LEVEL, environment) != null) return
    val context = LoggerFactory.getILoggerFactory() as? LoggerContext ?: return
    context.getLogger(Logger.ROOT_LOGGER_NAME).level = Level.toLevel(name, Level.INFO)
  }
}
