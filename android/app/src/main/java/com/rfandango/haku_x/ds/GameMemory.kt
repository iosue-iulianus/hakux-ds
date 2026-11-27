package com.rfandango.haku_x.ds

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The game's memory, read only: typed reads by guest virtual address,
 * straight from the core's view of guest RAM (no copy, no wait on the
 * emulation). Values can change between two reads, as the game runs on.
 * Nothing here can write (a read-only buffer).
 */
class GameMemory private constructor(private val ram: ByteBuffer, private val pages: ByteBuffer) {

  companion object {
    /** The running game's memory, or null before it has booted. */
    fun open(): GameMemory? = try {
      val ram = DsNative.nativeRam()
      val pages = DsNative.nativePageTable()
      if (ram == null || pages == null) null
      else GameMemory(
        ram.asReadOnlyBuffer().order(ByteOrder.LITTLE_ENDIAN),
        pages.asReadOnlyBuffer().order(ByteOrder.LITTLE_ENDIAN),
      )
    } catch (e: UnsatisfiedLinkError) {
      null
    }
  }

  val size: Int get() = ram.capacity()

  /** The physical address of guest address va, or -1 when it isn't mapped (the core's page table, read here). */
  fun phys(va: Int): Int {
    val e = pages.getInt((va ushr 12) * 4)
    if (e and 1 == 0) return -1
    val p = (e and 0xFFF.inv()) or (va and 0xFFF)
    return if (p >= 0 && p < ram.capacity()) p else -1
  }

  private fun pa(va: Int, len: Int): Int {
    val p = phys(va)
    require(p >= 0 && p + len <= ram.capacity()) { "0x%08X isn't mapped".format(va) }
    return p
  }

  fun u8(va: Int): Int = ram.get(pa(va, 1)).toInt() and 0xFF
  fun u16(va: Int): Int = ram.getShort(pa(va, 2)).toInt() and 0xFFFF
  fun u32(va: Int): Int = ram.getInt(pa(va, 4))
  fun f32(va: Int): Float = ram.getFloat(pa(va, 4))

  /**
   * len bytes from va into dst, page by page (a guest range need not be
   * contiguous in physical RAM). False when part of it isn't mapped.
   */
  fun read(va: Int, dst: ByteArray, off: Int = 0, len: Int = dst.size - off): Boolean {
    var done = 0
    while (done < len) {
      val v = va + done
      val p = phys(v)
      if (p < 0) return false
      val n = minOf(len - done, 4096 - (v and 4095))
      ram.duplicate().apply { position(p) }.get(dst, off + done, n)
      done += n
    }
    return true
  }

  /** A UTF-16 string at va, up to its NUL or maxChars; null when it isn't mapped. */
  fun utf16(va: Int, maxChars: Int = 64): String? {
    if (va and 1 != 0 || phys(va) < 0) return null
    val sb = StringBuilder()
    var a = va
    while (sb.length < maxChars) {
      val p = phys(a)
      if (p < 0) break
      val c = ram.getShort(p).toInt().toChar()
      if (c == '\u0000') break
      sb.append(c)
      a += 2
    }
    return sb.toString()
  }

  /** By physical address (memory dumps, RAM compares). */
  fun readPhys(pa: Int, dst: ByteArray, off: Int = 0, len: Int = dst.size - off) {
    ram.duplicate().apply { position(pa) }.get(dst, off, len)
  }
}
