package net.vertexdezign.vdt.app

/**
 * Passes a polled value on once it has settled into something new: the same on two polls in a row,
 * and different from the last one passed on.
 *
 * For the wake-lock report (see `WakeLockReport`): the lock resolves asynchronously, so a poll that
 * lands between the request and its answer sees "wanted, not held" for a moment, and logging that
 * would put a refusal in the console that never happened. Two agreeing polls are half a second of a
 * state actually holding.
 */
class SettledChange<T : Any> {
  private var seen: T? = null
  private var passed: T? = null

  /** The value to act on now, or null when it is unsettled or nothing new. */
  fun offer(value: T?): T? {
    val settled = value != null && value == seen
    seen = value
    if (!settled || value == passed) return null
    passed = value
    return value
  }
}
