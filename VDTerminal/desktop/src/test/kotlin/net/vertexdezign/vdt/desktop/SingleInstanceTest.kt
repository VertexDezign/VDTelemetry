package net.vertexdezign.vdt.desktop

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SingleInstanceTest {
  /** The second start must not run, and the first must hear that it was asked to show itself. */
  @Test
  fun aSecondStartAsksTheFirstToShowAndStepsAside() = runBlocking {
    val dir = createTempDirectory("vdt-instance")
    val first = assertNotNull(SingleInstance.acquire(dir))
    try {
      assertNull(SingleInstance.acquire(dir))
      withTimeout(5000) { first.showRequests.first() }
    } finally {
      first.close()
    }
  }

  /** The claim goes with the copy that held it, so the next start is the first again. */
  @Test
  fun aClosedInstanceFreesTheClaim() {
    val dir = createTempDirectory("vdt-instance")
    assertNotNull(SingleInstance.acquire(dir)).close()
    assertNotNull(SingleInstance.acquire(dir)).close()
  }
}
