package com.rfandango.haku_x.ds.devices

import android.content.Context
import com.rfandango.haku_x.NativeCoreActivity
import com.rfandango.haku_x.data.AppPrefs
import com.rfandango.haku_x.ds.DsPrefs
import com.rfandango.haku_x.ds.drivers.RecommendedDriver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The per-device table (#77, #84): which device gets which driver and render scale, and the first start's scale. */
@RunWith(RobolectricTestRunner::class)
class RecommendedSettingsTest {
  private val app: Context get() = RuntimeEnvironment.getApplication()
  /** The app's own start (HakuXApplication) already looked, on the host: no device in the table. */
  @Before fun asBeforeTheFirstStart() {
    assertTrue(DsPrefs(app).renderScaleRecommended)
    DsPrefs(app).renderScaleRecommended = false
  }

  private fun find(maker: String, model: String, soc: String = "") = RecommendedSettings.forDevice(maker, model, soc)

  @Test fun theDuoByItsName() {
    for (maker in listOf("Retroid", "", "anything")) {
      assertSame(RecommendedSettings.DUO, find(maker, "Retroid Pocket Duo"))
    }
    assertSame(RecommendedSettings.DUO, find("", "RETROID POCKET DUO"))
    assertSame(RecommendedSettings.DUO, find("", " Retroid-Pocket_Duo "))
  }

  /** Another firmware's name: the Duo by its chip. */
  @Test fun theDuoByItsChip() {
    assertSame(RecommendedSettings.DUO, find("", "sun", "CQ7790S"))
    assertSame(RecommendedSettings.DUO, find("", "", " cq7790s "))
  }

  /** The Thor by its model and its maker together ("Thor" alone is too common a name). */
  @Test fun theThor() {
    assertSame(RecommendedSettings.THOR, find("AYN", "Thor", "SM8550"))
    assertSame(RecommendedSettings.THOR, find("ayn", "THOR"))
    assertNull(find("", "Thor"))
    assertNull(find("Another maker", "Thor"))
    /* never by its chip: Snapdragon 8 Gen 2 is in other devices */
    assertNull(find("Samsung", "SM-S911B", "SM8550"))
  }

  /** Not recognised: no recommendation, later models included. */
  @Test fun otherDevicesHaveNone() {
    assertNull(find("Retroid", "Retroid Pocket Duo 2", "SM8650"))
    assertNull(find("Retroid", "Retroid Pocket 5", "SM8250"))
    assertNull(find("AYN", "Odin2", "SM8550"))
    assertNull(find("AYN", "Thor Max 2"))
    assertNull(find("Google", "Pixel 9", "Tensor G4"))
    assertNull(find("", "", ""))
  }

  /** What each gets: one table holds both the driver and the scale. */
  @Test fun whatEachGets() {
    assertSame(RecommendedDriver.TURNIP_DUO, RecommendedSettings.DUO.driver)
    assertEquals(3, RecommendedSettings.DUO.renderScale)
    assertNull(RecommendedSettings.THOR.driver)
    assertEquals(3, RecommendedSettings.THOR.renderScale)
    for (d in RecommendedSettings.DEVICES) {
      d.renderScale?.let { assertTrue("${d.name}: $it", it in 1..4) }
    }
  }

  private fun scaleSet() = app.getSharedPreferences(AppPrefs.NAME, Context.MODE_PRIVATE).contains(NativeCoreActivity.PREF_SCALE)

  @Test fun aFreshInstallGetsTheDevicesScale() {
    RecommendedSettings.applyAtFirstStart(app, recommended = 3)
    assertEquals(3, AppPrefs(app).renderScale)
    assertTrue(DsPrefs(app).renderScaleRecommended)
  }

  /** Once only: the player's own choice afterwards stays. */
  @Test fun onceOnly() {
    RecommendedSettings.applyAtFirstStart(app, recommended = 3)
    AppPrefs(app).renderScale = 1
    RecommendedSettings.applyAtFirstStart(app, recommended = 3)
    assertEquals(1, AppPrefs(app).renderScale)
  }

  /** An install set up before this (an update) keeps its scale, the default included. */
  @Test fun anInstallSetUpBeforeKeepsItsScale() {
    AppPrefs(app).setupComplete = true
    RecommendedSettings.applyAtFirstStart(app, recommended = 3)
    assertFalse(scaleSet())
    assertEquals(NativeCoreActivity.DEFAULT_SCALE, AppPrefs(app).renderScale)
    assertTrue(DsPrefs(app).renderScaleRecommended)
  }

  /** A scale already chosen (brought over by the migration, say) is never replaced. */
  @Test fun aChosenScaleStays() {
    AppPrefs(app).renderScale = 2
    RecommendedSettings.applyAtFirstStart(app, recommended = 3)
    assertEquals(2, AppPrefs(app).renderScale)
  }

  /** A device without a recommendation: upstream's default, nothing written. */
  @Test fun noRecommendationNoChange() {
    RecommendedSettings.applyAtFirstStart(app, recommended = null)
    assertFalse(scaleSet())
    assertEquals(NativeCoreActivity.DEFAULT_SCALE, AppPrefs(app).renderScale)
  }

  /** The host isn't a device in the table: the app's own start changed nothing. */
  @Test fun theHostIsNoKnownDevice() {
    assertNull(RecommendedSettings.forThisDevice())
    assertFalse(scaleSet())
  }
}
