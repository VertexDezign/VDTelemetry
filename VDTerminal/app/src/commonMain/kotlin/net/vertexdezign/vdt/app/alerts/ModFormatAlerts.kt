package net.vertexdezign.vdt.app.alerts

import net.vertexdezign.vdt.ModFormat

/**
 * The shell's own alert rules, which belong to no app: the mod and the terminal disagreeing about a
 * channel's format (see [ModFormat] for why that is a normal state once the mod ships on ModHub).
 *
 * Keyed per channel, so the alert names every file that is off -- kept current as channels are fixed --
 * and a second channel going stale later raises again. A Warning rather than Critical: everything that still matches keeps working, and
 * nothing in the game is at stake -- but it needs the player to go and install something, which an
 * Info nobody hears would not get done.
 */
object ModFormatAlerts {
  const val MOD_OUTDATED_ID = "shell.modOutdated"
  const val TERMINAL_OUTDATED_ID = "shell.terminalOutdated"
  const val UPDATE_AVAILABLE_ID = "shell.updateAvailable"

  val rules: List<AlertRule> =
    listOf(
      KeyedAlertRule(
        id = MOD_OUTDATED_ID,
        severity = AlertSeverity.Warning,
        title = { it.alerts.modOutdated },
        activeEntities = { _, inputs -> channels(inputs, ModFormat.Mismatch.ModOutdated) },
        message = { strings, channels -> strings.alerts.modOutdatedMessage(channels.joinToString()) },
        restatesWholeSet = true,
      ),
      KeyedAlertRule(
        id = TERMINAL_OUTDATED_ID,
        severity = AlertSeverity.Warning,
        title = { it.alerts.terminalOutdated },
        activeEntities = { _, inputs -> channels(inputs, ModFormat.Mismatch.TerminalOutdated) },
        message = { strings, channels -> strings.alerts.terminalOutdatedMessage(channels.joinToString()) },
        restatesWholeSet = true,
      ),
      // A newer release on GitHub. Info, so it is not chimed: nothing is wrong, and the driver can
      // update whenever suits. Keyed by the release, so the next one raises again even if this one
      // was never acted on; the server checks daily, so a long session hears of it without a restart.
      KeyedAlertRule(
        id = UPDATE_AVAILABLE_ID,
        severity = AlertSeverity.Info,
        title = { it.alerts.updateAvailable },
        activeEntities = { _, inputs -> updates(inputs) },
        message = { strings, latest -> strings.alerts.updateAvailableMessage(latest.first()) },
        restatesWholeSet = true,
      ),
    )

  /** The release to move to, keyed by itself; empty when up to date, null while nothing is known. */
  private fun updates(inputs: AlertInputs): Map<String, String>? =
    inputs.update?.let { check -> check.latest?.let { mapOf(it to it) } ?: emptyMap() }

  private fun channels(inputs: AlertInputs, mismatch: ModFormat.Mismatch): Map<String, String>? =
    inputs.formatVersions?.filter { (channel, version) -> ModFormat.check(channel, version) == mismatch }
      ?.mapValues { (channel, _) -> channel }
}
