package com.rfandango.haku_x.ds.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Settings' "Recommended for this device" beside the render scale (#84). */
@RunWith(RobolectricTestRunner::class)
class RecommendedScaleTest {
  private val app get() = RuntimeEnvironment.getApplication()
  private val label: (Int) -> String = { "${it}x" }

  @Test fun theNote() {
    assertEquals("Recommended for this device: 3x.", RecommendedScale.note(app, 3, label))
    assertNull(RecommendedScale.note(app, null, label))
  }

  @Test fun theRecommendedOptionIsMarked() {
    assertEquals("3x (recommended for this device)", RecommendedScale.option(app, 3, 3, "3x"))
    assertEquals("2x", RecommendedScale.option(app, 2, 3, "2x"))
    assertEquals("1x (native)", RecommendedScale.option(app, 1, null, "1x (native)"))
  }
}
