package com.rfandango.haku_x.ds.nfl2k5

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.SystemClock
import com.rfandango.haku_x.NativeCoreActivity
import com.rfandango.haku_x.ds.DsLog
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * NFL 2K5's own play-call lettering and sprites, read from the player's disc
 * (global.iff, in archive 0): the play cards' font (font8) and the play-call
 * sprite sheet (`playcall_icons`: the A, B, X, Y orbs, the L badge, the
 * lineman's square, the defender's x, the jersey ring). Loaded once, off the
 * UI thread; until then (or if the disc can't be read) the page draws its own.
 */
object GameArt {
  private const val GLOBAL = 0x8EE9EEED.toInt() /* global.iff */
  private const val FONT_INDEX = 7 /* font8: the 8th FONT chunk */

  enum class Icon(val col: Int, val row: Int) { A(0, 0), B(1, 0), X(2, 0), Y(3, 0), L(0, 1), SQUARE(1, 1), CROSS(2, 1), RING(3, 1) }

  @Volatile var font: GameFont? = null
    private set
  @Volatile var icons: Map<Icon, Bitmap>? = null
    private set
  @Volatile private var started = false

  /** The disc the game runs from: the activity's own (its intent, else hakuX's saved choice). */
  private fun discUri(context: Context): Uri? {
    val a = context as? Activity
    val s = a?.intent?.getStringExtra(NativeCoreActivity.EXTRA_DVD_URI)
      ?: context.getSharedPreferences("x1box_prefs", Context.MODE_PRIVATE).getString("dvdUri", null)
    return s?.takeIf { it.isNotBlank() }?.let(Uri::parse)
  }

  /** The art from an open disc, now (the background load's work; the host's tests call it directly). */
  internal fun read(disc: GameData) {
    val data = disc.packed(GLOBAL) ?: return
    val chunks = GameData.chunks(data)
    try {
      chunks.filter { it.tag == "FONT" }.getOrNull(FONT_INDEX)?.let { c ->
        font = GameFont.parse(GameData.body(data, c), c.system)
      }
      for (c in chunks) {
        if (c.tag != "TXTR") continue
        val body = GameData.body(data, c)
        if (Textures.name(body) == "playcall_icons") {
          val sheet = Textures.decode(body, c.system) ?: break
          icons = Icon.values().associateWith { Bitmap.createBitmap(sheet, it.col * 32, it.row * 32, 32, 32) }
          break
        }
      }
    } catch (e: IllegalArgumentException) {
      DsLog.i("game art: $e")
    }
  }

  /**
   * The disc, opened again for what is read later (the end zones, a game's
   * own): the device's from [load], the host's from [useHostDisc].
   */
  @Volatile private var disc: ((use: (GameData) -> Unit) -> Unit)? = null
  /* the host reads at once, so a render has what it asked for */
  @Volatile private var synchronous = false

  /** The end zones of the field last asked for ([endZones]) and their art once read (null: none found). */
  @Volatile private var zones: Pair<EndZones.Field, EndZones.Art?>? = null
  @Volatile private var zonesWanted: EndZones.Field? = null

  /** Counts the art read since the start: the page redraws when it changes. */
  @Volatile var version = 0
    private set

  /**
   * The end zones' art for a game's field, or null until read: asking starts
   * the read (in the background on the device), once a field.
   */
  fun endZones(field: EndZones.Field): EndZones.Art? {
    zones?.let { if (it.first == field) return it.second }
    if (zonesWanted == field) return null
    val open = disc ?: return null
    zonesWanted = field
    val work = {
      val t0 = SystemClock.elapsedRealtime()
      var art: EndZones.Art? = null
      try {
        open { d -> art = EndZones.read(d, field) }
      } catch (e: RuntimeException) {
        DsLog.i("end zones: $e")
      }
      zones = field to art
      version++
      DsLog.i("end zones for $field: ${if (art != null) "read" else "missing"} in ${SystemClock.elapsedRealtime() - t0} ms")
    }
    if (synchronous) work() else Thread(work, "ds-end-zones").start()
    return zones?.takeIf { it.first == field }?.second
  }

  /** The host's disc image (tests, the PC harness's check): read from at once. */
  internal fun useHostDisc(file: java.io.File) {
    synchronous = true
    disc = { use -> GameData.openFile(file) { use(it) } }
  }

  /** The end zones' art set directly (the host's renders, on art built in the test). */
  internal fun setEndZones(field: EndZones.Field, art: EndZones.Art?) {
    zones = field to art
    zonesWanted = field
  }

  /** Loads the art in the background, once. */
  fun load(context: Context) {
    if (started) return
    started = true
    val uri = discUri(context) ?: return
    val app = context.applicationContext
    disc = { use -> GameData.open(app, uri) { use(it) } }
    Thread({
      val t0 = SystemClock.elapsedRealtime()
      GameData.open(app, uri) { disc -> read(disc) }
      version++
      DsLog.i("game art: font ${if (font != null) "read" else "missing"}, icons ${if (icons != null) "read" else "missing"} in ${SystemClock.elapsedRealtime() - t0} ms")
    }, "ds-game-art").start()
  }
}

/** Xbox swizzle (x and y bits interleaved from the lowest, x first) undone, for 8-bit texels. */
internal fun unswizzle(src: ByteArray, at: Int, w: Int, h: Int): ByteArray {
  val xb = 31 - Integer.numberOfLeadingZeros(w)
  val yb = 31 - Integer.numberOfLeadingZeros(h)
  val xs = IntArray(w)
  val ys = IntArray(h)
  var pos = 0
  for (k in 0 until maxOf(xb, yb)) {
    if (k < xb) {
      for (v in 0 until w) if (v shr k and 1 != 0) xs[v] = xs[v] or (1 shl pos)
      pos++
    }
    if (k < yb) {
      for (v in 0 until h) if (v shr k and 1 != 0) ys[v] = ys[v] or (1 shl pos)
      pos++
    }
  }
  return ByteArray(w * h) { i -> src[at + xs[i % w] + ys[i / w]] }
}

/**
 * A FONT chunk: its system part (+0x30 the first and last character, +0x3C
 * the space's advance, +0x40 the line height; from +0x100 a 0x60-byte record
 * a character: the advance, four corners as (x, y) floats 16 bytes apart from
 * +0x10, then u0 v0 u1 v1 at +0x50) and its video part (an 8-bit swizzled
 * sheet, then a 256-colour palette whose alpha is the glyphs' coverage).
 */
class GameFont private constructor(
  private val sheet: Bitmap,
  private val first: Int,
  private val glyphs: Array<Glyph?>,
  private val space: Int,
  val line: Int,
) {
  private class Glyph(val advance: Int, val box: RectF, val src: Rect)

  companion object {
    private val SIZES = mapOf(17408 to (128 to 128), 33792 to (256 to 128), 66560 to (256 to 256))

    fun parse(body: ByteArray, system: Int): GameFont {
      val b = ByteBuffer.wrap(body).order(ByteOrder.LITTLE_ENDIAN)
      val (w, h) = SIZES[body.size - system] ?: throw IllegalArgumentException("font sheet of ${body.size - system} bytes")
      val texels = unswizzle(body, system, w, h)
      val palette = system + w * h
      val alpha = ByteArray(w * h) { body[palette + 4 * (texels[it].toInt() and 0xFF) + 3] }
      val sheet = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
      sheet.copyPixelsFromBuffer(ByteBuffer.wrap(alpha))
      val first = b.getShort(0x30).toInt() and 0xFFFF
      val last = b.getShort(0x32).toInt() and 0xFFFF
      val glyphs = Array(last - first + 1) { i ->
        val o = 0x100 + 0x60 * i
        if (o + 0x60 > system) null
        else Glyph(
          b.getInt(o),
          RectF(b.getFloat(o + 0x10), b.getFloat(o + 0x14), b.getFloat(o + 0x40), b.getFloat(o + 0x44)),
          Rect(
            Math.round(b.getFloat(o + 0x50) * w), Math.round(b.getFloat(o + 0x54) * h),
            Math.round(b.getFloat(o + 0x58) * w), Math.round(b.getFloat(o + 0x5C) * h),
          ),
        )
      }
      return GameFont(sheet, first, glyphs, b.getInt(0x3C).coerceIn(2, 64), b.getInt(0x40).coerceIn(8, 128))
    }
  }

  private fun glyph(c: Char): Glyph? = glyphs.getOrNull(c.code - first)

  /** The width of s at scale (1: the game's own pixels). */
  fun width(s: String, scale: Float): Float = s.sumOf { (glyph(it)?.advance ?: space).toDouble() }.toFloat() * scale

  /** s drawn with its line's top at (x, top), in paint's colour (the sheet is coverage only). */
  fun draw(c: Canvas, s: String, x: Float, top: Float, scale: Float, paint: Paint) {
    var pen = x
    val dst = RectF()
    for (ch in s) {
      val g = glyph(ch)
      if (g == null) {
        pen += space * scale
        continue
      }
      if (!g.src.isEmpty) {
        dst.set(pen + g.box.left * scale, top + g.box.top * scale, pen + g.box.right * scale, top + g.box.bottom * scale)
        c.drawBitmap(sheet, g.src, dst, paint)
      }
      pen += g.advance * scale
    }
  }
}

/**
 * TXTR chunks: the system part has "TXTR" at +0xC, the name's offset less
 * 0xF at +0x10 (UTF-16), a descriptor's offset less 0x13 at +0x14; the
 * descriptor from its +4: the texels' and the palette's offsets in the video
 * part, a format word (bits 8 to 15 the format, 20 to 23 and 24 to 27 log2
 * width and height), an explicit size (0: the format word's). Only what the
 * play-call sprites need: P8 (format 0x0B, palette BGRA).
 */
internal object Textures {
  fun name(body: ByteArray): String? {
    if (body.size < 0x20 || String(body, 0xC, 4, Charsets.ISO_8859_1) != "TXTR") return null
    val b = ByteBuffer.wrap(body).order(ByteOrder.LITTLE_ENDIAN)
    val at = b.getInt(0x10) + 0xF
    if (at !in 0x18 until body.size) return null
    val sb = StringBuilder()
    var o = at
    while (o + 1 < body.size && sb.length < 64) {
      val c = (body[o].toInt() and 0xFF) or ((body[o + 1].toInt() and 0xFF) shl 8)
      if (c == 0) break
      sb.append(c.toChar())
      o += 2
    }
    return sb.toString()
  }

  fun decode(body: ByteArray, system: Int): Bitmap? {
    val b = ByteBuffer.wrap(body).order(ByteOrder.LITTLE_ENDIAN)
    return p8(body, system, b.getInt(0x14) + 0x13 + 4)?.bitmap()
  }

  /** A decoded texture: its size and its texels as ARGB, row by row. */
  class Image(val w: Int, val h: Int, val argb: IntArray) {
    fun bitmap(): Bitmap = Bitmap.createBitmap(argb, w, h, Bitmap.Config.ARGB_8888)
  }

  /**
   * A P8 texture from its descriptor at [desc] (in the system part): the
   * texels' and the palette's offsets in the video part (from [system]), the
   * format word, an explicit size (0: the format word's). The play-call
   * sprites' and the end zones' format; null for any other, or out of range.
   */
  fun p8(body: ByteArray, system: Int, desc: Int): Image? {
    if (desc < 0 || desc + 16 > body.size) return null
    val b = ByteBuffer.wrap(body).order(ByteOrder.LITTLE_ENDIAN)
    val pix = b.getInt(desc)
    val pal = b.getInt(desc + 4)
    val fmt = b.getInt(desc + 8)
    if (b.getInt(desc + 12) != 0 || fmt shr 8 and 0xFF != 0x0B) return null
    val w = 1 shl (fmt shr 20 and 15)
    val h = 1 shl (fmt shr 24 and 15)
    if (pix < 0 || pal < 0 || system.toLong() + pix + w * h > body.size || system.toLong() + pal + 1024 > body.size) return null
    val idx = unswizzle(body, system + pix, w, h)
    val p = system + pal
    val argb = IntArray(w * h) { i ->
      val e = p + 4 * (idx[i].toInt() and 0xFF)
      val blue = body[e].toInt() and 0xFF
      val green = body[e + 1].toInt() and 0xFF
      val red = body[e + 2].toInt() and 0xFF
      val alpha = body[e + 3].toInt() and 0xFF
      (alpha shl 24) or (red shl 16) or (green shl 8) or blue
    }
    return Image(w, h, argb)
  }
}
