package net.vertexdezign.vdt.app.i18n

/** The shell's alerts: the notification centre and the mod-format rules. */
interface AlertsStrings {
  val modOutdated: String
  val terminalOutdated: String
  fun modOutdatedMessage(channels: String): String
  fun terminalOutdatedMessage(channels: String): String

  /** A newer VDTerminal on GitHub; [version] is the release to move to, e.g. `1.0.1`. */
  val updateAvailable: String
  fun updateAvailableMessage(version: String): String
  val notifications: String
  val clear: String
  val nothingYet: String
  val active: String
}
