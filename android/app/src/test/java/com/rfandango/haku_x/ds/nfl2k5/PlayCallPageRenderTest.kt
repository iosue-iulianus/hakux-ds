package com.rfandango.haku_x.ds.nfl2k5

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.rfandango.haku_x.ds.nfl2k5.PlayCall.Spot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The page drawn on the host: it draws, at the Duo's size, its renders kept in build/ds-render to look at. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlayCallPageRenderTest {
  private val iPro = listOf(
    Spot(0, -5, -185), Spot(1, 304, 0), Spot(2, -304, 0), Spot(3, 0, 0), Spot(4, 152, 0), Spot(5, -152, 0),
    Spot(6, 457, 0, PlayCall.Button.Y), Spot(8, 1371, -219, PlayCall.Button.B), Spot(7, -1371, 0, PlayCall.Button.L),
    Spot(9, 0, -502, PlayCall.Button.X), Spot(10, 0, -731, PlayCall.Button.A),
  )

  @Test
  fun offensePlaysDraw() {
    val s = PlayCall.State(
      team = 0, screen = PlayCall.Screen.PLAYS, page = 0, pages = 4, depth = 1, sub = 0, subs = 1,
      formation = "I Pro", items = listOf("90 Z Speed Under", "Strong Iso", "50 Double Post"), spots = iPro,
      runs = listOf(false, true, false),
    )
    PageRender.gameArt()
    val b = PageRender.render(s)
    PageRender.save(b, PageRender.out().resolve("offense-plays.png"))
    assertEquals(PageRender.W, b.width)
  }

  /** End zone art built here: the end's colour, a white bar along its top (the end line's side) and its letter at the left. */
  private fun endArt(colour: Int, letter: String): Bitmap {
    val b = Bitmap.createBitmap(768, 128, Bitmap.Config.ARGB_8888)
    val c = Canvas(b)
    c.drawColor(colour)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 90f }
    c.drawRect(0f, 0f, 768f, 16f, p)
    c.drawText(letter, 300f, 110f, p)
    return b
  }

  @Test
  fun theEndZoneAheadDrawsUprightPastTheGoalLine() {
    val field = EndZones.Field.of("s07ad.iff", "07hdn.iff", "16adn.iff")!!
    GameArt.setEndZones(field, EndZones.Art(north = endArt(Color.rgb(40, 60, 160), "N"), south = endArt(Color.rgb(160, 40, 40), "S")))
    val s = PlayCall.State(
      team = 0, screen = PlayCall.Screen.PLAYS, page = 0, pages = 4, depth = 1, sub = 0, subs = 1,
      formation = "I Pro", items = listOf("90 Z Speed Under", "Strong Iso", "50 Double Post"), spots = iPro,
      runs = listOf(false, true, false), ballZ = -45f * Framing.YARD, direction = -1, field = field,
    )
    PageRender.gameArt()
    val b = PageRender.render(s)
    PageRender.save(b, PageRender.out().resolve("offense-goal-line.png"))
    /* Away 5: the north end zone (blue) from 5 yards up the first card to its top, upright: the white end-line bar at the top */
    val f = PageLayout.of(PageRender.W.toFloat(), PageRender.H.toFloat(), cards = 3, arrows = false, keys = 3).cards[0].field
    fun at(dx: Float, dy: Float) = b.getPixel((f.left + dx * (f.right - f.left)).toInt(), (f.top + dy * (f.bottom - f.top)).toInt())
    val blue = at(0.05f, 0.3f)
    assertEquals(40f, Color.red(blue).toFloat(), 12f)
    assertEquals(160f, Color.blue(blue).toFloat(), 12f)
    val bar = at(0.05f, 0.01f)
    assertTrue(Color.red(bar) > 220 && Color.green(bar) > 220 && Color.blue(bar) > 220)
    /* the field of play below the goal line: grass, not the art */
    assertTrue(Color.green(at(0.05f, 0.5f)) > Color.blue(at(0.05f, 0.5f)))
  }
}
