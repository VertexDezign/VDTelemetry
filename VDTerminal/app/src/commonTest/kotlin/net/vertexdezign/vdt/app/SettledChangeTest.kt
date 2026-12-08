package net.vertexdezign.vdt.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SettledChangeTest {
  @Test
  fun aValuePassesOnItsSecondPoll() {
    val gate = SettledChange<String>()
    assertNull(gate.offer("held"))
    assertEquals("held", gate.offer("held"))
  }

  @Test
  fun anUnchangedValuePassesOnce() {
    val gate = SettledChange<String>()
    gate.offer("held")
    gate.offer("held")
    assertNull(gate.offer("held"))
    assertNull(gate.offer("held"))
  }

  /** The case it exists for: the moment between a request and its answer is never reported. */
  @Test
  fun aPassingStateIsNotReported() {
    val gate = SettledChange<String>()
    gate.offer("held")
    gate.offer("held")
    assertNull(gate.offer("waiting"))
    assertNull(gate.offer("held"))
    assertNull(gate.offer("held"), "back where it was: nothing new to say")
  }

  @Test
  fun aRealChangeIsReported() {
    val gate = SettledChange<String>()
    gate.offer("held")
    gate.offer("held")
    assertNull(gate.offer("lost"))
    assertEquals("lost", gate.offer("lost"))
  }

  @Test
  fun nothingIsNeverReported() {
    val gate = SettledChange<String>()
    assertNull(gate.offer(null))
    assertNull(gate.offer(null))
  }
}
