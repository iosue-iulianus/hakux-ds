package com.rfandango.haku_x.ds.settings

import android.app.Application
import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** Where Settings opens (#89, the owner's pick A): on the second screen where there is one. */
@RunWith(RobolectricTestRunner::class)
class SettingsWindowTest {
  @Test fun theSecondScreenWhereThereIsOne() {
    // the Duo: the top screen is display 0, the bottom one display 2, a presentation display
    assertEquals(2, SettingsWindow.displayFor(listOf(2)))
    // the default display listed as a presentation display too: the other one still
    assertEquals(2, SettingsWindow.displayFor(listOf(0, 2)))
  }

  @Test fun oneScreenItsOwn() {
    assertEquals(0, SettingsWindow.displayFor(emptyList()))
    assertEquals(0, SettingsWindow.displayFor(listOf(0)))
  }

  @Test fun itOpensSettingsInATaskOfItsOwn() {
    val app = RuntimeEnvironment.getApplication() as Application
    SettingsWindow.open(app, backToLibrary = true)
    val started: Intent = shadowOf(app).nextStartedActivity
    assertEquals(SettingsActivity::class.java.name, started.component?.className)
    assertTrue(started.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    assertTrue(started.flags and Intent.FLAG_ACTIVITY_NO_ANIMATION != 0)
    assertTrue(started.getBooleanExtra(SettingsWindow.EXTRA_BACK_TO_LIBRARY, false))
  }

  /** The library's gear: no other app's task to return to; nothing is moved when Settings closes. */
  @Test fun fromTheLibraryNoTaskToReturnTo() {
    val app = RuntimeEnvironment.getApplication() as Application
    SettingsWindow.open(app, backToLibrary = true)
    val started: Intent = shadowOf(app).nextStartedActivity
    assertEquals(SettingsWindow.NO_TASK, started.getIntExtra(SettingsWindow.EXTRA_RETURN_TASK, 0))
    assertFalse(SettingsWindow.returnTo(app, SettingsWindow.NO_TASK))
  }

  @Test fun anotherAppsTaskGoesAlong() {
    val app = RuntimeEnvironment.getApplication() as Application
    SettingsWindow.open(app, backToLibrary = false, returnTask = 42)
    val started: Intent = shadowOf(app).nextStartedActivity
    assertEquals(42, started.getIntExtra(SettingsWindow.EXTRA_RETURN_TASK, SettingsWindow.NO_TASK))
  }

  @Test fun fromAnotherAppNotBackToTheLibrary() {
    val app = RuntimeEnvironment.getApplication() as Application
    SettingsWindow.open(app, backToLibrary = false)
    val started: Intent = shadowOf(app).nextStartedActivity
    assertEquals(false, started.getBooleanExtra(SettingsWindow.EXTRA_BACK_TO_LIBRARY, true))
  }
}
