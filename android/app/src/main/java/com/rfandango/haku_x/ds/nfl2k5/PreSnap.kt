package com.rfandango.haku_x.ds.nfl2k5

import com.rfandango.haku_x.ds.Pad
import com.rfandango.haku_x.ds.Pad.Step

/**
 * What the player can do at the line before the snap, each as the game's
 * own presses (its manual, on the disc: "ESPN Tip -- Offensive Hot Routes",
 * "Individual Defensive Back and Linebacker Adjustments"; PlayStation names
 * there, R1/L1 the Xbox's right/left triggers, R2/L2 Black/White, as the
 * game's own glyph table draws them: FINDINGS.md). Pure,
 * tested (PreSnapTest). Never a memory write.
 *
 * - Hot route: the right stick toward the route, then the receiver's
 *   button (L: the left trigger); "out" away from the middle of the field.
 * - Pass block: the right stick clicked and held, then the receiver's.
 * - Audible: Y opens the menu, X, A or B picks.
 * - Flip the play: Black; flip the routes: the right stick clicked.
 * - Defense: the line shifts with the right stick (up spreads, down
 *   pinches); the linebackers with the left trigger held, the backs with
 *   the right trigger held (up off coverage, down tight, left inside, right
 *   outside).
 */
object PreSnap {
  /** The game's hot routes: the right stick's direction (up, out), out away from the middle. */
  enum class Route(val label: String, val up: Int, val out: Int) {
    GO("Go", 1, 0), STOP("Stop", -1, 0), OUT("Out", 0, 1), IN("In", 0, -1),
    CORNER("Quick Corner", 1, 1), SLANT("Slant", 1, -1), SPEED_OUT("Speed Out", -1, 1), SPEED_UNDER("Speed Under", -1, -1),
  }

  enum class Shift(val label: String, val up: Int, val right: Int) {
    LEFT("Left", 0, -1), RIGHT("Right", 0, 1), SPREAD("Spread", 1, 0), PINCH("Pinch", -1, 0),
  }

  enum class Cover(val label: String, val up: Int, val right: Int) {
    OFF("Off", 1, 0), TIGHT("Tight", -1, 0), INSIDE("Inside", 0, -1), OUTSIDE("Outside", 0, 1),
  }

  /** The button a receiver's icon names (the L receiver's: the left trigger). */
  fun button(b: PlayCall.Button): Int = when (b) {
    PlayCall.Button.A -> Pad.A
    PlayCall.Button.B -> Pad.B
    PlayCall.Button.X -> Pad.X
    PlayCall.Button.Y -> Pad.Y
    PlayCall.Button.L -> Pad.LT
  }

  /** The right stick held up (1) or down (-1), right (1) or left (-1). */
  fun stick(up: Int, right: Int): Int =
    (if (up > 0) Pad.RS_UP else if (up < 0) Pad.RS_DOWN else 0) or (if (right > 0) Pad.RS_RIGHT else if (right < 0) Pad.RS_LEFT else 0)

  /** Held, then the button pressed with it (the stick or trigger first, as the manual has it). */
  private fun holdThen(held: Int, press: Int) = listOf(Step(held, down = 6, up = 0), Step(held or press, down = 4, up = 4))

  /** A hot route for the receiver on button [b], standing at [x] cm as the cards draw it. */
  fun hotRoute(b: PlayCall.Button, x: Int, route: Route): List<Step> {
    val right = if (x >= 0) route.out else -route.out
    return holdThen(stick(route.up, right), button(b))
  }

  fun passBlock(b: PlayCall.Button): List<Step> = holdThen(Pad.RTHUMB, button(b))

  /**
   * The hot route a drag draws, from a receiver standing at [x] cm: the
   * drag's direction (pixels, y down) in eight sectors as the game's stick
   * reads it, "out" away from the middle; null for a tap (shorter than
   * [min] pixels).
   */
  fun routeFor(dx: Float, dy: Float, x: Int, min: Float = 30f): Route? {
    if (Math.hypot(dx.toDouble(), dy.toDouble()) < min) return null
    val out = if (x >= 0) dx else -dx
    val a = Math.toDegrees(Math.atan2((-dy).toDouble(), out.toDouble())) /* 0 out, 90 up */
    val sector = Math.floorMod(Math.round(a / 45.0).toInt(), 8)
    return when (sector) {
      0 -> Route.OUT
      1 -> Route.CORNER
      2 -> Route.GO
      3 -> Route.SLANT
      4 -> Route.IN
      5 -> Route.SPEED_UNDER
      6 -> Route.STOP
      else -> Route.SPEED_OUT
    }
  }

  /** A hot route's shape from (0, 0) as the card draws it (cm, y up the field, x out positive): for the page's own mark. */
  fun shape(r: Route): List<Pair<Float, Float>> {
    val yd = 91.44f
    return when (r) {
      Route.GO -> listOf(0f to 0f, 0f to 15 * yd)
      Route.STOP -> listOf(0f to 0f, 0f to 5 * yd, 0f to 4 * yd)
      Route.OUT -> listOf(0f to 0f, 0f to 5 * yd, 5 * yd to 5 * yd)
      Route.IN -> listOf(0f to 0f, 0f to 5 * yd, -5 * yd to 5 * yd)
      Route.CORNER -> listOf(0f to 0f, 0f to 5 * yd, 4 * yd to 9 * yd)
      Route.SLANT -> listOf(0f to 0f, 0f to 1 * yd, -6 * yd to 7 * yd)
      Route.SPEED_OUT -> listOf(0f to 0f, 0f to 3 * yd, 5 * yd to 3 * yd)
      Route.SPEED_UNDER -> listOf(0f to 0f, 0f to 2 * yd, -7 * yd to 3 * yd)
    }
  }

  /** The audible on slot 0, 1, 2 (X, A, B): the menu, then its button. */
  fun audible(slot: Int): List<Step> = listOf(Step(Pad.Y, down = 3, up = 10), Step(listOf(Pad.X, Pad.A, Pad.B)[slot]))

  val flipPlay: List<Step> = listOf(Step(Pad.BLACK))
  val flipRoutes: List<Step> = listOf(Step(Pad.RTHUMB))

  fun line(s: Shift): List<Step> = listOf(Step(stick(s.up, s.right), down = 6, up = 4))
  fun linebackers(s: Shift): List<Step> = holdThen(Pad.LT, stick(s.up, s.right))
  fun backs(c: Cover): List<Step> = holdThen(Pad.RT, stick(c.up, c.right))
}
