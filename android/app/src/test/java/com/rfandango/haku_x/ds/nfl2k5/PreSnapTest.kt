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

  @Test
  fun aDrawnRouteByItsDirection() {
    // a receiver on the right: up-left is a slant, right is out; on the left the same drags mirror
    assertEquals(Route.SLANT, PreSnap.routeFor(-60f, -60f, 1371))
    assertEquals(Route.OUT, PreSnap.routeFor(80f, 0f, 1371))
    assertEquals(Route.IN, PreSnap.routeFor(80f, 0f, -1371))
    assertEquals(Route.GO, PreSnap.routeFor(5f, -90f, -822))
    assertEquals(Route.STOP, PreSnap.routeFor(0f, 60f, 457))
    assertEquals(Route.CORNER, PreSnap.routeFor(-60f, -60f, -1371))
    assertEquals(Route.SPEED_OUT, PreSnap.routeFor(60f, 60f, 1371))
    assertEquals(Route.SPEED_UNDER, PreSnap.routeFor(-60f, 60f, 1371))
    assertEquals("a tap", null, PreSnap.routeFor(5f, 8f, 1371))
  }
}
