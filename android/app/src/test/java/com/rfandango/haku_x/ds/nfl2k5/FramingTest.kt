package com.rfandango.haku_x.ds.nfl2k5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The cards' framing (rule NFL-7), on the Duo's bottom screen's card sizes: the owner's reports as checks. */
class FramingTest {
  private val yard = Framing.YARD
  /* a play card's field and the formation card's field on the 1280 x 960 screen */
  private val playW = 393f
  private val playH = 450f
  private val formW = 970f
  private val formH = 465f

  private fun yardsShown(f: Framing, height: Float) = height / (yard * f.sy)

  @Test
  fun offensePlaysShowTheGamesWindowNotHalfAField() {
    // the owner: "still showing like 40-50 yards"; the game shows about 10 ahead and the backfield
    val f = Framing.of(playW, playH, formationCard = false, defense = false)
    assertEquals(18f, yardsShown(f, playH), 0.01f)
    assertEquals(10f, f.lineFromTop / (yard * f.sy), 0.01f)
  }

  @Test
  fun defensePlaysShowTheDeepMenAndTheLine() {
    val f = Framing.of(playW, playH, formationCard = false, defense = true)
    val safety = 1188f /* cm, the 4-3's deepest */
    val y = f.lineFromTop - safety * f.sy
    assertTrue("the safety is on the card", y > 0f)
    assertEquals(15f, yardsShown(f, playH), 0.01f)
  }

  @Test
  fun wideoutsSitInsideTheEdgeAndSlotsApart() {
    // the owner: wideouts at the edge, slots too close to them
    for ((w, h, card) in listOf(Triple(playW, playH, false), Triple(formW, formH, true))) {
      val f = Framing.of(w, h, card, defense = false)
      val wideout = w / 2f + 1371f * f.sx
      val slot = w / 2f + 900f * f.sx
      assertTrue("wideout inside the edge", wideout < w - 20f)
      assertTrue("slot well apart from the wideout", wideout - slot > w * 0.1f)
    }
  }

  @Test
  fun theBackfieldStaysApartFromTheLineOnTheFormationCard() {
    // the owner: the QB too far under center, the halfback too close (50d8d3c)
    val f = Framing.of(formW, formH, formationCard = true, defense = false)
    val halfback = 731f * f.sy
    assertTrue("the halfback a clear distance behind the line", halfback > 60f)
    assertTrue("the halfback on the card", f.lineFromTop + halfback < formH)
  }

  @Test
  fun theFormationCardKeepsTheGamesProportion() {
    val f = Framing.of(formW, formH, formationCard = true, defense = false)
    assertEquals(0.6f, f.sy / (formW / 2400f), 0.01f)
  }
}
