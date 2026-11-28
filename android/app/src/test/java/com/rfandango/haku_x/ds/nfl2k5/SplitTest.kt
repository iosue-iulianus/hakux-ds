package com.rfandango.haku_x.ds.nfl2k5

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The split's layouts: which one where, and what the core is given. */
class SplitTest {
  private fun state(stadium: String, team: Int, spots: List<PlayCall.Spot>?) = PlayCall.State(
    team = team, screen = PlayCall.Screen.FORMATIONS, page = 0, pages = 1, depth = 0, sub = 0, subs = 1,
    formation = null, items = listOf("F"), spots = spots, field = EndZones.Field(stadium, "07hds.iff", "17ads.iff"),
  )
  private val offense = listOf(PlayCall.Spot(0, -5, -185), PlayCall.Spot(1, 304, 0))
  private val defense = listOf(PlayCall.Spot(0, 365, 0), PlayCall.Spot(5, 0, 457))

  @Test
  fun practiceOnItsOwnFieldAGameOnAClubsBySide() {
    assertSame(Split.PRACTICE, Split.of(state("s32ad.iff", 1, defense)))
    assertSame(Split.GAME, Split.of(state("s07dd.iff", 0, offense)))
    assertSame(Split.GAME_DEFENSE, Split.of(state("s07dd.iff", 1, defense)))
    // spots unread: the second caller is the defense
    assertSame(Split.GAME_DEFENSE, Split.of(state("s07dd.iff", 1, null)))
    assertSame(Split.GAME, Split.of(state("s07dd.iff", 0, null)))
  }

  @Test
  fun theCoreGetsPanelWindowPlaceAndKeptPiecesInOrder() {
    val g = Split.GAME.ints()
    assertEquals(20, g.size)
    assertArrayEquals(intArrayOf(45, 264, 606, 192), g.copyOfRange(0, 4))
    assertArrayEquals(intArrayOf(316, 81, 331, 189), g.copyOfRange(4, 8))
    assertArrayEquals(intArrayOf(40, 57, 640, 366), g.copyOfRange(8, 12))
    assertArrayEquals(intArrayOf(45, 34, 606, 38), g.copyOfRange(12, 16))
    assertArrayEquals(IntArray(4), g.copyOfRange(16, 20))
    // practice: the panel alone, the frame as it is on top
    assertArrayEquals(IntArray(16), Split.PRACTICE.ints().copyOfRange(4, 20))
  }

  @Test
  fun everythingInsideTheFramesPicture() {
    for (l in listOf(Split.PRACTICE, Split.GAME, Split.GAME_DEFENSE)) {
      for (r in listOfNotNull(l.panel, l.window, l.to) + l.keep) {
        assertTrue("$r", r.x >= 40 && r.y >= 16 && r.x + r.w <= 680 && r.y + r.h <= 464)
      }
    }
    // the window keeps its shape scaled up (within 2 %)
    for (g in listOf(Split.GAME, Split.GAME_DEFENSE)) assertEquals(g.window!!.aspect, g.to!!.aspect, g.to.aspect * 0.02f)
  }
}
