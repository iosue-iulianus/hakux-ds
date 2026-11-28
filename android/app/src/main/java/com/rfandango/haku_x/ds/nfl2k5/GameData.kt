package com.rfandango.haku_x.ds.nfl2k5

import android.content.Context
import android.net.Uri
import com.rfandango.haku_x.data.XboxDisc
import com.rfandango.haku_x.ds.DsLog
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.Locale

/**
 * NFL 2K5's packed game data (Visual Concepts' archives), read from the
 * player's own disc image: nothing of the game's is shipped with the app.
 *
 * The archives `vc_53450030/0`..`F`, one run of sectors: archive 0 starts
 * with a u32 count, at +0xC the sixteen archives' lengths in sectors, then at
 * [INDEX] that many (identity, size, sector) entries for every packed file,
 * sectors of 2048 bytes counted from archive 0's start across all sixteen
 * ([locate]). A packed file's identity is the CRC-32 of its name, upper case,
 * in UTF-16 ([identity]). A packed file is a run of resource
 * chunks: a 0x20-byte header (tag, stored size, system bytes, video bytes,
 * [COMPRESSED] when compressed) and the stored body, the game's LZ (see
 * [unlz]). The formats were learnt from 2K Football Mod Tools' notes and
 * decoders (MIT), read as documentation; this code is hakuX DS's own
 * (`tools/vcpack.py` in the project is the same in Python).
 */
class GameData private constructor(private val ch: FileChannel, private val partition: Long) {

  class Chunk(val offset: Int, val tag: String, val stored: Int, val system: Int, val video: Int, val compressed: Boolean)

  companion object {
    private const val SECTOR = 2048L
    private const val VOLUME = 0x10000L + 20 /* the volume descriptor's root directory, past its magic */
    private const val INDEX = 0x9C
    private const val COMPRESSED = 0xFEEDBEEF.toInt()
    private const val MAX_FILE = 16 shl 20

    /** The disc at uri opened for use; null when it can't be read. */
    fun <T> open(context: Context, uri: Uri, use: (GameData) -> T): T? = try {
      context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
        FileInputStream(pfd.fileDescriptor).use { fis ->
          val ch = fis.channel
          XboxDisc.partitionOf(ch)?.let { use(GameData(ch, it)) }
        }
      }
    } catch (e: Exception) {
      DsLog.i("game data: $e")
      null
    }

    /** The disc image at [file] opened for use (the host: tests and the PC harness's check). */
    internal fun <T> openFile(file: java.io.File, use: (GameData) -> T): T? =
      FileInputStream(file).use { fis ->
        val ch = fis.channel
        XboxDisc.partitionOf(ch)?.let { use(GameData(ch, it)) }
      }

    /** A packed file's identity: the CRC-32 of its name in upper case, UTF-16 (global.iff: 0x8EE9EEED). */
    fun identity(name: String): Int {
      val crc = java.util.zip.CRC32()
      crc.update(name.uppercase(Locale.ROOT).toByteArray(Charsets.UTF_16LE))
      return crc.value.toInt()
    }

    /**
     * Where a packed file lies, from archive 0's head (its count, the
     * archives' lengths in sectors at +0xC, the index at [INDEX]): (archive,
     * its first sector within that archive, its length), or null.
     */
    fun locate(head: ByteBuffer, identity: Int): Triple<Int, Long, Int>? {
      val count = head.getInt(0)
      for (i in 0 until count) {
        val e = INDEX + 12 * i
        if (e + 12 > head.limit()) return null
        if (head.getInt(e) != identity) continue
        var sector = head.getInt(e + 8).toLong() and 0xFFFFFFFFL
        for (k in 0 until 16) {
          val n = head.getInt(0xC + 4 * k).toLong() and 0xFFFFFFFFL
          if (sector < n) return Triple(k, sector, head.getInt(e + 4))
          sector -= n
        }
        return null
      }
      return null
    }

    /** The resource chunks of a packed file. */
    fun chunks(data: ByteArray): List<Chunk> {
      val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
      val out = ArrayList<Chunk>()
      var o = 0
      while (o + 0x20 <= data.size) {
        val tag = String(data, o, 4, Charsets.ISO_8859_1)
        if (!tag.all { it in ' '..'~' }) break
        val stored = b.getInt(o + 4)
        if (stored <= 0 || o + 0x20 + stored > data.size) break
        out += Chunk(o, tag, stored, b.getInt(o + 8), b.getInt(o + 12), b.getInt(o + 16) == COMPRESSED)
        o += 0x20 + stored
      }
      return out
    }

    /** A chunk's body: its system part then its video part. */
    fun body(data: ByteArray, c: Chunk): ByteArray =
      if (c.compressed) unlz(data, c.offset + 0x20) else data.copyOfRange(c.offset + 0x20, c.offset + 0x20 + c.stored)

    /**
     * The game's LZ: output size u32, a tag u32, the distance's bit count u8,
     * then tokens under flag bytes read low bit first: 0 a literal byte, 1 a
     * u16 holding the distance (low bits) and the length less 3 (high bits),
     * copied last byte first (as the game's decoder does).
     */
    fun unlz(s: ByteArray, at: Int): ByteArray {
      fun u8(i: Int) = s[i].toInt() and 0xFF
      val size = u8(at) or (u8(at + 1) shl 8) or (u8(at + 2) shl 16) or (u8(at + 3) shl 24)
      require(size in 0..MAX_FILE) { "LZ size $size" }
      val bits = u8(at + 8)
      val mask = (1 shl bits) - 1
      val out = ByteArray(size)
      var src = at + 9
      var dst = 0
      var flags = 0
      var bit = 8
      while (dst < size) {
        if (bit == 8) {
          flags = u8(src++)
          bit = 0
        }
        if (flags shr bit and 1 != 0) {
          val code = u8(src) or (u8(src + 1) shl 8)
          src += 2
          val dist = code and mask
          val n = (code shr bits) + 3
          require(dist in 1..dst && dst + n <= size) { "LZ match at $dst" }
          for (k in n - 1 downTo 0) out[dst + k] = out[dst - dist + k]
          dst += n
        } else {
          out[dst++] = s[src++]
        }
        bit++
      }
      return out
    }
  }

  private fun read(pos: Long, n: Int): ByteBuffer {
    val buf = ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN)
    var at = pos
    while (buf.hasRemaining()) {
      val got = ch.read(buf, at)
      require(got > 0) { "disc read at $pos" }
      at += got
    }
    buf.flip()
    return buf
  }

  /** A file's (start sector, size) by its path from the root, or null. */
  fun lookup(path: String): Pair<Long, Int>? {
    val vd = read(partition + VOLUME, 8)
    var sector = vd.int.toLong() and 0xFFFFFFFFL
    var size = vd.int
    for (part in path.split('/').filter { it.isNotEmpty() }) {
      if (size <= 0 || size > (1 shl 20)) return null
      val dir = read(partition + sector * SECTOR, size)
      val e = find(dir, part.lowercase(Locale.ROOT)) ?: return null
      sector = e.first
      size = e.second
    }
    return sector to size
  }

  /** An entry of a directory (an XDVDFS binary tree): (sector, size). */
  private fun find(dir: ByteBuffer, wanted: String): Pair<Long, Int>? {
    fun search(o: Int, depth: Int): Pair<Long, Int>? {
      if (depth > 64 || o < 0 || o + 14 > dir.capacity()) return null
      val left = dir.getShort(o).toInt() and 0xFFFF
      val right = dir.getShort(o + 2).toInt() and 0xFFFF
      if (left == 0xFFFF) return null
      val nameLen = dir.get(o + 13).toInt() and 0xFF
      if (o + 14 + nameLen > dir.capacity()) return null
      val name = String(ByteArray(nameLen) { dir.get(o + 14 + it) }, Charsets.ISO_8859_1).lowercase(Locale.ROOT)
      if (name == wanted) return (dir.getInt(o + 4).toLong() and 0xFFFFFFFFL) to dir.getInt(o + 8)
      if (left != 0) search(left * 4, depth + 1)?.let { return it }
      if (right != 0) search(right * 4, depth + 1)?.let { return it }
      return null
    }
    return search(0, 0)
  }

  /** A packed file by its identity ([identity] of its name), from whichever archive holds it, or null. */
  fun packed(identity: Int): ByteArray? {
    val (sector0, size0) = lookup("vc_53450030/0") ?: return null
    val base = partition + sector0 * SECTOR
    val count = read(base, 4).int
    if (count !in 1..65536 || INDEX + 12L * count > size0) return null
    val (archive, sector, length) = locate(read(base, INDEX + 12 * count), identity) ?: return null
    val (start, size) = (if (archive == 0) sector0 to size0 else lookup("vc_53450030/%X".format(archive))) ?: return null
    if (length !in 1..MAX_FILE || sector * SECTOR + length > (size.toLong() and 0xFFFFFFFFL)) return null
    return ByteArray(length).also { read(partition + start * SECTOR + sector * SECTOR, length).get(it) }
  }
}
