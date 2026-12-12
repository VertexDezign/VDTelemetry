package net.vertexdezign.vdt.app.apps

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Grass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import net.vertexdezign.vdt.app.i18n.Strings
import net.vertexdezign.vdt.app.state.LocalVdtStore
import net.vertexdezign.vdt.app.widgets.CropRotationWidget
import net.vertexdezign.vdt.app.widgets.Widget

/**
 * Crop rotation: FS25_CropRotation's planner or FS25_RealisticCropRotation's per-field rotations,
 * whichever is installed (see [CropRotationWidget]). Full page fills the screen; also the tile.
 */
object CropRotationApp : VdtApp {
  override val id = "cropRotation"
  override fun title(strings: Strings) = strings.apps.cropRotation
  override val icon: ImageVector = Icons.Filled.Grass
  override val widgets: List<Widget> = listOf(CropRotationWidget)

  // Same mod-not-installed contract as the task list: a null channel means the mod is absent. Either
  // rotation mod makes the app available; both flows are read every time (see availableApps).
  @Composable
  override fun isAvailable(): Boolean {
    val store = LocalVdtStore.current
    val cropRotation by store.cropRotation.collectAsState()
    val realistic by store.realisticCropRotation.collectAsState()
    return cropRotation != null || realistic != null
  }

  @Composable
  override fun FullPage(modifier: Modifier) = CropRotationWidget.Content(modifier)
}
