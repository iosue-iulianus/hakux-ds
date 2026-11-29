package com.rfandango.haku_x.ds

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** debug.hakux.ds.press's value, as DebugPress reads it. */
class DebugPressTest {
  private fun steps(v: String) = DebugPress.parse(v)?.map { it.buttons to it.down }

  @Test
  fun aValueIsStepsOfButtonNames() {
    assertEquals(listOf(Pad.DOWN to 3, Pad.DOWN to 3, Pad.A to 3), steps("DOWN,DOWN,A"))
    assertEquals(listOf((Pad.RS_UP or Pad.B) to 3), steps("rs_up+b#2"))
    assertEquals(listOf(Pad.START to 30), steps("START/30#x"))
  }

  @Test
  fun anythingElseIsNoPress() {
    assertNull(DebugPress.parse(""))
    assertNull(DebugPress.parse("#1"))
    assertNull(DebugPress.parse("JUMP"))
    assertNull(DebugPress.parse("A,,B"))
    assertNull(DebugPress.parse("A/0"))
    assertNull(DebugPress.parse("A/300"))
    assertNull(DebugPress.parse("A/x"))
  }
}
