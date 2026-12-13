package com.rfandango.haku_x.ds

import android.content.res.Resources
import com.rfandango.haku_x.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * #77: what the player reads names the app RetroDX. Upstream's strings naming hakuX are replaced
 * by RetroDX's (src/ds/res); only hakuX's own history (migrate_*: its move from the xemu-based
 * core) and the "Based on hakuX" credit still say hakuX, and nothing says hakuX DS.
 */
@RunWith(RobolectricTestRunner::class)
class RetroDxNameTest {
  private val res: Resources = RuntimeEnvironment.getApplication().resources

  /** Every string and plural the app has, by name. */
  private fun all(): Map<String, String> {
    val out = mutableMapOf<String, String>()
    for (f in R.string::class.java.fields) {
      out[f.name] = res.getText(f.getInt(null)).toString()
    }
    for (f in R.plurals::class.java.fields) {
      val id = f.getInt(null)
      out[f.name + ":one"] = res.getQuantityText(id, 1).toString()
      out[f.name + ":other"] = res.getQuantityText(id, 2).toString()
    }
    return out
  }

  @Test fun theAppsName() {
    assertEquals("RetroDX Debug", res.getString(R.string.app_name))
    assertEquals("Welcome to RetroDX", res.getString(R.string.setup_title))
  }

  @Test fun noStringNamesHakuxDs() {
    val bad = all().filterValues { "hakuX DS" in it }
    assertTrue("strings naming hakuX DS: ${bad.keys}", bad.isEmpty())
  }

  @Test fun hakuxOnlyWhereItMeansUpstream() {
    val bad = all().filter { (name, value) ->
      "hakuX" in value && !name.startsWith("migrate_") && !name.startsWith("ds_about_")
    }
    assertTrue("strings naming hakuX as the app: ${bad.keys}", bad.isEmpty())
  }
}
