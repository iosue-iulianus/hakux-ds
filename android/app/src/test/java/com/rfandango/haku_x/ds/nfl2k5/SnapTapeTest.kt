package com.rfandango.haku_x.ds.nfl2k5

import com.rfandango.haku_x.ds.SnapTape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** debug.hakux.ds.dumpseq's value and the tape's index, as SnapTape reads and writes them. */
class SnapTapeTest {
  @Test
  fun aTapeRequestNamesItsCountAndSpacing() {
    assertEquals(SnapTape.Request("line", 10, 30), SnapTape.parse("line"))
    assertEquals(SnapTape.Request("line-2", 20, 15), SnapTape.parse("line-2:20:15"))
    assertEquals(SnapTape.Request("a_b", 5, 30), SnapTape.parse("a_b:5"))
    assertEquals(SnapTape.Request("ab", 1, 1), SnapTape.parse("a/b:1:1")) /* no path out of its folder */
    assertNull(SnapTape.parse(""))
    assertNull(SnapTape.parse("x:0"))
    assertNull(SnapTape.parse("x:${SnapTape.MAX + 1}"))
    assertNull(SnapTape.parse("x:5:0"))
    assertNull(SnapTape.parse("x:five"))
    assertNull(SnapTape.parse("x:1:2:3"))
    assertEquals("007.snap frame=1234 ms=56789 copy-us=12000 write-ms=310", SnapTape.indexLine(7, 1234, 56789, 12000, 310))
  }
}
