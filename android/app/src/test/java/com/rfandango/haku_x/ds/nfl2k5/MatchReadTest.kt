package com.rfandango.haku_x.ds.nfl2k5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The match reader (rules NFL-20, NFL-22, NFL-23) on guest memory built in
 * the test, laid out as the USA release keeps it. The numbers are the Duo's
 * slot 8 capture's (NE 3 at OAK 0, 1st quarter 2:49, OAK's 1st & 10 at its
 * own 19), but that the game keeps them there is the device's word
 * (ds/docs/nfl2k5.md, the measured table), not this test's.
 */
class MatchReadTest {
  private val away = 0xE5FC60
  private val home = 0xE5FC20
  private val clockObj = 0xB28680
  private val downs = 0xB28080
  private val awayScore = 0xB25E48
  private val homeScore = 0xB25E30
  private val awayStats = 0xBF0B5C
  private val homeStats = 0xBF08E0

  /** A game: [mode] 3, the slot 8 values unless changed. */
  private fun guest(
    mode: Int = 3,
    clock: Float = 168.47f,
    period: Int = 1,
    phase: Int = 4,
    possession: Int = home,
    down: Int = 1,
    ball: Float = -2899.57f,
    line: Float = -1985.17f,
    awayPoints: Int = 3,
    homePoints: Int = 0,
  ): GuestRam {
    val r = GuestRam()
    r.u32(0xA9288C, mode)
    r.u32(0xE6028C, clockObj).f32(clockObj + 0x10, clock)
    r.u32(0xE602C4, period).f32(0xE602B0, 300f).u32(0xE602B4, phase)
    r.u32(away + 8, awayScore).u32(awayScore, awayPoints).u32(awayScore + 4, 3)
    r.u32(home + 8, homeScore).u32(homeScore, homePoints).u32(homeScore + 4, 2)
    r.u32(away + 0x18, awayStats).u32(home + 0x18, homeStats)
    /* each block holds the rushing yards its team allowed: NE's 3 are in OAK's */
    stats(r, awayStats, first = 4, pass = 69, rushAllowed = 0f, tried = 2, made = 1, pens = 1, penYards = 10f)
    stats(r, homeStats, first = 0, pass = 0, rushAllowed = 3f, tried = 0, made = 0, pens = 6, penYards = 18f)
    r.u32(0xE60280, possession)
    r.u32(0xE602EC, downs).u32(downs + 4, down).f32(downs + 0x18, ball).f32(downs + 0x28, line)
    r.utf16(0xB30810, "NE-pb.iff").utf16(0xB307D0, "OAK-pb.iff")
    return r
  }

  private fun stats(r: GuestRam, at: Int, first: Int, pass: Int, rushAllowed: Float, tried: Int, made: Int, pens: Int, penYards: Float) {
    r.u32(at + 0x214, first).u16(at + 0x128, pass).f32(at + 0x20C, rushAllowed)
    r.u32(at + 0x218, tried).u32(at + 0x21C, made).u32(at + 0x240, pens).f32(at + 0x244, penYards)
  }

  @Test
  fun aGameReadsAsItsScorebugShowsIt() {
    val m = Match.read(guest().memory())!!
    assertEquals("NE", m.away.code)
    assertEquals("OAK", m.home.code)
    assertEquals(3, m.away.score)
    assertEquals(0, m.home.score)
    assertEquals(3, m.away.timeouts)
    assertEquals(2, m.home.timeouts)
    assertEquals(1, m.possession) /* the home team, OAK */
    assertEquals("1st", m.quarter)
    assertEquals("2:49", m.clockText)
    assertEquals("1st & 10", m.downText)
    assertEquals("OAK 19", m.spot)
  }

  @Test
  fun teamStatsAsTheGamecastPageLists() {
    val m = Match.read(guest().memory())!!
    assertEquals(Match.Stats(4, 69, 3, 1, 2, 1, 10), m.away.stats)
    assertEquals(72, m.away.stats!!.total)
    assertEquals(6, m.home.stats!!.penalties)
    assertEquals(18, m.home.stats!!.penaltyYards)
  }

  @Test
  fun negativeRushingYards() {
    val r = guest()
    r.f32(homeStats + 0x20C, -4f)
    assertEquals(-4, Match.read(r.memory())!!.away.stats!!.rushing)
  }

  @Test
  fun rushingIsWhatTheOpponentAllowedNotTheOldI16() {
    /* device, Nov 30, 2026: the i16 at +0x110 held 1 and -1 where Gamecast showed NO 29 and DAL 40 */
    val r = guest()
    r.u16(awayStats + 0x110, 1).u16(homeStats + 0x110, -1)
    r.f32(homeStats + 0x20C, 29f).f32(awayStats + 0x20C, 40f)
    val m = Match.read(r.memory())!!
    assertEquals(29, m.away.stats!!.rushing)
    assertEquals(40, m.home.stats!!.rushing)
  }

  @Test
  fun turnoversAsGamecastCountsThem() {
    /* device, Nov 30, 2026: a byte at +0xF2, NO 2 and DAL 4 (+0xF3 the takeaways) */
    val r = guest()
    r.u8(awayStats + 0xF2, 2).u8(awayStats + 0xF3, 4).u8(homeStats + 0xF2, 4).u8(homeStats + 0xF3, 2)
    val m = Match.read(r.memory())!!
    assertEquals(2, m.away.stats!!.turnovers)
    assertEquals(4, m.home.stats!!.turnovers)
  }

  @Test
  fun theOtherWayTheSpotIsTheOffensesOwnHalfToo() {
    /* slot 7: NE's ball going -z, 35.4 yards from its goal: NE 36 */
    val m = Match.read(guest(possession = away, ball = 1334.39f, line = 419.99f).memory())!!
    assertEquals("NE 36", m.spot)
    assertEquals("1st & 10", m.downText)
  }

  @Test
  fun pastMidfieldTheSpotIsTheDefensesHalf() {
    val m = Match.read(guest(ball = 1000f, line = 1914.4f).memory())!!
    assertEquals("NE 40", m.spot) /* 39.06 yards from NE's goal, rounded up */
  }

  @Test
  fun aLineToGainOnTheGoalLineIsGoal() {
    val m = Match.read(guest(down = 3, ball = 4000f, line = 4572f).memory())!!
    assertEquals("3rd & Goal", m.downText)
  }

  @Test
  fun yardsAndSpotsRoundUpAsTheScorebug() {
    /* the Duo's captures: 18.29 yards from the goal showed 19, 13.29 showed 14, 0.52 showed 1; 27.77 to go showed 28 */
    assertEquals("OAK 14", Match.spot(-3356.77f, 1, "OAK", "NE"))
    assertEquals("OAK 1", Match.spot(-4524.62f, 1, "OAK", "NE"))
    assertEquals("50", Match.spot(0f, 1, "OAK", "NE"))
    assertEquals(28, Match.yards(-1985.17f - -4524.62f))
    assertEquals(10, Match.yards(914.4f))
    assertEquals(20, Match.yards(20 * Match.YARD + 0.3f)) /* a float's hair over is still 20 */
  }

  @Test
  fun clockAndQuarterAsTheScorebug() {
    assertEquals("4:37", Match.clockText(276.18f))
    assertEquals("5:00", Match.clockText(300f))
    assertEquals("0:00", Match.clockText(0f))
    assertEquals("0:01", Match.clockText(0.2f))
    assertEquals("Pregame", Match.quarterName(0))
    assertEquals("4th", Match.quarterName(4))
    assertEquals("OT", Match.quarterName(5))
    assertEquals("OT2", Match.quarterName(6))
  }

  @Test
  fun teamCodesFromThePlaybooksNames() {
    assertEquals("NE", Match.code("NE-pb.iff"))
    assertEquals("OAK", Match.code("OAK-pb.iff"))
    assertNull(Match.code("pb.iff"))
    assertNull(Match.code(""))
    assertNull(Match.code(null))
    assertNull(Match.code("ab-pb.iff"))
  }

  @Test
  fun practiceAndTheFrontEndAreNoMatch() {
    assertNull(Match.read(guest(mode = 5).memory())) /* Practice keeps a match in memory: never shown */
    assertNull(Match.read(guest(mode = 0).memory()))
    assertNull(Match.read(guest(mode = 1).memory()))
    assertNull(Match.read(GuestRam().memory())) /* nothing mapped */
  }

  @Test
  fun aValueOutOfItsRangeIsNoMatch() {
    assertNull(Match.read(guest().u32(0xE6028C, 0).memory())) /* no clock: no match */
    assertNull(Match.read(guest(clock = -1f).memory()))
    assertNull(Match.read(guest(clock = 5000f).memory()))
    assertNull(Match.read(guest(period = 13).memory()))
    assertNull(Match.read(guest(awayPoints = 300).memory()))
    assertNull(Match.read(guest().u32(homeScore + 4, 12).memory()))
    assertNull(Match.read(guest().utf16(0xB30810, "??").memory()))
  }

  @Test
  fun badStatsLeaveTheMatchWithoutThem() {
    val r = guest()
    r.u32(awayStats + 0x21C, 5) /* made more third downs than tried */
    val m = Match.read(r.memory())
    assertNotNull(m)
    assertNull(m!!.away.stats)
    assertNotNull(m.home.stats)
  }

  @Test
  fun noDownOffAScrimmageDown() {
    val kickoff = Match.read(guest(phase = 2).memory())!!
    assertNull(kickoff.downText)
    assertNull(kickoff.spot)
    assertNull(Match.read(guest(down = 0).memory())!!.downText)
    assertNull(Match.read(guest(possession = 0).memory())!!.possession)
  }

  @Test
  fun theClockRunOutIsAPeriodsEnd() {
    assertTrue(Match.read(guest(clock = 0f).memory())!!.periodOver)
    assertFalse(Match.read(guest().memory())!!.periodOver)
    assertFalse(Match.read(guest(period = 0, clock = 0f).memory())!!.periodOver)
  }

  @Test
  fun eachPeriodsEndHasItsName() {
    val m = Match.read(guest(clock = 0f).memory())!!
    assertEquals("END OF 1ST QUARTER", periodEnd(m))
    assertEquals("HALFTIME", periodEnd(m.copy(period = 2)))
    assertEquals("END OF 3RD QUARTER", periodEnd(m.copy(period = 3)))
    assertEquals("FINAL", periodEnd(m.copy(period = 4)))
    assertEquals("END OF REGULATION", periodEnd(m.copy(period = 4, away = m.away.copy(score = 0))))
    assertEquals("END OF OVERTIME", periodEnd(m.copy(period = 5, away = m.away.copy(score = 0))))
    assertEquals("FINAL", periodEnd(m.copy(period = 5)))
  }
}
