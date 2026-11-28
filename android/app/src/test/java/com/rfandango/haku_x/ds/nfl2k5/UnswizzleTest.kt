package com.rfandango.haku_x.ds.nfl2k5

import org.junit.Assert.assertArrayEquals
import org.junit.Test

/** The Xbox texture swizzle undone, against a plain bit-by-bit reference. */
class UnswizzleTest {

  /** Where texel (x, y) lies in a swizzled w x h texture: x and y bits interleaved from the lowest, x first. */
  private fun swizzledIndex(x: Int, y: Int, w: Int, h: Int): Int {
    var i = 0
    var bit = 0
    var k = 0
    while ((1 shl k) < w || (1 shl k) < h) {
      if ((1 shl k) < w) {
        i = i or ((x shr k and 1) shl bit)
        bit++
      }
      if ((1 shl k) < h) {
        i = i or ((y shr k and 1) shl bit)
        bit++
      }
      k++
    }
    return i
  }

  private fun check(w: Int, h: Int) {
    val linear = ByteArray(w * h) { (it * 7 + 3).toByte() }
    val swizzled = ByteArray(w * h)
    for (y in 0 until h) for (x in 0 until w) swizzled[swizzledIndex(x, y, w, h)] = linear[y * w + x]
    assertArrayEquals(linear, unswizzle(swizzled, 0, w, h))
  }

  @Test fun square() = check(16, 16)
  @Test fun wide() = check(256, 128) /* a font's sheet */
  @Test fun wider() = check(128, 64) /* the play-call sprites */
  @Test fun tall() = check(32, 128)

  @Test
  fun anOffsetIntoABody() {
    val w = 8
    val h = 4
    val body = ByteArray(10) + ByteArray(w * h) { it.toByte() }
    val plain = unswizzle(body.copyOfRange(10, body.size), 0, w, h)
    assertArrayEquals(plain, unswizzle(body, 10, w, h))
  }
}
