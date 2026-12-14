package com.rfandango.haku_x.ds.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where the selection goes on a page of Settings (#89): rows, greyed-out ones passed over, then the keys. */
class PageCursorTest {
  // rows 0..3 (row 2 greyed out), then two keys (4: Back, 5: Advanced)
  private val c = PageCursor(listOf(true, true, false, true), keys = 2)

  @Test fun downPassesOverGreyedRowsThenReachesTheKeys() {
    assertEquals(1, c.down(0))
    assertEquals(3, c.down(1))
    assertEquals(4, c.down(3))
    assertEquals(4, c.down(4)) // (on the keys, Down stays)
  }

  @Test fun upFromTheKeysIsTheLastRow() {
    assertEquals(3, c.up(4))
    assertEquals(3, c.up(5))
    assertEquals(1, c.up(3))
    assertEquals(0, c.up(1))
    assertEquals(0, c.up(0))
  }

  @Test fun leftAndRightMoveAlongTheKeysOnly() {
    assertEquals(5, c.right(4))
    assertEquals(5, c.right(5))
    assertEquals(4, c.left(5))
    assertEquals(4, c.left(4))
    assertEquals(1, c.right(1))
  }

  @Test fun theFirstChoosableAndKeys() {
    assertEquals(0, c.first())
    assertEquals(1, PageCursor(listOf(false, true), 1).first())
    assertEquals(2, PageCursor(listOf(false, false), 1).first())
    assertTrue(c.isKey(4))
    assertFalse(c.isKey(3))
  }

  @Test fun aPlaceKeptFromBeforeStaysWhereItStillIs() {
    assertEquals(3, c.clamp(3))
    assertEquals(5, c.clamp(5))
    assertEquals(0, c.clamp(2)) // greyed out now
    assertEquals(0, c.clamp(9)) // the page is shorter now
  }

  @Test fun rowsWithoutKeys() {
    val rows = PageCursor(listOf(true, true), keys = 0)
    assertEquals(1, rows.down(1))
    assertEquals(0, rows.up(0))
  }
}
