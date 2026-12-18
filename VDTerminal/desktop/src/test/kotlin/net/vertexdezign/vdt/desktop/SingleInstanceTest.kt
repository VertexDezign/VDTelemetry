package net.vertexdezign.vdt.desktop

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.net.InetAddress
import java.net.Socket
import kotlin.io.path.createTempDirectory
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SingleInstanceTest {
  /** The second start must not run, and the first must hear that it was asked to show itself. */
  @Test
  fun aSecondStartAsksTheFirstToShowAndStepsAside() = runBlocking {
    val dir = createTempDirectory("vdt-instance")
    val first = assertNotNull(SingleInstance.acquire(dir))
    try {
      assertTrue(first.reachable)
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

  /**
   * A peer that connects and trickles bytes without ever ending its line must not hold the only reader:
   * the handshake has one deadline and a length cap, so the real second start still gets through.
   */
  @Test
  fun aPeerThatNeverFinishesItsLineDoesNotBlockTheNextStart() = runBlocking {
    val dir = createTempDirectory("vdt-instance")
    val first = assertNotNull(SingleInstance.acquire(dir))
    try {
      val port = dir.resolve("desktop.port").readText().trim().toInt()
      Socket(InetAddress.getLoopbackAddress(), port).use { stalling ->
        stalling.getOutputStream().write("xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx".toByteArray())
        stalling.getOutputStream().flush()
        assertNull(SingleInstance.acquire(dir))
        withTimeout(8000) { first.showRequests.first() }
      }
    } finally {
      first.close()
    }
  }

  /** A peer that starts a word and then goes quiet is dropped at the deadline, not waited on. */
  @Test
  fun aPeerThatGoesQuietIsDroppedAtTheDeadline() = runBlocking {
    val dir = createTempDirectory("vdt-instance")
    val first = assertNotNull(SingleInstance.acquire(dir))
    try {
      val port = dir.resolve("desktop.port").readText().trim().toInt()
      Socket(InetAddress.getLoopbackAddress(), port).use { quiet ->
        quiet.getOutputStream().write("sh".toByteArray())
        quiet.getOutputStream().flush()
        assertNull(SingleInstance.acquire(dir))
        withTimeout(8000) { first.showRequests.first() }
      }
    } finally {
      first.close()
    }
  }

  /** Without a lock there is no published port, so a closed window could not be found again. */
  @Test
  fun aCopyThatCouldNotClaimTheFolderIsNotReachable() {
    // A data folder that is a file cannot be locked; the copy runs anyway, unreachable.
    val file = kotlin.io.path.createTempFile("vdt-instance")
    val instance = assertNotNull(SingleInstance.acquire(file))
    try {
      assertFalse(instance.reachable)
    } finally {
      instance.close()
    }
  }
}
