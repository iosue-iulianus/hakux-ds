package com.rfandango.haku_x.ds.nfl2k5

import android.graphics.Bitmap
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The end zones as the game paints them, read from the player's disc at run
 * time (nothing of the game's is shipped), for the turf under the play art.
 *
 * A game loads its stadium (`sNNxx.iff`, its field a scene) and a pack for
 * each team (`NNhxs.iff` the home team's, `NNaxs.iff` the visitor's: NN the
 * team, then h or a, a weather letter, then s or n); the game builds their
 * names at fixed addresses ([PlayCall.field]). A stadium's field scene names
 * its end zones' materials `endzone_N_L`, `_N_M`, `_N_R` and `endzone_S_L`
 * to `_S_R`, each a 256 x 128 texture (left, middle, right as seen from the
 * field). Where the packs are the `s` kind (the game picks them for some
 * stadiums, its default.xbe at 0x62D68), the home pack's `endzone_south_*`
 * and the visitor's `endzone_north_*` paint the two ends instead: each team
 * its own end. South is +z (the home side: Practice's Home 40 is z = +10
 * yards; the field's 20-yard markers `marker_20s*` lie at +2753 cm).
 *
 * Found on the disc and the PC harness (Nov 28, 2026; FINDINGS.md): the
 * scene's layout (a 0x54-byte descriptor of (count, pointer) pairs, its
 * pointers relative to their own field less one; textures 0x20 bytes,
 * materials 0x80, a material's texture pointer at +0x30) learnt from 2K
 * Football Mod Tools' notes (MIT) as documentation; this code is our own.
 */
object EndZones {
  /** The end zone's depth and the goal line's place, cm (10 yards; 50 yards from midfield). */
  const val DEPTH = 10f * Framing.YARD
  const val GOAL = 50f * Framing.YARD

  /**
   * The width the three pieces span together, centred across the field, cm:
   * the Practice stadium's art at Away 10 on the PC (its plate 185 texels,
   * 190 pixels of a 369-pixel card 1064 cm across: about 2.9 cm a texel).
   */
  const val ACROSS = 2150f

  /** The files a game loaded: its stadium and the home and visiting teams' packs (`s32ad.iff`, `13hdn.iff`, `28adn.iff`). */
  data class Field(val stadium: String, val home: String, val away: String) {
    /** The teams paint their own end zones (their packs the `s` kind), not the stadium. */
    val teamsPaint: Boolean get() = home[4] == 's' && away[4] == 's'

    companion object {
      private val STADIUM = Regex("s\\d\\d[a-z][a-z]\\.iff")
      private val PACK = Regex("\\d\\d[ha][a-z][sn]\\.iff")

      /** The three names as the game wrote them, or null if they aren't (no game loaded, another release). */
      fun of(stadium: String?, home: String?, away: String?): Field? {
        val s = stadium?.lowercase() ?: return null
        val h = home?.lowercase() ?: return null
        val a = away?.lowercase() ?: return null
        if (!STADIUM.matches(s) || !PACK.matches(h) || !PACK.matches(a) || h[2] != 'h' || a[2] != 'a') return null
        return Field(s, h, a)
      }
    }
  }

  /**
   * The two ends' art, each its three pieces side by side (768 x 128 in the
   * game's), and the stadium field's own textures where read: its turf
   * (`color_premipped`), its yard numbers (`numbers`: 0's left half, 2, 4
   * over 1, 3, 5) and its midfield logo (`center_logo`).
   */
  class Art(val north: Bitmap, val south: Bitmap, val turf: Bitmap? = null, val numbers: Bitmap? = null, val logo: Bitmap? = null)

  /** The end zones' art of [field] from the disc, or null (a file or a texture not found). */
  fun read(disc: GameData, field: Field): Art? {
    val (north, south) = images(disc, field) ?: return null
    val own = fieldTextures(disc, field)
    return Art(north.bitmap(), south.bitmap(), own["color_premipped"]?.bitmap(), own["numbers"]?.bitmap(), own["center_logo"]?.bitmap())
  }

  /** The stadium field scene's own textures by material: the turf, the yard numbers, the midfield logo. */
  internal fun fieldTextures(disc: GameData, field: Field): Map<String, Textures.Image> {
    val data = disc.packed(GameData.identity(field.stadium)) ?: return emptyMap()
    val c = GameData.chunks(data).firstOrNull { it.tag == "SCNE" } ?: return emptyMap()
    val body = GameData.body(data, c)
    val materials = Scene.materials(body, c.system) ?: return emptyMap()
    return listOf("color_premipped", "numbers", "center_logo").mapNotNull { n ->
      materials[n]?.let { t -> Textures.p8(body, c.system, t + 4)?.let { n to it } }
    }.toMap()
  }

  /**
   * The yard numbers' glyphs in the `numbers` texture (256 x 256 texels):
   * 0 is its left half drawn twice (the second mirrored), the others whole.
   */
  val DIGIT = mapOf(
    0 to android.graphics.Rect(16, 12, 54, 115), 1 to android.graphics.Rect(12, 142, 75, 244),
    2 to android.graphics.Rect(90, 12, 162, 115), 3 to android.graphics.Rect(91, 142, 162, 244),
    4 to android.graphics.Rect(169, 12, 246, 115), 5 to android.graphics.Rect(176, 142, 246, 244),
  )

  /**
   * The field's markings in the turf's own centimetres (the game's play art
   * draws its turf closer than its players, [Framing.turfX]), measured on
   * the Duo's play cards (a 432-pixel card: its hashes 53 % of it apart,
   * 564 cm): the yard numbers centred 488 cm either side of the middle, 49
   * cm tall; the midfield logo 480 cm across (345 on a play card, about
   * 1.2 hash spacings on the formation card, nearer its camera). Along the field the game's
   * camera squashes the turf less than [Framing.turfY] does: the logo's and
   * the digits' depth is [DEEP] times their texels' shape.
   */
  const val NUMBER_CENTRE = 488f
  const val NUMBER_HIGH = 49f
  const val NUMBER_GAP = 8f
  const val LOGO = 480f
  const val DEEP = 1.92f

  /** The two ends' images (north, south), each its pieces joined. */
  internal fun images(disc: GameData, field: Field): Pair<Textures.Image, Textures.Image>? {
    if (field.teamsPaint) {
      val south = packPieces(disc.packed(GameData.identity(field.home)) ?: return null, "south") ?: return null
      val north = packPieces(disc.packed(GameData.identity(field.away)) ?: return null, "north") ?: return null
      return join(north) to join(south)
    }
    val data = disc.packed(GameData.identity(field.stadium)) ?: return null
    val c = GameData.chunks(data).firstOrNull { it.tag == "SCNE" } ?: return null
    return stadiumPieces(GameData.body(data, c), c.system)?.let { (n, s) -> join(n) to join(s) }
  }

  private val PIECES = listOf("left" to "L", "middle" to "M", "right" to "R")

  /** A team pack's three pieces for its end (TXTR chunks `endzone_<end>_left` ...). */
  internal fun packPieces(data: ByteArray, end: String): List<Textures.Image>? {
    val found = HashMap<String, Textures.Image>()
    for (c in GameData.chunks(data)) {
      if (c.tag != "TXTR") continue
      val body = GameData.body(data, c)
      val name = Textures.name(body) ?: continue
      if (!name.startsWith("endzone_$end")) continue
      val b = ByteBuffer.wrap(body).order(ByteOrder.LITTLE_ENDIAN)
      Textures.p8(body, c.system, b.getInt(0x14) + 0x13 + 4)?.let { found[name] = it }
    }
    return PIECES.map { found["endzone_${end}_${it.first}"] ?: return null }
  }

  /** A stadium field scene's pieces for (north, south): its materials `endzone_N_L` ... `endzone_S_R`. */
  internal fun stadiumPieces(body: ByteArray, system: Int): Pair<List<Textures.Image>, List<Textures.Image>>? {
    val materials = Scene.materials(body, system) ?: return null
    fun end(e: String): List<Textures.Image>? =
      PIECES.map { p -> materials["endzone_${e}_${p.second}"]?.let { Textures.p8(body, system, it + 4) } ?: return null }
    return (end("N") ?: return null) to (end("S") ?: return null)
  }

  /** Pieces of one height side by side, left first. */
  internal fun join(pieces: List<Textures.Image>): Textures.Image {
    val h = pieces.minOf { it.h }
    val w = pieces.sumOf { it.w }
    val out = IntArray(w * h)
    var x0 = 0
    for (p in pieces) {
      for (y in 0 until h) System.arraycopy(p.argb, y * p.w, out, y * w + x0, p.w)
      x0 += p.w
    }
    return Textures.Image(w, h, out)
  }

  /**
   * An end zone's art on a card: its rectangle in pixels, and whether it is
   * drawn upright (its top, the end line's side, up the card: the end zone
   * ahead, as the game shows it; behind, it is turned half round, read from
   * the field). [yAt] places a z (cm from midfield) on the card; [ox] is the
   * field's middle across, [turfX] the turf's pixels a centimetre across.
   */
  data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float, val upright: Boolean)

  fun box(south: Boolean, ox: Float, turfX: Float, yAt: (Float) -> Float): Box {
    val sign = if (south) 1f else -1f
    val goal = yAt(sign * GOAL)
    val end = yAt(sign * (GOAL + DEPTH))
    val half = ACROSS / 2f * turfX
    return Box(ox - half, minOf(goal, end), ox + half, maxOf(goal, end), upright = end < goal)
  }
}

/**
 * A scene (SCNE chunk) as far as its materials: the system part's +0x14
 * points at a 0x54-byte descriptor whose +0x14/+0x18 count and point at the
 * texture descriptors (0x20 bytes each: +4 the texels, +8 the palette, +0xC
 * the format, +0x10 a size, as a TXTR's) and +0x1C/+0x20 at the materials
 * (0x80 bytes: +0 the name, UTF-16; +0x30 its texture). Every pointer is
 * relative to its own field, less one.
 */
internal object Scene {
  private fun rel(b: ByteBuffer, field: Int, limit: Int): Int? {
    if (field < 0 || field + 4 > limit) return null
    val v = b.getInt(field)
    if (v == 0) return null
    val t = field - 1 + v
    return t.takeIf { it in 0 until limit }
  }

  private fun name(body: ByteArray, at: Int, limit: Int): String? {
    if (at and 1 != 0) return null
    val sb = StringBuilder()
    var o = at
    while (o + 1 < limit && sb.length < 64) {
      val c = (body[o].toInt() and 0xFF) or ((body[o + 1].toInt() and 0xFF) shl 8)
      if (c == 0) return sb.toString()
      sb.append(c.toChar())
      o += 2
    }
    return null
  }

  /** Each named material's texture descriptor (its offset in the system part), or null if the scene can't be read. */
  fun materials(body: ByteArray, system: Int): Map<String, Int>? {
    if (system > body.size || system < 0x18) return null
    val b = ByteBuffer.wrap(body).order(ByteOrder.LITTLE_ENDIAN)
    val d = rel(b, 0x14, system) ?: return null
    if (d + 0x54 > system) return null
    val textures = b.getInt(d + 0x14)
    val tAt = rel(b, d + 0x18, system)
    val count = b.getInt(d + 0x1C)
    val mAt = rel(b, d + 0x20, system) ?: return null
    if (count !in 0..4096 || textures !in 0..4096 || mAt + 0x80L * count > system) return null
    val out = HashMap<String, Int>()
    for (i in 0 until count) {
      val m = mAt + 0x80 * i
      val n = rel(b, m, system)?.let { name(body, it, system) } ?: continue
      val t = rel(b, m + 0x30, system) ?: continue
      if (tAt == null || t < tAt || t >= tAt + 0x20 * textures || (t - tAt) % 0x20 != 0) continue
      out[n] = t
    }
    return out
  }
}
