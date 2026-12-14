package com.rfandango.haku_x.ds.devices

import android.content.Context
import android.os.Build
import com.rfandango.haku_x.NativeCoreActivity
import com.rfandango.haku_x.data.AppPrefs
import com.rfandango.haku_x.ds.drivers.RecommendedDriver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowBuild
import org.robolectric.util.ReflectionHelpers

/** The per-device table (#77, #84): which device gets which driver and render scale, and the scale an install has until its player chooses one (#82). */
@RunWith(RobolectricTestRunner::class)
class RecommendedSettingsTest {
  private val app: Context get() = RuntimeEnvironment.getApplication()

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

  private fun device(maker: String, model: String, soc: String = "") {
    ShadowBuild.setManufacturer(maker)
    ShadowBuild.setModel(model)
    ReflectionHelpers.setStaticField(Build::class.java, "SOC_MODEL", soc)
  }

  /** #82: a Duo whose player never chose a scale has 3x, read, nothing written. */
  @Test fun aDuoThatNeverChoseHas3x() {
    device("Retroid", "Retroid Pocket Duo", "CQ7790S")
    assertEquals(3, AppPrefs(app).renderScale)
    assertFalse(scaleSet())
  }

  @Test fun aDuoOnAnotherFirmwareByItsChip() {
    device("", "sun", "CQ7790S")
    assertEquals(3, AppPrefs(app).renderScale)
  }

  @Test fun theThorHas3x() {
    device("AYN", "Thor", "SM8550")
    assertEquals(3, AppPrefs(app).renderScale)
  }

  /** An install set up before (an update from dev-7 or earlier) that never chose: the device's scale too. */
  @Test fun anInstallSetUpBeforeHasItToo() {
    device("Retroid", "Retroid Pocket Duo")
    AppPrefs(app).setupComplete = true
    assertEquals(3, AppPrefs(app).renderScale)
  }

  /** A scale the player chose (Settings, or a handoff's HO-10) is kept, 1x included. */
  @Test fun aChosenScaleStays() {
    device("Retroid", "Retroid Pocket Duo")
    for (chosen in listOf(1, 2, 4)) {
      AppPrefs(app).renderScale = chosen
      assertEquals(chosen, AppPrefs(app).renderScale)
    }
  }

  /** Other devices keep upstream's 1x. */
  @Test fun otherDevicesKeep1x() {
    device("Google", "Pixel 9", "Tensor G4")
    assertEquals(NativeCoreActivity.DEFAULT_SCALE, AppPrefs(app).renderScale)
    assertEquals(NativeCoreActivity.DEFAULT_SCALE, RecommendedSettings.defaultRenderScale(recommended = null))
    assertEquals(3, RecommendedSettings.defaultRenderScale(recommended = 3))
  }

  /** The host isn't a device in the table. */
  @Test fun theHostIsNoKnownDevice() {
    assertNull(RecommendedSettings.forThisDevice())
    assertEquals(NativeCoreActivity.DEFAULT_SCALE, AppPrefs(app).renderScale)
  }
}
