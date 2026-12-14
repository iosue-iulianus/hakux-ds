package com.rfandango.haku_x.ds.ui

import android.content.Context
import com.rfandango.haku_x.R

/**
 * Settings, Graphics, Resolution scale on a device RetroDX recommends one for (#84,
 * RecommendedSettings): "Recommended for this device" beside the scale, and on its option in the
 * scale's dialog. Elsewhere nothing changes. The labels come from the screen's own (scaleLabel).
 */
object RecommendedScale {
  /** The line after the scale's value; null: no recommendation for this device. */
  fun note(context: Context, recommended: Int?, label: (Int) -> String): String? =
    recommended?.let { context.getString(R.string.ds_scale_recommended, label(it)) }

  /** An option's label in the scale's dialog: the recommended one marked. */
  fun option(context: Context, value: Int, recommended: Int?, label: String): String =
    if (value == recommended) context.getString(R.string.ds_scale_option_recommended, label) else label
}
