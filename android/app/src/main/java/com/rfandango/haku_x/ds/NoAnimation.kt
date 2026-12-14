package com.rfandango.haku_x.ds

import android.app.Activity
import android.content.Intent
import android.os.Build

/**
 * RetroDX's own windows open and close without Android's slide and its light edge (#87): the game
 * started from the library, from Settings or for another app (RetroDS), its Exit back to whoever
 * started it, the handoff's window. On the Duo only FLAG_ACTIVITY_NO_ANIMATION on the starting intent
 * stopped the opening slide (RetroDS's finding: a 0, 0 custom animation alone didn't); closing is
 * the finishing activity's own override.
 */
object NoAnimation {
  /** The intent starting one of RetroDX's windows, with no opening animation. */
  fun start(intent: Intent): Intent = intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)

  /**
   * In the activity's onCreate (Android 14 and later): no animation as it closes, whichever way it
   * goes (its Exit, Back, finish()), and with open, none as it opens either.
   */
  fun onCreate(activity: Activity, open: Boolean) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
    if (open) activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN, 0, 0)
    activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0)
  }

  /** Right after finish(): no closing animation on Android 13 and earlier (14 and later: onCreate). */
  @Suppress("DEPRECATION")
  fun afterFinish(activity: Activity) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) activity.overridePendingTransition(0, 0)
  }
}
