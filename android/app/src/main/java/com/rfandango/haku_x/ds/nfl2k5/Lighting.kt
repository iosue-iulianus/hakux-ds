package com.rfandango.haku_x.ds.nfl2k5

import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter

/**
 * The game's lighting on its turf, for the page's own field: the game draws
 * the stadium's turf texture lit (a night game's a dark olive, a dome's
 * near the texture's own), the page drew the texture as it is. From one of
 * the game's own card fields (the GPU's capture) and the raw texture: each
 * channel's median over the capture's middle against the texture's, the
 * page's turf, numbers, logo and end zones scaled by it.
 */
object Lighting {
  /** Channel scales (red, green, blue) taking [texture]'s turf to [capture]'s, each within 0.25 to 1.5; null if either is empty. */
  fun of(capture: Bitmap, texture: Bitmap): FloatArray? {
    val c = medians(capture, middle = true) ?: return null
    val t = medians(texture, middle = false) ?: return null
    return FloatArray(3) { i -> if (t[i] < 1f) 1f else (c[i] / t[i]).coerceIn(0.25f, 1.5f) }
  }

  /** The filter scaling a bitmap's colours by [k] (its alpha kept). */
  fun filter(k: FloatArray): ColorMatrixColorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setScale(k[0], k[1], k[2], 1f) })

  /* each channel's median, of the middle half (a capture: its edges have the card's lines and numbers) or all */
  private fun medians(b: Bitmap, middle: Boolean): FloatArray? {
    val x0 = if (middle) b.width / 4 else 0
    val y0 = if (middle) b.height / 4 else 0
    val w = if (middle) b.width / 2 else b.width
    val h = if (middle) b.height / 2 else b.height
    if (w <= 0 || h <= 0) return null
    val px = IntArray(w * h)
    b.getPixels(px, 0, w, x0, y0, w, h)
    return FloatArray(3) { ch ->
      val v = IntArray(px.size) { (px[it] shr (16 - 8 * ch)) and 0xFF }
      v.sort()
      v[v.size / 2].toFloat()
    }
  }
}
