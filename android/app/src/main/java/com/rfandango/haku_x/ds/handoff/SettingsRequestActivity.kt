package com.rfandango.haku_x.ds.handoff

import android.app.Activity
import android.os.Build
import android.os.Bundle
import com.rfandango.haku_x.ds.DsLog
import com.rfandango.haku_x.ds.settings.SettingsWindow

/**
 * Another app's request for RetroDX's own Settings (ds/docs/handoff.md HO-11): the action SETTINGS,
 * no window of its own. Settings opens where RetroDX's Settings always does (SettingsWindow: the
 * second screen where there is one), not back to the library when it closes, so Back from its
 * first page returns to the app that asked. Nothing is answered.
 */
class SettingsRequestActivity : Activity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    DsLog.i("handoff: settings from ${referrer ?: "?"}")
    SettingsWindow.open(this, backToLibrary = false)
    finish()
    noTransition()
  }

  /** Gone without Android's slide (the other app starts it with FLAG_ACTIVITY_NO_ANIMATION; adb's am start doesn't). */
  @Suppress("DEPRECATION")
  private fun noTransition() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
      overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
    } else {
      overridePendingTransition(0, 0)
    }
  }
}
