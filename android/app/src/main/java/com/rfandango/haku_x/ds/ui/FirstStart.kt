package com.rfandango.haku_x.ds.ui

import android.content.Context
import com.rfandango.haku_x.GpuDriverHelper
import com.rfandango.haku_x.data.AppPrefs
import com.rfandango.haku_x.data.Storage
import com.rfandango.haku_x.ds.DsPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * The first start's steps (#77, #80): the games folder, then the graphics driver, then the library.
 * Another app's setup (the handoff, HandoffActivity) may add the folder or choose the driver while
 * a step is open. The first start looks again when it comes back to the front and when a handoff
 * applies in its process, and when a handoff has applied since it last looked, moves past the steps
 * now done; never back to one. The player's own choices on a step don't move it: they press its
 * button as before.
 *
 * Handoffs are counted in the app's settings (DsPrefs.handoffsApplied), so a handoff applied while
 * RetroDX's process was gone is seen too: the first start comes back with its step restored, its
 * count from before.
 */
object FirstStart {
  enum class Step { FOLDER, DRIVER, LIBRARY }

  /** What is done now, as the first start reads it. */
  data class Done(
    /** A games folder RetroDX can read (LauncherActivity's own test for the folder step). */
    val folder: Boolean,
    /** The driver chosen, or none to choose (a GPU that can't load another). */
    val driver: Boolean,
  )

  /** The first step not done yet. */
  fun step(done: Done): Step = when {
    !done.folder -> Step.FOLDER
    !done.driver -> Step.DRIVER
    else -> Step.LIBRARY
  }

  /**
   * Where the first start goes from the step it is on, having seen `seen` handoffs, now that `now`
   * have applied: a later step when one applied meanwhile and this step (and any after it) is done,
   * else null (stay). Never back.
   */
  fun next(on: Step, done: Done, seen: Int, now: Int): Step? {
    if (now == seen) return null
    return step(done).takeIf { it > on }
  }

  /** What is done, read now. */
  fun done(context: Context): Done {
    val prefs = AppPrefs(context)
    return Done(
      folder = prefs.gamesFolders.any { Storage.hasReadPermission(context, it) },
      driver = DsPrefs(context).driverChosen || !GpuDriverHelper.supportsCustomDriverLoading(),
    )
  }

  /** Handoffs applied so far, on this install. */
  fun handoffs(context: Context): Int = DsPrefs(context).handoffsApplied

  private val applied = MutableStateFlow(0)

  /** Changes when a handoff applies in this process: an open first start looks again at once. */
  val appliedHere: StateFlow<Int> get() = applied

  /** A handoff's setup has applied (HandoffActivity, before it answers; from its worker thread). */
  fun handoffApplied(context: Context) {
    val prefs = DsPrefs(context)
    prefs.handoffsApplied = prefs.handoffsApplied + 1
    applied.update { it + 1 }
  }
}
