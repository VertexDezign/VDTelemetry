import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// What the two Compose UIs share: the dashboard (`app`, wasm) and the desktop window (`desktop`, JVM).
// Today that is the palette — `VdtColors` and its light and dark `VdtPalette` — so the window obeys the
// same design rules as the dashboard by construction rather than by copying hex values. The package
// stays `net.vertexdezign.vdt.app.theme`, the one the dashboard has always imported it from.
plugins {
  alias(libs.plugins.kotlin.multiplatform)
  alias(libs.plugins.compose)
  alias(libs.plugins.kotlin.compose)
}

kotlin {
  // Pinned like `shared`: see the comment there.
  jvm {
    compilerOptions {
      jvmTarget = JvmTarget.JVM_25
      freeCompilerArgs.add("-Xjdk-release=25")
    }
  }
  // No wasm tests: what is tested here (contrast ratios, the brand table) is plain arithmetic, so it
  // runs on the JVM in a second rather than in a headless browser — see `jvmTest`.
  @OptIn(ExperimentalWasmDsl::class)
  wasmJs {
    browser {
      testTask { enabled = false }
    }
  }

  sourceSets {
    commonMain.dependencies {
      implementation(compose.runtime)
      // Named although nothing here uses it directly: material3 is versioned apart from the rest of
      // Compose and pulls an older foundation along, which the plugin then flags as a mismatch.
      implementation(compose.foundation)
      implementation(compose.ui)
      implementation(compose.material3)
    }
    // Declared on commonTest, where the Kotlin plugin picks the JVM's test framework by itself; the
    // tests themselves live in jvmTest.
    commonTest.dependencies {
      implementation(kotlin("test"))
    }
  }
}

// The Compose plugin asks every wasm target with Compose on it to bundle its tests with webpack, for
// UI tests that need the Skiko runtime. This module has no wasm tests at all (see above), so there is
// nothing for the check to protect, and the executable binary it asks for would make a library build
// a whole app bundle.
tasks.named("checkComposeUiTestConfigurationForWasmJs") { enabled = false }
