package com.rfandango.haku_x.ds.nfl2k5

import com.rfandango.haku_x.ds.nfl2k5.PlayArt.FT
import com.rfandango.haku_x.ds.nfl2k5.PlayArt.Ink
import com.rfandango.haku_x.ds.nfl2k5.PlayArt.Node
import com.rfandango.haku_x.ds.nfl2k5.PlayCall.Spot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A play's art (routes, blocks, the run, zones, rushes, man marks) from its
 * instructions, as the game's play-call cards draw them (checked on the PC
 * harness against the game's own cards, Nov 28, 2026). Plays built here.
 */
class PlayArtTest {
  /** A route leg: type, length in feet. */
  private fun leg(type: Int, feet: Int) = Node(0x12, 0, ((feet + 0x40) shl 24) or (0xF shl 20) or type)
  private val start = Node(0x01, 0, 0x80400301.toInt())
  /** A drive block (type 0), straight ahead. */
  private val block = Node(0x11, 2, 0x80434020.toInt())

  /** I Pro's eleven: QB, the line, then Y (457, 0), B (1371, -219), L (-1371, 0), X (0, -502), A (0, -731). */
  private val iPro = listOf(
    Spot(0, -5, -185), Spot(1, 304, 0), Spot(2, -304, 0), Spot(3, 0, 0), Spot(4, 152, 0), Spot(5, -152, 0),
    Spot(6, 457, 0), Spot(8, 1371, -219), Spot(7, -1371, 0), Spot(9, 0, -502), Spot(10, 0, -731),
  )

  private fun play(run: Boolean = false, chains: Map<Int, List<Node>>) =
    PlayArt.Play("Test", if (run) 0x8000 else 0x2200, (0 until 11).map { chains[it] ?: listOf(start) })

  private fun near(a: Pair<Float, Float>, x: Float, y: Float) =
    assertTrue("$a near ($x, $y)", kotlin.math.abs(a.first - x) < 1f && kotlin.math.abs(a.second - y) < 1f)

  @Test
  fun aRouteUpThenOutAndItsLastLegCapped() {
    // the flanker on the right: 10 ft up, then out 30 ft, drawn 18 ft (the game's cards cap a last leg)
    val pts = PlayArt.route(listOf(leg(0, 10), leg(5, 30)), 1371f, -219f)
    near(pts[1], 1371f, -219f + 10 * FT)
    near(pts[2], 1371f + PlayArt.LAST_LEG, -219f + 10 * FT)
  }

  @Test
  fun inIsTowardTheBallOnEitherSide() {
    val left = PlayArt.route(listOf(leg(4, 5)), -1371f, 0f)
    val right = PlayArt.route(listOf(leg(4, 5)), 1371f, 0f)
    assertTrue(left[1].first > -1371f)
    assertTrue(right[1].first < 1371f)
    // a back right behind the ball runs his outs to the right, as the game's
    assertTrue(PlayArt.route(listOf(leg(5, 5)), 0f, -731f)[1].first > 0f)
  }

  @Test
  fun diagonalsAtTheirAngles() {
    val pts = PlayArt.route(listOf(leg(2, 10)), -1371f, 0f)
    val (dx, dy) = pts[1].first + 1371f to pts[1].second
    assertEquals(1f, dx / dy, 0.01f) // 45 degrees, in
    val out = PlayArt.route(listOf(leg(6, 10)), -1371f, 0f)
    assertTrue(out[1].first < -1371f) // 6: 45 degrees out
  }

  @Test
  fun theKeyReceiverIsRed() {
    // the quarterback's pass (op 0x06): field 1 + 5 the key's place (90 Z Speed Under: 0x00051422, the flanker, place 7)
    val qb = listOf(start, Node(0x03, 0, 0), Node(0x06, 2, 0x00051422))
    val p = play(chains = mapOf(0 to qb, 7 to listOf(start, leg(0, 10), leg(3, 15)), 6 to listOf(start, leg(0, 8))))
    assertEquals(7, PlayArt.key(p))
    val art = PlayArt.of(iPro, p, defense = false)
    assertEquals(Ink.RED, art.strokes.single { it.points[0] == 1371f to -219f }.ink)
    assertEquals(Ink.WHITE, art.strokes.single { it.points[0] == 457f to 0f }.ink)
  }

  @Test
  fun aFlippedPlaysKeyPlayerIsTheOneTheGameSwapsIn() {
    // NFL-15: the pass to the flanker (place 7); flipped, the game names the player at his mirror partner's place
    // (I Pro's places 7 and 8: flip-flipped, the game's Glenn 83 for Johnson 19)
    val qb = listOf(start, Node(0x03, 0, 0), Node(0x06, 2, 0x00051422))
    val none = List(11) { 0x01B11013 } /* every code's bits 20-23 0xB: no stand-in of the play's own */
    val p = play(chains = mapOf(0 to qb)).copy(codes = none)
    assertEquals(7, PlayArt.keyPlace(p, iPro, flipped = false))
    assertEquals(8, PlayArt.keyPlace(p, iPro, flipped = true))
    // the play's own stand-in comes first
    val own = p.copy(codes = none.toMutableList().also { it[7] = 0x01911013 })
    assertEquals(9, PlayArt.keyPlace(own, iPro, flipped = true))
    // a player with no partner (0xB) stays himself, as does a key with no formation read
    val alone = iPro.toMutableList().also { it[7] = it[7].copy(slot = 0xB) }
    assertEquals(7, PlayArt.keyPlace(p, alone, flipped = true))
    assertEquals(7, PlayArt.keyPlace(p, null, flipped = true))
    // the tight end (place 6) is his own partner: a pass to him names him flipped too
    val te = play(chains = mapOf(0 to listOf(start, Node(0x03, 0, 0), Node(0x06, 2, 0x00051412)))).copy(codes = none)
    assertEquals(6, PlayArt.keyPlace(te, iPro, flipped = true))
  }

  @Test
  fun aRunsCarrierToHisTargetInRed() {
    // Strong Iso: the handoff (op 0x13) to place 10, his run to 3 ft short of the line (op 0x15: 0x803D849F)
    val qb = listOf(start, Node(0x03, 0, 0), Node(0x13, 2, 0x0A))
    val a = listOf(start, Node(0x16, 0, 0x60000000), Node(0x15, 2, 0x803D849F.toInt()))
    val p = play(run = true, chains = mapOf(0 to qb, 10 to a, 1 to listOf(start, block), 9 to listOf(start, block)))
    assertEquals(10, PlayArt.key(p))
    val art = PlayArt.of(iPro, p, defense = false)
    val run = art.strokes.single { it.ink == Ink.RED }
    near(run.points.last(), 0f, -3 * FT)
    assertTrue(run.arrow)
    // on a run, the line's blocks are grey T's; the fullback leads with a short white arrow
    assertEquals(Ink.GREY, art.strokes.single { it.points[0].first == 304f }.ink)
    assertTrue(art.strokes.single { it.points[0].first == 304f }.bar)
    val lead = art.strokes.single { it.points[0] == 0f to -502f }
    assertEquals(Ink.WHITE, lead.ink)
    assertTrue(lead.arrow && !lead.bar)
  }

  @Test
  fun aPullAlongTheLineToItsT() {
    // Strong Sweep's tackle: 0x6843800C, 24 ft across (to the right as drawn)
    val p = play(run = true, chains = mapOf(5 to listOf(start, Node(0x11, 2, 0x6843800C))))
    val s = PlayArt.of(iPro, p, defense = false).strokes.single()
    assertTrue(s.bar)
    assertEquals(-152f + 24 * FT, s.points.last().first, 1f)
    assertEquals(s.points[0].second, s.points.last().second, 0.01f)
  }

  @Test
  fun aDrawsLineArrowsUp() {
    // Weak Draw: a pass set (type 1) then a block: grey arrows up, no T
    val p = play(run = true, chains = mapOf(1 to listOf(start, Node(0x11, 0, 0x803D5361.toInt()), Node(0x11, 2, 0x80464020.toInt()))))
    val s = PlayArt.of(iPro, p, defense = false).strokes.single()
    assertTrue(s.arrow && !s.bar)
    assertTrue("ahead of the line", s.points.last().second > s.points[0].second)
  }

  @Test
  fun motionAndTheBacksSwing() {
    // Weak Dive's fullback: motion (op 0x1A) out to his side; 50 Z Comeback's back: a swing (length -15) to the right
    val motion = play(run = true, chains = mapOf(9 to listOf(Node(0x1A, 0, 0x80400327.toInt()), start, block)))
    val m = PlayArt.of(iPro, motion, defense = false).strokes.single()
    assertTrue(m.arrow)
    assertTrue(m.points.last().first > 0f) // the fullback at x 0: to the right
    val swing = PlayArt.route(listOf(leg(9, -15)), -250f, -502f)
    assertTrue(swing.last().first > -250f)
  }

  @Test
  fun aPassSetForTheLine() {
    val p = play(chains = mapOf(1 to listOf(start, block)))
    val s = PlayArt.of(iPro, p, defense = false).strokes.single()
    assertEquals(Ink.GREY, s.ink)
    assertTrue("behind the line", s.points.all { it.second < 0f })
  }

  /** The 4-3's eleven, as the cards draw them. */
  private val fourThree = listOf(
    Spot(1, 365, 0), Spot(0, -365, 0), Spot(3, 150, 0), Spot(2, -150, 0), Spot(6, 402, 365), Spot(5, 0, 457),
    Spot(4, -402, 365), Spot(8, 640, 1188), Spot(7, -640, 1097), Spot(10, 1371, 365), Spot(9, -1371, 365),
  )

  @Test
  fun zonesAcrossMirroredAndFromTheDefendersDepth() {
    // Spear 3's right outside linebacker (place 4): 0xA15205A9, 33 ft across, 18 ft deeper than him
    val p = play(chains = mapOf(4 to listOf(Node(0x1B, 0, 0x80400000.toInt()), Node(0x0D, 2, 0xA15205A9.toInt()))))
    val art = PlayArt.of(fourThree, p, defense = true)
    val z = art.zones.single()
    assertEquals(-33 * FT, z.x, 0.5f)
    assertEquals(365f + 18 * FT, z.y, 0.5f)
    assertEquals(PlayArt.ZONE_HALF, z.rx, 0.01f)
    near(art.strokes.single().points.last(), z.x, z.y) // his line to its centre
  }

  @Test
  fun aBlitzAndManMarks() {
    // Force Fire 0's linebacker (place 4): a rush in lane 15, mirrored to the left of the ball; a corner in man
    val p = play(chains = mapOf(
      4 to listOf(Node(0x1B, 0, 0), Node(0x0B, 2, 0x78000002)),
      9 to listOf(Node(0x1B, 0, 0), Node(0x0E, 2, 0x00000490)),
    ))
    val art = PlayArt.of(fourThree, p, defense = true)
    val rush = art.strokes.single { it.arrow }
    assertTrue(rush.points.last().first < 0f)
    assertTrue("behind the line", rush.points.last().second < 0f)
    val man = art.strokes.single { !it.arrow }
    assertTrue("a mark up from the corner", man.points.last().second > man.points[0].second)
    assertTrue(art.zones.isEmpty())
  }

  @Test
  fun nothingWithoutInstructions() {
    val p = play(chains = emptyMap())
    val art = PlayArt.of(iPro, p, defense = false)
    assertTrue(art.strokes.isEmpty())
    assertNull(art.key)
  }
}
