package com.rfandango.haku_x.ds.nfl2k5

import com.rfandango.haku_x.ds.GameMemory
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** Snapshots on the host: the Duo's HXSNAP2 (GameMemory.writeSnapshot) and the PC harness's HXSNAP1 read alike, by guest address. */
class SnapshotFormatTest {
  private fun guest() = GuestRam()
    .u32(0x10000, 0x48454258)
    .utf16(0xB70FFC, "Base Bunch") /* across a page boundary */
    .f32(0xBDFBF8, 1828.8f)
    .u32(0x80001000.toInt(), 7)

  private fun hxsnap2(m: GameMemory): ByteArray {
    val ram = ByteArray(m.size).also { m.readPhys(0, it) }
    return ByteArrayOutputStream().also { GameMemory.writeSnapshot(it, m.mappedPages(), ram) }.toByteArray()
  }

  @Test
  fun theDuosSnapshotReadsBackByGuestAddress() {
    val m = guest().memory()
    val back = GameMemory.snapshot(hxsnap2(m))
    assertEquals(0x48454258, back.u32(0x10000))
    assertEquals("Base Bunch", back.utf16(0xB70FFC))
    assertEquals(1828.8f, back.f32(0xBDFBF8))
    assertEquals(7, back.u32(0x80001000.toInt()))
    assertEquals(-1, back.phys(0x20000))
    assertArrayEquals(m.mappedPages(), back.mappedPages())
  }

  @Test
  fun theHarnesssSnapshotReadsTheSame() {
    val m = guest().memory()
    val pages = m.mappedPages()
    val n = pages.size / 2
    val b = ByteBuffer.allocate(12 + 4 * n + 4096 * n).order(ByteOrder.LITTLE_ENDIAN)
    b.put("HXSNAP1\u0000".toByteArray(Charsets.ISO_8859_1)).putInt(n)
    for (i in 0 until n) b.putInt(pages[2 * i])
    val page = ByteArray(4096)
    for (i in 0 until n) {
      m.read(pages[2 * i], page)
      b.put(page)
    }
    val back = GameMemory.snapshot(b.array())
    assertEquals("Base Bunch", back.utf16(0xB70FFC))
    assertEquals(1828.8f, back.f32(0xBDFBF8))
  }

  @Test(expected = IllegalArgumentException::class)
  fun aShortSnapshotIsRefused() {
    val whole = hxsnap2(guest().memory())
    GameMemory.snapshot(whole.copyOf(whole.size - 1))
  }
}
