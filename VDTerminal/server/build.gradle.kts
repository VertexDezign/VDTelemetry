import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.kotlin.jvm)
  alias(libs.plugins.kotlin.serialization)
  application
}

dependencies {
  implementation(projects.shared)

  implementation(libs.ktor.server.core)
  implementation(libs.ktor.server.netty)
  implementation(libs.ktor.server.websockets)
  implementation(libs.ktor.server.cors)
  implementation(libs.ktor.server.content.negotiation)
  implementation(libs.ktor.serialization.kotlinx.json)
  implementation(libs.ktor.network.tls.certificates)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.logback.classic)
  implementation(libs.qrcodegen)
  implementation(libs.kaml)

  testImplementation(kotlin("test"))
  testImplementation(libs.ktor.server.test.host)
}

// Pinned so the artifact matches the documented "JDK 25+", whatever JDK built it. `-Xjdk-release`
// is the half that bites: without it a JDK 26 build happily links a JDK 26 API into class files
// stamped 25, and the failure lands on the user's machine rather than in CI.
kotlin {
  compilerOptions {
    jvmTarget = JvmTarget.JVM_25
    freeCompilerArgs.add("-Xjdk-release=25")
  }
}

java {
  sourceCompatibility = JavaVersion.VERSION_25
  targetCompatibility = JavaVersion.VERSION_25
}

/**
 * Netty's business, on every runtime that runs this server.
 *
 * From JDK 24 on, loading the native epoll transport is a restricted operation, and Netty's own
 * memory allocation wants the same grant: with it, 4.2 links `malloc`/`free` through MemorySegment,
 * which is its fastest path; without it, it falls back to shared arenas, whose deallocation costs
 * thread-local handshakes. Ungranted, both also print a warning apiece into the console window the
 * player is reading, which is the only place this program says anything.
 *
 * ALL-UNNAMED rather than `io.netty.common`: the app runs off the classpath, not the module path.
 */
private val nativeAccess = "--enable-native-access=ALL-UNNAMED"

application {
  mainClass.set("net.vertexdezign.vdt.server.ServerKt")
  // Reaches the portable archive's start scripts and `:server:run`; the desktop app, which runs this
  // server in-process, grants the same thing itself (`desktop/build.gradle.kts`).
  applicationDefaultJvmArgs = listOf(nativeAccess)
}

// Bundle the production wasm app into the server's resources under `static/`, so a single
// server artifact serves both the dashboard and the API/WebSocket.
//
// `-PvdtWebBundle=<dir>` takes a bundle built by some earlier build instead, which keeps the whole
// Kotlin/Wasm toolchain — node, yarn, webpack — out of the task graph. That is how the release
// workflow packages the Windows download: the npm install loses a race on a Windows runner often
// enough to have cost releases, and the bundle is identical whatever builds it, carrying no per-OS
// and no per-version content. Relative paths resolve against `VDTerminal/`.
private val prebuiltWebBundle =
  (findProperty("vdtWebBundle") as String?)
    ?.takeIf { it.isNotBlank() }
    ?.let { rootProject.file(it) }
    ?.also {
      // Gradle copies nothing at all from a missing or empty directory, so a bundle that never
      // arrived would otherwise be a server that starts, answers /health, and serves a blank page —
      // discovered by whoever downloads the release rather than here.
      require(it.resolve("app.js").isFile) {
        "-PvdtWebBundle=$it holds no built dashboard (no app.js in it)"
      }
    }

private val builtWebBundle =
  rootProject.layout.projectDirectory
    .dir("app/build/dist/wasmJs/productionExecutable")
    .asFile

// The version the release tag gave this build, where the running server can read it back
// (`TerminalVersion`): the update check needs to know what it is comparing against.
tasks.jar {
  manifest { attributes("Implementation-Version" to project.version.toString()) }
}

tasks.named<ProcessResources>("processResources") {
  // Only when this build is the one producing it; with a prebuilt bundle there is nothing to build.
  if (prebuiltWebBundle == null) {
    dependsOn(":app:wasmJsBrowserDistribution")
  }
  from(prebuiltWebBundle ?: builtWebBundle) {
    into("static")
  }
}

// --- The portable distribution --------------------------------------------------------------------
//
// `installDist` / `distZip` are the headless, bring-your-own-JDK terminal: cross-platform, no window,
// the console its only output. The two bundled-JRE downloads are the desktop app's (see
// `desktop/build.gradle.kts`), which runs this same server in-process.

/**
 * What ships beside the program in every download: the licences and the setup instructions.
 *
 * The repo's own terms, and the attribution the bundled DSEG fonts' OFL requires travel with them —
 * an archive is the only place a player ever sees either. The fonts are inside the jar, so this
 * applies to the portable distribution exactly as much as to the two bundled-JRE ones, which ship the
 * same list (`desktop/build.gradle.kts`).
 */
private fun CopySpec.releaseNotices() {
  from(rootProject.file("licenses")) { into("licenses") }
  from(rootProject.file("../docs")) { include("setup.*.md") }
  from(rootProject.file("../LICENSE"))
  from(rootProject.file("../NOTICE"))
}

distributions {
  named("main") {
    contents { releaseNotices() }
  }
}
