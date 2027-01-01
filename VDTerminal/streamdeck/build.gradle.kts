import org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsExec

plugins {
  alias(libs.plugins.kotlin.multiplatform)
  alias(libs.plugins.kotlin.serialization)
}

kotlin {
  js {
    nodejs()
    // CommonJS, because the packed plugin has no package.json to tell Node that a .js is a module.
    useCommonJs()
    binaries.executable()
  }

  sourceSets {
    jsMain.dependencies {
      implementation(projects.shared)
      implementation(libs.kotlinx.serialization.json)
    }
    jsTest.dependencies {
      implementation(kotlin("test"))
    }
  }
}

// The manifest and the icons, written by the plugin itself from the list of actions it has (PluginFiles.kt).
// Its version is the release's in four numbers, as the mod's is: 1.0.0-beta.2 is 1.0.0.2, a final release 1.0.0.0.
val releaseVersion = version.toString()
val prereleaseNumber = releaseVersion.substringAfterLast('.').takeIf { '-' in releaseVersion }?.toIntOrNull() ?: 0
val pluginVersion = "${releaseVersion.substringBefore('-')}.$prereleaseNumber"
val pluginFiles = layout.buildDirectory.dir("plugin-files")
tasks.named<NodeJsExec>("jsNodeProductionRun") {
  description = "Writes the plugin's manifest and icons."
  args("--write-files", pluginFiles.get().asFile.absolutePath, pluginVersion)
  outputs.dir(pluginFiles)
  // Emptied first: an icon from an earlier build would be packed, and OpenDeck takes an old .svg over a new .png.
  val folder = pluginFiles.get().asFile
  doFirst { folder.deleteRecursively() }
}

// What a player installs: OpenDeck -> Plugins -> install from file. The folder inside the archive is the plugin's id,
// to OpenDeck and Elgato's software alike.
tasks.register<Zip>("packagePlugin") {
  group = "distribution"
  description = "Packs the Stream Deck plugin into build/distributions."
  archiveFileName = "VDTerminal-$releaseVersion.streamDeckPlugin"
  destinationDirectory = layout.buildDirectory.dir("distributions")
  into("net.vertexdezign.vdterminal.sdPlugin") {
    from("src/plugin")
    from(tasks.named("jsNodeProductionRun"))
    from(tasks.named("compileProductionExecutableKotlinJs")) {
      include("*.js")
      rename { "plugin.js" }
    }
    from(layout.settingsDirectory.file("licenses/MaterialSymbols-Apache-2.0.txt"))
    from(layout.settingsDirectory.file("../LICENSE"))
    from(layout.settingsDirectory.file("../NOTICE"))
  }
}
