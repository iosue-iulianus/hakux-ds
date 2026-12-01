package com.rfandango.haku_x.ds.nfl2k5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The last play (NFL-25): its result from the match before the snap and
 * after the whistle (LastPlay), and when the page shows it (PageFlow).
 * Matches built in the test; the real tapes play through SequencePlaybackTest.
 */
class LastPlayTest {
  private val yd = Match.YARD
  private val no = Match.Side("NO", 0, 3, null)
  private val dal = Match.Side("DAL", 7, 3, null)

  /** DAL (home) with the ball, going -z, 2nd & 10 at the DAL 30 (z 20 yards from midfield on its own side). */
  private val before = Match(
    2, 300f, 4, no, dal, 1, 2, 10, false, "DAL 30",
    ball = 20 * yd, way = -1,
  )

  private fun after(gain: Float, down: Int = 3, possession: Int? = 1, home: Int = 7, away: Int = 0, phase: Int = 4) =
    before.copy(
      phase = phase, possession = possession, down = down, toGo = 4, spot = "DAL 36",
      ball = before.ball!! - gain * yd, away = no.copy(score = away), home = dal.copy(score = home),
    )

  @Test
  fun aGainCountsTheOffensesWay() {
    val r = LastPlay.result(before, after(6f))
    assertEquals("6 YARD GAIN", r.headline)
    assertFalse(r.firstDown)
    assertEquals("3rd & 4, DAL 36", r.next)
  }

  @Test
  fun aLossAndNoGain() {
    assertEquals("2 YARD LOSS", LastPlay.result(before, after(-2f)).headline)
    assertEquals("NO GAIN", LastPlay.result(before, after(0f)).headline)
    /* the other way: an offense going +z gains when z grows */
    val up = before.copy(ball = -20 * yd, way = 1)
    assertEquals("9 YARD GAIN", LastPlay.result(up, up.copy(ball = -11 * yd, down = 3)).headline)
  }

  @Test
  fun aNewFirstDownForTheSameOffense() {
    val r = LastPlay.result(before, after(12f, down = 1))
    assertEquals("12 YARD GAIN", r.headline)
    assertTrue(r.firstDown)
  }

  @Test
  fun aScoreIsToldByThePoints() {
    /* by the whistle the game has set the try and added the points (device, Nov 30, 2026) */
    val td = LastPlay.result(before, after(0f, home = 13, phase = LastPlay.TRY))
    assertEquals("70 YARD TOUCHDOWN DAL", td.headline) /* from the DAL 30 */
    assertFalse(td.firstDown)
    assertEquals("EXTRA POINT", td.next)
    assertEquals("TOUCHDOWN NO", LastPlay.result(before, after(0f, possession = 0, away = 6, phase = LastPlay.TRY)).headline)
    assertEquals("87 YARD FIELD GOAL DAL", LastPlay.result(before, after(0f, home = 10, possession = 0)).headline) /* from its own 30: 70 + 17 */
    assertEquals("SAFETY NO", LastPlay.result(before, after(0f, away = 2)).headline)
  }

  @Test
  fun aTouchdownsYardsFromTheSpotBeforeTheSnap() {
    /* DAL going -z from the NO 38: 12 yards on NO's side of midfield */
    val no38 = before.copy(ball = -12 * yd, spot = "NO 38")
    assertEquals("38 YARD TOUCHDOWN DAL", LastPlay.result(no38, after(0f, home = 13, phase = LastPlay.TRY)).headline)
    /* rounded up as the scorebug counts the spot: 37.3 yards out is the NO 38 */
    assertEquals(38, LastPlay.touchdownYards(before.copy(ball = -12.7f * yd)))
    /* the other way */
    assertEquals(5, LastPlay.touchdownYards(before.copy(ball = 45 * yd, way = 1)))
    /* no spot, no yards; a try has none */
    assertEquals("TOUCHDOWN DAL", LastPlay.result(before.copy(ball = null), after(0f, home = 13, phase = LastPlay.TRY)).headline)
    assertNull(LastPlay.touchdownYards(before.copy(phase = LastPlay.TRY)))
  }

  @Test
  fun aFieldGoalsDistanceIsTheSpotPlus17() {
    /* PC, Dec 1, 2026: "37 Yard Attempt" from the JAX 20 (DAL here going -z from the NO 20) */
    val no20 = before.copy(ball = -30 * yd, down = 4, spot = "NO 20")
    assertEquals(37, LastPlay.fieldGoalYards(no20))
    assertEquals("37 YARD FIELD GOAL DAL", LastPlay.result(no20, after(0f, home = 10, possession = 0), fieldGoal = true).headline)
    /* a miss scores nothing: from the Field Goal formation only */
    assertEquals("37 YARD FIELD GOAL NO GOOD", LastPlay.result(no20, after(0f, down = 1, possession = 0), fieldGoal = true).headline)
    assertEquals("NO BALL", LastPlay.result(no20, after(0f, down = 1, possession = 0)).headline)
  }

  @Test
  fun theResultInItsPartsALineEach() {
    /* the owner, Dec 1, 2026: "53 YARD" / "FIELD GOAL" / "OAK", not wrapped by width */
    val no36 = before.copy(ball = -14 * yd, down = 4, spot = "NO 36")
    assertEquals(listOf("53 YARD", "FIELD GOAL", "DAL"), LastPlay.result(no36, after(0f, home = 10, possession = 0), fieldGoal = true).lines)
    assertEquals(listOf("70 YARD", "TOUCHDOWN", "DAL"), LastPlay.result(before, after(0f, home = 13, phase = LastPlay.TRY)).lines)
    assertEquals(listOf("2-POINT", "CONVERSION", "GOOD"),
      LastPlay.result(before.copy(phase = LastPlay.TRY), before.copy(phase = 2, home = dal.copy(score = 9))).lines)
    /* the comma stays in the headline, not on its own line */
    val to = LastPlay.result(turnovers(before, 1), turnovers(after(3f, down = 1, possession = 0), 2))
    assertEquals(listOf("TURNOVER", "NO BALL"), to.lines)
    assertEquals(listOf("6 YARD GAIN"), LastPlay.result(before, after(6f)).lines)
  }

  @Test
  fun theKickerOnAKick() {
    val no36 = before.copy(ball = -14 * yd, down = 4, spot = "NO 36")
    val good = LastPlay.result(no36, after(0f, home = 10, possession = 0), fieldGoal = true, kicker = "Cundiff 3")
    assertEquals("Cundiff 3", good.player)
    assertEquals(listOf("53 YARD", "FIELD GOAL", "DAL"), good.lines)
    assertEquals("Cundiff 3", LastPlay.result(no36, after(0f, down = 1, possession = 0), fieldGoal = true, kicker = "Cundiff 3").player)
    val tryPlay = before.copy(phase = LastPlay.TRY, home = dal.copy(score = 13))
    assertEquals("Cundiff 3", LastPlay.result(tryPlay, tryPlay.copy(phase = 2, home = dal.copy(score = 14)), fieldGoal = true, kicker = "Cundiff 3").player)
    /* not on a touchdown or a gain, even with a kicker on the field */
    assertNull(LastPlay.result(before, after(6f), kicker = "Cundiff 3").player)
    assertNull(LastPlay.result(before, after(0f, home = 13, phase = LastPlay.TRY), kicker = "Cundiff 3").player)
  }

  @Test
  fun theKickerFromTheFieldsPositions() {
    /* device, Nov 30, 2026: the PAT's line (td4), Cundiff K at the offense's place 0, the quarterback holding */
    val r = GuestRam()
    fun rec(at: Int, name: String, number: Int, position: Int) {
      r.u32(at + 0x14, at + 0x100).utf16(at + 0x100, name).u16(at + 0x20, number shl 3).u8(at + 0x35, position)
    }
    rec(0x800000, "Cundiff", 3, 1)
    rec(0x800200, "Hutchinson", 7, 0)
    rec(0x800400, "Whitehead", 95, 16)
    r.u32(0xB3F62C, 0x800000).u32(0xB3F62C - 0x50, 0x800200)
    r.u32(0xB3F2BC, 0x800400)
    for (i in 2 until 11) r.u32(0xB3F62C - 0x50 * i, 0)
    for (i in 1 until 11) r.u32(0xB3F2BC - 0x50 * i, 0)
    assertEquals(PlayCall.Player("Cundiff", 3), PlayCall.kicker(r.memory()))
    /* no kicker on the field: none named */
    r.u8(0x800000 + 0x35, 2)
    assertNull(PlayCall.kicker(r.memory()))
  }

  @Test
  fun theBigMomentsWordsInGold() {
    /* the owner, Dec 1, 2026: TOUCHDOWN etc. in gold, as FIRST DOWN */
    val td = LastPlay.result(before, after(0f, home = 13, phase = LastPlay.TRY))
    assertEquals(setOf(1), td.gold) /* "70 YARD" / "TOUCHDOWN" / "DAL" */
    val no36 = before.copy(ball = -14 * yd, down = 4, spot = "NO 36")
    assertEquals(setOf(1), LastPlay.result(no36, after(0f, home = 10, possession = 0), fieldGoal = true).gold)
    assertEquals(setOf(0), LastPlay.result(turnovers(before, 1), turnovers(after(3f, down = 1, possession = 0), 2)).gold)
    val tryPlay = before.copy(phase = LastPlay.TRY, home = dal.copy(score = 13))
    assertEquals(setOf(0, 1), LastPlay.result(tryPlay, tryPlay.copy(phase = 2, home = dal.copy(score = 15))).gold) /* 2-POINT / CONVERSION */
    /* a miss, a gain, a punt: no gold */
    assertEquals(emptySet<Int>(), LastPlay.result(no36, after(0f, down = 1, possession = 0), fieldGoal = true).gold)
    assertEquals(emptySet<Int>(), LastPlay.result(before, after(6f)).gold)
    assertEquals(emptySet<Int>(), LastPlay.result(before, after(3f, down = 1, possession = 0)).gold)
  }

  @Test
  fun theTry() {
    val tryPlay = before.copy(phase = LastPlay.TRY, home = dal.copy(score = 13))
    assertEquals("EXTRA POINT GOOD", LastPlay.result(tryPlay, tryPlay.copy(phase = 2, home = dal.copy(score = 14))).headline)
    assertEquals("2-POINT CONVERSION GOOD", LastPlay.result(tryPlay, tryPlay.copy(phase = 2, home = dal.copy(score = 15))).headline)
    assertEquals("NO GOOD", LastPlay.result(tryPlay, tryPlay.copy(phase = 2)).headline)
  }

  @Test
  fun theBallChangingHands() {
    assertEquals("NO BALL", LastPlay.result(before, after(3f, down = 1, possession = 0)).headline)
    assertFalse(LastPlay.result(before, after(3f, down = 1, possession = 0)).firstDown)
  }

  /** The offense's (DAL's) Turnovers count, as Gamecast's (device, Nov 30, 2026). */
  private fun turnovers(m: Match, n: Int) = m.copy(home = m.home.copy(stats = Match.Stats(0, 0, 0, 0, 0, 0, 0, turnovers = n)))

  @Test
  fun aTurnoverByTheOffensesCount() {
    /* a fumble or an interception: DAL's giveaways go from 1 to 2 */
    val r = LastPlay.result(turnovers(before, 1), turnovers(after(3f, down = 1, possession = 0), 2))
    assertEquals("TURNOVER, NO BALL", r.headline)
    assertFalse(r.firstDown)
    /* returned for a touchdown */
    assertEquals("TURNOVER, TOUCHDOWN NO",
      LastPlay.result(turnovers(before, 1), turnovers(after(0f, possession = 0, away = 6, phase = LastPlay.TRY), 2)).headline)
    /* a punt or downs: the count stays */
    assertEquals("NO BALL", LastPlay.result(turnovers(before, 1), turnovers(after(3f, down = 1, possession = 0), 1)).headline)
  }

  @Test
  fun noSpotsNoYards() {
    assertNull(LastPlay.yards(before.copy(ball = null), after(4f)))
    assertEquals("", LastPlay.result(before.copy(ball = null), after(4f)).headline)
  }

  /* PageFlow: when the last play shows */

  private val line = PlayCall.Line(
    team = 1, defense = false, formation = "I Pro", call = "Strong Iso", play = null, spots = null,
    audibles = emptyList(), players = null, flipped = false,
  )
  private val call = PlayCall.State(
    team = 1, screen = PlayCall.Screen.FORMATIONS, page = 0, pages = 1, depth = 0, sub = 0, subs = 1,
    formation = null, items = listOf("I Pro"), spots = null,
  )

  /** The line page, then the snap and the play (black), then the whistle at [whistle] ms. */
  private fun snapped(f: PageFlow, whistle: Long = 5000): PageFlow.Show {
    f.show(null, line, true, 0, before, phase = 2)
    f.show(null, null, true, 100, before, phase = 3)
    assertEquals(PageFlow.Show.Black, f.show(null, null, true, 100 + PageFlow.HOLD + 1, before, phase = 4))
    return f.show(null, null, true, whistle, after(6f), phase = 5)
  }

  @Test
  fun afterTheWhistleTheLastPlay() {
    val f = PageFlow()
    val s = snapped(f)
    assertEquals(PageFlow.Show.Last(line, LastPlay.result(before, after(6f)), after(6f)), s)
    /* through the after-play scenes (where the replays run) */
    assertTrue(f.show(null, null, true, 9000, after(6f), phase = 6) is PageFlow.Show.Last)
    /* until the next screen */
    assertEquals(PageFlow.Show.Call(call, held = false), f.show(call, null, true, 12000, after(6f), phase = 1))
    assertFalse(f.show(null, null, true, 12000 + PageFlow.HOLD + 1, after(6f), phase = 6) is PageFlow.Show.Last)
  }

  @Test
  fun noSnapNoLastPlay() {
    /* a flag before the snap (a delay of game): the line goes, no snap was seen */
    val f = PageFlow()
    f.show(null, line, true, 0, before, phase = 2)
    assertTrue(f.show(null, null, true, 100, before, phase = 5) is PageFlow.Show.Line) /* held first */
    assertEquals(PageFlow.Show.Black, f.show(null, null, true, 100 + PageFlow.HOLD + 1, before, phase = 5))
  }

  @Test
  fun aPauseThenTheLastPlayAgain() {
    val f = PageFlow()
    snapped(f)
    assertTrue(f.show(null, null, true, 6000, after(6f), paused = true, phase = 6) is PageFlow.Show.Pause)
    assertTrue(f.show(null, null, true, 7000, after(6f), phase = 6) is PageFlow.Show.Last)
  }

  @Test
  fun aQuarterEndShowsItsBreak() {
    val f = PageFlow()
    f.show(null, line, true, 0, before, phase = 2)
    f.show(null, null, true, 100, before, phase = 3)
    val over = after(6f).copy(clock = 0f)
    assertEquals(PageFlow.Show.Breaks(over, PageFlow.Break.PERIOD_END), f.show(null, null, true, 5000, over, phase = 5))
  }

  @Test
  fun notOutsideAGame() {
    /* Practice and Situation have no match (the owner, Nov 30, 2026): black after the whistle as before */
    val f = PageFlow()
    f.show(null, line, true, 0, null, phase = 2)
    f.show(null, null, true, 100, null, phase = 3)
    assertEquals(PageFlow.Show.Black, f.show(null, null, true, 5000, null, phase = 5))
  }
}
