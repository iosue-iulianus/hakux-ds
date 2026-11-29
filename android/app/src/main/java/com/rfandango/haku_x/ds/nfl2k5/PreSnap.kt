package com.rfandango.haku_x.ds.nfl2k5

import com.rfandango.haku_x.ds.Pad
import com.rfandango.haku_x.ds.Pad.Step
import kotlin.math.abs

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
   * The hot route a drag draws ([drag]: the finger's points, pixels, y
   * down), from a receiver standing at [x] cm, "out" away from the middle;
   * null for a tap (never further than [min] pixels from where it began).
   * Read in the game's stick's eight directions (NFL-16): a straight drag
   * by its own direction (down a Stop, down and out a Speed Out); a drawn
   * route, up the field and then a cut, by the cut's (the leg from its
   * corner, the point furthest off the line from start to finish, to the
   * finish): across an In or an Out, up and across a Slant or a Corner, as
   * the game's cards draw them. The chord alone read an In or an Out drawn
   * so as a Slant or a Corner (device, Nov 29, 2026).
   */
  fun routeFor(drag: List<Pair<Float, Float>>, x: Int, min: Float = 30f): Route? {
    if (drag.size < 2) return null
    val (x0, y0) = drag[0]
    if (drag.none { (px, py) -> Math.hypot((px - x0).toDouble(), (py - y0).toDouble()) >= min }) return null
    val (x1, y1) = drag.last()
    val chord = Math.hypot((x1 - x0).toDouble(), (y1 - y0).toDouble()).toFloat()
    /* the corner: the point furthest off the chord; a bend under a fifth of the chord is a straight drag */
    var corner = drag[0]
    var off = 0f
    if (chord > 0f) for (p in drag) {
      val d = abs((x1 - x0) * (y0 - p.second) - (x0 - p.first) * (y1 - y0)) / chord
      if (d > off) {
        off = d
        corner = p
      }
    }
    val cut = Math.hypot((x1 - corner.first).toDouble(), (y1 - corner.second).toDouble()).toFloat()
    val bent = off >= chord * 0.2f && cut >= chord * 0.2f
    val (fx, fy) = if (bent) corner else drag[0]
    return direction(x1 - fx, y1 - fy, x)
  }

  /** A direction on the page (pixels, y down) in the stick's eight, as the route the game gives it. */
  private fun direction(dx: Float, dy: Float, x: Int): Route {
    val out = if (x >= 0) dx else -dx
    val a = Math.toDegrees(Math.atan2((-dy).toDouble(), out.toDouble())) /* 0 out, 90 up */
    return when (Math.floorMod(Math.round(a / 45.0).toInt(), 8)) {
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
