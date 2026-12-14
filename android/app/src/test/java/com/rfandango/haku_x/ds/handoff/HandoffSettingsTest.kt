package com.rfandango.haku_x.ds.handoff

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.view.Display
import com.rfandango.haku_x.ds.DsLog
import com.rfandango.haku_x.ds.settings.SettingsActivity
import com.rfandango.haku_x.ds.settings.SettingsInTaskActivity
import com.rfandango.haku_x.ds.settings.SettingsWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowActivity.IntentForResult
import org.robolectric.shadows.ShadowDisplayManager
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
   * The Duo's second screen: a presentation display besides the default one, where the library's
   * gear opens Settings (SettingsWindow.displayFor) and where another app's own second screen is.
   */
  private fun duosBottomScreen(): Int {
    val id = ShadowDisplayManager.addDisplay("w640dp-h480dp", TYPE_EXTERNAL)
    shadowOf(app.getSystemService(DisplayManager::class.java).getDisplay(id)).setFlags(Display.FLAG_PRESENTATION)
    val presentation = app.getSystemService(DisplayManager::class.java)
      .getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION).map { it.displayId }
    assertEquals("the gear would open Settings there", id, SettingsWindow.displayFor(presentation))
    return id
  }

  /** The request as the other app starts it: inside its task (RetroDS: no NEW_TASK) or as its own task's root (adb). */
  private fun request(taskRoot: Boolean): SettingsRequestActivity {
    val controller = Robolectric.buildActivity(SettingsRequestActivity::class.java, settings())
    shadowOf(controller.get()).setIsTaskRoot(taskRoot)
    return controller.setup().get()
  }

  /** The display a start asked for (ActivityOptions.setLaunchDisplayId's key), null for none. */
  private fun launchDisplay(started: IntentForResult): Int? =
    started.options?.takeIf { it.containsKey(LAUNCH_DISPLAY) }?.getInt(LAUNCH_DISPLAY)

  /** Gone at once, without a slide, nothing answered, and the request logged. */
  private fun goneQuietly(activity: SettingsRequestActivity) {
    assertTrue("gone at once", activity.isFinishing)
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

  /**
   * RetroDS's way (#97): the request came inside the other app's task, so Settings opens in that
   * task, over it (SettingsInTaskActivity, no NEW_TASK), on the display the request was started on,
   * with no slide; nothing to bring back when it closes (Back is a close inside that task), and not
   * the library either.
   */
  @Test fun inTheCallersTaskSettingsOpensThereOnItsDisplay() {
    val bottom = duosBottomScreen()
    val activity = request(taskRoot = false)
    goneQuietly(activity)

    val forResult = shadowOf(activity).nextStartedActivityForResult
    val started = forResult.intent
    assertEquals(SettingsInTaskActivity::class.java.name, started.component?.className)
    assertEquals(0, started.flags and Intent.FLAG_ACTIVITY_NEW_TASK)
    assertTrue(started.flags and Intent.FLAG_ACTIVITY_NO_ANIMATION != 0)
    assertEquals(false, started.getBooleanExtra(SettingsWindow.EXTRA_BACK_TO_LIBRARY, true))
    assertEquals(SettingsWindow.NO_TASK, started.getIntExtra(SettingsWindow.EXTRA_RETURN_TASK, 0))
    assertEquals("the request's display", Display.DEFAULT_DISPLAY, SettingsWindow.displayOf(activity))
    assertEquals("the request's display", Display.DEFAULT_DISPLAY, launchDisplay(forResult))
    assertNotEquals("not the second screen", bottom, launchDisplay(forResult))
    assertNull("nothing else started", shadowOf(activity).nextStartedActivityForResult)
  }

  /**
   * A request in a task of its own (adb's am start, a frontend's NEW_TASK): Settings in its own task
   * (SettingsActivity), on the request's display all the same, the request's task to the front again
   * when it closes.
   */
  @Test fun inATaskOfItsOwnSettingsOpensOnItsDisplay() {
    val bottom = duosBottomScreen()
    val activity = request(taskRoot = true)
    goneQuietly(activity)

    val forResult = shadowOf(activity).nextStartedActivityForResult
    val started = forResult.intent
    assertEquals(SettingsActivity::class.java.name, started.component?.className)
    assertTrue(started.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    assertTrue(started.flags and Intent.FLAG_ACTIVITY_NO_ANIMATION != 0)
    assertEquals(false, started.getBooleanExtra(SettingsWindow.EXTRA_BACK_TO_LIBRARY, true))
    assertEquals(activity.taskId, started.getIntExtra(SettingsWindow.EXTRA_RETURN_TASK, SettingsWindow.NO_TASK))
    assertEquals("the request's display", Display.DEFAULT_DISPLAY, SettingsWindow.displayOf(activity))
    assertEquals("the request's display", Display.DEFAULT_DISPLAY, launchDisplay(forResult))
    assertNotEquals("not the second screen", bottom, launchDisplay(forResult))
    assertNull("nothing else started", shadowOf(activity).nextStartedActivityForResult)
  }

  /** The two intents side by side, as the request chooses between them. */
  @Test fun theRequestsIntents() {
    val inTask = SettingsWindow.requestIntent(app, inCallersTask = true, requestTask = 7)
    assertEquals(SettingsInTaskActivity::class.java.name, inTask.component?.className)
    assertEquals(SettingsWindow.NO_TASK, inTask.getIntExtra(SettingsWindow.EXTRA_RETURN_TASK, 0))
    val own = SettingsWindow.requestIntent(app, inCallersTask = false, requestTask = 7)
    assertEquals(SettingsActivity::class.java.name, own.component?.className)
    assertEquals(7, own.getIntExtra(SettingsWindow.EXTRA_RETURN_TASK, 0))
  }

  /** Settings in the other app's task: the standard launch mode (singleTask would leave that task), not exported. */
  @Test fun settingsInTheCallersTaskStaysThere() {
    val info = app.packageManager.getActivityInfo(ComponentName(app, SettingsInTaskActivity::class.java), 0)
    assertEquals(ActivityInfo.LAUNCH_MULTIPLE, info.launchMode)
    assertEquals(false, info.exported)
    assertEquals("the app's own affinity, not Settings' task", app.packageName, info.taskAffinity)
  }

  private companion object {
    /** ActivityOptions' key for setLaunchDisplayId (the framework's own, in its bundle). */
    const val LAUNCH_DISPLAY = "android.activity.launchDisplayId"
    /** Display.TYPE_EXTERNAL (hidden): a presentation display needs a type such as it, besides its flag. */
    const val TYPE_EXTERNAL = 2
  }
}
