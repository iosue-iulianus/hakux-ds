package com.rfandango.haku_x.ds

import java.io.OutputStream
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

    /**
     * Over plain buffers (tests, the PC harness's snapshots): [ram] the
     * pages' bytes, [pages] a u32 a 4 KiB guest page as the core's own
     * table has it (the page's offset in ram with bit 0 set; 0 unmapped).
     */
    internal fun over(ram: ByteBuffer, pages: ByteBuffer): GameMemory = GameMemory(
      ram.asReadOnlyBuffer().order(ByteOrder.LITTLE_ENDIAN),
      pages.asReadOnlyBuffer().order(ByteOrder.LITTLE_ENDIAN),
    )

    /** Guest pages by their virtual address (a test's memory, built in the test). */
    internal fun of(pages: Map<Int, ByteArray>): GameMemory {
      val ram = ByteBuffer.allocate(pages.size * 4096)
      val table = ByteBuffer.allocate(PAGE_TABLE).order(ByteOrder.LITTLE_ENDIAN)
      for ((i, e) in pages.entries.withIndex()) {
        require(e.key and 4095 == 0 && e.value.size == 4096) { "a page: 4 KiB at a 4 KiB boundary" }
        ram.position(i * 4096)
        ram.put(e.value)
        table.putInt((e.key ushr 12) * 4, (i * 4096) or 1)
      }
      ram.clear()
      return over(ram, table)
    }

    /**
     * A snapshot, read by guest address as the game's own memory:
     * - HXSNAP1, the PC harness's (`pc/drive.py snap`): "HXSNAP1\0", a u32
     *   count, that many u32 page addresses, then the pages in order;
     * - HXSNAP2, the Duo's ([writeSnapshot]): "HXSNAP2\0", a u32 count, the
     *   u32 size of physical RAM, that many (guest page, physical address)
     *   u32 pairs from the core's page table, then physical RAM whole.
     */
    internal fun snapshot(data: ByteArray): GameMemory {
      val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
      val magic = String(data, 0, 7, Charsets.ISO_8859_1)
      if (magic == "HXSNAP2") return snapshot2(data, b)
      require(magic == "HXSNAP1") { "not a snapshot (HXSNAP1 or HXSNAP2)" }
      val n = b.getInt(8)
      val first = 12 + 4 * n
      require(first + n.toLong() * 4096 <= data.size) { "a short snapshot" }
      val table = ByteBuffer.allocate(PAGE_TABLE).order(ByteOrder.LITTLE_ENDIAN)
      for (i in 0 until n) table.putInt((b.getInt(12 + 4 * i) ushr 12) * 4, (i * 4096) or 1)
      val ram = ByteBuffer.wrap(data, first, n * 4096).slice()
      return over(ram, table)
    }

    private fun snapshot2(data: ByteArray, b: ByteBuffer): GameMemory {
      val n = b.getInt(8)
      val size = b.getInt(12)
      val first = 16 + 8 * n
      require(n >= 0 && size >= 0 && first.toLong() + size <= data.size) { "a short snapshot" }
      val table = ByteBuffer.allocate(PAGE_TABLE).order(ByteOrder.LITTLE_ENDIAN)
      for (i in 0 until n) {
        val va = b.getInt(16 + 8 * i)
        val pa = b.getInt(20 + 8 * i)
        require(pa and 4095 == 0 && pa >= 0 && pa.toLong() + 4096 <= size) { "a page outside RAM" }
        table.putInt((va ushr 12) * 4, pa or 1)
      }
      return over(ByteBuffer.wrap(data, first, size).slice(), table)
    }

    /** Writes an HXSNAP2 snapshot ([snapshot]): [pages] from [GameMemory.mappedPages], [ram] a copy of physical RAM. */
    fun writeSnapshot(out: OutputStream, pages: IntArray, ram: ByteArray) {
      val head = ByteBuffer.allocate(16 + 4 * pages.size).order(ByteOrder.LITTLE_ENDIAN)
      head.put("HXSNAP2\u0000".toByteArray(Charsets.ISO_8859_1))
      head.putInt(pages.size / 2)
      head.putInt(ram.size)
      for (v in pages) head.putInt(v)
      out.write(head.array())
      out.write(ram)
    }

    /** The page table's size: a u32 for each 4 KiB page of the 4 GiB guest space. */
    private const val PAGE_TABLE = 4 shl 20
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

  /** Every mapped guest page: (guest address, physical address) pairs from the core's page table, in guest order. */
  fun mappedPages(): IntArray {
    val out = ArrayList<Int>()
    val n = pages.capacity() / 4
    for (i in 0 until n) {
      val e = pages.getInt(i * 4)
      if (e and 1 == 0) continue
      val pa = e and 0xFFF.inv()
      if (pa < 0 || pa + 4096 > ram.capacity()) continue
      out += i shl 12
      out += pa
    }
    return out.toIntArray()
  }

  /** By physical address (memory dumps, RAM compares). */
  fun readPhys(pa: Int, dst: ByteArray, off: Int = 0, len: Int = dst.size - off) {
    ram.duplicate().apply { position(pa) }.get(dst, off, len)
  }
}
