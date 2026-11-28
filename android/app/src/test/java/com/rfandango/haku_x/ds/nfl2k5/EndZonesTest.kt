package com.rfandango.haku_x.ds.nfl2k5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The end zones' art: the field's names, a stadium's scene and the teams' packs, all built here (no game data). */
class EndZonesTest {

  /* a 4 x 2 P8 texture's format word (P8 0x0B, log2 width 2, log2 height 1) */
  private val FORMAT = (0x0B shl 8) or (2 shl 20) or (1 shl 24)
  private val TEXELS = 8

  /** A video part: for each colour a 4 x 2 texture of that one colour (all its texels index 0), then its palette (BGRA). */
  private fun video(colours: List<Int>): ByteArray {
    val out = ByteArrayOutputStream()
    for (c in colours) {
      out.write(ByteArray(TEXELS))
      val pal = ByteArray(1024)
      pal[0] = (c and 0xFF).toByte()
      pal[1] = (c shr 8 and 0xFF).toByte()
      pal[2] = (c shr 16 and 0xFF).toByte()
      pal[3] = (c ushr 24).toByte()
      out.write(pal)
    }
    return out.toByteArray()
  }

  private fun pixAt(k: Int) = k * (TEXELS + 1024)
  private fun palAt(k: Int) = pixAt(k) + TEXELS

  private fun ByteBuffer.utf16(at: Int, s: String) = s.forEachIndexed { i, ch -> putShort(at + 2 * i, ch.code.toShort()) }

  /** A field-relative pointer, as the scene's: its target less the field's place, plus one. */
  private fun ByteBuffer.rel(field: Int, target: Int) = putInt(field, target - field + 1)

  /** A field scene: its materials (name to texture number), its textures one colour each. */
  private fun scene(materials: List<Pair<String, Int?>>, colours: List<Int>): Pair<ByteArray, Int> {
    val system = 0x1000
    val b = ByteBuffer.allocate(system).order(ByteOrder.LITTLE_ENDIAN)
    val desc = 0x40
    val tex = 0xA0
    val mat = 0x200
    var names = 0xC00
    b.utf16(names, "field")
    b.rel(0x10, names)
    names += 0x20
    b.rel(0x14, desc)
    b.putInt(desc + 0x14, colours.size)
    b.rel(desc + 0x18, tex)
    b.putInt(desc + 0x1C, materials.size)
    b.rel(desc + 0x20, mat)
    colours.indices.forEach { k ->
      val t = tex + 0x20 * k
      b.putInt(t + 4, pixAt(k))
      b.putInt(t + 8, palAt(k))
      b.putInt(t + 12, FORMAT)
    }
    materials.forEachIndexed { i, (name, texture) ->
      val m = mat + 0x80 * i
      b.utf16(names, name)
      b.rel(m, names)
      names += 2 * name.length + 2
      if (texture != null) b.rel(m + 0x30, tex + 0x20 * texture)
    }
    return (b.array() + video(colours)) to system
  }

  private val RED = 0xFFFF0000.toInt()
  private val GREEN = 0xFF00FF00.toInt()
  private val BLUE = 0xFF0000FF.toInt()
  private val GREY = 0xFF808080.toInt()

  @Test
  fun aSceneNamesItsMaterialsTextures() {
    val (body, system) = scene(listOf("center_logo" to 1, "border" to null, "endzone_N_M" to 0), listOf(RED, GREEN))
    val m = Scene.materials(body, system)!!
    assertEquals(setOf("center_logo", "endzone_N_M"), m.keys)
    assertEquals(0xA0 + 0x20, m["center_logo"])
    assertEquals(0xA0, m["endzone_N_M"])
  }

  @Test
  fun aStadiumsEndsComeFromItsSixMaterialsLeftToRight() {
    val ends = listOf("N_L" to 0, "N_M" to 1, "N_R" to 2, "S_L" to 3, "S_M" to 4, "S_R" to 5).map { "endzone_${it.first}" to it.second }
    val (body, system) = scene(listOf("numbers" to 0) + ends, listOf(RED, GREEN, BLUE, GREY, BLUE, RED))
    val (north, south) = EndZones.stadiumPieces(body, system)!!
    assertEquals(listOf(RED, GREEN, BLUE), north.map { it.argb[0] })
    assertEquals(listOf(GREY, BLUE, RED), south.map { it.argb[0] })
    val joined = EndZones.join(north)
    assertEquals(12, joined.w)
    assertEquals(2, joined.h)
    assertEquals(listOf(RED, GREEN, BLUE), listOf(0, 4, 8).map { joined.argb[it] })
    assertEquals(BLUE, joined.argb[12 + 11]) /* the second row's last texel */
  }

  @Test
  fun aStadiumMissingAPieceHasNoEnds() {
    val (body, system) = scene(listOf("endzone_N_L" to 0, "endzone_N_M" to 0, "endzone_S_L" to 0), listOf(RED))
    assertNull(EndZones.stadiumPieces(body, system))
  }

  /** A TXTR chunk (raw): its system part (+0xC "TXTR", +0x10 the name's offset less 0xF, +0x14 the descriptor's less 0x13), then a one-colour texture. */
  private fun txtr(name: String, colour: Int): ByteArray {
    val system = 128
    val b = ByteBuffer.allocate(system).order(ByteOrder.LITTLE_ENDIAN)
    "TXTR".forEachIndexed { i, ch -> b.put(0xC + i, ch.code.toByte()) }
    b.putInt(0x10, 0x30 - 0xF)
    b.utf16(0x30, name)
    b.putInt(0x14, 0x18 - 0x13)
    b.putInt(0x18 + 4, 0)
    b.putInt(0x18 + 8, TEXELS)
    b.putInt(0x18 + 12, FORMAT)
    val body = b.array() + video(listOf(colour))
    val out = ByteArrayOutputStream()
    val head = ByteBuffer.allocate(0x20).order(ByteOrder.LITTLE_ENDIAN)
    "TXTR".forEachIndexed { i, ch -> head.put(i, ch.code.toByte()) }
    head.putInt(4, body.size)
    head.putInt(8, system)
    head.putInt(12, body.size - system)
    out.write(head.array())
    out.write(body)
    return out.toByteArray()
  }

  @Test
  fun aTeamPackPaintsItsOwnEnd() {
    val pack = txtr("coachshirt", GREY) + txtr("endzone_south_right", BLUE) + txtr("endzone_south_left", RED) +
      txtr("endzone_north_middle", GREY) + txtr("endzone_south_middle", GREEN)
    assertEquals(listOf(RED, GREEN, BLUE), EndZones.packPieces(pack, "south")!!.map { it.argb[0] })
    assertNull(EndZones.packPieces(pack, "north"))
  }

  @Test
  fun theFieldsNamesAsTheGameWritesThem() {
    val f = EndZones.Field.of("s32ad.iff", "13hdn.iff", "28adn.iff")!!
    assertEquals("13hdn.iff", f.home)
    assertFalse(f.teamsPaint)
    assertTrue(EndZones.Field.of("s42ad.iff", "07hds.iff", "16ads.iff")!!.teamsPaint)
    assertNotNull(EndZones.Field.of("S32AD.IFF", "13HDN.IFF", "28ADN.IFF"))
  }

  @Test
  fun namesThatArentAGamesAreRefused() {
    assertNull(EndZones.Field.of(null, "13hdn.iff", "28adn.iff"))
    assertNull(EndZones.Field.of("", "", ""))
    assertNull(EndZones.Field.of("s32ad.iff", "28adn.iff", "13hdn.iff")) /* home and away the wrong way round */
    assertNull(EndZones.Field.of("global.iff", "13hdn.iff", "28adn.iff"))
  }

  /* a card as Framing's turf: the line at y 500, 0.05 pixels a cm in depth, 0.01 across, the middle at x 100 */
  private fun yAt(z0: Float, dir: Int) = { z: Float -> 500f - (z - z0) * dir * 0.05f }

  @Test
  fun theEndZoneAheadIsUprightTenYardsDeepFromTheGoalLine() {
    /* Away 10 (z -40 yards), the offense going to -z: the north end zone ahead */
    val y = yAt(-40f * Framing.YARD, -1)
    val north = EndZones.box(south = false, ox = 100f, turfX = 0.01f, yAt = y)
    assertTrue(north.upright)
    assertEquals(500f - 10f * Framing.YARD * 0.05f, north.bottom, 0.01f) /* the goal line, 10 yards up */
    assertEquals(500f - 20f * Framing.YARD * 0.05f, north.top, 0.01f)
    assertEquals(100f - EndZones.ACROSS / 2f * 0.01f, north.left, 0.01f)
    assertEquals(100f + EndZones.ACROSS / 2f * 0.01f, north.right, 0.01f)
  }

  @Test
  fun theEndZoneBehindIsTurnedHalfRound() {
    /* Home 5 (z +45 yards), the offense going to -z: the south end zone behind it, down the card */
    val y = yAt(45f * Framing.YARD, -1)
    val south = EndZones.box(south = true, ox = 0f, turfX = 0.01f, yAt = y)
    assertFalse(south.upright)
    assertEquals(500f + 5f * Framing.YARD * 0.05f, south.top, 0.01f)
    assertEquals(500f + 15f * Framing.YARD * 0.05f, south.bottom, 0.01f)
    /* the offense going to +z from the same spot: that end zone ahead, upright */
    assertTrue(EndZones.box(south = true, ox = 0f, turfX = 0.01f, yAt = yAt(45f * Framing.YARD, 1)).upright)
  }
}
