package com.rfandango.haku_x.ds

import android.content.Context
import androidx.core.content.edit
import com.rfandango.haku_x.data.AppPrefs

/** RetroDX's own settings, in the app's settings file (AppPrefs.NAME) beside upstream's. */
class DsPrefs(context: Context) {
  private val sp = context.getSharedPreferences(AppPrefs.NAME, Context.MODE_PRIVATE)

  /**
   * The graphics driver was chosen (#77): the recommended one downloaded, a file chosen or the
   * system driver kept, at the first start, in Settings, GPU driver, or by another app's setup (the
   * handoff). Until then the first start asks.
   */
  var driverChosen: Boolean
    get() = sp.getBoolean(KEY_DRIVER_CHOSEN, false)
    set(value) = sp.edit { putBoolean(KEY_DRIVER_CHOSEN, value) }

  /**
   * The first start's recommended render scale was looked at (#84, RecommendedSettings
   * .applyAtFirstStart): once per install, applied or not.
   */
  var renderScaleRecommended: Boolean
    get() = sp.getBoolean(KEY_SCALE_RECOMMENDED, false)
    set(value) = sp.edit { putBoolean(KEY_SCALE_RECOMMENDED, value) }

  companion object {
    private const val KEY_DRIVER_CHOSEN = "ds_driver_chosen"
    private const val KEY_SCALE_RECOMMENDED = "ds_render_scale_recommended"
  }
}
