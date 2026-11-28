package com.rfandango.haku_x.ds.nfl2k5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The line page's touches as the page sees them: a receiver picked on the card, then his route's key. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LineTouchTest {
  /* the Cowboys' I Twins as the Duo logged it (Nov 28, 2026) */
  private val iTwins = listOf(
    PlayCall.Spot(0, -5, -185, null), PlayCall.Spot(2, -304, 0, null), PlayCall.Spot(1, 304, 0, null),
    PlayCall.Spot(3, 0, 0, null), PlayCall.Spot(5, -152, 0, null), PlayCall.Spot(4, 152, 0, null),
    PlayCall.Spot(6, 457, 0, PlayCall.Button.B), PlayCall.Spot(8, -822, -219, PlayCall.Button.X),
    PlayCall.Spot(7, -1371, 0, PlayCall.Button.L), PlayCall.Spot(9, 0, -502, PlayCall.Button.Y),
    PlayCall.Spot(10, 0, -731, PlayCall.Button.A),
  )

  private fun line(defense: Boolean = false) = PlayCall.Line(
    team = 0, defense = defense, formation = "I Twins", call = "90 X/Z Slants", play = null,
    spots = iTwins, audibles = listOf("", "", ""), players = null, flipped = false,
  )

  private fun page() = PlayCallPage(RuntimeEnvironment.getApplication()).also { it.size(1280, 960) }

  @Test
  fun aRouteKeyAfterAReceiverIsPickedSendsHisHotRoute() {
    val p = page()
    val l = line()
    for ((b, at) in p.receivers(l)) {
      assertEquals("a tap on $b's spot picks him", b, p.receiverAt(l, at.first, at.second))
      p.selected = b
      val keys = PageLayout.line(1280f, 960f, rows = 3, cols = 3, keys = 3).grid
      for (k in keys) {
        assertNull("the key at ${k.centerX},${k.centerY} isn't a receiver", p.receiverAt(l, k.centerX, k.centerY))
        val t = assertNotNull(p.hitLine(l, k.centerX, k.centerY))
        assertTrue("${t.name} for $b sends presses", !t.steps.isNullOrEmpty())
      }
    }
  }

  @Test
  fun withNoReceiverPickedTheRouteKeysWaitAndSayWhy() {
    val p = page()
    val l = line()
    val k = PageLayout.line(1280f, 960f, rows = 3, cols = 3, keys = 3).grid[1]
    val t = assertNotNull(p.hitLine(l, k.centerX, k.centerY))
    assertTrue(t.steps.isNullOrEmpty())
    assertEquals(PICK, t.action)
    // asked, the page rings every receiver until one is picked
    p.asking = true
    val b = android.graphics.Bitmap.createBitmap(1280, 960, android.graphics.Bitmap.Config.ARGB_8888)
    p.drawLine(android.graphics.Canvas(b), l)
    PageRender.save(b, PageRender.out().resolve("line-asking.png"))
    val gold = android.graphics.Color.rgb(0xD7, 0xBF, 0x4F)
    for ((rb, at) in p.receivers(l)) {
      val near = (-60..60).any { dx -> (-60..60).any { dy ->
        val x = (at.first + dx).toInt()
        val y = (at.second + dy).toInt()
        x in 0 until 1280 && y in 0 until 960 && b.getPixel(x, y) == gold
      } }
      assertTrue("$rb ringed in gold", near)
    }
  }

  private fun <T> assertNotNull(v: T?): T {
    assertNotNull(null, v)
    return v!!
  }
}
