package com.rfandango.haku_x.ds.nfl2k5

import com.rfandango.haku_x.ds.Pad
import com.rfandango.haku_x.ds.nfl2k5.PreSnap.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The line's adjustments as the game's own presses, from its manual's text on the disc. */
class PreSnapTest {
  @Test
  fun aHotRouteIsTheStickThenTheReceiversButton() {
    // a slant for the receiver on B standing on the right: the stick up and in (left), then B with it
    val steps = PreSnap.hotRoute(PlayCall.Button.B, 1371, Route.SLANT)
    assertEquals(2, steps.size)
    assertEquals(Pad.RS_UP or Pad.RS_LEFT, steps[0].buttons)
    assertEquals(Pad.RS_UP or Pad.RS_LEFT or Pad.B, steps[1].buttons)
    assertEquals(0, steps[0].up) // the stick still held when the button comes
  }

  @Test
  fun outIsAwayFromTheMiddleOnEitherSide() {
    assertEquals(Pad.RS_LEFT, PreSnap.hotRoute(PlayCall.Button.L, -1371, Route.OUT)[0].buttons)
    assertEquals(Pad.RS_RIGHT, PreSnap.hotRoute(PlayCall.Button.B, 1371, Route.OUT)[0].buttons)
    // the L receiver's button is the left trigger
    assertEquals(Pad.LT, PreSnap.hotRoute(PlayCall.Button.L, -1371, Route.GO)[1].buttons and Pad.LT)
    assertEquals(Pad.RS_DOWN, PreSnap.hotRoute(PlayCall.Button.X, -822, Route.STOP)[0].buttons)
  }

  @Test
  fun passBlockAudiblesAndFlips() {
    assertEquals(Pad.RTHUMB or Pad.Y, PreSnap.passBlock(PlayCall.Button.Y)[1].buttons)
    val audible = PreSnap.audible(2)
    assertEquals(Pad.Y, audible[0].buttons)
    assertEquals(Pad.B, audible[1].buttons)
    assertEquals(Pad.BLACK, PreSnap.flipPlay.single().buttons)
    assertEquals(Pad.RTHUMB, PreSnap.flipRoutes.single().buttons)
  }

  @Test
  fun theDefensesShifts() {
    assertEquals(Pad.RS_UP, PreSnap.line(PreSnap.Shift.SPREAD).single().buttons)
    assertEquals(Pad.RS_DOWN, PreSnap.line(PreSnap.Shift.PINCH).single().buttons)
    val lb = PreSnap.linebackers(PreSnap.Shift.LEFT)
    assertEquals(Pad.LT, lb[0].buttons)
    assertEquals(Pad.LT or Pad.RS_LEFT, lb[1].buttons)
    val db = PreSnap.backs(PreSnap.Cover.TIGHT)
    assertEquals(Pad.RT or Pad.RS_DOWN, db[1].buttons)
    assertTrue(db.all { it.buttons and Pad.RT != 0 })
  }

  /* a drag on the page: from (0, 0), pixels, y down; each corner given, the finger's points between them every 10 px */
  private fun drag(vararg corners: Pair<Float, Float>): List<Pair<Float, Float>> {
    val pts = arrayListOf(0f to 0f)
    for ((x, y) in corners) {
      val (px, py) = pts.last()
      val n = maxOf(1, (Math.hypot((x - px).toDouble(), (y - py).toDouble()) / 10).toInt())
      for (k in 1..n) pts += (px + (x - px) * k / n) to (py + (y - py) * k / n)
    }
    return pts
  }

  @Test
  fun aStraightDragByTheSticksDirection() {
    // a receiver on the right: up-left is a slant, right is out; on the left the same drags mirror
    assertEquals(Route.SLANT, PreSnap.routeFor(drag(-60f to -60f), 1371))
    assertEquals(Route.OUT, PreSnap.routeFor(drag(80f to 0f), 1371))
    assertEquals(Route.IN, PreSnap.routeFor(drag(80f to 0f), -1371))
    assertEquals(Route.GO, PreSnap.routeFor(drag(5f to -90f), -822))
    assertEquals(Route.STOP, PreSnap.routeFor(drag(0f to 60f), 457))
    assertEquals(Route.CORNER, PreSnap.routeFor(drag(-60f to -60f), -1371))
    assertEquals(Route.SPEED_OUT, PreSnap.routeFor(drag(60f to 60f), 1371))
    assertEquals(Route.SPEED_UNDER, PreSnap.routeFor(drag(-60f to 60f), 1371))
    assertEquals("a tap", null, PreSnap.routeFor(drag(5f to 8f), 1371))
    assertEquals("a tap that wobbled back", null, PreSnap.routeFor(drag(20f to -15f, 2f to 3f), 1371))
  }

  @Test
  fun aDrawnRouteByItsShapeAsTheCardsDrawIt() {
    // up the field, then across: an In or an Out (the chord alone, up and across, read these as a Slant or a Corner: device)
    assertEquals(Route.IN, PreSnap.routeFor(drag(0f to -80f, -80f to -80f), 1371))
    assertEquals(Route.OUT, PreSnap.routeFor(drag(0f to -80f, 80f to -80f), 1371))
    // a receiver on the left: in is to the right
    assertEquals(Route.IN, PreSnap.routeFor(drag(0f to -80f, 80f to -80f), -1371))
    assertEquals(Route.OUT, PreSnap.routeFor(drag(0f to -80f, -80f to -80f), -1371))
    // short or long stems, and a long cut, still an In or an Out
    assertEquals(Route.IN, PreSnap.routeFor(drag(0f to -50f, -110f to -50f), 1371))
    assertEquals(Route.OUT, PreSnap.routeFor(drag(0f to -120f, 70f to -120f), 1371))
    // a cut drifting a little upfield is still across
    assertEquals(Route.IN, PreSnap.routeFor(drag(0f to -80f, -90f to -100f), 1371))
    // up, then diagonally out: a corner; diagonally in from the start: a slant
    assertEquals(Route.CORNER, PreSnap.routeFor(drag(0f to -80f, 60f to -140f), 1371))
    assertEquals(Route.SLANT, PreSnap.routeFor(drag(0f to -15f, -90f to -100f), 1371))
    // a finger's wobble: an In drawn unevenly
    val wobbly = listOf(0f to 0f, 3f to -20f, -2f to -45f, 4f to -70f, 0f to -82f, -20f to -86f, -45f to -79f, -70f to -84f, -88f to -80f)
    assertEquals(Route.IN, PreSnap.routeFor(wobbly, 1371))
    // the size doesn't count: the same In at a quarter
    assertEquals(Route.IN, PreSnap.routeFor(drag(0f to -24f, -24f to -24f), 1371))
  }
}
