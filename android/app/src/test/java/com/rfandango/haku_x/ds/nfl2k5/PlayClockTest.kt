package com.rfandango.haku_x.ds.nfl2k5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The play clock's last five seconds as heartbeats (NFL-26). */
class PlayClockTest {
  @Test
  fun theSecondAsTheGameShowsIt() {
    /* PC, Dec 1, 2026: six paused captures against the scorebug */
    assertEquals(22, PlayClock.shown(21.21f))
    assertEquals(18, PlayClock.shown(17.34f))
    assertEquals(13, PlayClock.shown(12.53f))
    assertEquals(8, PlayClock.shown(7.62f))
    assertEquals(4, PlayClock.shown(3.0f))
    assertEquals(1, PlayClock.shown(0.08f))
    assertEquals(0, PlayClock.shown(0f))
  }

  /** A countdown read ten times a second, from [from] to the flag. */
  private fun countdown(w: PlayClock.Watch, from: Float = 7f, offense: Boolean = true, paused: Boolean = false): List<Int> {
    val beats = ArrayList<Int>()
    var t = from
    while (t >= 0f) {
      w.update(t, offense, paused)?.let { beats += it }
      t -= 0.1f
    }
    w.update(0f, offense, paused)?.let { beats += it }
    return beats
  }

  @Test
  fun eachOfTheLastFiveSecondsBeatsOnce() {
    assertEquals(listOf(5, 4, 3, 2, 1), countdown(PlayClock.Watch()))
  }

  @Test
  fun neverOnDefenseNorPaused() {
    assertEquals(emptyList<Int>(), countdown(PlayClock.Watch(), offense = false))
    assertEquals(emptyList<Int>(), countdown(PlayClock.Watch(), paused = true))
  }

  @Test
  fun neverWhenTheClockStandsStill() {
    val w = PlayClock.Watch()
    assertNull(w.update(4.5f, true, false))
    assertNull(w.update(4.5f, true, false))
    assertNull(w.update(4.5f, true, false))
  }

  @Test
  fun aNewPlaysClockStartsAfresh() {
    val w = PlayClock.Watch()
    assertEquals(listOf(5, 4, 3, 2, 1), countdown(w))
    w.update(25f, true, false) /* set again for the next play */
    assertEquals(listOf(5, 4, 3, 2, 1), countdown(w))
  }

  @Test
  fun aSnapMidwayStopsTheBeats() {
    /* the ball snapped at :03: the clock stands still after, nothing more */
    val w = PlayClock.Watch()
    val beats = ArrayList<Int>()
    var t = 6f
    while (t > 2.5f) {
      w.update(t, true, false)?.let { beats += it }
      t -= 0.1f
    }
    repeat(20) { w.update(2.5f, true, false)?.let { beats += it } }
    assertEquals(listOf(5, 4, 3), beats)
  }

  @Test
  fun theBorderThumpsTwiceAndFades() {
    assertEquals(0f, PlayClock.pulse(-1), 0f)
    assertEquals(1f, PlayClock.pulse(40), 0.001f) /* the lub's peak */
    val dip = PlayClock.pulse(215)
    val dub = PlayClock.pulse(260)
    assertTrue("the dub rises again after the lub fades ($dip, $dub)", dub > dip)
    assertTrue(dub < 1f)
    assertTrue(PlayClock.pulse(600) < 0.2f)
    assertEquals(0f, PlayClock.pulse(PlayClock.BEAT_MS), 0f)
  }

  @Test
  fun theGlowFadesSmoothlyWithNoSteps() {
    /* the owner, Dec 1, 2026: less banding than four bands */
    assertEquals(1f, PlayClock.falloff(0f), 0f)
    assertEquals(0f, PlayClock.falloff(1f), 0f)
    var last = 1f
    for (k in 1..100) {
      val v = PlayClock.falloff(k / 100f)
      assertTrue("falls at every step", v <= last)
      assertTrue("no step bigger than 2 %", last - v < 0.02f)
      last = v
    }
  }
}
