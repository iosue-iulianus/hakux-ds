package com.rfandango.haku_x.ds.nfl2k5

import com.rfandango.haku_x.ds.GameMemory

/** A guest's memory built in a test: values written at virtual addresses, pages made as needed. */
class GuestRam {
  private val pages = HashMap<Int, ByteArray>()

  private fun page(va: Int) = pages.getOrPut(va and 4095.inv()) { ByteArray(4096) }

  fun u8(va: Int, v: Int) = apply { page(va)[va and 4095] = v.toByte() }
  fun u16(va: Int, v: Int) = apply { u8(va, v); u8(va + 1, v shr 8) }
  fun u32(va: Int, v: Int) = apply { u16(va, v); u16(va + 2, v ushr 16) }
  fun f32(va: Int, v: Float) = u32(va, v.toRawBits())
  fun bytes(va: Int, b: ByteArray) = apply { b.forEachIndexed { i, x -> u8(va + i, x.toInt()) } }
  fun utf16(va: Int, s: String) = apply {
    s.forEachIndexed { i, c -> u16(va + 2 * i, c.code) }
    u16(va + 2 * s.length, 0)
  }

  fun memory(): GameMemory = GameMemory.of(pages)
}
