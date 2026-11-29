package com.rfandango.haku_x.ds

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The game's memory as the core hands it over (native/ds: physical RAM and
 * its page table, a u32 a 4 KiB guest page, physical address | 1), on RAM
 * and a table built here.
 */
class GameMemoryTest {

  private val pages = 16

  private fun ram(): ByteBuffer {
    val b = ByteBuffer.allocateDirect(pages * 4096).order(ByteOrder.LITTLE_ENDIAN)
    for (i in 0 until pages * 4096) b.put(i, (i * 7 + i / 4096).toByte())
    return b
  }

  private fun table(): ByteBuffer {
    val t = ByteBuffer.allocateDirect(4 shl 20).order(ByteOrder.LITTLE_ENDIAN)
    fun map(va: Long, pa: Int) = t.putInt(((va ushr 12) * 4).toInt(), pa)
    map(0x10000, 3 * 4096 or 1)          // guest 0x10000: physical page 3
    map(0x11000, 9 * 4096 or 1)          // the next guest page elsewhere
    map(0xD0000000, 2 * 4096)            // without its valid bit
    map(0xD0001000, pages * 4096 or 1)   // valid, past the end of RAM
    map(0x80000000, 0 or 1)              // the contiguous window's first page
    map(0xFFFFF000, 1 * 4096 or 1)       // the space's last page
    return t
  }

  private fun byteAt(ram: ByteBuffer, pa: Int) = ram.get(pa).toInt() and 0xFF

  @Test fun aGuestAddressThroughThePageTable() {
    val ram = ram()
    val m = GameMemory.over(ram, table())
    assertEquals(3 * 4096, m.phys(0x10000))
    assertEquals(3 * 4096 + 0xABC, m.phys(0x10ABC))
    assertEquals(9 * 4096, m.phys(0x11000))
    assertEquals(4, m.phys(0x80000004.toInt()))           // addresses above 2 GiB: negative ints
    assertEquals(4096 + 0xFFF, m.phys(-1))
    assertEquals(byteAt(ram, 3 * 4096 + 0xABC), m.u8(0x10ABC))
  }

  @Test fun anUnmappedPage() {
    val m = GameMemory.over(ram(), table())
    assertEquals(-1, m.phys(0))
    assertEquals(-1, m.phys(0x12000))
    assertEquals(-1, m.phys(0xD0000010.toInt()))
    assertEquals(-1, m.phys(0xD0001010.toInt()))
    assertEquals(null, m.utf16(0x12000))
    assertFalse(m.read(0x11FF0, ByteArray(32)))           // runs off the mapped pages
    val pairs = m.mappedPages().toList().chunked(2).map { it[0] to it[1] }
    assertEquals(listOf(0x10000 to 3 * 4096, 0x11000 to 9 * 4096, 0x80000000.toInt() to 0,
                        0xFFFFF000.toInt() to 4096), pairs)
  }

  @Test fun aReadAcrossPagesFollowsEachPage() {
    val ram = ram()
    val m = GameMemory.over(ram, table())
    val got = ByteArray(32)
    assertTrue(m.read(0x10FF0, got))
    val want = ByteArray(32) { i -> ram.get(if (i < 16) 3 * 4096 + 0xFF0 + i else 9 * 4096 + i - 16) }
    assertArrayEquals(want, got)
  }

  @Test fun readOnlyAndNothingWritten() {
    val ram = ram()
    val table = table()
    val before = ByteArray(ram.capacity()).also { ram.duplicate().get(it) }
    val m = GameMemory.over(ram, table)
    for (f in listOf("ram", "pages")) {
      val held = GameMemory::class.java.getDeclaredField(f).apply { isAccessible = true }.get(m) as ByteBuffer
      assertTrue("$f is read only", held.isReadOnly)
    }
    m.read(0x10000, ByteArray(8192))
    m.u32(0x10ABC)
    m.utf16(0x10000)
    m.mappedPages()
    val after = ByteArray(ram.capacity()).also { ram.duplicate().get(it) }
    assertArrayEquals(before, after)
    assertEquals(0, ram.position())                         // the core's buffer's own position untouched
  }
}
