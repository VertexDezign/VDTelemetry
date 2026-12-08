package net.vertexdezign.vdt.server

import io.ktor.server.engine.embeddedServer
import io.ktor.server.engine.sslConnector
import io.ktor.server.netty.Netty
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import java.security.KeyStore
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TlsCertificateTest {
  private val dir: Path = Files.createTempDirectory("vdt-tls")
  private val lanAddress = InetAddress.getByName("192.168.1.20")

  @AfterTest
  fun cleanUp() {
    dir.toFile().deleteRecursively()
  }

  private fun KeyStore.cert() = getCertificate(TlsCertificate.ALIAS) as X509Certificate

  /**
   * The point of keeping it: a browser remembers the user's "proceed" against this exact certificate,
   * so a second start has to serve the same one, or every tablet is warned again.
   */
  @Test
  fun aSecondStartServesTheSameCertificate() {
    val first = assertNotNull(TlsCertificate.loadOrCreate(dir, listOf(lanAddress))).cert()
    val second = assertNotNull(TlsCertificate.loadOrCreate(dir, listOf(lanAddress))).cert()
    assertContentEquals(first.encoded, second.encoded)
  }

  /** Nor does a new LAN address replace it (see the class doc for why the names don't matter here). */
  @Test
  fun aChangedAddressKeepsTheCertificate() {
    val first = assertNotNull(TlsCertificate.loadOrCreate(dir, listOf(lanAddress))).cert()
    val moved = assertNotNull(TlsCertificate.loadOrCreate(dir, listOf(InetAddress.getByName("10.0.0.7")))).cert()
    assertContentEquals(first.encoded, moved.encoded)
  }

  @Test
  fun aCertificateNearItsEndIsReplaced() {
    val first = assertNotNull(TlsCertificate.loadOrCreate(dir, listOf(lanAddress))).cert()
    val later = Instant.now().plus(800, ChronoUnit.DAYS)
    val renewed = assertNotNull(TlsCertificate.loadOrCreate(dir, listOf(lanAddress), now = later)).cert()
    assertFalse(first.encoded.contentEquals(renewed.encoded))
  }

  /** Nothing about the certificate may stop the server: no HTTPS, and the plain listener carries on. */
  @Test
  fun anUnusableDataFolderMeansNoCertificateRatherThanAThrow() {
    val notAFolder = dir.resolve("file").also { it.writeText("in the way") }
    assertNull(TlsCertificate.loadOrCreate(notAFolder.resolve("sub"), listOf(lanAddress)))
  }

  @Test
  fun theKeyIsReadableByItsOwnerAlone() {
    assertNotNull(TlsCertificate.loadOrCreate(dir, listOf(lanAddress)))
    val file = dir.resolve("vdterminal-https.p12")
    if (file.fileSystem.supportedFileAttributeViews().contains("posix")) {
      assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(file)))
    }
  }

  @Test
  fun anUnreadableFileIsReplacedRatherThanFatal() {
    dir.resolve("vdterminal-https.p12").writeText("not a keystore")
    assertNotNull(TlsCertificate.loadOrCreate(dir, listOf(lanAddress)))
  }

  /**
   * What a browser refuses without offering a way past: a SHA-1 signature or a short key (the
   * library's defaults), and a lifetime beyond Apple's 825 days. Anything else is click-through.
   */
  @Test
  fun theCertificateIsOneABrowserLetsTheUserAccept() {
    val cert = TlsCertificate.create(listOf(lanAddress)).cert()
    assertEquals("SHA256withRSA", cert.sigAlgName)
    assertEquals(2048, (cert.publicKey as RSAPublicKey).modulus.bitLength())
    val days = ChronoUnit.DAYS.between(cert.notBefore.toInstant(), cert.notAfter.toInstant())
    assertTrue(days <= 825, "valid for $days days")
    assertTrue(cert.extendedKeyUsage.contains("1.3.6.1.5.5.7.3.1"), "serverAuth") // id-kp-serverAuth
    val ips = cert.subjectAlternativeNames.filter { it[0] == 7 }.map { it[1] }
    assertTrue("192.168.1.20" in ips, "SANs: $ips")
    assertTrue("127.0.0.1" in ips, "SANs: $ips")
  }

  /**
   * The keystore is one Netty can actually serve from, end to end: a client that trusts this one
   * certificate completes the handshake and gets the page — hostname check included, which is what
   * the loopback SAN is for.
   */
  @Test
  fun nettyServesHttpsFromIt() {
    val store = assertNotNull(TlsCertificate.loadOrCreate(dir, listOf(lanAddress)))
    val port = ServerSocket(0).use { it.localPort }
    val server =
      embeddedServer(
        Netty,
        configure = {
          sslConnector(store, TlsCertificate.ALIAS, { TlsCertificate.password }, { TlsCertificate.password }) {
            this.port = port
            host = "127.0.0.1"
          }
        },
      ) {
        routing { get("/health") { call.respondText("OK") } }
      }.start(wait = false)
    try {
      val trust =
        KeyStore.getInstance("PKCS12").apply {
          load(null, null)
          setCertificateEntry("vdt", store.cert())
        }
      val context =
        SSLContext.getInstance("TLS").apply {
          init(null, TrustManagerFactory.getInstance("PKIX").apply { init(trust) }.trustManagers, null)
        }
      val connection = URI("https://127.0.0.1:$port/health").toURL().openConnection() as HttpsURLConnection
      connection.sslSocketFactory = context.socketFactory
      assertEquals(200, connection.responseCode)
      assertEquals("OK", connection.inputStream.bufferedReader().readText())
    } finally {
      server.stop(0, 0)
    }
  }
}
