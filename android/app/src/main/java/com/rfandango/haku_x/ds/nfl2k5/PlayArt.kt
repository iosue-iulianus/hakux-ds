package com.rfandango.haku_x.ds.nfl2k5

import kotlin.math.cos
import kotlin.math.sin

/**
 * A play's art as the game draws it on its play-call cards, from the play's
 * record: each player's routes, blocks, the ball carrier's run, and on
 * defense its zones, rushes and man marks. Pure: positions in the game's
 * centimetres as the cards draw them (x across, y up the card: downfield on
 * offense, deep on defense), tested on its own (PlayArtTest).
 *
 * A play record (0x60 bytes): its name, four flag bytes (+5 bit 7 a run),
 * then eleven (code, pointer) pairs by place in the formation record; each
 * pointer starts a chain of 8-byte instructions (op, flags, two bytes, a
 * u32 operand) ending at the one with bit 1 of its flags set. The ops'
 * meanings from the game's own handlers (FINDINGS.md, "Routes, continued"):
 *
 * - 0x12 a route leg: type (bits 0-3), length in feet (bits 24-31, less
 *   0x40); 0 upfield, 1/2/3 30/45/60 degrees in, 6 45 out, 4 across in, 5
 *   across out, 7 and 11 a step back, 8 a turn back, 9 the backs' swing,
 *   10 a curl. A route's last leg is drawn at most [LAST_LEG] long, with its
 *   arrow.
 * - 0x11 a block: its type (bits 0-4: 1 a pass set) and (byte 3 - 0x80)
 *   feet across: T's on a run (a lineman's pull along the line to its T, a
 *   back's lead block a short arrow), the pass set on a pass, grey arrows up
 *   on a draw.
 * - 0x1A motion before the snap: a short arrow out to his side.
 * - 0x13 the quarterback's handoff (field 0: the carrier's place), 0x15
 *   the carrier's run to a point ((byte 3 - 0x80) feet across, (byte 2 -
 *   0x40) from the line), 0x16 his hole (bits 0-3, even right, odd left).
 * - 0x06 the quarterback's pass: field 1 (bits 4-7) plus 5 the key
 *   receiver's place, drawn red (the game's 0x1A8DE0).
 * - Defense: 0x0D a zone, (bits 24-31 less 0x80) feet across (mirrored as
 *   the cards draw x), (bits 16-23 less 0x40) feet deeper than its
 *   defender (all drawn one size, [ZONE_HALF]); 0x0E man
 *   coverage; 0x0B a rush, its lane (bits 27-31) one of 17 across the
 *   line, half a gap apart (mirrored too).
 */
object PlayArt {
  const val FT = 30.48f
  /** A route's last leg drawn at most this long (cm): about 18 ft, as the game's cards. */
  const val LAST_LEG = 18f * FT
  private const val HALF_GAP = 76f
  /** A motion's arrow, across (cm). */
  private const val MOTION = 7f * FT
  /** A zone's half width: every zone the game draws one size, about 25 ft across. */
  const val ZONE_HALF = 12.5f * FT

  data class Node(val op: Int, val flags: Int, val v: Int) {
    fun byte(i: Int) = (v ushr (8 * i)) and 0xFF
  }

  /** A play: its name, flags (the record's +4), and each place's instructions. */
  /**
   * A play record: its name, flags (+4) and, by place, its instructions'
   * chains and its codes (+8 + 8 k: bits 20-23 the place that stands in for
   * this one on a flipped play, 0xB none; [keyPlace]).
   */
  data class Play(val name: String, val flags: Int, val chains: List<List<Node>>, val codes: List<Int> = emptyList()) {
    val run: Boolean get() = (flags ushr 8) and 0x80 != 0
  }

  enum class Ink { WHITE, RED, GREY }

  /** A line through points; [arrow] an arrowhead at its end, [bar] a T's crossbar there. */
  data class Stroke(val points: List<Pair<Float, Float>>, val ink: Ink, val arrow: Boolean = false, val bar: Boolean = false)

  /** A zone: its centre and half sizes, and the defender's place it belongs to. */
  data class Zone(val x: Float, val y: Float, val rx: Float, val ry: Float, val place: Int)

  data class Art(val strokes: List<Stroke>, val zones: List<Zone>, val key: Int?) {
    /** The art of the flipped play: mirrored across. */
    fun mirrored(): Art = Art(
      strokes.map { st -> st.copy(points = st.points.map { (x, y) -> -x to y }) },
      zones.map { it.copy(x = -it.x) },
      key,
    )
  }

  /** The key player's place: the pass's target (op 0x06), else the carrier of the handoff (op 0x13). */
  fun key(play: Play): Int? {
    for (n in play.chains.getOrNull(0).orEmpty()) {
      if (n.op == 0x06) return ((n.v ushr 4) and 0xF) + 5
    }
    return carrier(play)
  }

  /**
   * The key player's place as the game names him in the card's strip: [key],
   * and on a flipped play the place that stands in for it (the game's
   * 0x163C00): the play's code's bits 20-23 for that place, else the
   * formation's mirror partner ([PlayCall.Spot.slot]), else the place
   * itself (0xB is "none" in both). On I Pro the flip swaps the wide
   * receivers' places 7 and 8 (`flip-flipped`: the game's Glenn 83).
   */
  fun keyPlace(play: Play, spots: List<PlayCall.Spot>?, flipped: Boolean): Int? {
    val k = key(play) ?: return null
    if (!flipped) return k
    val code = play.codes.getOrNull(k)?.let { (it ushr 20) and 0xF } ?: NONE
    if (code != NONE) return code.takeIf { it in 0..10 } ?: k
    val partner = spots?.getOrNull(k)?.slot ?: NONE
    return if (partner != NONE && partner in 0..10) partner else k
  }

  private const val NONE = 0xB

  /** The handoff's carrier (op 0x13's field 0), or the player whose instructions run (0x15/0x16). */
  fun carrier(play: Play): Int? {
    for (chain in play.chains) for (n in chain) if (n.op == 0x13) return (n.v and 0xF).takeIf { it in 0..10 }
    return play.chains.indexOfFirst { c -> c.any { it.op == 0x15 || it.op == 0x16 } }.takeIf { it >= 0 }
  }

  fun of(spots: List<PlayCall.Spot>, play: Play, defense: Boolean): Art {
    val strokes = ArrayList<Stroke>()
    val zones = ArrayList<Zone>()
    val key = key(play)
    val runner = if (play.run) carrier(play) else null
    for ((place, chain) in play.chains.withIndex()) {
      val p = spots.getOrNull(place) ?: continue
      val x = p.x.toFloat()
      val y = p.y.toFloat()
      val ink = if (place == key) Ink.RED else Ink.WHITE
      if (defense) {
        defenseArt(chain, place, x, y, strokes, zones)
        continue
      }
      if (place == runner) {
        strokes += run(chain, x, y)
        continue
      }
      val legs = chain.filter { it.op == 0x12 }
      if (legs.isNotEmpty()) {
        strokes += Stroke(route(legs, x, y), ink, arrow = true)
        continue
      }
      /* motion before the snap (op 0x1A, first): his arrow, out to his side, in place of his block */
      if (chain.firstOrNull()?.op == 0x1A) {
        val side = if (x >= 0f) 1f else -1f
        strokes += Stroke(listOf(x to y, x + side * 3f * FT to y - 1.5f * FT, x + side * MOTION to y - 1.5f * FT), Ink.WHITE, arrow = true)
        continue
      }
      val blocks = chain.filter { it.op == 0x11 }
      if (blocks.isNotEmpty()) strokes += block(p, blocks, x, y, play.run)
    }
    return Art(strokes, zones, key)
  }

  /** A route's points from (x, y): its legs, the last at most [LAST_LEG]. */
  fun route(legs: List<Node>, x0: Float, y0: Float): List<Pair<Float, Float>> {
    val pts = arrayListOf(x0 to y0)
    var x = x0
    var y = y0
    /* in: toward the ball; a back right behind it runs his outs to the right, as the game's */
    val inside = if (x0 >= 0f) -1f else 1f
    for ((i, n) in legs.withIndex()) {
      var len = ((n.v ushr 24) - 0x40) * FT
      if (i == legs.size - 1) len = len.coerceAtMost(LAST_LEG)
      val (dx, dy) = when (n.v and 0xF) {
        0, 10 -> 0f to len
        1 -> diagonal(30f, inside, len)
        2 -> diagonal(45f, inside, len)
        3 -> diagonal(60f, inside, len)
        6 -> diagonal(45f, -inside, len)
        4 -> inside * len to 0f
        5 -> -inside * len to 0f
        9 -> {
          /* the backs' swing: right as the cards draw it unless its length is above 0 (the game's 0x182384), a curve */
          val dx = (if (len > 0f) -1f else 1f) * 8f * FT
          pts += x + dx * 0.5f to y - 1f * FT
          dx to 2f * FT
        }
        7, 11 -> inside * 2f * FT to -4f * FT
        8 -> inside * 4f * FT to -2f * FT
        else -> continue
      }
      x += dx
      y += dy
      pts += x to y
    }
    return pts
  }

  private fun diagonal(deg: Float, side: Float, len: Float): Pair<Float, Float> {
    val a = Math.toRadians(deg.toDouble())
    return side * len * sin(a).toFloat() to len * cos(a).toFloat()
  }

  /**
   * The carrier's run, red, to its target (op 0x15: (byte 3 - 0x80) feet
   * across, mirrored as the cards draw x, (byte 2 - 0x40) feet from the
   * line); without one, to his hole at the line (op 0x16).
   */
  private fun run(chain: List<Node>, x: Float, y: Float): Stroke {
    val to = chain.lastOrNull { it.op == 0x15 }
    if (to != null) return Stroke(listOf(x to y, -(to.byte(3) - 0x80) * FT to (to.byte(2) - 0x40) * FT), Ink.RED, arrow = true)
    val hole = chain.firstOrNull { it.op == 0x16 }?.let { it.v and 0xF }
    return Stroke(listOf(x to y, (if (hole == null) x else holeX(hole)) to 0f), Ink.RED, arrow = true)
  }

  /** A hole's place across: 0 and 1 the A gaps, 2 and 3 the B gaps, ... even to the right. */
  fun holeX(hole: Int): Float = (if (hole % 2 == 0) 1f else -1f) * (HALF_GAP + 2f * HALF_GAP * (hole / 2))

  /**
   * A block (op 0x11: its type in bits 0-4, (byte 3 - 0x80) feet across,
   * mirrored as the cards draw x): a pass set (type 1) behind the line on a
   * pass, grey arrows up on a run (a draw); else a T ahead of him toward his
   * man, a pull (more than 10 ft across) along the line to its T; grey for
   * the line, white for others.
   */
  private fun block(p: PlayCall.Spot, blocks: List<Node>, x: Float, y: Float, run: Boolean): Stroke {
    val ink = if (p.slot in 1..5) Ink.GREY else Ink.WHITE
    if (blocks.any { (it.v and 0x1F) == 1 }) {
      return if (run) Stroke(listOf(x to y + 0.9f * HALF_GAP, x to y + 2.4f * HALF_GAP), Ink.GREY, arrow = true)
      else Stroke(listOf(x to y - 2.2f * HALF_GAP, x to y - 1.2f * HALF_GAP), Ink.GREY, arrow = true)
    }
    val last = blocks.last()
    val dx = -(last.byte(3) - 0x80) * FT
    if (!run) return Stroke(listOf(x to y - 2.2f * HALF_GAP, x to y - 1.2f * HALF_GAP), Ink.GREY, arrow = true)
    val line = p.slot in 1..5
    return when {
      /* a lineman pulling: along the line to his T */
      line && kotlin.math.abs(dx) > 10f * FT -> Stroke(listOf(x to y + 0.6f * HALF_GAP, x + dx to y + 0.6f * HALF_GAP), ink, bar = true)
      /* a back leading: a short arrow toward his man */
      !line && p.slot !in 6..8 && p.y < -100 -> Stroke(listOf(x to y, x + dx * 0.3f to y + 2f * HALF_GAP), ink, arrow = true)
      else -> Stroke(listOf(x to y + 0.9f * HALF_GAP, x + dx * 0.5f to y + 2.4f * HALF_GAP), ink, bar = true)
    }
  }

  private fun defenseArt(chain: List<Node>, place: Int, x: Float, y: Float, strokes: MutableList<Stroke>, zones: MutableList<Zone>) {
    for (n in chain) when (n.op) {
      0x0D -> {
        /* across mirrored as the cards draw x; deep from the defender's own depth */
        val zx = -(n.byte(3) - 0x80) * FT
        val zy = y + (n.byte(2) - 0x40) * FT
        zones += Zone(zx, zy, ZONE_HALF, ZONE_HALF * 0.72f, place)
        strokes += Stroke(listOf(x to y, zx to zy), Ink.WHITE)
      }
      0x0E -> strokes += Stroke(listOf(x to y, x to y + 2f * 3f * FT), Ink.WHITE)
      0x0B -> {
        /* the lane mirrored as the cards draw x; the arrow ends behind the line, a blitzer's further */
        val lane = (n.v ushr 27) and 0x1F
        strokes += Stroke(listOf(x to y, -(lane - 8) * HALF_GAP to -(5f * FT + 0.5f * y.coerceAtLeast(0f))), Ink.WHITE, arrow = true)
      }
    }
  }
}
