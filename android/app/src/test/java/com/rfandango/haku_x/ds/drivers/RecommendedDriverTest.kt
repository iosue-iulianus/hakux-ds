package com.rfandango.haku_x.ds.drivers

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

/** The recommended driver (#77): which device gets one, and a download checked against its pin. */
class RecommendedDriverTest {
  @Test fun theDuoByItsName() {
    assertSame(RecommendedDriver.TURNIP_DUO, RecommendedDriver.forDevice("Retroid Pocket Duo", ""))
    assertSame(RecommendedDriver.TURNIP_DUO, RecommendedDriver.forDevice("RETROID POCKET DUO", ""))
    assertSame(RecommendedDriver.TURNIP_DUO, RecommendedDriver.forDevice(" Retroid-Pocket_Duo ", ""))
  }

  /** Another firmware's name: the Duo by its chip. */
  @Test fun theDuoByItsChip() {
    assertSame(RecommendedDriver.TURNIP_DUO, RecommendedDriver.forDevice("sun", "CQ7790S"))
    assertSame(RecommendedDriver.TURNIP_DUO, RecommendedDriver.forDevice("", "cq7790s"))
  }

  /** Not recognised: no recommendation (a file or the system driver), a later model included. */
  @Test fun otherDevicesHaveNone() {
    assertNull(RecommendedDriver.forDevice("Retroid Pocket Duo 2", "SM8650"))
    assertNull(RecommendedDriver.forDevice("Retroid Pocket 5", "SM8250"))
    assertNull(RecommendedDriver.forDevice("Pixel 9", "Tensor G4"))
    assertNull(RecommendedDriver.forDevice("", ""))
  }

  /** The pin: the release's own page and asset, never a copy elsewhere. */
  @Test fun theDuosPin() {
    val d = RecommendedDriver.TURNIP_DUO
    assertEquals("https://github.com/sherft2607/turnip-adreno722-duo/releases/tag/5.1", d.releasePage)
    assertEquals("https://github.com/sherft2607/turnip-adreno722-duo/releases/download/5.1/Turnip-Duo-v5.1.zip", d.url)
    assertEquals("Turnip-Duo-v5.1.zip", d.fileName)
    assertEquals(64, d.sha256.length)
    assertEquals(d.sha256, d.sha256.lowercase())
  }

  private fun pinned(bytes: ByteArray) = RecommendedDriver.TURNIP_DUO.copy(
    size = bytes.size.toLong(),
    sha256 = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) },
  )

  private fun failure(bytes: ByteArray, d: RecommendedDriver.Driver): RecommendedDriver.Error {
    try {
      RecommendedDriver.copyChecked(ByteArrayInputStream(bytes), ByteArrayOutputStream(), d)
    } catch (e: RecommendedDriver.Failed) {
      return e.error
    }
    fail("accepted")
    error("unreachable")
  }

  @Test fun aMatchingDownloadIsCopied() {
    val bytes = ByteArray(200_000) { (it * 31).toByte() }
    val out = ByteArrayOutputStream()
    var last = 0L
    RecommendedDriver.copyChecked(ByteArrayInputStream(bytes), out, pinned(bytes)) { last = it }
    assertArrayEquals(bytes, out.toByteArray())
    assertEquals(bytes.size.toLong(), last)
  }

  @Test fun aChangedByteIsRefused() {
    val bytes = ByteArray(5000) { it.toByte() }
    val d = pinned(bytes)
    bytes[1234] = 99
    assertEquals(RecommendedDriver.Error.CHECKSUM, failure(bytes, d))
  }

  @Test fun theWrongSizeIsRefused() {
    val bytes = ByteArray(5000) { it.toByte() }
    assertEquals(RecommendedDriver.Error.SIZE, failure(bytes.copyOf(4999), pinned(bytes)))
    /* more than the pin's size: stopped as soon as it is */
    assertEquals(RecommendedDriver.Error.SIZE, failure(bytes + ByteArray(70_000), pinned(bytes)))
  }
}
