package net.vertexdezign.vdt.app.i18n

/** The shell around every screen: the header and footer bars, and the connection states. */
interface ShellStrings {
  val loading: String
  val connecting: String
  val connectionLost: String
  val openLauncher: String
  val openNotifications: String
  val edit: String
  val done: String
  val editLayoutDescription: String

  /** The header's wake-lock control: short, it shares a slot with an icon. */
  val wakeOn: String
  val wakeOff: String
  val wakeUnsupported: String
  val wakeLockDescription: String

  /**
   * The notice offering the HTTPS address, for a tablet whose screen still turns off: what is wrong,
   * what the browser will show on the way (a certificate warning, and how to get past it), the button,
   * and the dismiss button's description.
   */
  val secureNotice: String
  val secureNoticeHint: String
  val secureOpen: String
  val secureDismiss: String
}
