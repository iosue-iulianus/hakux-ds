package com.rfandango.haku_x.ds.nfl2k5

import com.rfandango.haku_x.ds.nfl2k5.PlayCall.Button
import com.rfandango.haku_x.ds.nfl2k5.PlayCall.Spot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Which receiver each button throws to (rule NFL-10), against the game's
 * own play art on the Duo (the owner's screens, Nov 28): the record names
 * five receivers; A the halfback, L the leftmost of the rest, B the
 * rightmost, X and Y between, X the left one. Positions as drawn (cm, the
 * formations' real values).
 */
class FormationButtonsTest {
  private fun record(vararg slots: Int) = ByteArray(0xB4).also { r -> slots.forEachIndexed { i, s -> r[8 + i] = s.toByte() } }

  /** The line and the quarterback, the same in all three. */
  private val core = listOf(
    Spot(0, -5, -185), Spot(1, 304, 0), Spot(2, -304, 0), Spot(3, 0, 0), Spot(4, 152, 0), Spot(5, -152, 0),
  )

  @Test
  fun iPro() {
    // the game: L the split end (left), Y the tight end, B the flanker (right), X the fullback, A the halfback
    val spots = core + listOf(
      Spot(6, 457, 0), Spot(7, -1371, 0), Spot(8, 1371, -219), Spot(9, 0, -502), Spot(10, 0, -731),
    )
    val b = PlayCall.receiverButtons(record(10, 7, 9, 6, 8), spots)
    assertEquals(mapOf(10 to Button.A, 7 to Button.L, 9 to Button.X, 6 to Button.Y, 8 to Button.B), b)
  }

  @Test
  fun trips() {
    // the game: L the left wideout, X the outer and Y the inner left slot, B the right wideout
    val spots = core + listOf(
      Spot(6, -1371, 0), Spot(7, -822, -219), Spot(8, 1371, 0), Spot(9, -1097, -219), Spot(10, 0, -632),
    )
    val b = PlayCall.receiverButtons(record(10, 6, 7, 9, 8), spots)
    assertEquals(mapOf(10 to Button.A, 6 to Button.L, 9 to Button.X, 7 to Button.Y, 8 to Button.B), b)
  }

  @Test
  fun aceTrips() {
    // the game: L the left tight end, X the right tight end, Y the slot, B the right wideout
    val spots = core + listOf(
      Spot(6, -457, 0), Spot(7, 822, -219), Spot(8, 1371, -219), Spot(9, 457, 0), Spot(10, 0, -632),
    )
    val b = PlayCall.receiverButtons(record(10, 7, 6, 8, 9), spots)
    assertEquals(mapOf(10 to Button.A, 6 to Button.L, 9 to Button.X, 7 to Button.Y, 8 to Button.B), b)
  }

  @Test
  fun theDefenseHasNone() {
    assertTrue(PlayCall.receiverButtons(record(0xFF, 0xFF, 0xFF, 0xFF, 0xFF), core).isEmpty())
  }
}
