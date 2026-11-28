package com.rfandango.haku_x.ds.nfl2k5

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The game's lighting on the turf, from a field of its against the raw texture (both made here). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LightingTest {
  @Test
  fun aNightGamesDarkTurfScalesThePagesDown() {
    val texture = Bitmap.createBitmap(16, 8, Bitmap.Config.ARGB_8888).also { it.eraseColor(Color.rgb(100, 160, 80)) }
    // the game's field: the turf lit half as bright, a white line and a number at its edges
    val capture = Bitmap.createBitmap(192, 115, Bitmap.Config.ARGB_8888).also { it.eraseColor(Color.rgb(50, 80, 40)) }
    val c = Canvas(capture)
    val white = Paint().apply { color = Color.WHITE }
    c.drawRect(0f, 0f, 192f, 6f, white)
    c.drawRect(0f, 0f, 20f, 115f, white)
    val k = assertNotNull(Lighting.of(capture, texture))
    assertEquals(0.5f, k[0], 0.02f)
    assertEquals(0.5f, k[1], 0.02f)
    assertEquals(0.5f, k[2], 0.02f)
    // never darker than a quarter, nor brighter than half again
    val black = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).also { it.eraseColor(Color.BLACK) }
    assertEquals(0.25f, Lighting.of(black, texture)!![1], 0.001f)
  }

  private fun <T> assertNotNull(v: T?): T {
    assertNotNull(null, v)
    return v!!
  }
}
