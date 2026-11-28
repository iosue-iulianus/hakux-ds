package com.rfandango.haku_x.ds.nfl2k5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The page's layout on the Duo's bottom screen (1280 x 960), the owner's
 * reports as checks: the play cards centred with empty space above and
 * below ("we should make better use of it"); keep three across, the key
 * player strip over each, taller name bars and keys.
 */
class PageLayoutTest {
  private val w = 1280f
  private val h = 960f
  private val plays = PageLayout.of(w, h, cards = 3, arrows = false, keys = 3)
  private val formation = PageLayout.of(w, h, cards = 1, arrows = true, keys = 3)

  @Test
  fun threeCardsAcrossTheWidth() {
    assertEquals(3, plays.cards.size)
    val widths = plays.cards.map { it.box.width }
    assertTrue(widths.all { kotlin.math.abs(it - widths[0]) < 0.01f })
    assertEquals(PageLayout.GAP, plays.cards[0].box.left, 0.01f)
    assertEquals(w - PageLayout.GAP, plays.cards[2].box.right, 0.01f)
    for (i in 0 until 2) assertEquals(PageLayout.GAP, plays.cards[i + 1].box.left - plays.cards[i].box.right, 0.01f)
  }

  @Test
  fun theCardsFillTheHeightBetweenTitleAndKeys() {
    // the owner: empty space above and below the cards
    val c = plays.cards[0].box
    assertTrue("close under the title", c.top - plays.title.bottom <= 30f)
    assertTrue("close over the keys", plays.keys[0].top - c.bottom <= 45f)
  }

  @Test
  fun eachCardIsStripFieldBarTopToBottom() {
    for (card in plays.cards) {
      val strip = card.strip
      assertNotNull(strip)
      assertEquals(card.box.top, strip!!.top, 0.01f)
      assertEquals(PageLayout.EDGE, card.field.top - strip.bottom, 0.01f)
      assertEquals(PageLayout.EDGE, card.bar.top - card.field.bottom, 0.01f)
      assertEquals(card.box.bottom, card.bar.bottom, 0.01f)
      for (part in listOf(strip, card.field, card.bar)) {
        assertEquals(card.box.left, part.left, 0.01f)
        assertEquals(card.box.right, part.right, 0.01f)
      }
    }
  }

  @Test
  fun theFieldKeepsTheGamesShape() {
    val f = plays.cards[1].field
    assertEquals(Framing.PLAY_FIELD_ASPECT, f.width / f.height, 0.01f)
  }

  @Test
  fun stripAndBarRoomyForNames() {
    val card = plays.cards[0]
    // the game's strip is about 0.13 of its field; ours at least that, room for "Dillon 28" in large letters
    assertTrue(card.strip!!.height >= card.field.height * 0.13f)
    assertTrue(card.strip!!.height >= 60f)
    // name bars taller than before (130 px), and taller than the strip
    assertTrue(card.bar.height > 180f)
    assertTrue(card.bar.height > card.strip!!.height)
  }

  @Test
  fun keysTallerAndAlongTheBottom() {
    assertEquals(3, plays.keys.size)
    for (k in plays.keys) {
      assertTrue("taller than before (163 px)", k.height > 190f)
      assertEquals(h - PageLayout.GAP, k.bottom, 0.01f)
    }
    assertEquals(PageLayout.GAP, plays.keys[0].left, 0.01f)
    assertEquals(w - PageLayout.GAP, plays.keys[2].right, 0.01f)
  }

  @Test
  fun keysInTheSamePlaceOnEveryScreen() {
    assertEquals(plays.keys, formation.keys)
  }

  @Test
  fun theFormationCardSpansTheSameHeightWithArrows() {
    val card = formation.cards.single()
    assertNull(card.strip)
    assertEquals(plays.cards[0].box.top, card.box.top, 0.01f)
    assertEquals(plays.cards[0].box.bottom, card.box.bottom, 0.01f)
    assertEquals(PageLayout.FORMATION_BAR, card.bar.height, 0.01f)
    assertEquals(2, formation.arrows.size)
    assertTrue(formation.arrows[0].right < card.box.left)
    assertTrue(formation.arrows[1].left > card.box.right)
  }

  @Test
  fun everyFormationCardTheSameSizeWithOrWithoutArrows() {
    // rule NFL-6
    val alone = PageLayout.of(w, h, cards = 1, arrows = false, keys = 3)
    assertTrue(alone.arrows.isEmpty())
    assertEquals(formation.cards.single().box, alone.cards.single().box)
  }

  @Test
  fun nothingOverlapsOrLeavesTheScreen() {
    for (l in listOf(plays, formation)) {
      val boxes = l.cards.map { it.box } + l.arrows + l.keys
      for (b in boxes) assertTrue(b.left >= 0f && b.top > l.title.bottom && b.right <= w && b.bottom <= h)
      for (i in boxes.indices) for (j in i + 1 until boxes.size) {
        val a = boxes[i]
        val b = boxes[j]
        assertTrue("$a overlaps $b", a.right <= b.left || b.right <= a.left || a.bottom <= b.top || b.bottom <= a.top)
      }
    }
  }

  @Test
  fun flipInTheTitleBandsRight() {
    val f = plays.flip
    assertTrue(f.top >= plays.title.top && f.bottom <= plays.title.bottom)
    assertEquals(w - PageLayout.GAP, f.right, 0.01f)
    assertEquals(plays.flip, formation.flip)
  }

  @Test
  fun theLinePageCardGridAndKeysApart() {
    val l = PageLayout.line(w, h, rows = 5, cols = 3, keys = 2)
    assertEquals(15, l.grid.size)
    assertEquals(Framing.PLAY_FIELD_ASPECT, l.card.field.width / l.card.field.height, 0.01f)
    val boxes = listOf(l.card.box) + l.grid + l.keys
    for (b in boxes) assertTrue(b.left >= 0f && b.top > l.title.bottom && b.right <= w && b.bottom <= h)
    for (i in boxes.indices) for (j in i + 1 until boxes.size) {
      val a = boxes[i]
      val b = boxes[j]
      assertTrue("$a overlaps $b", a.right <= b.left || b.right <= a.left || a.bottom <= b.top || b.bottom <= a.top)
    }
  }

  @Test
  fun aShortScreenShrinksTheFieldNotTheBar() {
    val l = PageLayout.of(1280f, 600f, cards = 3, arrows = false, keys = 3)
    val card = l.cards[0]
    assertTrue(card.field.height > 0f)
    assertTrue(card.strip!!.height + card.bar.height >= 119f)
  }

  /* the play-call split: the game's own panel (about 3.1 : 1) across the top */
  private val panelPlays = PageLayout.panel(w, h, aspect = 606f / 193f, cards = 3, arrows = false, keys = 3)
  private val panelFormation = PageLayout.panel(w, h, aspect = 606f / 193f, cards = 1, arrows = true, keys = 3)

  @Test
  fun theGamesPanelAcrossTheTopItsColumnsTheCards() {
    val cards = panelPlays.cards
    assertEquals(3, cards.size)
    assertEquals(PageLayout.GAP, cards[0].box.left, 0.01f)
    assertEquals(w - PageLayout.GAP, cards[2].box.right, 0.01f)
    assertEquals(PageLayout.GAP, cards[0].box.top, 0.01f)
    // the panel keeps its shape, the columns meet edge to edge
    assertEquals((w - 2 * PageLayout.GAP) / (606f / 193f), cards[0].box.height, 0.5f)
    for (i in 0 until 2) assertEquals(cards[i].box.right, cards[i + 1].box.left, 0.01f)
    assertEquals(1, panelFormation.cards.size)
    assertEquals(cards[0].box.left, panelFormation.cards[0].box.left, 0.01f)
    assertEquals(cards[2].box.right, panelFormation.cards[0].box.right, 0.01f)
  }

  @Test
  fun underThePanelArrowsAndFlipThenTheKeysWhereTheyAlwaysAre() {
    val panelBottom = panelFormation.cards[0].box.bottom
    assertEquals(2, panelFormation.arrows.size)
    for (b in panelFormation.arrows + panelFormation.flip) {
      assertTrue(b.top >= panelBottom + PageLayout.GAP - 0.01f)
      assertTrue(b.bottom <= panelFormation.keys[0].top - PageLayout.GAP + 0.01f)
      assertTrue(b.height >= PageLayout.ROW)
    }
    assertTrue(panelFormation.arrows[0].right < panelFormation.flip.left)
    assertTrue(panelFormation.flip.right < panelFormation.arrows[1].left)
    assertEquals(plays.keys, panelPlays.keys)
    assertTrue(panelPlays.arrows.isEmpty())
  }

  @Test
  fun aWidePanelOnAShortScreenIsCappedAndCentred() {
    val l = PageLayout.panel(1280f, 600f, aspect = 2f, cards = 3, arrows = false, keys = 3)
    val box = PageLayout.Box(l.cards[0].box.left, l.cards[0].box.top, l.cards[2].box.right, l.cards[0].box.bottom)
    assertEquals(2f, box.width / box.height, 0.01f)
    assertEquals(1280f / 2f, box.centerX, 0.5f)
    assertTrue(l.flip.top >= box.bottom + PageLayout.GAP - 0.01f)
    assertTrue(l.flip.height >= PageLayout.ROW - 0.01f)
  }

  @Test
  fun theCardsFieldsTakeTheShapeOfTheGamesArtWhenItIsCut() {
    val cut = PageLayout.of(w, h, cards = 3, arrows = false, keys = 3, fieldAspect = 1.28f)
    for (c in cut.cards) assertEquals(1.28f, c.field.width / c.field.height, 0.01f)
    assertEquals(plays.cards[0].box, cut.cards[0].box)
  }

  @Test
  fun theFormationCardInTheGamesWideShapeCentred() {
    val l = PageLayout.of(w, h, cards = 1, arrows = true, keys = 3, formationAspect = 584f / 134f)
    val card = l.cards[0]
    assertEquals(584f / 134f, card.field.width / card.field.height, 0.01f)
    assertEquals(PageLayout.FORMATION_BAR, card.bar.height, 0.01f)
    // centred between the title and the keys, the arrows as tall as the card
    val above = card.box.top - (l.title.bottom + PageLayout.EDGE + PageLayout.GAP)
    val below = (l.keys[0].top - PageLayout.GAP * 2f) - card.box.bottom
    assertEquals(above, below, 0.5f)
    for (a in l.arrows) assertEquals(card.box.height, a.height, 0.01f)
  }
}
