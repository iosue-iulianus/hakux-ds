package com.rfandango.haku_x.ds.settings

import android.app.Activity
import android.app.ActivityManager
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import com.rfandango.haku_x.ds.DsLog

/**
 * Where RetroDX's Settings opens (#89, the owner's pick A, ds/docs/settings.md): its own window
 * (SettingsActivity) on the second screen where there is one (the Duo's bottom screen), the
 * library staying on the top one; on a phone with one screen, on that screen: [open], the library's
 * gear. Another app's request (RetroDS's SETTINGS, #88) opens it where the request was started
 * instead (#97): [openForRequest].
 */
object SettingsWindow {
  /** True: opened from RetroDX's library, which comes to the front again when Settings closes. */
  const val EXTRA_BACK_TO_LIBRARY = "io.github.iosue_iulianus.retrodx.settings.BACK_TO_LIBRARY"
  /**
   * The task another app asked from (#88, HO-11): to the front again when Settings closes, so the
   * pad goes back to that app on its screen. Absent (NO_TASK): none known (the library's gear, adb).
   */
  const val EXTRA_RETURN_TASK = "io.github.iosue_iulianus.retrodx.settings.RETURN_TASK"
  const val NO_TASK = -1

  /**
   * The display Settings opens on: the first presentation display that isn't the default one (the
   * game's), as the game's second screen is chosen (DualScreen); none, the default.
   */
  fun displayFor(presentationDisplays: List<Int>, default: Int = Display.DEFAULT_DISPLAY): Int =
    presentationDisplays.firstOrNull { it != default } ?: default

  /** The Intent that opens Settings (a new task of its own: SettingsActivity's). */
  fun intent(context: Context, backToLibrary: Boolean, returnTask: Int = NO_TASK): Intent =
    Intent(context, SettingsActivity::class.java)
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
      .putExtra(EXTRA_BACK_TO_LIBRARY, backToLibrary)
      .putExtra(EXTRA_RETURN_TASK, returnTask)

  /**
   * Opens Settings on its screen (the second one where there is one); returnTask: the task another
   * app asked from, brought to the front when Settings closes ([returnTo]).
   */
  fun open(context: Context, backToLibrary: Boolean, returnTask: Int = NO_TASK) {
    val displays = context.getSystemService(DisplayManager::class.java)
    val id = displayFor(
      displays?.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)?.map { it.displayId }.orEmpty(),
    )
    DsLog.i("settings: on display $id")
    start(context, intent(context, backToLibrary, returnTask), id)
  }

  /**
   * Opens Settings for another app's request (HO-11, #97), from the request's activity: on the
   * display the request was started on (the other app's, RetroDS's main display), never moved to the
   * second screen, where the other app's own second screen (a Presentation, above every app's
   * windows) would cover it and keep the pad. Started inside the other app's task (RetroDS: no
   * NEW_TASK, so the request isn't its task's root, as LAUNCH's launcher in #87), Settings opens in
   * that task over it ([SettingsInTaskActivity]): Back is a close inside that task, with no slide,
   * and nothing to bring back. Started in a task of its own (adb, NEW_TASK), Settings in its own
   * task on that display, and that task to the front again when it closes.
   */
  fun openForRequest(activity: Activity) {
    val id = displayOf(activity)
    val intent = requestIntent(activity, inCallersTask = !activity.isTaskRoot, requestTask = activity.taskId)
    DsLog.i("settings: requested on display $id, ${if (intent.component?.className == SettingsActivity::class.java.name) "its own task" else "the caller's task"}")
    start(activity, intent, id)
  }

  /**
   * The Intent that opens Settings for another app's request: inCallersTask, in that app's task
   * (the standard launch mode's [SettingsInTaskActivity], no NEW_TASK, no task to return to: Back is
   * a close inside it); otherwise [intent]'s own task, returning to the request's task on close.
   */
  fun requestIntent(context: Context, inCallersTask: Boolean, requestTask: Int): Intent =
    if (inCallersTask) {
      Intent(context, SettingsInTaskActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
        .putExtra(EXTRA_BACK_TO_LIBRARY, false)
        .putExtra(EXTRA_RETURN_TASK, NO_TASK)
    } else {
      intent(context, backToLibrary = false, returnTask = requestTask)
    }

  /**
   * The display an activity is on (the one it was started on); its window manager's display where
   * the activity's context has none of its own (Robolectric's, whose base context isn't a window's).
   */
  @Suppress("DEPRECATION")
  fun displayOf(activity: Activity): Int {
    val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      try {
        activity.display
      } catch (e: UnsupportedOperationException) {
        activity.windowManager.defaultDisplay
      }
    } else {
      activity.windowManager.defaultDisplay
    }
    return display?.displayId ?: Display.DEFAULT_DISPLAY
  }

  /**
   * The task another app asked from, to the front again without an animation (REORDER_TASKS, a
   * normal permission): the pad goes back to it on its screen. False: none given, or gone (that app
   * closed meanwhile), and Android's own choice stands.
   */
  fun returnTo(context: Context, task: Int): Boolean {
    if (task == NO_TASK) return false
    val am = context.getSystemService(ActivityManager::class.java) ?: return false
    return try {
      am.moveTaskToFront(task, 0, ActivityOptions.makeCustomAnimation(context, 0, 0).toBundle())
      DsLog.i("settings: back to task $task")
      true
    } catch (e: RuntimeException) { /* (gone, or not ours to move) */
      DsLog.i("settings: task $task not brought back ($e)")
      false
    }
  }

  /** Starts an activity on the given display; where Android refuses it, on the default one. */
  fun start(context: Context, intent: Intent, display: Int) {
    val options = ActivityOptions.makeBasic().setLaunchDisplayId(display).toBundle()
    try {
      context.startActivity(intent, options)
    } catch (e: RuntimeException) { /* (a display gone meanwhile, or one Android won't start it on) */
      DsLog.i("settings: display $display refused ($e), the default one")
      context.startActivity(intent)
    }
  }
}
