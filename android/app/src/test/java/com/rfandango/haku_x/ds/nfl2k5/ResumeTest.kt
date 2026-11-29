package com.rfandango.haku_x.ds.nfl2k5

import com.rfandango.haku_x.ds.Pad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** RESUME's presses (rule NFL-21): B, then Start, in turn, while the game stays paused. */
class ResumeTest {
  @Test
  fun nothingUntilTapped() {
    assertEquals(0, Resume().step(paused = true, now = 0))
  }

  @Test
  fun atStartsMenuOneBResumes() {
    val r = Resume()
    r.start()
    assertEquals(Pad.B, r.step(true, 0))
    assertEquals(0, r.step(true, 300)) /* the game has a moment to answer */
    assertEquals(0, r.step(false, 800)) /* it ran again: done */
    assertFalse(r.active)
  }

  @Test
  fun inAReplayStartThenB() {
    /* a replay: B does nothing, Start closes it to the menu, then B resumes */
    val r = Resume()
    r.start()
    assertEquals(Pad.B, r.step(true, 0))
    assertEquals(Pad.START, r.step(true, Resume.GAP))
    assertEquals(Pad.B, r.step(true, 2 * Resume.GAP))
    assertEquals(0, r.step(false, 3 * Resume.GAP))
  }

  @Test
  fun neverMoreThanSixPresses() {
    val r = Resume()
    r.start()
    val presses = (0 until 20).map { r.step(true, it * Resume.GAP) }.filter { it != 0 }
    assertEquals(listOf(Pad.B, Pad.START, Pad.B, Pad.START, Pad.B, Pad.START), presses)
    assertFalse(r.active)
  }

  @Test
  fun aNewTapStartsAgain() {
    val r = Resume()
    r.start()
    repeat(10) { r.step(true, it * Resume.GAP) }
    r.start()
    assertTrue(r.active)
    assertEquals(Pad.B, r.step(true, 100 * Resume.GAP))
  }
}
