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

  /* the clock at 0: a route set here was just sent (drawn as asked for, NFL-16) */
  private fun page() = PlayCallPage(RuntimeEnvironment.getApplication()).also { it.size(1280, 960); it.clock = { 0L } }

  private val yellow = android.graphics.Color.rgb(0xF5, 0xD5, 0x20)

  /** Yellow pixels within [r] px above and beside [at] on [bmp]. */
  private fun yellowNear(bmp: android.graphics.Bitmap, at: Pair<Float, Float>, r: Int = 90): Int {
    var n = 0
    for (y in (at.second - r).toInt().coerceAtLeast(0)..at.second.toInt() step 2)
      for (x in (at.first - r).toInt().coerceAtLeast(0)..(at.first + r).toInt().coerceAtMost(1279) step 2) if (bmp.getPixel(x, y) == yellow) n++
    return n
  }

  private fun drawn(p: PlayCallPage, l: PlayCall.Line): android.graphics.Bitmap {
    val bmp = android.graphics.Bitmap.createBitmap(1280, 960, android.graphics.Bitmap.Config.ARGB_8888)
    p.drawLine(android.graphics.Canvas(bmp), l)
    return bmp
  }

  /* a Go route's legs as the game's table holds it: 75 ft straight up */
  private val goLegs = listOf(PlayArt.Node(0x12, 0x0E, 0x8BF00010.toInt()))

  @Test
  fun theRouteTheGameHoldsIsDrawnEvenWithNoneSent() {
    // NFL-16: read back from the game: L's Go, though the page sent nothing
    val p = page()
    val l = line().copy(hot = mapOf(8 to PlayCall.Hot(7, goLegs)))
    assertEquals(PreSnap.Route.GO, l.hot.getValue(8).route)
    val bmp = drawn(p, l)
    PageRender.save(bmp, PageRender.out().resolve("line-hot-held.png"))
    assertTrue(yellowNear(bmp, p.receivers(l).getValue(PlayCall.Button.L)) > 20)
    assertTrue(yellowNear(drawn(p, line()), p.receivers(line()).getValue(PlayCall.Button.L)) == 0)
  }

  @Test
  fun aSentRouteWaitsForTheGameThenIsNotTaken() {
    // NFL-16: drawn as asked for until the game holds it, at most its wait; then gone, and the title says so
    var now = 0L
    val p = page().also { it.clock = { now } }
    val l = line()
    p.send(PlayCall.Button.L, PreSnap.Route.OUT)
    val at = p.receivers(l).getValue(PlayCall.Button.L)
    assertTrue(yellowNear(drawn(p, l), at) > 20)
    assertEquals(false, p.notTaken(l))
    now = 1499L
    assertEquals(false, p.notTaken(l))
    now = 1500L
    assertEquals(true, p.notTaken(l))
    val bmp = drawn(p, l)
    PageRender.save(bmp, PageRender.out().resolve("line-hot-not-taken.png"))
    assertEquals(0, yellowNear(bmp, at))
    // held by the game (its Out for L, place 8): taken, the game's drawn
    val held = l.copy(hot = mapOf(8 to PlayCall.Hot(3, listOf(PlayArt.Node(0x12, 0x0C, 0x4FF00000), PlayArt.Node(0x12, 0x0A, 0x4FF00015)))))
    assertEquals(false, p.notTaken(held))
    assertTrue(yellowNear(drawn(p, held), at) > 20)
  }

  @Test
  fun aPassBlockTheGameHoldsIsNamed() {
    val p = page()
    val l = line().copy(hot = mapOf(8 to PlayCall.Hot(8, emptyList())))
    assertTrue(l.hot.getValue(8).block)
    assertNull(l.hot.getValue(8).route)
    val bmp = drawn(p, l)
    var n = 0
    for (y in 0 until 960 step 2) for (x in 0 until 1280 step 2) if (bmp.getPixel(x, y) == yellow) n++
    assertTrue("its name, in yellow", n > 10)
  }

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
        // a route key knows its route (the page draws it once pressed, as a drag's)
        if (t.name != "Pass block") assertNotNull(t.route)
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

  @Test
  fun hotRoutesDrawnLikeTheGamesWithTheirNamesOnTheCard() {
    val l = line()
    val b = PageRender.renderLine(l, PlayCall.Button.L) // L, the wideout far left, with a sample slant
    PageRender.save(b, PageRender.out().resolve("line-hot.png"))
    val p = page()
    p.selected = PlayCall.Button.L
    p.hot = PlayCallPage.Hot(PlayCall.Button.L, PreSnap.Route.OUT)
    val bmp = android.graphics.Bitmap.createBitmap(1280, 960, android.graphics.Bitmap.Config.ARGB_8888)
    p.drawLine(android.graphics.Canvas(bmp), l)
    PageRender.save(bmp, PageRender.out().resolve("line-hot-out.png"))
    val field = PageLayout.line(1280f, 960f, rows = 3, cols = 3, keys = 3).card.field
    // the yellow is all inside the card (the name too)
    val yellow = android.graphics.Color.rgb(0xF5, 0xD5, 0x20)
    var inside = 0
    var outside = 0
    for (y in 0 until 960 step 2) for (x in 0 until 1280 step 2) if (bmp.getPixel(x, y) == yellow) {
      if (x >= field.left - 1 && x <= field.right + 1 && y >= field.top - 1 && y <= field.bottom + 1) inside++ else outside++
    }
    assertTrue(inside > 50)
    assertEquals(0, outside)
  }

  @Test
  fun aSecondHotRouteReplacesTheFirstAsTheGames() {
    // NFL-16: one hot route a play; the receiver before goes back to his own route (device, the owner's check)
    PageRender.gameArt() /* the game's lettering with -Dds.disc, else the page's own */
    val l = line()
    val p = page()
    val field = PageLayout.line(1280f, 960f, rows = 3, cols = 3, keys = 3).card.field
    val at = p.receivers(l)
    val yellow = android.graphics.Color.rgb(0xF5, 0xD5, 0x20)
    /* yellow pixels within the reach of a receiver's route (the out runs 5 yards, about 60 px here) */
    fun near(bmp: android.graphics.Bitmap, b: PlayCall.Button): Int {
      val (cx, cy) = at.getValue(b)
      var n = 0
      for (y in (cy - 90).toInt()..cy.toInt() step 2) for (x in (cx - 90).toInt()..(cx + 90).toInt() step 2) {
        if (x < field.left || x > field.right || y < field.top || y > field.bottom) continue
        if (bmp.getPixel(x, y) == yellow) n++
      }
      return n
    }
    fun draw(name: String): android.graphics.Bitmap {
      val bmp = android.graphics.Bitmap.createBitmap(1280, 960, android.graphics.Bitmap.Config.ARGB_8888)
      p.drawLine(android.graphics.Canvas(bmp), l)
      PageRender.save(bmp, PageRender.out().resolve(name))
      return bmp
    }
    p.hot = PlayCallPage.Hot(PlayCall.Button.L, PreSnap.Route.OUT)
    val first = draw("line-hot-first.png")
    assertTrue(near(first, PlayCall.Button.L) > 20)
    // a second route, for another receiver: the first one's mark goes
    p.selected = PlayCall.Button.B
    p.hot = PlayCallPage.Hot(PlayCall.Button.B, PreSnap.Route.SLANT)
    val second = draw("line-hot-second.png")
    assertEquals(0, near(second, PlayCall.Button.L))
    assertTrue(near(second, PlayCall.Button.B) > 20)
    // and it all inside the card
    var outside = 0
    for (y in 0 until 960 step 2) for (x in 0 until 1280 step 2) if (second.getPixel(x, y) == yellow) {
      if (x < field.left - 1 || x > field.right + 1 || y < field.top - 1 || y > field.bottom + 1) outside++
    }
    assertEquals(0, outside)
  }

  @Test
  fun theDefensesKeysInwardBeforeOutward() {
    /* the owner, Dec 1, 2026: each row inward then outward, as the backs' Inside, Outside */
    val p = page()
    val l = line(defense = true)
    val grid = PageLayout.line(1280f, 960f, rows = 3, cols = 4, keys = 1).grid
    val names = grid.map { b -> p.hitLine(l, b.centerX, b.centerY)?.name }
    assertEquals(
      listOf(
        "Line Left", "Line Right", "Line Pinch", "Line Spread",
        "LB Left", "LB Right", "LB In", "LB Spread",
        "DB Off", "DB Tight", "DB Inside", "DB Outside",
      ),
      names,
    )
  }
}
