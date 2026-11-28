package com.rfandango.haku_x.ds.nfl2k5

import android.graphics.Bitmap
import android.graphics.Color
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The regression suite's own logic (Regress), on values built here; and the committed manifest is well formed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RegressTest {
  private fun ok(checks: List<Regress.Check>) = checks.all { it.ok }

  @Test
  fun fieldsCompareExactlyButFloatsWithinAHair() {
    val decoded = mapOf<String, Any?>("pages" to 4, "ballZ" to 1828.800048828125, "items" to listOf("A", "B"), "formation" to null)
    assertTrue(ok(Regress.compare("read", JSONObject("""{"pages": 4, "ballZ": 1828.8, "items": ["A", "B"], "formation": null}"""), decoded)))
    assertFalse(ok(Regress.compare("read", JSONObject("""{"pages": 5}"""), decoded)))
    assertFalse(ok(Regress.compare("read", JSONObject("""{"ballZ": 1828.9}"""), decoded)))
    assertFalse(ok(Regress.compare("read", JSONObject("""{"items": ["A"]}"""), decoded)))
    assertFalse(ok(Regress.compare("read", JSONObject("""{"formation": "I Pro"}"""), decoded)))
  }

  @Test
  fun anUnknownFieldFailsRatherThanPassing() {
    val c = Regress.compare("read", JSONObject("""{"itmes": ["A"]}"""), mapOf("items" to listOf("A")))
    assertFalse(c.single().ok)
    assertTrue(c.single().actual.startsWith("no such field"))
  }

  @Test
  fun nothingReadIsExpectedOrNot() {
    assertTrue(ok(Regress.compare("read", null, null)))
    assertFalse(ok(Regress.compare("read", null, mapOf("team" to 0))))
    assertFalse(ok(Regress.compare("line0", JSONObject("""{"defense": false}"""), null)))
  }

  @Test
  fun aKnownWrongFieldIsToleratedNotPassed() {
    val c = Regress.compare("read", JSONObject("""{"pages": 5}"""), mapOf("pages" to 4), mapOf("read.pages" to "why"))
    assertFalse(c.single().ok)
    assertTrue(c.single().tolerated)
    val r = Regress.Result(Regress.Case("x", "x.snap", emptyList(), null, null, emptyMap(), null))
    r.checks += c
    assertTrue(r.passed)
  }

  @Test
  fun globsPickCasesAndNothingMeansNone() {
    assertTrue(Regress.matches("line-before", "line-*"))
    assertTrue(Regress.matches("o-ipro-p1", "d-*, o-ipro-p1"))
    assertTrue(Regress.matches("flip-back", "flip-b??k"))
    assertFalse(Regress.matches("o-ipro-p1", "o-ipro"))
    assertFalse(Regress.matches("o-ipro-p1", null))
    assertFalse(Regress.matches("o-ipro-p1", ""))
  }

  @Test
  fun theDiffCountsPixelsPastTheTolerance() {
    val a = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).also { it.eraseColor(Color.rgb(10, 100, 10)) }
    val b = a.copy(Bitmap.Config.ARGB_8888, true)
    b.setPixel(0, 0, Color.rgb(13, 100, 10))
    b.setPixel(1, 1, Color.rgb(200, 0, 0))
    assertEquals(2, Regress.diff(a, b, 0).pixels)
    assertEquals(1, Regress.diff(a, b, 3).pixels)
    val d = Regress.diff(a, b, 3)
    assertEquals(Color.RED, d.image!!.getPixel(1, 1))
    assertTrue(Regress.diff(a, Bitmap.createBitmap(5, 4, Bitmap.Config.ARGB_8888), 0).sizeMismatch)
  }

  /** The committed manifest parses, and each known wrong field is one of its case's expected fields. */
  @Test
  fun theManifestIsWellFormed() {
    val cases = Regress.cases(Regress.manifest())
    assertTrue(cases.size >= 20)
    for (c in cases) {
      assertTrue("${c.id}: expects something", c.expect.isNotEmpty())
      for (k in c.known.keys) {
        val (reader, field) = k.split('.', limit = 2)
        assertTrue("${c.id}: known $k isn't expected", c.expect[reader]?.has(field) == true)
      }
      c.golden?.let { assertTrue("${c.id}: a golden of a known wrong reading", c.known.keys.none { k -> k.startsWith(it.render.replace("page", "read")) }) }
    }
    assertNull(cases.firstOrNull { it.snap.contains('/') })
  }
}
