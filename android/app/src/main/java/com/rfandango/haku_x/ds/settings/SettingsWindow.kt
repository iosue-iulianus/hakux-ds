package com.rfandango.haku_x.ds.settings

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.view.Display
import com.rfandango.haku_x.ds.DsLog

/**
 * Where RetroDX's Settings opens (#89, the owner's pick A, ds/docs/settings.md): its own window
 * (SettingsActivity) on the second screen where there is one (the Duo's bottom screen), the
 * library staying on the top one; on a phone with one screen, on that screen. The one way in, from
 * the library's gear and from another app (RetroDS's SETTINGS request, #88): [open].
 */
object SettingsWindow {
  /** True: opened from RetroDX's library, which comes to the front again when Settings closes. */
  const val EXTRA_BACK_TO_LIBRARY = "io.github.iosue_iulianus.retrodx.settings.BACK_TO_LIBRARY"

  /**
   * The display Settings opens on: the first presentation display that isn't the default one (the
   * game's), as the game's second screen is chosen (DualScreen); none, the default.
   */
  fun displayFor(presentationDisplays: List<Int>, default: Int = Display.DEFAULT_DISPLAY): Int =
    presentationDisplays.firstOrNull { it != default } ?: default

  /** The Intent that opens Settings (a new task of its own: SettingsActivity's). */
  fun intent(context: Context, backToLibrary: Boolean): Intent =
    Intent(context, SettingsActivity::class.java)
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
      .putExtra(EXTRA_BACK_TO_LIBRARY, backToLibrary)

  /** Opens Settings on its screen (the second one where there is one). */
  fun open(context: Context, backToLibrary: Boolean) {
    val displays = context.getSystemService(DisplayManager::class.java)
    val id = displayFor(
      displays?.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)?.map { it.displayId }.orEmpty(),
    )
    DsLog.i("settings: on display $id")
    start(context, intent(context, backToLibrary), id)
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
