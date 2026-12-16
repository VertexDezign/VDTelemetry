package net.vertexdezign.vdt.server

import org.slf4j.LoggerFactory
import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import kotlin.io.path.Path

/**
 * The Windows Documents folder, as Windows itself reports it (`SHGetKnownFolderPath` with
 * `FOLDERID_Documents`) — the same lookup the game makes for its own `My Games` folder.
 *
 * Guessing the folder from `user.home` breaks wherever Documents has been moved. OneDrive's backup
 * moves it into the OneDrive folder *under its display name*, so on a Portuguese Windows it really is
 * `OneDrive\Documentos` on disk (#224), and a user can move it anywhere through its Location tab.
 * Only Windows knows where it went, so we ask.
 *
 * Called through the FFM API rather than a JNA dependency: the server already runs with
 * `--enable-native-access=ALL-UNNAMED` for Netty, so the call costs no new grant and prints no
 * warning. Never throws — a null result leaves [Config] with its guessed candidates.
 */
internal object WindowsDocuments {
  private val log = LoggerFactory.getLogger(WindowsDocuments::class.java)

  /** `S_OK`; anything else is a failure HRESULT (the folder is unset or cannot be resolved). */
  private const val S_OK = 0

  fun lookup(): Path? = runCatching { knownFolderDocuments() }
    .onFailure { log.warn("Could not ask Windows for the Documents folder; falling back to guessing it", it) }
    .getOrNull()

  private fun knownFolderDocuments(): Path? = Arena.ofConfined().use { arena ->
    val linker = Linker.nativeLinker()
    val shell32 = SymbolLookup.libraryLookup("shell32.dll", arena)
    val ole32 = SymbolLookup.libraryLookup("ole32.dll", arena)
    // HRESULT SHGetKnownFolderPath(REFKNOWNFOLDERID rfid, DWORD dwFlags, HANDLE hToken, PWSTR *ppszPath)
    val getPath =
      linker.downcallHandle(
        shell32.find("SHGetKnownFolderPath").orElseThrow(),
        FunctionDescriptor.of(
          ValueLayout.JAVA_INT,
          ValueLayout.ADDRESS,
          ValueLayout.JAVA_INT,
          ValueLayout.ADDRESS,
          ValueLayout.ADDRESS,
        ),
      )
    // void CoTaskMemFree(LPVOID pv)
    val free =
      linker.downcallHandle(
        ole32.find("CoTaskMemFree").orElseThrow(),
        FunctionDescriptor.ofVoid(ValueLayout.ADDRESS),
      )

    val out = arena.allocate(ValueLayout.ADDRESS)
    val hr = getPath.invokeWithArguments(documentsFolderId(arena), 0, MemorySegment.NULL, out) as Int
    val path = out.get(ValueLayout.ADDRESS, 0)
    try {
      if (hr != S_OK || path == MemorySegment.NULL) {
        log.warn("Windows did not report a Documents folder (HRESULT 0x{})", Integer.toHexString(hr))
        null
      } else {
        Path(path.reinterpret(Long.MAX_VALUE).getString(0, StandardCharsets.UTF_16LE))
      }
    } finally {
      // The buffer is the caller's to free, failure or not (freeing NULL is a no-op).
      free.invokeWithArguments(path)
    }
  }

  /**
   * `FOLDERID_Documents` = `{FDD39AD0-238F-46AF-ADB4-6C85480369C7}`, laid out as a `GUID`: a
   * 32-bit, two 16-bit fields in native (little-endian) order, then eight bytes as written.
   */
  private fun documentsFolderId(arena: Arena): MemorySegment {
    val guid = arena.allocate(16, 4)
    guid.set(ValueLayout.JAVA_INT, 0, 0xFDD39AD0.toInt())
    guid.set(ValueLayout.JAVA_SHORT, 4, 0x238F.toShort())
    guid.set(ValueLayout.JAVA_SHORT, 6, 0x46AF.toShort())
    bytes(0xAD, 0xB4, 0x6C, 0x85, 0x48, 0x03, 0x69, 0xC7)
      .forEachIndexed { i, b -> guid.set(ValueLayout.JAVA_BYTE, 8L + i, b) }
    return guid
  }

  private fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }
}
