package com.rfandango.haku_x.ds.nfl2k5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A hot route's name on the line page's card: inside it, off its route's line and arrow, off the others (issue #4). */
class RouteLabelTest {
  private val field = RouteLabel.Box(40f, 120f, 1240f, 560f)
  private val gap = 26f /* the page's: 2.4 line widths of 10.8 px */

  /* routes in page pixels, the receiver at (x, y): up the screen is downfield */
  private fun out(x: Float, y: Float) = listOf(x to y, x to y - 60f, x + 60f to y - 60f)
  private fun go(x: Float, y: Float) = listOf(x to y, x to y - 180f)
  private fun corner(x: Float, y: Float) = listOf(x to y, x to y - 60f, x + 50f to y - 110f)
  private fun slant(x: Float, y: Float) = listOf(x to y, x to y - 12f, x - 72f to y - 84f)

  private fun inside(b: RouteLabel.Box) =
    b.left >= field.left && b.top >= field.top && b.right <= field.right && b.bottom <= field.bottom

  private fun clear(b: RouteLabel.Box, routes: List<List<Pair<Float, Float>>>) =
    RouteLabel.cost(b, routes, emptyList(), 0f, emptyList(), gap) == 0

  @Test
  fun theOldPlaceSatOnAnOutsArrowTheNewOneIsClear() {
    val r = out(600f, 400f)
    val (ex, ey) = r.last()
    // as the page had it: 22 px above the end, centred on it (150 x 20)
    val old = RouteLabel.Box(ex - 75f, ey - 22f - 10f, ex + 75f, ey - 22f + 10f)
    assertFalse("the old place covers the route", clear(old, listOf(r)))
    val b = RouteLabel.place(r, 150f, 20f, field, listOf(r), gap = gap)
    assertTrue(inside(b))
    assertTrue("clear of the route and its arrow: $b", clear(b, listOf(r)))
    // past the arrowhead along the last leg (the first place tried, clear here)
    assertTrue(b.left >= ex + gap - 0.5f)
    assertEquals(ey, b.centerY, 0.5f)
  }

  @Test
  fun aGoIsNamedPastItsArrowhead() {
    val r = go(600f, 400f)
    val b = RouteLabel.place(r, 40f, 20f, field, listOf(r), gap = gap)
    assertEquals(600f, b.centerX, 0.5f)
    assertTrue("above the tip by the gap", b.bottom <= 220f - gap + 0.5f)
  }

  @Test
  fun aWideoutsOutAtTheCardsEdgeIsNamedInsideAndOffTheRoute() {
    // the out runs into the card's right edge: no room past the arrow
    val r = out(1170f, 400f).map { (x, y) -> minOf(x, field.right - 32f) to y }
    val b = RouteLabel.place(r, 150f, 20f, field, listOf(r), gap = gap)
    assertTrue(inside(b))
    assertTrue("clear of the route: $b", clear(b, listOf(r)))
  }

  @Test
  fun aRouteNearTheCardsTopIsNamedInsideIt() {
    val r = go(600f, 320f).map { (x, y) -> x to maxOf(y, field.top + 32f) }
    val b = RouteLabel.place(r, 40f, 20f, field, listOf(r), gap = gap)
    assertTrue(inside(b))
    assertTrue(clear(b, listOf(r)))
  }

  @Test
  fun twoRoutesEndingCloseNameEachOtherClear() {
    // a slot's corner and the wideout's slant crossing it: their ends close together
    val a = corner(560f, 420f)
    val s = slant(700f, 420f)
    val routes = listOf(a, s)
    val first = RouteLabel.place(a, 150f, 20f, field, routes, gap = gap)
    val second = RouteLabel.place(s, 60f, 20f, field, routes, taken = listOf(first), gap = gap)
    assertFalse("the names overlap: $first $second", first.overlaps(second))
    assertTrue(clear(first, routes))
    assertTrue(clear(second, routes))
  }

  @Test
  fun aNameKeepsOffThePlayers() {
    val r = go(600f, 400f)
    // a player standing just past the tip: the name goes beside the route instead
    val b = RouteLabel.place(r, 40f, 20f, field, listOf(r), players = listOf(600f to 180f), sprite = 30f, gap = gap)
    assertFalse(b.contains(600f, 180f, 15f))
    assertTrue(clear(b, listOf(r)))
  }

  @Test
  fun onACrowdedCardTheNameFindsAClearPlaceFurtherOut() {
    // a speed under ending among players: past its tip, beside its last leg and round its end all covered
    val r = listOf(380f to 520f, 380f to 500f, 245f to 482f)
    val players = listOf(212f to 480f, 378f to 465f, 330f to 435f, 300f to 470f, 245f to 440f, 245f to 525f, 160f to 482f)
    val b = RouteLabel.place(r, 190f, 30f, field, listOf(r), players = players, sprite = 40f, gap = gap)
    assertEquals("clear of the route and every player: $b", 0, RouteLabel.cost(b, listOf(r), players, 40f, emptyList(), gap))
    assertTrue(inside(b))
  }

  @Test
  fun aBoxTooBigForTheCardStaysAtItsTopLeft() {
    val small = RouteLabel.Box(0f, 0f, 100f, 40f)
    val b = RouteLabel.inside(RouteLabel.Box(50f, 30f, 250f, 90f), small)
    assertEquals(0f, b.left, 0f)
    assertEquals(0f, b.top, 0f)
    assertEquals(200f, b.width, 0f)
  }
}
