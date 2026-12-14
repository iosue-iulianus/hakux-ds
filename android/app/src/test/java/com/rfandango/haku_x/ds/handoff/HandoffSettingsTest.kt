package com.rfandango.haku_x.ds.handoff

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Looper
import com.rfandango.haku_x.LauncherActivity
import com.rfandango.haku_x.ds.DsLog
import com.rfandango.haku_x.ui.Routes
import com.rfandango.haku_x.ui.startRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLog

/** RetroDX's own Settings opened by another app (ds/docs/handoff.md HO-11), on the host. */
@RunWith(RobolectricTestRunner::class)
class HandoffSettingsTest {
  private val app get() = RuntimeEnvironment.getApplication()

  /** The handoff's log lines so far (adb logcat -s hakuX-ds on the Duo). */
  private fun logged(): List<String> = ShadowLog.getLogsForTag(DsLog.TAG).map { it.msg }

  /** The other app's intent, as RetroDS builds it: the action and RetroDX's package, nothing else. */
  private fun settings(): Intent =
    Intent(Handoff.ACTION_SETTINGS).setPackage(app.packageName).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)

  /** The name RetroDS starts (its RetrodxBridge): the prefix of the other names, the same in the debug build. */
  @Test fun theActionsName() {
    assertEquals("io.github.iosue_iulianus.retrodx.action.SETTINGS", Handoff.ACTION_SETTINGS)
    assertEquals(Handoff.ACTION_SETUP.substringBeforeLast('.'), Handoff.ACTION_SETTINGS.substringBeforeLast('.'))
  }

  /** What the other app checks before it offers the row: the action resolves, to the activity hosting Settings, exported. */
  @Test fun itResolvesForAnotherApp() {
    val found = app.packageManager.resolveActivity(settings(), PackageManager.MATCH_DEFAULT_ONLY)
    assertNotNull("SETTINGS resolves", found)
    assertEquals(LauncherActivity::class.java.name, found!!.activityInfo.name)
    assertTrue("exported", found.activityInfo.exported)
  }

  @Test fun onlyTheSettingsActionOpensSettings() {
    assertTrue(Handoff.opensSettings(settings()))
    assertFalse(Handoff.opensSettings(Intent(Handoff.ACTION_LAUNCH).putExtra("rom", "/storage/emulated/0/x.iso")))
    assertFalse(Handoff.opensSettings(Intent(Intent.ACTION_MAIN)))
    assertFalse(Handoff.opensSettings(null))
  }

  /** Settings first when asked, whatever else is still to do; without it, the first screens as before. */
  @Test fun theFirstScreen() {
    for (migration in listOf(false, true)) for (setup in listOf(false, true)) for (driver in listOf(false, true)) {
      assertEquals(Routes.SETTINGS, startRoute(migration, setup, driver, openSettings = true))
    }
    assertEquals(Routes.MIGRATE, startRoute(true, true, true, openSettings = false))
    assertEquals(Routes.SETUP, startRoute(false, true, true, openSettings = false))
    assertEquals(Routes.DRIVER_SETUP, startRoute(false, false, true, openSettings = false))
    assertEquals(Routes.LIBRARY, startRoute(false, false, false, openSettings = false))
  }

  /** Opened, it stays (no game started, nothing else opened) with no animation; Back finishes it, again with none. */
  @Test fun backReturnsToTheOtherApp() {
    val activity = Robolectric.buildActivity(LauncherActivity::class.java, settings()).setup().get()
    shadowOf(Looper.getMainLooper()).idle()
    assertFalse("open on Settings", activity.isFinishing)
    assertTrue(logged().toString(), logged().any { it.startsWith("handoff: settings from") })
    assertNull("nothing started", shadowOf(app).nextStartedActivity)
    val shadow = shadowOf(activity)
    for (type in listOf(Activity.OVERRIDE_TRANSITION_OPEN, Activity.OVERRIDE_TRANSITION_CLOSE)) {
      val t = shadow.getOverriddenActivityTransition(type)
      assertNotNull("transition $type overridden", t)
      assertEquals(0, t!!.enterAnim)
      assertEquals(0, t.exitAnim)
    }

    activity.onBackPressedDispatcher.onBackPressed()
    shadowOf(Looper.getMainLooper()).idle()
    assertTrue("Back from Settings finishes it", activity.isFinishing)
    /* by Settings' own Back (the system's default would finish it too, with its animation) */
    assertTrue(logged().toString(), "handoff: settings closed" in logged())
    assertNull("no library in between", shadowOf(app).nextStartedActivity)
  }

  /** RetroDX's own start (its first setup, here) keeps Android's animations. */
  @Test fun itsOwnStartIsUnchanged() {
    val activity = Robolectric.buildActivity(LauncherActivity::class.java, Intent(Intent.ACTION_MAIN)).setup().get()
    shadowOf(Looper.getMainLooper()).idle()
    assertNull(shadowOf(activity).getOverriddenActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN))
    assertNull(shadowOf(activity).getOverriddenActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE))
  }
}
