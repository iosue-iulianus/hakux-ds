package com.rfandango.haku_x.ds

import android.app.Activity
import android.app.ActivityManager
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * RetroDX's own windows open and close without Android's slide and its light edge (#87): the game
 * started from the library, from Settings or for another app (RetroDS), its Exit back to whoever
 * started it, the handoff's window. On the Duo only FLAG_ACTIVITY_NO_ANIMATION on the starting intent
 * stopped the opening slide (RetroDS's finding: a 0, 0 custom animation alone didn't); closing is
 * the finishing activity's own override within its task. Back to another app's task (the game's
 * Exit to the frontend that started it), Android animates the switch between tasks whatever the
 * finishing activity asks (the Duo, Dec 14, 2026: the game slid out, the frontend in, a light edge
 * between): RetroDX brings that task to the front itself, without an animation, first (toTask).
 */
object NoAnimation {
  /** The task of the app that started the game (a frontend's LAUNCH), to go back to on its Exit. */
  const val EXTRA_RETURN_TASK = "io.github.iosue_iulianus.retrodx.RETURN_TASK"
  const val NO_TASK = -1

  /**
   * Another app's task to the front without an animation (REORDER_TASKS, a normal permission).
   * False: none given, or gone (that app closed meanwhile), and Android's own choice stands.
   */
  fun toTask(context: Context, task: Int): Boolean {
    if (task == NO_TASK) return false
    val am = context.getSystemService(ActivityManager::class.java) ?: return false
    return try {
      am.moveTaskToFront(task, 0, ActivityOptions.makeCustomAnimation(context, 0, 0).toBundle())
      DsLog.i("back to task $task, no animation")
      true
    } catch (e: RuntimeException) { /* (gone, or not ours to move) */
      DsLog.i("task $task not brought back ($e)")
      false
    }
  }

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
