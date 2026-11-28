package com.rfandango.haku_x.ds.nfl2k5

import com.rfandango.haku_x.ds.nfl2k5.PlayCall.Button
import com.rfandango.haku_x.ds.nfl2k5.PlayCall.Spot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Which receiver each button throws to (rule NFL-10): a formation record's
 * +8..+0xC name the receivers for A, B, X, Y and L by their place among its
 * eleven players. Each case is a formation as its record holds it (players
 * in the record's order, positions as drawn, in cm), and the buttons where
 * the game's own play art puts them (PC, Nov 28, 2026: every offensive
 * formation of a playbook checked, these the telling ones). Records built
 * here, none of the game's.
 */
class FormationButtonsTest {
  /** A receiver in the record: its slot id and where it is drawn. */
  private data class P(val slot: Int, val x: Int, val y: Int)

  /**
   * A 0xB4-byte formation record: the quarterback at place 0, the line at 1
   * to 5, [others] at 6 to 10; [abxyl] the places named for A, B, X, Y, L.
   */
  private fun record(others: List<P>, abxyl: List<Int>, qbY: Int = -185): ByteArray {
    val players = listOf(P(0, -5, qbY)) +
      listOf(304, -304, 0, 152, -152).mapIndexed { i, x -> P(i + 1, x, 0) } + others
    val b = ByteArray(0xB4)
    abxyl.forEachIndexed { i, place -> b[8 + i] = place.toByte() }
    players.forEachIndexed { i, p ->
      val o = 0x1A + 14 * i
      b[o + 1] = ((p.slot shl 4) or 3).toByte()
      for (v in 0 until 3) { /* the record's x has the drawn one's sign turned; three variants alike */
        put16(b, o + 2 + 2 * v, -p.x)
        put16(b, o + 8 + 2 * v, p.y)
      }
    }
    return b
  }

  private fun put16(b: ByteArray, o: Int, v: Int) {
    b[o] = v.toByte()
    b[o + 1] = (v shr 8).toByte()
  }

  /** The buttons as drawn: each button at its receiver's place on the card. */
  private fun drawn(record: ByteArray): Map<Button, Pair<Int, Int>> =
    PlayCall.formationSpots(record)!!.filter { it.button != null }.associate { it.button!! to (it.x to it.y) }

  private fun assertButtons(record: ByteArray, vararg expected: Pair<Button, Pair<Int, Int>>) =
    assertEquals(expected.toMap(), drawn(record))

  @Test
  fun iPro() {
    // the game: L the split end, X the fullback, A the halfback, Y the tight end, B the flanker
    val r = record(listOf(P(6, 457, 0), P(8, 1371, -219), P(7, -1371, 0), P(9, 0, -502), P(10, 0, -731)), listOf(10, 7, 9, 6, 8))
    assertButtons(
      r, Button.L to (-1371 to 0), Button.X to (0 to -502), Button.A to (0 to -731), Button.Y to (457 to 0),
      Button.B to (1371 to -219),
    )
  }

  @Test
  fun iTwinsTheTightEndIsB() {
    // the game: B the tight end on the line, Y the fullback behind the quarterback
    val r = record(listOf(P(6, 457, 0), P(8, -822, -219), P(7, -1371, 0), P(9, 0, -502), P(10, 0, -731)), listOf(10, 6, 7, 9, 8))
    assertButtons(
      r, Button.L to (-1371 to 0), Button.X to (-822 to -219), Button.A to (0 to -731), Button.Y to (0 to -502),
      Button.B to (457 to 0),
    )
  }

  @Test
  fun trips() {
    // the game: L the left wideout, X the outer and Y the inner left slot, B the right wideout
    val r = record(listOf(P(8, 1371, 0), P(9, -1097, -219), P(6, -1371, 0), P(7, -822, -219), P(10, 0, -632)), listOf(10, 6, 7, 9, 8))
    assertButtons(
      r, Button.L to (-1371 to 0), Button.X to (-1097 to -219), Button.Y to (-822 to -219), Button.A to (0 to -632),
      Button.B to (1371 to 0),
    )
  }

  @Test
  fun aceTrips() {
    // the game: L the left tight end, X the right tight end, Y the slot, B the right wideout
    val r = record(listOf(P(9, 457, 0), P(8, 1371, -219), P(7, 822, -219), P(6, -457, 0), P(10, 0, -632)), listOf(10, 7, 6, 8, 9))
    assertButtons(
      r, Button.L to (-457 to 0), Button.X to (457 to 0), Button.A to (0 to -632), Button.Y to (822 to -219),
      Button.B to (1371 to -219),
    )
  }

  @Test
  fun baseBunch() {
    // the bunch on the right: X the back one inside, Y the point on the line, B the back one outside
    val r = record(listOf(P(8, 762, 0), P(9, 914, -219), P(6, -1371, 0), P(7, 610, -219), P(10, 0, -632)), listOf(10, 7, 9, 6, 8))
    assertButtons(
      r, Button.L to (-1371 to 0), Button.A to (0 to -632), Button.X to (610 to -219), Button.Y to (762 to 0),
      Button.B to (914 to -219),
    )
  }

  @Test
  fun splitBacksTheRightOneIsA() {
    // Split Jokers: two backs side by side, A the right one, X the left
    val r = record(listOf(P(8, 457, 0), P(7, 1371, -219), P(6, -457, 0), P(9, 250, -502), P(10, -250, -502)), listOf(9, 7, 10, 6, 8))
    assertButtons(
      r, Button.L to (-457 to 0), Button.X to (-250 to -502), Button.A to (250 to -502), Button.Y to (457 to 0),
      Button.B to (1371 to -219),
    )
  }

  @Test
  fun gunPairSlotLeftBIsOnTheLeft() {
    // the game: B the left slot (not the rightmost receiver), A the tight end, X the back, Y the right slot
    val r = record(
      listOf(P(6, 457, 0), P(8, -822, -219), P(7, -1371, 0), P(9, 610, -219), P(10, -250, -502)), listOf(6, 7, 10, 9, 8),
      qbY = -482,
    )
    assertButtons(
      r, Button.L to (-1371 to 0), Button.B to (-822 to -219), Button.X to (-250 to -502), Button.A to (457 to 0),
      Button.Y to (610 to -219),
    )
  }

  @Test
  fun emptyBackfieldAIsASlot() {
    // Gun: Base Open: no back; slot 10 is the left wideout (L), A the right slot
    val r = record(
      listOf(P(6, -457, 0), P(7, 822, -219), P(8, 1371, 0), P(9, 457, -219), P(10, -1371, -219)), listOf(9, 8, 6, 7, 10),
      qbY = -482,
    )
    assertButtons(
      r, Button.L to (-1371 to -219), Button.X to (-457 to 0), Button.A to (457 to -219), Button.Y to (822 to -219),
      Button.B to (1371 to 0),
    )
  }

  @Test
  fun doublesHFlex() {
    // no back: A the right slot, B the right wideout (slot 10)
    val r = record(listOf(P(6, 457, 0), P(8, 822, -219), P(7, -1371, 0), P(9, -822, -219), P(10, 1371, -219)), listOf(7, 10, 9, 6, 8))
    assertButtons(
      r, Button.L to (-1371 to 0), Button.X to (-822 to -219), Button.Y to (457 to 0), Button.A to (822 to -219),
      Button.B to (1371 to -219),
    )
  }

  @Test
  fun aceTripsOpenKeepsSlotEleven() {
    // a slot id of 11 (the reader once dropped such formations whole): A that player
    val r = record(listOf(P(9, 457, 0), P(10, 1371, -219), P(11, 822, -219), P(6, -457, 0), P(7, -1371, -219)), listOf(8, 7, 9, 6, 10))
    val spots = PlayCall.formationSpots(r)
    assertNotNull(spots)
    assertEquals(11, spots!!.size)
    assertTrue(spots.any { it.slot == 11 && it.button == Button.A })
    assertButtons(
      r, Button.L to (-1371 to -219), Button.X to (-457 to 0), Button.Y to (457 to 0), Button.A to (822 to -219),
      Button.B to (1371 to -219),
    )
  }

  @Test
  fun theDefenseHasNone() {
    val r = record(listOf(P(6, 0, 300), P(7, 640, 1097), P(8, -640, 1188), P(9, 1371, 365), P(10, -1371, 365)), List(5) { 0xFF })
    assertTrue(PlayCall.receiverButtons(r).isEmpty())
    assertEquals(11, PlayCall.formationSpots(r)!!.count { it.button == null })
  }

  @Test
  fun aBadListGivesNoButtons() {
    val others = listOf(P(6, 457, 0), P(7, -1371, 0), P(8, 1371, -219), P(9, 0, -502), P(10, 0, -731))
    assertTrue("a place named twice", PlayCall.receiverButtons(record(others, listOf(10, 7, 9, 9, 8))).isEmpty())
    assertTrue("a place past the eleven", PlayCall.receiverButtons(record(others, listOf(11, 7, 9, 6, 8))).isEmpty())
  }

  @Test
  fun notAFormationRecord() {
    val r = record(listOf(P(6, 457, 0), P(7, -1371, 0), P(8, 1371, -219), P(9, 0, -502), P(10, 0, -731)), listOf(10, 7, 9, 6, 8))
    r[0x1A + 14 * 4] = 1 /* a player's first byte, always 0 in the game's records */
    assertNull(PlayCall.formationSpots(r))
    assertNull(PlayCall.formationSpots(ByteArray(0x40)))
  }

  @Test
  fun theDrawnSpotsKeepTheRecordsOrder() {
    val r = record(listOf(P(6, 457, 0), P(8, 1371, -219), P(7, -1371, 0), P(9, 0, -502), P(10, 0, -731)), listOf(10, 7, 9, 6, 8))
    val spots = PlayCall.formationSpots(r)!!
    assertEquals(listOf(0, 1, 2, 3, 4, 5, 6, 8, 7, 9, 10), spots.map { it.slot })
    assertEquals(Spot(0, -5, -185), spots[0])
  }
}
