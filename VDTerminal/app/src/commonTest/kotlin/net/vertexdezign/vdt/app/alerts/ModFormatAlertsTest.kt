package net.vertexdezign.vdt.app.alerts

import net.vertexdezign.vdt.ModFormat
import net.vertexdezign.vdt.UpdateCheck
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ModFormatAlertsTest {
  private val current = ModFormat.expected.mapValues { it.value.toString() }

  private fun process(engine: AlertEngine, versions: Map<String, String>?) =
    engine.process(AlertInputs(formatVersions = versions))

  @Test
  fun matchingVersionsRaiseNothing() {
    val engine = AlertEngine(ModFormatAlerts.rules)
    assertTrue(process(engine, current).isEmpty())
    assertTrue(process(engine, null).isEmpty())
  }

  @Test
  fun anOlderChannelAsksForTheModAndNamesIt() {
    val engine = AlertEngine(ModFormatAlerts.rules)
    val raised = process(engine, current + ("storage" to "3"))
    assertEquals(listOf(ModFormatAlerts.MOD_OUTDATED_ID), raised.map { it.rule.id })
    assertTrue("storage" in raised.single().message)
  }

  @Test
  fun aNewerChannelAsksForTheTerminal() {
    val engine = AlertEngine(ModFormatAlerts.rules)
    val raised = process(engine, current + ("telemetry" to "999"))
    assertEquals(listOf(ModFormatAlerts.TERMINAL_OUTDATED_ID), raised.map { it.rule.id })
  }

  @Test
  fun aChannelThatGoesAwayClearsTheAlert() {
    val engine = AlertEngine(ModFormatAlerts.rules)
    process(engine, current + ("invoices" to "0"))
    process(engine, current - "invoices")
    assertTrue(engine.active.value.isEmpty())
  }

  @Test
  fun theMessageNamesEveryOffChannelAndDropsFixedOnes() {
    val engine = AlertEngine(ModFormatAlerts.rules)
    process(engine, current + ("storage" to "1"))
    val second = process(engine, current + ("storage" to "1") + ("finance" to "0")).single()
    assertTrue("storage" in second.message && "finance" in second.message)

    assertTrue(process(engine, current + ("finance" to "0")).isEmpty())
    val message = engine.active.value.single().message
    assertTrue("finance" in message)
    assertFalse("storage" in message)
  }

  @Test
  fun aNewerReleaseRaisesAnUnchimedNotice() {
    val engine = AlertEngine(ModFormatAlerts.rules)
    val raised = engine.process(AlertInputs(update = UpdateCheck("1.0.0", "1.0.1", "https://example/v1.0.1")))
    assertEquals(listOf(ModFormatAlerts.UPDATE_AVAILABLE_ID), raised.map { it.rule.id })
    assertEquals(AlertSeverity.Info, raised.single().rule.severity)
    assertTrue("1.0.1" in raised.single().message)
  }

  /** "Unknown" — no check has answered — must not clear a notice the last answer raised. */
  @Test
  fun noAnswerFreezesAndUpToDateClears() {
    val engine = AlertEngine(ModFormatAlerts.rules)
    engine.process(AlertInputs(update = UpdateCheck("1.0.0", "1.0.1")))
    engine.process(AlertInputs(update = null))
    assertEquals(1, engine.active.value.size)
    engine.process(AlertInputs(update = UpdateCheck("1.0.1")))
    assertTrue(engine.active.value.isEmpty())
  }

  /** Keyed by the release: the next one is news again, even while the last is still unread. */
  @Test
  fun eachNewReleaseRaisesAgain() {
    val engine = AlertEngine(ModFormatAlerts.rules)
    engine.process(AlertInputs(update = UpdateCheck("1.0.0", "1.0.1")))
    val again = engine.process(AlertInputs(update = UpdateCheck("1.0.0", "1.0.2")))
    assertEquals(1, again.size)
    assertTrue("1.0.2" in again.single().message)
  }
}
