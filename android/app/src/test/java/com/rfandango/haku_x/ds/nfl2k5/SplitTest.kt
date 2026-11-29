package com.rfandango.haku_x.ds.nfl2k5

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    // Practice's offense: the panel along the bottom, as in a game
    assertSame(Split.PRACTICE_OFFENSE, Split.of(state("s32ad.iff", 0, offense)))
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
    for (l in listOf(Split.PRACTICE, Split.PRACTICE_OFFENSE, Split.GAME, Split.GAME_DEFENSE)) {
      for (r in listOfNotNull(l.panel, l.window, l.to) + l.keep) {
        assertTrue("$r", r.x >= 40 && r.y >= 16 && r.x + r.w <= 680 && r.y + r.h <= 464)
      }
    }
    // the window keeps its shape scaled up (within 2 %)
    for (g in listOf(Split.GAME, Split.GAME_DEFENSE)) assertEquals(g.window!!.aspect, g.to!!.aspect, g.to.aspect * 0.02f)
  }

  @Test
  fun theCardsArtOfTheOverlaysClipsInsideThePanel() {
    // the three play cards' clips as the PC's frames have them (defense plays), and the picture's own
    val clips = intArrayOf(
      40, 16, 640, 448,
      259, 99, 192, 134,
      63, 99, 192, 134,
      455, 99, 192, 134,
    )
    val panel = Split.Rect(47, 69, 603, 191)
    // the panel read at twice the frame's size
    val cards = Split.cardsIn(clips, panel, 1206, 382)
    assertEquals(3, cards.size)
    // the clip alone (the page draws the buttons that hang past it)
    assertEquals(Split.Rect(32, 60, 384, 268), cards[0])
    // a margin, when asked, stays inside the panel
    val edge = Split.cardsIn(intArrayOf(63, 72, 192, 134), panel, 603, 191, margin = 8)
    assertEquals(0, edge[0].y)
    assertEquals(134 + 3 + 8, edge[0].h)
    assertEquals((259 - 47) * 2, cards[1].x)
    assertEquals((455 - 47) * 2, cards[2].x)
    assertTrue(Split.cardsIn(null, panel, 1206, 382).isEmpty())
  }

  @Test
  fun theButtonMarkersInThePanelsPixels() {
    // the Y and A markers of a card on the PC's offense plays (30 frame pixels square), one outside the panel
    val marks = intArrayOf(
      3, 188, 367, 30, 30,
      0, 144, 399, 30, 30,
      2, 10, 10, 30, 30,
    )
    val panel = Split.Rect(45, 264, 606, 192)
    val m = Split.marksIn(marks, panel, 1212, 384)
    assertEquals(2, m.size)
    assertEquals(PlayCall.Button.Y, m[0].button)
    assertEquals(Split.Rect((188 - 45) * 2, (367 - 264) * 2, 60, 60), m[0].at)
    assertEquals(PlayCall.Button.A, m[1].button)
    assertTrue(Split.marksIn(null, panel, 1212, 384).isEmpty())
  }

  @Test
  fun aPanelIsShownOnceItsCardsHoldStill() {
    val steady = Split.Steady()
    val cards = listOf(Split.Rect(36, 100, 384, 230), Split.Rect(428, 100, 384, 230))
    assertTrue(!steady.accept(cards))           // first seen
    assertTrue(steady.accept(cards))            // held a frame: shown
    assertTrue(steady.accept(cards))
    // a play picked: the game slides its cards away, a new place each frame
    for (k in 1..5) assertTrue(!steady.accept(cards.map { it.copy(y = it.y + 20 * k) }))
    // none at all: never
    assertTrue(!steady.accept(emptyList()))
    assertTrue(!steady.accept(emptyList()))
    // a new screen settles in two reads
    val one = listOf(Split.Rect(36, 62, 1168, 268))
    assertTrue(!steady.accept(one))
    assertTrue(steady.accept(one))
  }

  @Test
  fun theFirstCardsMarkersInItsOwnPixels() {
    val cell = Split.Rect(36, 100, 384, 230)
    val marks = listOf(
      Split.Mark(PlayCall.Button.A, Split.Rect(50, 150, 30, 30)),   // inside
      Split.Mark(PlayCall.Button.B, Split.Rect(440, 150, 30, 30)),  // the next card's
      Split.Mark(PlayCall.Button.X, Split.Rect(20, 150, 30, 30)),   // its centre (35) just left of the card
    )
    val inCard = Split.inCard(cell, marks)
    assertEquals(listOf(Split.Mark(PlayCall.Button.A, Split.Rect(14, 50, 30, 30))), inCard)
    assertTrue(Split.inCard(cell, emptyList()).isEmpty())
  }

  @Test
  fun aFailedFitIsTriedAgainOnlyWhenItsScreenOrMarkersChange() {
    val noFit = Split.NoFit()
    val plays = state("s07dd.iff", 0, offense).copy(screen = PlayCall.Screen.PLAYS)
    assertTrue("never tried: try", noFit.retry(plays, emptyList()))
    noFit.failed(plays, emptyList())
    // the same screen, still no markers (issue #2: was tried and logged every read)
    for (k in 1..30) assertTrue(!noFit.retry(plays, emptyList()))
    // its markers drawn: try again
    val drawn = listOf(Split.Mark(PlayCall.Button.A, Split.Rect(14, 50, 30, 30)))
    assertTrue(noFit.retry(plays, drawn))
    noFit.failed(plays, drawn)
    assertTrue(!noFit.retry(plays, drawn))
    // another screen (the next page of plays): try
    assertTrue(noFit.retry(plays.copy(page = 1), drawn))
  }

  @Test
  fun theGamesPlacingFittedFromItsMarkers() {
    // a made card: 0.05 px a cm across from x 100, the line at y 80, 0.04 px a cm in depth
    fun at(x: Int, y: Int) = Split.Rect((100 + x * 0.05f).toInt() - 15, (80 - y * 0.04f).toInt() - 15, 30, 30)
    val spots = listOf(
      PlayCall.Spot(0, -5, -185), PlayCall.Spot(6, 457, 0, PlayCall.Button.B), PlayCall.Spot(7, -1371, 0, PlayCall.Button.L),
      PlayCall.Spot(8, -822, -219, PlayCall.Button.X), PlayCall.Spot(10, 0, -731, PlayCall.Button.A),
    )
    // markers in another order than the spots: paired by button
    val marks = listOf(
      Split.Mark(null, at(-5, -185), 5),
      Split.Mark(PlayCall.Button.A, at(0, -731)), Split.Mark(PlayCall.Button.L, at(-1371, 0)),
      Split.Mark(PlayCall.Button.B, at(457, 0)), Split.Mark(PlayCall.Button.X, at(-822, -219)),
    )
    val c = Split.fit(marks, spots, flipped = false)!!
    assertEquals(0.05f, c.sx, 0.002f)
    assertEquals(100f, c.ox, 1.5f)
    assertEquals(0.04f, c.sy, 0.002f)
    assertEquals(80f, c.oy, 1.5f)
    assertEquals(30f, c.sprite, 0.01f)
    // flipped: the art mirrored, the fit the same
    val m2 = marks.map { m -> m.copy(at = m.at.copy(x = (200 - (m.at.x + 15)) - 15)) }
    val f = Split.fit(m2, spots, flipped = true)!!
    assertEquals(0.05f, f.sx, 0.002f)
    // nothing to fit across
    assertNull(Split.fit(marks.take(2), spots, false))
  }
}
