package com.rfandango.haku_x.ds.ui

import android.content.Intent
import android.net.Uri
import android.os.Looper
import com.rfandango.haku_x.data.AppPrefs
import com.rfandango.haku_x.ds.handoff.Handoff
import com.rfandango.haku_x.ds.handoff.HandoffActivity
import com.rfandango.haku_x.ds.ui.FirstStart.Done
import com.rfandango.haku_x.ds.ui.FirstStart.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** The first start's refresh after another app's setup (#80). */
@RunWith(RobolectricTestRunner::class)
class FirstStartTest {
  private val app get() = RuntimeEnvironment.getApplication()
  private val none = Done(folder = false, driver = false)
  private val folder = Done(folder = true, driver = false)
  private val both = Done(folder = true, driver = true)

  @Test fun theStepsInOrder() {
    assertEquals(Step.FOLDER, FirstStart.step(none))
    assertEquals(Step.FOLDER, FirstStart.step(Done(folder = false, driver = true)))
    assertEquals(Step.DRIVER, FirstStart.step(folder))
    assertEquals(Step.LIBRARY, FirstStart.step(both))
  }

  /** A handoff set the folder while the folder step was open: on to the driver step. */
  @Test fun theFolderSetByAHandoff() {
    assertEquals(Step.DRIVER, FirstStart.next(Step.FOLDER, folder, seen = 0, now = 1))
  }

  /** The folder and the driver both: past the driver step too, to the library. */
  @Test fun theFolderAndTheDriverSetByAHandoff() {
    assertEquals(Step.LIBRARY, FirstStart.next(Step.FOLDER, both, seen = 0, now = 1))
    assertEquals(Step.LIBRARY, FirstStart.next(Step.DRIVER, both, seen = 3, now = 4))
  }

  /** No handoff since it last looked: the player's own choice on the step doesn't move it (they press its button). */
  @Test fun noHandoffNoMove() {
    assertNull(FirstStart.next(Step.FOLDER, both, seen = 2, now = 2))
    assertNull(FirstStart.next(Step.DRIVER, both, seen = 0, now = 0))
  }

  /** A handoff that left this step undone: stay. */
  @Test fun aHandoffThatLeftTheStep() {
    assertNull(FirstStart.next(Step.FOLDER, none, seen = 0, now = 1))
    assertNull(FirstStart.next(Step.DRIVER, folder, seen = 0, now = 1))
  }

  /** Never back: a folder gone while the driver step is open doesn't return to the folder step. */
  @Test fun neverBack() {
    assertNull(FirstStart.next(Step.DRIVER, none, seen = 0, now = 1))
    assertNull(FirstStart.next(Step.LIBRARY, none, seen = 0, now = 1))
  }

  /** The folder counts as done when RetroDX holds a read grant for it (as LauncherActivity's test). */
  @Test fun theFolderIsReadFromTheGrants() {
    assertFalse(FirstStart.done(app).folder)
    val tree = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3AROMs%2Fxbox")
    AppPrefs(app).gamesFolders = listOf(tree)
    assertFalse("listed but not readable", FirstStart.done(app).folder)
    app.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    assertTrue(FirstStart.done(app).folder)
  }

  /** A handoff's setup counts itself, kept in the settings (seen again after the process is gone) and told at once. */
  @Test fun aHandoffIsCounted() {
    val before = FirstStart.appliedHere.value
    assertEquals(0, FirstStart.handoffs(app))
    val setup = Intent(app, HandoffActivity::class.java).setAction(Handoff.ACTION_SETUP)
      .putExtra(Handoff.EXTRA_VERSION, 1).putExtra(Handoff.EXTRA_DRIVER, Handoff.DRIVER_SYSTEM)
    val activity = Robolectric.buildActivity(HandoffActivity::class.java, setup).setup().get()
    val deadline = System.currentTimeMillis() + 10_000
    while (!activity.isFinishing && System.currentTimeMillis() < deadline) {
      shadowOf(Looper.getMainLooper()).idle()
      Thread.sleep(10)
    }
    assertTrue("answered", activity.isFinishing)
    assertEquals(1, FirstStart.handoffs(app))
    assertEquals(before + 1, FirstStart.appliedHere.value)
  }
}
