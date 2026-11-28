package com.rfandango.haku_x.ds.nfl2k5

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The split's layouts: which one where, and what the core is given. */
class SplitTest {
  @Test
  fun practiceOnItsOwnFieldAGameOnAClubs() {
    assertSame(Split.PRACTICE, Split.of(EndZones.Field("s32ad.iff", "07hdn.iff", "16adn.iff")))
    assertSame(Split.GAME, Split.of(EndZones.Field("s07dd.iff", "07hds.iff", "17ads.iff")))
    assertSame(Split.GAME, Split.of(null))
  }

  @Test
  fun theCoreGetsPanelWindowPlaceAndKeptPiecesInOrder() {
    val g = Split.GAME.ints()
    assertEquals(20, g.size)
    assertArrayEquals(intArrayOf(122, 262, 458, 181), g.copyOfRange(0, 4))
    assertArrayEquals(intArrayOf(327, 92, 248, 176), g.copyOfRange(4, 8))
    assertArrayEquals(intArrayOf(40, 16, 640, 448), g.copyOfRange(8, 12))
    assertArrayEquals(intArrayOf(122, 47, 458, 37), g.copyOfRange(12, 16))
    assertArrayEquals(IntArray(4), g.copyOfRange(16, 20))
    // practice: the panel alone, the frame as it is on top
    assertArrayEquals(IntArray(16), Split.PRACTICE.ints().copyOfRange(4, 20))
  }

  @Test
  fun everythingInsideTheFramesPicture() {
    for (l in listOf(Split.PRACTICE, Split.GAME)) {
      for (r in listOfNotNull(l.panel, l.window, l.to) + l.keep) {
        assertTrue("$r", r.x >= 40 && r.y >= 16 && r.x + r.w <= 680 && r.y + r.h <= 464)
      }
    }
    // the window keeps its shape scaled up (within 2 %)
    val g = Split.GAME
    assertEquals(g.window!!.aspect, g.to!!.aspect, g.to.aspect * 0.02f)
  }
}
