package net.vertexdezign.vdt.desktop

import androidx.compose.ui.res.loadXmlImageVector
import androidx.compose.ui.unit.Density
import org.xml.sax.InputSource
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Every icon in `composeResources/drawable/` is a vector Compose can read: 24 dp, drawn on Material
 * Symbols' 960-unit viewport, with at least one path. Loaded with Compose Desktop's own Android-vector
 * parser, which, like the resources library, refuses the Android references the downloads come with.
 */
class DesktopIconsTest {
  private val folder = File("src/main/composeResources/drawable")

  @Test
  fun everyIconLoads() {
    val files = folder.listFiles { file -> file.extension == "xml" }.orEmpty()
    assertTrue(files.isNotEmpty(), "no icons in ${folder.absolutePath}")
    files.forEach { file ->
      assertTrue("android:tint" !in file.readText(), "${file.name} still carries its Android tint")
      val icon = file.inputStream().use { loadXmlImageVector(InputSource(it), Density(1f)) }
      assertEquals(24f, icon.defaultWidth.value, file.name)
      assertEquals(960f, icon.viewportWidth, file.name)
      assertTrue(icon.root.size > 0, "${file.name} has no paths")
    }
  }
}
