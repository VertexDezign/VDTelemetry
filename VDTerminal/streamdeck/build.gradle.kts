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

// The name of the folder inside the archive is the plugin's id, to OpenDeck and Elgato's software alike.
val pluginFolder = "net.vertexdezign.vdterminal.sdPlugin"

// What a player installs: OpenDeck -> Plugins -> install from file.
tasks.register<Zip>("packagePlugin") {
  group = "distribution"
  description = "Packs the Stream Deck plugin into build/distributions."
  archiveFileName = "vd-terminal.streamDeckPlugin"
  destinationDirectory = layout.buildDirectory.dir("distributions")
  into(pluginFolder) {
    from("src/plugin")
    from(tasks.named("compileProductionExecutableKotlinJs")) {
      include("*.js")
      rename { "plugin.js" }
    }
  }
}
