package net.vertexdezign.vdt.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.russhwolf.settings.Settings
import net.vertexdezign.vdt.app.components.ToolButton
import net.vertexdezign.vdt.app.i18n.LocalStrings
import net.vertexdezign.vdt.app.theme.VdtColors

/**
 * The offer to move this device to the server's HTTPS address, under the header.
 *
 * Shown only where it would help: a page opened over plain HTTP from another device, which has no
 * Screen Wake Lock API and keeps the screen on with a looping video that Android does not honour (see
 * the app's SecureOrigin.kt). The header still says AWAKE there, because the video *is* playing, so
 * without this the tablet that dims has nothing on screen to say why or what to do.
 *
 * It names the certificate warning up front: the browser will show one on the way, a full-page red
 * one, and a driver who wasn't told to expect it would rightly turn back.
 *
 * Dismissed for good on this device — someone who has decided against it should not be asked on
 * every start. The HTTPS address stays in the server's console and the setup guide.
 */
@Composable
internal fun SecureAddressNotice(onOpen: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
  val strings = LocalStrings.current.shell
  Row(
    modifier
      .fillMaxWidth()
      .background(VdtColors.Surface)
      .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // Explicit line heights: a Text with only a font size still gets Material's 24dp line boxes.
    Column(Modifier.weight(1f)) {
      Text(
        strings.secureNotice,
        color = VdtColors.TextDark,
        fontSize = 12.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Bold,
      )
      Text(strings.secureNoticeHint, color = VdtColors.DarkGray, fontSize = 11.sp, lineHeight = 14.sp)
    }
    Row(
      Modifier
        .heightIn(min = 40.dp)
        .clip(RoundedCornerShape(6.dp))
        .background(VdtColors.AccentText)
        .clickable(role = Role.Button, onClick = onOpen)
        .padding(horizontal = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(Icons.Filled.Lock, null, tint = VdtColors.OnFill, modifier = Modifier.size(16.dp))
      Text(
        strings.secureOpen,
        color = VdtColors.OnFill,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Bold,
        softWrap = false,
      )
    }
    ToolButton(Icons.Filled.Close, strings.secureDismiss, onClick = onDismiss)
  }
}

/** Whether this device has waved the notice away (see [SecureAddressNotice]). */
internal object SecureNoticeDismissal {
  private const val KEY = "vdt.secureNotice.dismissed"

  fun isDismissed(settings: Settings): Boolean = settings.getBoolean(KEY, false)

  fun dismiss(settings: Settings) = settings.putBoolean(KEY, true)
}
