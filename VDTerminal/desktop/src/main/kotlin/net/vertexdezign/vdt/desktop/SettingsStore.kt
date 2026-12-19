package net.vertexdezign.vdt.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import net.vertexdezign.vdt.server.SettingsFile
import net.vertexdezign.vdt.server.StoredSettings
import org.slf4j.LoggerFactory
import java.nio.file.Path

/**
 * `settings.yml` as the window sees it: loaded once at start, written whenever the player saves —
 * on Apply, and when the close question's answer is to be remembered.
 */
class SettingsStore(private val dataDir: Path, initial: StoredSettings = SettingsFile.read(dataDir)) {
  private val log = LoggerFactory.getLogger(SettingsStore::class.java)

  private val state = MutableStateFlow(initial)
  val stored: StateFlow<StoredSettings> = state.asStateFlow()

  val file: Path get() = SettingsFile.path(dataDir)

  /** Saves [settings]; false, and logged, when the file could not be written. Kept in memory either way. */
  fun save(settings: StoredSettings): Boolean {
    state.value = settings
    return runCatching { SettingsFile.write(dataDir, settings) }
      .onFailure { log.error("Could not write {}", file, it) }
      .isSuccess
  }

  fun update(change: (StoredSettings) -> StoredSettings): Boolean = save(change(state.value))
}
