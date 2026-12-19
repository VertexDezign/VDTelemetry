import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.imageio.ImageIO

// The desktop app: a window and a tray icon around the server, which runs in-process (issue #225).
// What the player downloads with a bundled JRE; the portable distZip stays the headless `:server`.
plugins {
  alias(libs.plugins.kotlin.jvm)
  alias(libs.plugins.compose)
  alias(libs.plugins.kotlin.compose)
  application
}

dependencies {
  implementation(projects.server)
  implementation(projects.shared)
  implementation(projects.uiCore)

  implementation(compose.desktop.currentOs)
  implementation(compose.material3)
  // The icons are Material Symbols as vector resources (see DesktopIcons.kt).
  implementation(libs.compose.components.resources)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.logback.classic)
  implementation(libs.qrcodegen)
  // The tray, on all three systems. Not Compose's own `Tray`: that is AWT's, which on Linux speaks
  // only the old XEmbed protocol — no Wayland compositor's bar (Waybar on Hyprland, sway) offers it,
  // so the icon never appeared there. Nucleus registers a StatusNotifierItem with a DBusMenu, and
  // falls back to XEmbed itself. Its JNI library is in the jar; on Linux it needs libsystemd.
  implementation(libs.nucleus.tray)
  // The folder chooser: the desktop's own, through the XDG portal on Linux (Swing's chooser, opened
  // from Compose, stayed invisible on Hyprland while holding the keyboard) and native on Windows.
  implementation(libs.filekit.dialogs)

  testImplementation(kotlin("test"))
}

/**
 * The platform this build packages for, in skiko's naming (`linux-x64`, `windows-x64`, …).
 *
 * Compose's renderer is native, and `currentOs` now brings `skiko-awt-runtime-all`: one jar with the
 * library for six platforms, about 45 MB of which a download needs one. Compose's own packaging
 * strips the rest; this build packages with jpackage directly, so it asks for the one platform's
 * runtime instead. Each release image is built on its own OS anyway (see below), so "the OS this
 * build runs on" is exactly the platform it is for — and `:desktop:run` gets the right one too.
 */
private val skikoPlatform =
  providers.systemProperty("os.name").zip(providers.systemProperty("os.arch")) { os, arch ->
    val system =
      os.lowercase().let {
        when {
          it.startsWith("win") -> "windows"
          "mac" in it -> "macos"
          else -> "linux"
        }
      }
    "$system-" + if (arch == "aarch64" || arch == "arm64") "arm64" else "x64"
  }

configurations.runtimeClasspath {
  resolutionStrategy.eachDependency {
    if (requested.group == "org.jetbrains.skiko" && requested.name == "skiko-awt-runtime-all") {
      useTarget("org.jetbrains.skiko:skiko-awt-runtime-${skikoPlatform.get()}:${requested.version}")
      because("a download carries the renderer for its own platform only")
    }
  }
}

compose.resources {
  packageOfResClass = "net.vertexdezign.vdt.desktop.resources"
}

// Pinned like the server: see the comment in `server/build.gradle.kts`.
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
 * The server's Netty wants it (see `server/build.gradle.kts`), and so does skiko, which loads the
 * native half of Compose's renderer: ungranted, both print a JVM warning at every start.
 */
private val nativeAccess = "--enable-native-access=ALL-UNNAMED"

private val mainClassName = "net.vertexdezign.vdt.desktop.MainKt"

application {
  mainClass.set(mainClassName)
  applicationDefaultJvmArgs = listOf(nativeAccess)
}

// --- The icon ----------------------------------------------------------------------------------
//
// One picture, the mod's own icon, everywhere the app shows one: the window, the tray, and the
// launcher jpackage builds. Taken from the mod at build time rather than copied in, so there is one
// file to change.

private val modIcon = rootProject.file("../vdTelemetry/icon_vdTelemetry.png")

tasks.named<ProcessResources>("processResources") {
  from(modIcon) { rename { "vdterminal-icon.png" } }
}

/**
 * The launcher icons jpackage takes: a `.png` on Linux, an `.ico` on Windows.
 *
 * The `.ico` is built here rather than committed: an ICO is a small directory of PNG images, one per
 * size, and Windows picks the size it needs — 16 px in a title bar, 256 px in a file view. Scaling once
 * here beats Windows shrinking a 512 px picture into a 16 px tray slot on its own.
 */
abstract class LauncherIcons : DefaultTask() {
  @get:InputFile
  @get:PathSensitive(PathSensitivity.NONE)
  abstract val source: RegularFileProperty

  @get:OutputDirectory
  abstract val outputDir: DirectoryProperty

  @TaskAction
  fun write() {
    val image = ImageIO.read(source.get().asFile)
    val dir = outputDir.get().asFile.apply { mkdirs() }
    dir.resolve("VDTerminal.png").writeBytes(png(scaled(image, 256)))

    val sizes = listOf(16, 32, 48, 256)
    val pngs = sizes.map { png(scaled(image, it)) }
    val header = 6 + 16 * sizes.size
    val ico = ByteBuffer.allocate(header + pngs.sumOf { it.size }).order(ByteOrder.LITTLE_ENDIAN)
    ico.putShort(0).putShort(1).putShort(sizes.size.toShort())
    var offset = header
    sizes.zip(pngs).forEach { (size, bytes) ->
      // A width or height of 256 is written as 0: the field is one byte.
      ico.put((size % 256).toByte()).put((size % 256).toByte()).put(0).put(0)
      ico.putShort(1).putShort(32).putInt(bytes.size).putInt(offset)
      offset += bytes.size
    }
    pngs.forEach { ico.put(it) }
    dir.resolve("VDTerminal.ico").writeBytes(ico.array())
  }

  private fun scaled(image: BufferedImage, size: Int): BufferedImage =
    BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB).also {
      val g = it.createGraphics()
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
      g.drawImage(image, 0, 0, size, size, null)
      g.dispose()
    }

  private fun png(image: BufferedImage): ByteArray = ByteArrayOutputStream().also {
    ImageIO.write(image, "png", it)
  }.toByteArray()
}

private val launcherIcons =
  tasks.register<LauncherIcons>("launcherIcons") {
    source.set(modIcon)
    outputDir.set(layout.buildDirectory.dir("icons"))
  }

// --- Release packaging -------------------------------------------------------------------------
//
// jpackage wraps the program and its libraries with a JRE, so the download is "unzip, run" — a JDK
// being the one thing a Farming Simulator player has no reason to have. jpackage cannot
// cross-compile: each OS image is built on its own runner, which also suits Compose, whose renderer
// is native and per OS (`currentOs` above).

private val appName = "VDTerminal"

// jpackage takes a numeric version only, so a prerelease tag's suffix is dropped for the image's
// own metadata. The archive around it keeps the full name.
private val appVersion = version.toString().substringBefore('-')

private val isWindows =
  providers
    .systemProperty("os.name")
    .get()
    .lowercase()
    .startsWith("win")

private val jpackageBin =
  providers.systemProperty("java.home").map { "$it/bin/jpackage" + if (isWindows) ".exe" else "" }

private val jpackageDir = layout.buildDirectory.dir("jpackage")
private val jpackageInputDir = layout.buildDirectory.dir("jpackage-input")

/**
 * The jars jpackage puts on the classpath: this module's, and every library, each library prefixed
 * with its group.
 *
 * Not `installDist`'s `lib/`, which names each jar by its file name alone — and Compose ships two
 * different jars under one name (`runtime-saveable-desktop-1.13.0.jar`, once from androidx and once
 * from JetBrains). One folder can hold only one of them, so a plain copy either fails or, told to
 * skip duplicates, quietly ships an app missing half of Compose's state saving. jpackage takes every
 * jar in its input folder, so the names only have to be unique, not meaningful.
 */
private val jpackageInput =
  tasks.register<Sync>("jpackageInput") {
    val runtime = configurations.runtimeClasspath
    val groups =
      runtime
        .flatMap { it.incoming.artifacts.resolvedArtifacts }
        .map { artifacts ->
          artifacts
            .mapNotNull { artifact ->
              (artifact.id.componentIdentifier as? ModuleComponentIdentifier)?.let {
                artifact.file.absolutePath to
                  it.group
              }
            }.toMap()
        }
    from(tasks.jar)
    from(runtime)
    into(jpackageInputDir)
    eachFile { groups.get()[file.absolutePath]?.let { group -> name = "$group.$name" } }
  }

// The application plugin's own distributions copy into exactly such a `lib/` folder (see above), so
// they are switched off rather than left to fail `assemble`. This module's downloads are the
// jpackage images; the portable, bring-your-own-JDK one is the headless `:server`'s.
listOf("distZip", "distTar", "installDist", "startScripts").forEach { tasks.named(it) { enabled = false } }

// jpackage refuses to write into a directory that already holds the image, and the task's own
// output is exactly that directory — so it is cleared first rather than left to fail on the second
// run.
private val clearJpackageImage =
  tasks.register<Delete>("clearJpackageImage") {
    delete(jpackageDir)
  }

private val jpackageImage =
  tasks.register<Exec>("jpackageImage") {
    group = "distribution"
    description = "Self-contained app image with a bundled JRE, for the OS this build runs on."
    dependsOn(jpackageInput, clearJpackageImage, launcherIcons)

    inputs.dir(jpackageInputDir)
    inputs.dir(launcherIcons.flatMap { it.outputDir })
    outputs.dir(jpackageDir)

    val icon =
      launcherIcons
        .flatMap { it.outputDir }
        .get()
        .file(if (isWindows) "VDTerminal.ico" else "VDTerminal.png")
        .asFile.absolutePath

    commandLine(
      buildList {
        add(jpackageBin.get())
        addAll(listOf("--type", "app-image"))
        addAll(listOf("--name", appName))
        addAll(listOf("--app-version", appVersion))
        addAll(listOf("--vendor", "VertexDezign"))
        addAll(listOf("--description", "VDTelemetry dashboard for Farming Simulator 25"))
        addAll(listOf("--icon", icon))
        addAll(
          listOf(
            "--input",
            jpackageInputDir.get().asFile.absolutePath,
          ),
        )
        addAll(
          listOf(
            "--main-jar",
            tasks.jar
              .get()
              .archiveFileName
              .get(),
          ),
        )
        addAll(listOf("--main-class", mainClassName))
        addAll(listOf("--java-options", nativeAccess))
        addAll(listOf("--dest", jpackageDir.get().asFile.absolutePath))
        // No --win-console any more: the window shows the addresses, the QR code and the log that
        // the console window used to be the only place for. Without a display the app runs headless
        // and logs to standard output, which a windowed Windows launcher does not have — but a
        // Windows PC without a display is not where this download goes.
      },
    )
  }

/**
 * The three files jpackage marks executable: the launcher, and two helpers the bundled runtime
 * shells out to.
 *
 * Gradle's archive tasks normalise permissions to 644 on the way in, which turns `bin/VDTerminal`
 * into a file the user cannot run — so the bit is handed back explicitly. Nothing else in the image
 * carries it, the `.so` files included.
 */
private val executablesInImage =
  listOf("**/bin/*", "**/lib/runtime/lib/jexec", "**/lib/runtime/lib/jspawnhelper")

/**
 * What ships beside the program: the licences and the setup instructions — the same list as the
 * portable distribution's (`server/build.gradle.kts`), for the same reason.
 */
private fun CopySpec.releaseContents() {
  from(jpackageDir) {
    filesMatching(executablesInImage) { permissions { unix("755") } }
  }
  from(rootProject.file("licenses")) { into("licenses") }
  from(rootProject.file("../docs")) { include("setup.*.md") }
  from(rootProject.file("../LICENSE"))
  from(rootProject.file("../NOTICE"))
}

private val jpackageZip =
  tasks.register<Zip>("jpackageZip") {
    dependsOn(jpackageImage)
    releaseContents()
    archiveFileName.set("$appName-$version-windows-x64.zip")
    destinationDirectory.set(layout.buildDirectory.dir("release"))
  }

// tar rather than zip on Linux: zip carries no executable bit at all, so the launcher would arrive
// unrunnable however it was set here.
private val jpackageTar =
  tasks.register<Tar>("jpackageTar") {
    dependsOn(jpackageImage)
    releaseContents()
    compression = Compression.GZIP
    archiveFileName.set("$appName-$version-linux-x64.tar.gz")
    destinationDirectory.set(layout.buildDirectory.dir("release"))
  }

tasks.register("packageRelease") {
  group = "distribution"
  description = "Bundled-JRE release archive for the OS this build runs on (build/release/)."
  dependsOn(if (isWindows) jpackageZip else jpackageTar)
}
