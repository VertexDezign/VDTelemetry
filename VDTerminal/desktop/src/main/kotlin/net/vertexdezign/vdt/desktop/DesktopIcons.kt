package net.vertexdezign.vdt.desktop

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import net.vertexdezign.vdt.desktop.resources.Res
import net.vertexdezign.vdt.desktop.resources.check
import net.vertexdezign.vdt.desktop.resources.check_circle
import net.vertexdezign.vdt.desktop.resources.coffee
import net.vertexdezign.vdt.desktop.resources.computer
import net.vertexdezign.vdt.desktop.resources.content_copy
import net.vertexdezign.vdt.desktop.resources.dashboard_customize
import net.vertexdezign.vdt.desktop.resources.delete
import net.vertexdezign.vdt.desktop.resources.do_not_disturb_on
import net.vertexdezign.vdt.desktop.resources.download
import net.vertexdezign.vdt.desktop.resources.edit
import net.vertexdezign.vdt.desktop.resources.error
import net.vertexdezign.vdt.desktop.resources.folder_open
import net.vertexdezign.vdt.desktop.resources.hourglass_top
import net.vertexdezign.vdt.desktop.resources.keyboard_arrow_down
import net.vertexdezign.vdt.desktop.resources.keyboard_arrow_up
import net.vertexdezign.vdt.desktop.resources.link
import net.vertexdezign.vdt.desktop.resources.list_alt
import net.vertexdezign.vdt.desktop.resources.lock
import net.vertexdezign.vdt.desktop.resources.monitor_heart
import net.vertexdezign.vdt.desktop.resources.open_in_new
import net.vertexdezign.vdt.desktop.resources.power_settings_new
import net.vertexdezign.vdt.desktop.resources.qr_code_2
import net.vertexdezign.vdt.desktop.resources.schedule
import net.vertexdezign.vdt.desktop.resources.search
import net.vertexdezign.vdt.desktop.resources.settings
import net.vertexdezign.vdt.desktop.resources.stop_circle
import net.vertexdezign.vdt.desktop.resources.tablet_android
import net.vertexdezign.vdt.desktop.resources.upload
import net.vertexdezign.vdt.desktop.resources.warning
import org.jetbrains.compose.resources.vectorResource

/**
 * Every icon the window draws: Material Symbols (Outlined, weight 400, 24 px; Apache 2.0, see NOTICE),
 * kept as Android vector drawables under `composeResources/drawable/`. Not the Material Icons
 * artifacts: they stopped at 1.7.3 and are no longer released with Compose, and Material Symbols is
 * the set Google maintains in their place.
 *
 * Another is added by downloading its Android vector from Google's `material-design-icons` repository
 * (`symbols/android/<name>/materialsymbolsoutlined/<name>_24px.xml`) into that folder and naming it
 * below. Two Android references in the download have to go, or the vector does not load: drop the
 * `android:tint` attribute (a theme reference), and write the fill `@android:color/white` as
 * `#FF000000`. The `Icon`'s tint replaces the fill either way. `DesktopIconsTest` checks both.
 */
object DesktopIcons {
  val Check: ImageVector @Composable get() = vectorResource(Res.drawable.check)
  val CheckCircle: ImageVector @Composable get() = vectorResource(Res.drawable.check_circle)
  val Coffee: ImageVector @Composable get() = vectorResource(Res.drawable.coffee)
  val Computer: ImageVector @Composable get() = vectorResource(Res.drawable.computer)
  val ContentCopy: ImageVector @Composable get() = vectorResource(Res.drawable.content_copy)
  val DashboardCustomize: ImageVector @Composable get() = vectorResource(Res.drawable.dashboard_customize)
  val Delete: ImageVector @Composable get() = vectorResource(Res.drawable.delete)
  val DoNotDisturbOn: ImageVector @Composable get() = vectorResource(Res.drawable.do_not_disturb_on)
  val Download: ImageVector @Composable get() = vectorResource(Res.drawable.download)
  val Edit: ImageVector @Composable get() = vectorResource(Res.drawable.edit)
  val ErrorOutline: ImageVector @Composable get() = vectorResource(Res.drawable.error)
  val FolderOpen: ImageVector @Composable get() = vectorResource(Res.drawable.folder_open)
  val HourglassTop: ImageVector @Composable get() = vectorResource(Res.drawable.hourglass_top)
  val KeyboardArrowDown: ImageVector @Composable get() = vectorResource(Res.drawable.keyboard_arrow_down)
  val KeyboardArrowUp: ImageVector @Composable get() = vectorResource(Res.drawable.keyboard_arrow_up)
  val Link: ImageVector @Composable get() = vectorResource(Res.drawable.link)
  val ListAlt: ImageVector @Composable get() = vectorResource(Res.drawable.list_alt)
  val Lock: ImageVector @Composable get() = vectorResource(Res.drawable.lock)
  val MonitorHeart: ImageVector @Composable get() = vectorResource(Res.drawable.monitor_heart)
  val OpenInNew: ImageVector @Composable get() = vectorResource(Res.drawable.open_in_new)
  val PowerSettingsNew: ImageVector @Composable get() = vectorResource(Res.drawable.power_settings_new)
  val QrCode2: ImageVector @Composable get() = vectorResource(Res.drawable.qr_code_2)
  val Schedule: ImageVector @Composable get() = vectorResource(Res.drawable.schedule)
  val Search: ImageVector @Composable get() = vectorResource(Res.drawable.search)
  val Settings: ImageVector @Composable get() = vectorResource(Res.drawable.settings)
  val StopCircle: ImageVector @Composable get() = vectorResource(Res.drawable.stop_circle)
  val TabletAndroid: ImageVector @Composable get() = vectorResource(Res.drawable.tablet_android)
  val Upload: ImageVector @Composable get() = vectorResource(Res.drawable.upload)
  val Warning: ImageVector @Composable get() = vectorResource(Res.drawable.warning)
}
