package com.rfandango.haku_x.ds

import android.util.Log

/**
 * The second screen's log (tag hakuX-ds), written at error level: the
 * Retroid Pocket Duo's Android drops every line below error, from every app
 * (an info line from `log -p i` never reaches logcat), and nothing here
 * would show. Read it with `adb logcat -s hakuX-ds`.
 */
object DsLog {
  const val TAG = "hakuX-ds"

  fun i(msg: String) {
    Log.println(Log.ERROR, TAG, msg)
  }
}
