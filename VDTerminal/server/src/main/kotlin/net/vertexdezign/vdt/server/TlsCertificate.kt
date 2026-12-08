package net.vertexdezign.vdt.server

import io.ktor.network.tls.certificates.buildKeyStore
import io.ktor.network.tls.certificates.saveToFile
import io.ktor.network.tls.extensions.HashAlgorithm
import io.ktor.network.tls.extensions.SignatureAlgorithm
import org.slf4j.LoggerFactory
import java.net.InetAddress
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions
import java.security.KeyStore
import java.security.cert.X509Certificate
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.security.auth.x500.X500Principal
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteIfExists
import kotlin.io.path.exists
import kotlin.io.path.inputStream

/**
 * The certificate behind the HTTPS listener, which exists for one reason: the Screen Wake Lock API is
 * secure-context only, and a tablet reaches this server at `http://<lan-ip>`, which is not one. A
 * LAN address can't get a certificate any browser trusts, but it doesn't need to — a page served
 * over `https` whose certificate the user has waved through ("Advanced → Proceed") is still a secure
 * context, because what makes it one is the scheme, not the chain. So this is self-signed, and the
 * user accepts it once per device.
 *
 * **It is kept, not minted per start**, and that is the whole design. Browsers remember the
 * user's "proceed" against this exact certificate; a fresh one at every start would put the warning
 * back in front of the driver every morning. For the same reason it is *not* reissued when the PC's
 * LAN address changes: the names in it only matter to a browser that trusts the issuer, which none
 * does here — the user is overriding the mismatch along with everything else — while a reissue
 * would cost every device that already accepted it a fresh warning (a laptop whose VPN adapter comes
 * and goes would reissue on every start). The addresses it names are the ones the PC had when it was
 * made, as a courtesy to the warning page and nothing more.
 *
 * The one reason it is replaced is age. [VALID_DAYS] is Apple's ceiling for a TLS server
 * certificate, which iOS enforces even on a certificate the user has accepted, and an iPad is one of
 * the tablets this is for.
 *
 * The private key sits in the user's own profile ([Config.dataDir]) behind a fixed password: a
 * keystore needs one, and the file's protection is the profile's, as with everything else there. It
 * guards one LAN listener with a certificate nothing trusts, so a stolen copy lets someone
 * impersonate this terminal to a tablet that has already clicked through — not anything else.
 */
object TlsCertificate {
  private val log = LoggerFactory.getLogger(TlsCertificate::class.java)

  const val ALIAS = "vdterminal"
  private const val PASSWORD = "vdterminal"
  private const val FILE_NAME = "vdterminal-https.p12"

  /** Apple's limit for a TLS server certificate (see the class doc). */
  private const val VALID_DAYS = 825L

  /** Replaced this long before it runs out, so a long-running server never serves an expired one. */
  private const val RENEW_DAYS_BEFORE = 30L

  val password: CharArray get() = PASSWORD.toCharArray()

  /**
   * The keystore in [dir], made on first use and replaced when it is near its end; null when neither
   * works — the caller then runs without HTTPS, which costs the tablet its wake lock and nobody
   * anything else. [addresses] goes into a new certificate only (see the class doc).
   */
  fun loadOrCreate(dir: Path, addresses: List<InetAddress>, now: Instant = Instant.now()): KeyStore? = runCatching {
    loadOrCreateUnguarded(dir, addresses, now)
  }.onFailure {
    // Anything at all — an unreadable data folder, a keystore that can't be deleted — must cost the
    // HTTPS listener and nothing else: this runs before the plain-HTTP one is up.
    log.warn("No HTTPS certificate this time ({}): {}", dir, it.toString())
  }.getOrNull()

  private fun loadOrCreateUnguarded(dir: Path, addresses: List<InetAddress>, now: Instant): KeyStore? {
    val file = dir.resolve(FILE_NAME)
    load(file)?.let { store ->
      val cert = store.getCertificate(ALIAS) as? X509Certificate
      if (cert != null && cert.notAfter.toInstant().isAfter(now.plus(RENEW_DAYS_BEFORE, ChronoUnit.DAYS))) {
        return store
      }
      log.info("HTTPS certificate {} is near its end, making a new one", file)
    }
    return runCatching {
      val store = create(addresses)
      // Through a sibling, so a crash mid-write can't leave a truncated keystore that every later
      // start would fail to read and then — since it exists — replace anyway.
      val tmp = dir.resolve("$FILE_NAME.tmp")
      dir.createDirectories()
      createOwnerOnly(tmp)
      store.saveToFile(tmp.toFile(), PASSWORD)
      Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
      log.info("Made an HTTPS certificate: {}", file)
      store
    }.onFailure {
      log.warn("Could not make an HTTPS certificate in {}: {}", dir, it.toString())
    }.getOrNull()
  }

  /**
   * An empty [file] readable by this user alone, made so *before* the key is written into it — set
   * afterwards, the umask's usual world-readable default would hold for as long as the write takes.
   * Where the filesystem has no POSIX permissions (Windows) a plain file: the profile folder is
   * already private to its user, which is the protection the class doc leans on.
   */
  private fun createOwnerOnly(file: Path) {
    file.deleteIfExists()
    if (file.fileSystem.supportedFileAttributeViews().contains("posix")) {
      Files.createFile(file, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
    } else {
      Files.createFile(file)
    }
  }

  /** The stored keystore, or null if there is none or it can't be read (then it is made anew). */
  private fun load(file: Path): KeyStore? {
    if (!file.exists()) return null
    return runCatching {
      KeyStore.getInstance("PKCS12").apply { file.inputStream().use { load(it, password) } }
        .takeIf { it.isKeyEntry(ALIAS) }
    }.getOrNull() ?: run {
      log.warn("HTTPS certificate {} could not be read, making a new one", file)
      file.deleteIfExists()
      null
    }
  }

  internal fun create(addresses: List<InetAddress>): KeyStore = buildKeyStore {
    certificate(ALIAS) {
      password = PASSWORD
      // Not the library's defaults (SHA-1, 1024-bit): browsers refuse both outright, and a refusal
      // for a weak signature is not one the user can click through.
      hash = HashAlgorithm.SHA256
      sign = SignatureAlgorithm.RSA
      keySizeInBits = 2048
      daysValid = VALID_DAYS
      subject = X500Principal("CN=VDTerminal, O=VDTelemetry")
      domains = listOf("localhost")
      ipAddresses = (listOf(InetAddress.getLoopbackAddress()) + addresses).distinct()
    }
  }
}
