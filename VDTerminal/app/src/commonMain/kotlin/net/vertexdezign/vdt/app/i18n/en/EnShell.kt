package net.vertexdezign.vdt.app.i18n.en

import net.vertexdezign.vdt.app.i18n.ShellStrings

internal object EnShell : ShellStrings {
  override val loading = "VDTERMINAL LOADING…"
  override val connecting = "CONNECTING…"
  override val connectionLost = "CONNECTION LOST — RECONNECTING…"
  override val openLauncher = "open app launcher"
  override val openNotifications = "open notifications"
  override val edit = "EDIT"
  override val done = "DONE"
  override val editLayoutDescription = "edit layout"
  override val wakeOn = "AWAKE"
  override val wakeOff = "SLEEP"
  override val wakeUnsupported = "N/A"
  override val wakeLockDescription = "screen wake lock"
  override val secureNotice = "Over this address the screen may still turn off."
  override val secureNoticeHint =
    "The secure address lets the browser keep it on. Your browser warns about the certificate once: choose Advanced, then Proceed."
  override val secureOpen = "SECURE ADDRESS"
  override val secureDismiss = "dismiss"
}
