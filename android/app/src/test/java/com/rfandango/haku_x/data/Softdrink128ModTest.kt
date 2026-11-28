package com.rfandango.haku_x.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * The SOFTDRINK 2K28 v0.9 128 MB mod (mods/53450030.1/softdrink-128mb): its
 * patch, applied to a start-up check built here from the layout its source
 * documents (tools/k128/require_guard.S), turns the failed check's branch
 * into a jump to the game's own entry.
 */
class Softdrink128ModTest {
  private val text = File("../../mods/53450030.1/softdrink-128mb/mod.txt").readText()

  private fun hex(s: String) = s.trim().split(Regex("\\s+")).map { it.toInt(16).toByte() }.toByteArray()

  @Test
  fun parses() {
    val mod = ModCatalog.parseMod("softdrink-128mb", text)
    assertEquals("SOFTDRINK 2K28 v0.9: 128 MB on hakuX", mod.name)
    assertEquals(listOf("default.xbe" to "0x014ED47D: 75 3F -> EB 33"), mod.patches)
  }

  @Test
  fun jumpsToTheGamesEntry() {
    val check = 0x014ED470                       // the pack's XBE entry: its start-up check
    val code = ByteArray(0x4E) { 0xCC.toByte() }
    hex("60 9C E8 00 00 00 00 5D E8 A8 FE FF FF").copyInto(code, 0x00)   // pushad, pushfd, call base, pop, call guards
    hex("75 3F").copyInto(code, 0x0D)                                     // jne fail
    hex("9D 61 68 D1 6B 01 00 C3").copyInto(code, 0x42)                   // late: popfd, popad, push 0x16BD1, ret
    hex("FB F4 EB FD").copyInto(code, 0x4A)                               // halt: the black screen's loop

    val (_, line) = ModCatalog.parseMod("softdrink-128mb", text).patches.single()
    val va = line.substringBefore(':').removePrefix("0x").toInt(16)
    val (old, new) = line.substringAfter(':').split("->").map { hex(it) }
    val at = va - check
    assertArrayEquals(old, code.copyOfRange(at, at + old.size))           // the bytes it expects are the branch
    new.copyInto(code, at)

    assertEquals(0xEB.toByte(), code[at])                                 // now an unconditional short jump
    val target = at + 2 + code[at + 1]
    assertEquals(0x42, target)                                            // to late, not to fail (0x4E)
    assertArrayEquals(hex("9D 61 68 D1 6B 01 00 C3"), code.copyOfRange(target, target + 8))
    val entry = (code[target + 3].toInt() and 0xFF) or ((code[target + 4].toInt() and 0xFF) shl 8) or
      ((code[target + 5].toInt() and 0xFF) shl 16)
    assertEquals(0x16BD1, entry)                                          // the retail entry point
  }
}
