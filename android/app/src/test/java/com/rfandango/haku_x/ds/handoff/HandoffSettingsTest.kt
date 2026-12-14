package com.rfandango.haku_x.ds.handoff

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import com.rfandango.haku_x.ds.DsLog
import com.rfandango.haku_x.ds.settings.SettingsActivity
import com.rfandango.haku_x.ds.settings.SettingsWindow
import org.junit.Assert.assertEquals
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

  /** The other app's intent, as RetroDS builds it: the action and RetroDX's package, nothing else. */
  private fun settings(): Intent =
    Intent(Handoff.ACTION_SETTINGS).setPackage(app.packageName).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)

  /** The name RetroDS starts (its RetrodxBridge): the prefix of the other names, the same in the debug build. */
  @Test fun theActionsName() {
    assertEquals("io.github.iosue_iulianus.retrodx.action.SETTINGS", Handoff.ACTION_SETTINGS)
    assertEquals(Handoff.ACTION_SETUP.substringBeforeLast('.'), Handoff.ACTION_SETTINGS.substringBeforeLast('.'))
  }

  /** What the other app checks before it offers the row: the action resolves, to the request's activity, exported. */
  @Test fun itResolvesForAnotherApp() {
    val found = app.packageManager.resolveActivity(settings(), PackageManager.MATCH_DEFAULT_ONLY)
    assertNotNull("SETTINGS resolves", found)
    assertEquals(SettingsRequestActivity::class.java.name, found!!.activityInfo.name)
    assertTrue("exported", found.activityInfo.exported)
  }

  /*
   * The system's Back on Settings' first page closing through SettingsActivity.close (the asking
   * app's task to the front) is checked on the Duo (adb's KEYCODE_BACK, the log's "settings:
   * closed"), not here: SettingsActivity never goes idle under Robolectric (its setup's idle runs
   * without end, host, Dec 14, 2026), so it can't be built in a test.
   */

  /** Bringing the app that asked to the front again (SettingsWindow.returnTo) needs REORDER_TASKS. */
  @Test fun itMayReorderTasks() {
    val info = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
    assertTrue(info.requestedPermissions!!.toList().toString(), "android.permission.REORDER_TASKS" in info.requestedPermissions!!)
  }

  /** Settings itself isn't another app's to start: only through the request. */
  @Test fun settingsItselfIsNotExported() {
    val info = app.packageManager.getActivityInfo(ComponentName(app, SettingsActivity::class.java), 0)
    assertEquals(false, info.exported)
  }

  /**
   * The request opens Settings as the library's gear does (SettingsWindow: its own task, no
   * animation), but not back to the library: closed, it returns to the app that asked. The
   * request itself is gone at once, without a slide, and nothing is answered.
   */
  @Test fun itOpensSettingsNotBackToTheLibrary() {
    val activity = Robolectric.buildActivity(SettingsRequestActivity::class.java, settings()).setup().get()
    assertTrue("gone at once", activity.isFinishing)

    val started: Intent = shadowOf(app).nextStartedActivity
    assertEquals(SettingsActivity::class.java.name, started.component?.className)
    assertEquals(false, started.getBooleanExtra(SettingsWindow.EXTRA_BACK_TO_LIBRARY, true))
    /* the task it was asked from (the other app's, which the request ran in): back to it on close */
    assertEquals(activity.taskId, started.getIntExtra(SettingsWindow.EXTRA_RETURN_TASK, SettingsWindow.NO_TASK))
    assertTrue(started.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    assertTrue(started.flags and Intent.FLAG_ACTIVITY_NO_ANIMATION != 0)
    assertNull("nothing else started", shadowOf(app).nextStartedActivity)

    val shadow = shadowOf(activity)
    for (type in listOf(Activity.OVERRIDE_TRANSITION_OPEN, Activity.OVERRIDE_TRANSITION_CLOSE)) {
      val t = shadow.getOverriddenActivityTransition(type)
      assertNotNull("transition $type overridden", t)
      assertEquals(0, t!!.enterAnim)
      assertEquals(0, t.exitAnim)
    }
    assertEquals("no result", Activity.RESULT_CANCELED, shadow.resultCode)

    val logged = ShadowLog.getLogsForTag(DsLog.TAG).map { it.msg }
    assertTrue(logged.toString(), logged.any { it.startsWith("handoff: settings from") })
  }
}
