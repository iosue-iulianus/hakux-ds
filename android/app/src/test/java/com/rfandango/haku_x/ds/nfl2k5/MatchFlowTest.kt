package com.rfandango.haku_x.ds.nfl2k5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** PageFlow in a game (rules NFL-20, NFL-23): the pause page, the break pages, black during the play. */
class MatchFlowTest {
  private val side = Match.Side("NE", 3, 3, Match.Stats(4, 69, 3, 1, 2, 1, 10))
  private val match = Match(1, 168f, 4, side, side.copy(code = "OAK", score = 0), 1, 1, 10, false, "OAK 19")
  private val call = PlayCall.State(
    team = 0, screen = PlayCall.Screen.FORMATIONS, page = 0, pages = 1, depth = 0, sub = 0, subs = 1,
    formation = null, items = listOf("I Pro"), spots = null,
  )

  @Test
  fun pausedInAGameThePausePageAtOnce() {
    val f = PageFlow()
    f.show(call, null, true, 0, match)
    assertEquals(PageFlow.Show.Pause(match), f.show(null, null, true, 10, match, paused = true))
  }

  @Test
  fun afterThePauseNoHeldPage() {
    val f = PageFlow()
    f.show(call, null, true, 0, match)
    f.show(null, null, true, 10, match, paused = true)
    /* resumed into the play (no screen up): black at once, not the play-call page from before the pause */
    assertEquals(PageFlow.Show.Black, f.show(null, null, true, 20, match))
    assertEquals(PageFlow.Show.Call(call, held = false), f.show(call, null, true, 30, match))
  }

  @Test
  fun pausedInPracticeStaysAsBefore() {
    val f = PageFlow()
    f.show(call, null, true, 0, null)
    assertEquals(PageFlow.Show.Call(call, held = true), f.show(null, null, true, 10, null, paused = true))
    assertEquals(PageFlow.Show.Black, f.show(null, null, true, 10 + PageFlow.HOLD + 1, null, paused = true))
  }

  @Test
  fun thePlayItselfStaysBlack() {
    val f = PageFlow()
    f.show(call, null, true, 0, match)
    f.show(null, null, true, 10, match)
    assertEquals(PageFlow.Show.Black, f.show(null, null, true, 10 + PageFlow.HOLD + 1, match))
  }

  @Test
  fun aQuarterEndShowsItsBreakAfterTheHold() {
    val over = match.copy(clock = 0f)
    val f = PageFlow()
    f.show(call, null, true, 0, over)
    assertTrue(f.show(null, null, true, 10, over) is PageFlow.Show.Call) /* held first */
    assertEquals(PageFlow.Show.Breaks(over, PageFlow.Break.PERIOD_END), f.show(null, null, true, 10 + PageFlow.HOLD + 1, over))
  }

  @Test
  fun thePregameShowsTheMatchup() {
    val pre = match.copy(period = 0, clock = 300f)
    assertEquals(PageFlow.Show.Breaks(pre, PageFlow.Break.PREGAME), PageFlow().show(null, null, true, 0, pre))
  }

  @Test
  fun anotherGameNeverShowsAMatch() {
    assertEquals(PageFlow.Show.Test, PageFlow().show(null, null, false, 0, match, paused = true))
  }
}
