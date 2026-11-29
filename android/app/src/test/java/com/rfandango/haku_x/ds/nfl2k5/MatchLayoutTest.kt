package com.rfandango.haku_x.ds.nfl2k5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The score strip's room (NFL-22) and the pause and break pages' layout (NFL-20, NFL-23), on the Duo's bottom screen. */
class MatchLayoutTest {
  private val w = 1280f
  private val h = 960f
  private val s = PageLayout.STRIP

  private fun apart(boxes: List<PageLayout.Box>) {
    for (b in boxes) assertTrue("$b off the screen", b.left >= 0f && b.top >= 0f && b.right <= w && b.bottom <= h)
    for (i in boxes.indices) for (j in i + 1 until boxes.size) {
      val a = boxes[i]
      val b = boxes[j]
      assertTrue("$a overlaps $b", a.right <= b.left || b.right <= a.left || a.bottom <= b.top || b.bottom <= a.top)
    }
  }

  @Test
  fun withTheStripTheCardsKeepTheirSize() {
    for (cards in listOf(1, 3)) {
      val plain = PageLayout.of(w, h, cards = cards, arrows = cards == 1, keys = 3)
      val strip = PageLayout.of(w, h, cards = cards, arrows = cards == 1, keys = 3, strip = s)
      plain.cards.zip(strip.cards).forEach { (a, b) ->
        assertEquals(a.box.width, b.box.width, 0.01f)
        assertEquals(a.box.height, b.box.height, 0.01f)
        assertEquals(a.box.top + s, b.box.top, 0.01f)
      }
      assertTrue(strip.title.top >= s)
      /* the keys give up the room, still along the bottom */
      assertEquals(plain.keys[0].bottom, strip.keys[0].bottom, 0.01f)
      assertEquals(plain.keys[0].height - s, strip.keys[0].height, 0.01f)
      assertTrue(strip.keys[0].height >= 140f)
      apart(strip.cards.map { it.box } + strip.arrows + strip.keys + listOf(PageLayout.Box(0f, 0f, w, s)))
    }
  }

  @Test
  fun withTheStripTheGamesPanelKeepsItsSize() {
    val plain = PageLayout.panel(w, h, 1212f / 384f, cards = 3, arrows = false, keys = 3)
    val strip = PageLayout.panel(w, h, 1212f / 384f, cards = 3, arrows = false, keys = 3, strip = s)
    assertEquals(plain.cards[0].box.height, strip.cards[0].box.height, 0.01f)
    assertTrue(strip.cards[0].box.top >= s)
    apart(strip.cards.map { it.box } + strip.keys + listOf(strip.flip, PageLayout.Box(0f, 0f, w, s)))
  }

  @Test
  fun theLinePageUnderTheStrip() {
    val l = PageLayout.line(w, h, rows = 3, cols = 3, keys = 3, strip = s)
    assertTrue(l.title.top >= s && l.title.height >= PageLayout.MIN_TITLE)
    apart(listOf(l.card.box) + l.grid + l.keys + listOf(PageLayout.Box(0f, 0f, w, s), l.title))
  }

  @Test
  fun thePausePageTeamsSituationStatsAndResume() {
    val l = PageLayout.match(w, h, key = true)
    assertEquals(2, l.keys.size) /* SETTINGS, RESUME */
    apart(listOf(l.title) + l.teams + listOf(l.situation, l.stats) + l.keys)
    assertTrue(l.keys[0].right < l.keys[1].left)
    assertEquals(w / 2f, (l.keys[0].left + l.keys[1].right) / 2f, 0.01f)
    val key = l.keys[1]
    /* away left, home right, the same size */
    assertTrue(l.teams[0].right < l.teams[1].left)
    assertEquals(l.teams[0].width, l.teams[1].width, 0.01f)
    /* the keys along the bottom, big enough for a thumb */
    assertTrue(key.height >= 120f && key.width >= 300f)
    /* room for six stats rows */
    assertTrue(l.stats.height / 6f >= 45f)
  }

  @Test
  fun aBreakPageHasNoKey() {
    val l = PageLayout.match(w, h, key = false)
    assertTrue(l.keys.isEmpty())
    assertTrue(l.stats.bottom > PageLayout.match(w, h, key = true).stats.bottom)
  }

  @Test
  fun theSettingsPageRowsAndBack() {
    for (choices in listOf(listOf(2), listOf(2, 3, 4), List(6) { 3 })) {
      val l = PageLayout.settings(w, h, choices)
      assertEquals(choices.size, l.rows.size)
      l.rows.zip(choices).forEach { (r, n) ->
        assertEquals(n, r.choices.size)
        assertTrue(r.choices.all { it.height >= 60f && it.width >= 120f })
      }
      apart(listOf(l.title, l.back) + l.rows.flatMap { listOf(it.label) + it.choices })
    }
  }
}
