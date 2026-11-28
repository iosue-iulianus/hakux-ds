package com.rfandango.haku_x.ds.nfl2k5

import com.rfandango.haku_x.ds.nfl2k5.PlayCall.Button
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Which receiver each button throws to (rule NFL-10), from a formation
 * record's +8..+0xC, against the game's own play art: the two formations
 * checked on the Duo (the owner's Trips screen, Nov 28; the 90 Hitches
 * capture for I Pro).
 */
class FormationButtonsTest {
  private fun record(vararg slots: Int) = ByteArray(0xB4).also { r -> slots.forEachIndexed { i, s -> r[8 + i] = s.toByte() } }

  @Test
  fun trips() {
    // the game: L the left wideout (slot 6), B the right one (slot 8), X and Y the slots, A the halfback
    val b = PlayCall.receiverButtons(record(10, 6, 7, 9, 8))
    assertEquals(mapOf(10 to Button.A, 6 to Button.L, 7 to Button.X, 9 to Button.Y, 8 to Button.B), b)
  }

  @Test
  fun iPro() {
    // the game: L the split end (slot 7), B the flanker (slot 8), X the fullback, Y the tight end
    val b = PlayCall.receiverButtons(record(10, 7, 9, 6, 8))
    assertEquals(mapOf(10 to Button.A, 7 to Button.L, 9 to Button.X, 6 to Button.Y, 8 to Button.B), b)
  }

  @Test
  fun theDefenseHasNone() {
    val b = PlayCall.receiverButtons(record(0xFF, 0xFF, 0xFF, 0xFF, 0xFF))
    assertEquals(setOf(0xFF), b.keys)
  }
}
