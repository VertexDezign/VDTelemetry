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
val pluginFiles = layout.buildDirectory.dir("plugin-files")
tasks.named<NodeJsExec>("jsNodeProductionRun") {
  description = "Writes the plugin's manifest and icons."
  args("--write-files", pluginFiles.get().asFile.absolutePath)
  outputs.dir(pluginFiles)
}

// What a player installs: OpenDeck -> Plugins -> install from file. The folder inside the archive is the plugin's id,
// to OpenDeck and Elgato's software alike.
tasks.register<Zip>("packagePlugin") {
  group = "distribution"
  description = "Packs the Stream Deck plugin into build/distributions."
  archiveFileName = "vd-terminal.streamDeckPlugin"
  destinationDirectory = layout.buildDirectory.dir("distributions")
  into("net.vertexdezign.vdterminal.sdPlugin") {
    from("src/plugin")
    from(tasks.named("jsNodeProductionRun"))
    from(tasks.named("compileProductionExecutableKotlinJs")) {
      include("*.js")
      rename { "plugin.js" }
    }
    from(layout.settingsDirectory.file("licenses/MaterialSymbols-Apache-2.0.txt"))
  }
}
