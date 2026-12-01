package com.rfandango.haku_x.ds.nfl2k5

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint

/** The play clock's heartbeat border (NFL-26): red bands from the screen's edge in, each fainter, at [PlayClock.pulse]'s strength. */
object ClockBorder {
  private val paint = Paint().apply { style = Paint.Style.STROKE }

  /** Draws the border at strength [a] (0 to 1) round a [w] x [h] screen. */
  fun draw(c: Canvas, w: Float, h: Float, a: Float) {
    if (a <= 0f) return
    val band = w * 0.012f
    for (i in 0 until 4) {
      paint.strokeWidth = band
      paint.color = Color.argb((a * 255f * (1f - i * 0.24f)).toInt().coerceIn(0, 255), 0xE0, 0x10, 0x10)
      val inset = band * (i + 0.5f)
      c.drawRect(inset, inset, w - inset, h - inset, paint)
    }
  }
}
