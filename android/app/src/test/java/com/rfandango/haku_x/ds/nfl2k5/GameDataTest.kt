package com.rfandango.haku_x.ds.nfl2k5

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The game's packed data, on streams and chunks built here (no game data in the tests). */
class GameDataTest {

  /** An LZ stream: the output size, a tag, the distance bits, then tokens (null a literal from text, else (distance, length)). */
  private fun stream(size: Int, bits: Int, tokens: List<Any>): ByteArray {
    val out = ByteArrayOutputStream()
    fun u32(v: Int) = repeat(4) { out.write(v shr (8 * it) and 0xFF) }
    u32(size)
    u32(1)
    out.write(bits)
    for (group in tokens.chunked(8)) {
      var flags = 0
      group.forEachIndexed { i, t -> if (t is Pair<*, *>) flags = flags or (1 shl i) }
      out.write(flags)
      for (t in group) {
        if (t is Pair<*, *>) {
          val code = (t.first as Int) or (((t.second as Int) - 3) shl bits)
          out.write(code and 0xFF)
          out.write(code shr 8 and 0xFF)
        } else out.write((t as Char).code)
      }
    }
    return out.toByteArray()
  }

  @Test
  fun literalsOnly() {
    val s = stream(5, 11, "hello".toList())
    assertArrayEquals("hello".toByteArray(), GameData.unlz(s, 0))
  }

  @Test
  fun aMatchRepeatsEarlierBytes() {
    // "abcd" then copy 4 back, 4 long: "abcdabcd"
    val s = stream(8, 11, "abcd".toList() + (4 to 4))
    assertArrayEquals("abcdabcd".toByteArray(), GameData.unlz(s, 0))
  }

  @Test
  fun anOverlappingMatchCopiesLastByteFirst() {
    // The game copies a match from its end back: distance 1, length 4 after "ab"
    // fills out[5], out[4], out[3] from bytes not yet written (zero) and only
    // then out[2] from 'b', unlike LZSS (which would give "abbbbb").
    val s = stream(6, 11, "ab".toList() + (1 to 4))
    val out = GameData.unlz(s, 0)
    assertArrayEquals(byteArrayOf('a'.code.toByte(), 'b'.code.toByte(), 'b'.code.toByte(), 0, 0, 0), out)
  }

  @Test
  fun moreThanEightTokensReadANewFlagByte() {
    val text = "0123456789AB"
    val s = stream(text.length + 3, 12, text.toList() + (12 to 3))
    assertArrayEquals((text + "012").toByteArray(), GameData.unlz(s, 0))
  }

  @Test
  fun theDistanceBitsSplitTheCode() {
    // 10 distance bits: the length sits higher in the code than with 11
    val s = stream(6, 10, "xyz".toList() + (3 to 3))
    assertArrayEquals("xyzxyz".toByteArray(), GameData.unlz(s, 0))
  }

  @Test(expected = IllegalArgumentException::class)
  fun aMatchBeforeTheStartIsRefused() {
    GameData.unlz(stream(4, 11, listOf('a', 2 to 3)), 0)
  }

  /** A chunk: tag, stored size, system and video sizes, the compressed mark (or not), then the body. */
  private fun chunk(tag: String, body: ByteArray, system: Int, video: Int, compressed: Boolean): ByteArray {
    val out = ByteArrayOutputStream()
    fun u32(v: Int) = repeat(4) { out.write(v shr (8 * it) and 0xFF) }
    out.write(tag.toByteArray())
    u32(body.size)
    u32(system)
    u32(video)
    u32(if (compressed) 0xFEEDBEEF.toInt() else 0)
    repeat(3) { u32(0) }
    out.write(body)
    return out.toByteArray()
  }

  @Test
  fun chunksAreWalkedAndDecoded() {
    val packed = stream(7, 11, "font".toList() + (4 to 3))
    val a = chunk("FONT", packed, 4, 3, compressed = true)
    val b = chunk("TXTR", "raw!".toByteArray(), 2, 2, compressed = false)
    val data = a + b
    val list = GameData.chunks(data)
    assertEquals(2, list.size)
    assertEquals("FONT", list[0].tag)
    assertTrue(list[0].compressed)
    assertEquals(4, list[0].system)
    assertEquals(a.size, list[1].offset)
    assertFalse(list[1].compressed)
    assertArrayEquals("fontfon".toByteArray(), GameData.body(data, list[0]))
    assertArrayEquals("raw!".toByteArray(), GameData.body(data, list[1]))
  }

  @Test
  fun theWalkStopsAtSomethingThatIsNotAChunk() {
    val data = chunk("FONT", ByteArray(4), 2, 2, compressed = false) + ByteArray(0x40)
    assertEquals(1, GameData.chunks(data).size)
  }

  @Test
  fun aPackedFilesIdentityIsTheCrcOfItsNameUpperCaseInUtf16() {
    assertEquals(0x8EE9EEED.toInt(), GameData.identity("global.iff"))
    assertEquals(GameData.identity("GLOBAL.IFF"), GameData.identity("global.iff"))
  }

  /** Archive 0's head: the count, the archives' lengths in sectors at +0xC, the index at 0x9C. */
  private fun head(lengths: List<Int>, entries: List<Triple<Int, Int, Int>>): ByteBuffer {
    val b = ByteBuffer.allocate(0x9C + 12 * entries.size).order(ByteOrder.LITTLE_ENDIAN)
    b.putInt(0, entries.size)
    lengths.forEachIndexed { k, n -> b.putInt(0xC + 4 * k, n) }
    entries.forEachIndexed { i, (id, size, sector) ->
      b.putInt(0x9C + 12 * i, id)
      b.putInt(0x9C + 12 * i + 4, size)
      b.putInt(0x9C + 12 * i + 8, sector)
    }
    return b
  }

  @Test
  fun aPackedFilesSectorCountsAcrossTheArchives() {
    val h = head(listOf(10, 20, 30), listOf(Triple(7, 100, 5), Triple(8, 200, 15), Triple(9, 300, 31)))
    assertEquals(Triple(0, 5L, 100), GameData.locate(h, 7))
    assertEquals(Triple(1, 5L, 200), GameData.locate(h, 8))
    assertEquals(Triple(2, 1L, 300), GameData.locate(h, 9))
    assertEquals(null, GameData.locate(h, 10))
  }

  @Test
  fun aSectorPastEveryArchiveIsNotFound() {
    assertEquals(null, GameData.locate(head(listOf(10), listOf(Triple(7, 100, 12))), 7))
  }
}
