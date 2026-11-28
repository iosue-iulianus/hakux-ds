package com.rfandango.haku_x.ds.nfl2k5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The cards' framing (rule NFL-7): the plays as the game's play art draws
 * them, measured on the PC harness's captures (Nov 28, 2026), on the Duo's
 * bottom screen's card sizes.
 */
class FramingTest {
  private val playW = 400f
  private val playH = playW / Framing.PLAY_FIELD_ASPECT
  private val formW = 1020f
  private val formH = 416f

  private val offense = Framing.of(playW, playH, formationCard = false, defense = false)
  private val defense = Framing.of(playW, playH, formationCard = false, defense = true)

  @Test
  fun oneScaleAcrossAndInDepth() {
    // the game's diagram is square in its own pixels (the PC's 16:9 picture stretched it); the defense's depth 0.9 of it
    assertEquals(offense.sx, offense.sy, 1e-6f)
    assertEquals(0.9f, defense.sy / defense.sx, 1e-4f)
  }

  @Test
  fun theLinesBoxesAsTheGames() {
    // the game: boxes 152 cm apart, 4.3 % of a card's width; its wideouts (13.7 m out) 39 % of it from the middle
    assertEquals(0.043f, offense.unit / playW, 0.002f)
    assertEquals(0.39f, 1371f * offense.sx / playW, 0.01f)
  }

  @Test
  fun theLineOfScrimmageWhereTheGameHasIt() {
    assertEquals(0.595f, offense.lineFromTop / playH, 0.005f)
    assertEquals(0.68f, defense.lineFromTop / playH, 0.005f)
  }

  @Test
  fun theBackfieldOnTheCard() {
    // I Pro's halfback, 731 cm behind the line, and the 4-3's deepest safety, 1188 cm ahead
    assertTrue(offense.lineFromTop + 731f * offense.sy < playH)
    assertTrue(defense.lineFromTop - 1188f * defense.sy > 0f)
  }

  @Test
  fun spritesAtTheGamesSize() {
    // its orbs (23 of a cell's 32 texels) about 12 % of a card's width
    assertEquals(0.12f, offense.sprite * 23f / 32f / playW, 0.005f)
  }

  @Test
  fun theTurfCloserThanThePlayers() {
    // the game's turf: its lines 10 yards and 39.5 % of a card's height apart, its hash marks 53 % of its width apart
    assertEquals(0.395f, 10f * Framing.YARD * offense.turfY / playH, 0.002f)
    assertEquals(0.53f, Framing.HASH_APART * offense.turfX / playW, 0.002f)
    assertTrue("the turf closer than the players", offense.turfY > offense.sy && offense.turfX > offense.sx)
  }

  @Test
  fun aPlayCardInTheGamesShape() {
    // the owner: our play boxes smaller than the game's; its cells 430 x 300 on the Duo
    assertEquals(1.45f, Framing.PLAY_FIELD_ASPECT, 0.05f)
  }

  @Test
  fun theFormationCardKeepsItsProportion() {
    val f = Framing.of(formW, formH, formationCard = true, defense = false)
    // depth 0.9 of across (0.78 looked a little squashed), the halfback still on the card
    assertEquals(Framing.FORMATION_DEPTH, f.sy / f.sx, 0.01f)
    assertTrue("the halfback on the card", f.lineFromTop + 731f * f.sy < formH)
  }

  @Test
  fun theFormationCardZoomsToItsWidestPlayer() {
    // a wideout 1371 cm out: his ring whole just inside the side, a little room
    val f = Framing.of(formW, formH, formationCard = true, defense = false, widest = 1371f)
    val edge = formW / 2f - (1371f * f.sx + f.sprite / 2f)
    assertTrue("room past his ring ($edge)", edge > 0f && edge <= Framing.FORMATION_PAD * f.sx + 0.5f)
    assertTrue(f.sx > formW / Framing.ACROSS)
    // a tight formation: no more than twice the card's own scale
    assertEquals(2f * formW / Framing.ACROSS, Framing.of(formW, formH, true, false, widest = 200f).sx, 0.001f)
  }
}
