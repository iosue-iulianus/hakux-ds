package com.rfandango.haku_x.ds.nfl2k5

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint

/**
 * The play clock's heartbeat border (NFL-26): red from the screen's edge in,
 * fading smoothly to nothing over [PlayClock.GLOW_DEPTH] of its width (hairline strokes, each
 * fainter than the one outside it: the owner, Dec 1, 2026, four bands showed
 * steps), at [PlayClock.pulse]'s strength.
 */
object ClockBorder {
  private val paint = Paint().apply { style = Paint.Style.STROKE }

  /** Draws the border at strength [a] (0 to 1) round a [w] x [h] screen. */
  fun draw(c: Canvas, w: Float, h: Float, a: Float) {
    if (a <= 0f) return
    val depth = w * PlayClock.GLOW_DEPTH
    val n = maxOf(8, (depth / 1.5f).toInt())
    val step = depth / n
    paint.strokeWidth = step + 0.5f /* a hair of overlap: no seams between strokes */
    for (i in 0 until n) {
      val t = (i + 0.5f) / n
      paint.color = Color.argb((a * 255f * PlayClock.falloff(t)).toInt().coerceIn(0, 255), 0xE0, 0x10, 0x10)
      val inset = step * (i + 0.5f)
      c.drawRect(inset, inset, w - inset, h - inset, paint)
    }
  }
}
