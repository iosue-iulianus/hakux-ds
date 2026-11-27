package com.rfandango.haku_x.ds

import android.app.Activity
import android.app.Application
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Display

/**
 * hakuX DS: the second screen of a dual-screen device, beside the game.
 *
 * The game keeps the display its activity opened on (on the Retroid Pocket
 * Duo, display 0: the top 1920x1080 screen); the page goes on another
 * display Android offers for presentations (the Duo's bottom 1280x960 touch
 * screen, display 2). It follows the activity: shown while it can be seen
 * (onStart), hidden while it can't (onStop: Android would otherwise leave
 * the page up, awake and taking touches, after Home), gone with it.
 *
 * One call from the game's activity sets it up: [attach].
 */
class DualScreen private constructor(private val activity: Activity) :
  Application.ActivityLifecycleCallbacks, DisplayManager.DisplayListener {

  companion object {
    /**
     * The second screen for this game activity, from its onCreate. None
     * while `debug.hakux.ds.off` is 1 (set from adb): the game as hakuX
     * runs it, to tell the fork's doing from hakuX's.
     */
    fun attach(activity: Activity) {
      if (Props.get("debug.hakux.ds.off") == "1") {
        DsLog.i("second screen off (debug.hakux.ds.off)")
        return
      }
      val ds = DualScreen(activity)
      activity.application.registerActivityLifecycleCallbacks(ds)
      ds.displays.registerDisplayListener(ds, Handler(Looper.getMainLooper()))
    }
  }

  private val displays = activity.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
  private var page: PagePresentation? = null
  private var started = false

  /** The display for the page: a presentation display other than the game's. */
  private fun pageDisplay(): Display? {
    @Suppress("DEPRECATION")
    val game = activity.windowManager.defaultDisplay.displayId
    return displays.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
      .firstOrNull { it.displayId != game }
  }

  private fun show() {
    val p = page
    if (p != null) {
      if (!p.isShowing) p.show()
      return
    }
    val d = pageDisplay()
    if (d == null) {
      DsLog.i("no second display: the game alone")
      return
    }
    @Suppress("DEPRECATION")
    val game = activity.windowManager.defaultDisplay
    DsLog.i("game on display ${game.displayId} (${game.name}), page on display ${d.displayId} (${d.name})")
    try {
      page = PagePresentation(activity, d).also { it.show() }
    } catch (e: RuntimeException) { /* the display went meanwhile */
      DsLog.i("second screen: $e")
      page = null
    }
  }

  override fun onActivityStarted(a: Activity) {
    if (a !== activity) return
    started = true
    show()
  }

  override fun onActivityStopped(a: Activity) {
    if (a !== activity) return
    started = false
    page?.hide() /* keeps the window: show() can't fail on a display that's still there */
  }

  override fun onActivityDestroyed(a: Activity) {
    if (a !== activity) return
    page?.dismiss()
    page = null
    displays.unregisterDisplayListener(this)
    activity.application.unregisterActivityLifecycleCallbacks(this)
  }

  override fun onDisplayAdded(displayId: Int) {
    if (started && page == null) show()
  }

  override fun onDisplayRemoved(displayId: Int) {
    if (page?.display?.displayId == displayId) {
      page?.dismiss()
      page = null
    }
  }

  override fun onDisplayChanged(displayId: Int) {}
  override fun onActivityCreated(a: Activity, b: Bundle?) {}
  override fun onActivityResumed(a: Activity) {}
  override fun onActivityPaused(a: Activity) {}
  override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
}
