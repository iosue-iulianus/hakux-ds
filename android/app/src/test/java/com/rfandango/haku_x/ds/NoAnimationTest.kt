package com.rfandango.haku_x.ds

import android.app.Activity
import android.content.Intent
import android.os.Looper
import com.rfandango.haku_x.LauncherActivity
import com.rfandango.haku_x.NativeCoreActivity
import com.rfandango.haku_x.ds.handoff.Handoff
import com.rfandango.haku_x.ds.handoff.HandoffActivity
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
import java.io.File

/** RetroDX's windows open and close without Android's slide (#87), on the host (Android 15 and 16). */
@RunWith(RobolectricTestRunner::class)
class NoAnimationTest {
  private val app get() = RuntimeEnvironment.getApplication()

  private fun Activity.noTransition(which: Int) {
    val t = shadowOf(this).getOverriddenActivityTransition(which)
    assertNotNull("transition $which overridden", t)
    t!!
    assertEquals(0, t.enterAnim)
    assertEquals(0, t.exitAnim)
  }

  private fun Intent.noAnimation() =
    assertTrue("FLAG_ACTIVITY_NO_ANIMATION on $this", flags and Intent.FLAG_ACTIVITY_NO_ANIMATION != 0)

  @Test fun theStartingIntentCarriesTheFlag() {
    val i = NoAnimation.start(Intent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    i.noAnimation()
    assertTrue(i.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
  }

  @Test fun onCreateOverridesTheClosingAndOptionallyTheOpening() {
    val both = Robolectric.buildActivity(Activity::class.java).get()
    NoAnimation.onCreate(both, open = true)
    both.noTransition(Activity.OVERRIDE_TRANSITION_OPEN)
    both.noTransition(Activity.OVERRIDE_TRANSITION_CLOSE)

    val closing = Robolectric.buildActivity(Activity::class.java).get()
    NoAnimation.onCreate(closing, open = false)
    assertNull(shadowOf(closing).getOverriddenActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN))
    closing.noTransition(Activity.OVERRIDE_TRANSITION_CLOSE)
  }

  /** The game a frontend asks for, the launcher started at the root of its task or inside the frontend's. */
  private fun launchGame(taskRoot: Boolean): Pair<LauncherActivity, Intent> {
    val disc = File.createTempFile("game", ".iso").apply { writeText("x"); deleteOnExit() }
    val launch = Intent(app, LauncherActivity::class.java).putExtra(Handoff.EXTRAS_ROM.last(), disc.path)
    val controller = Robolectric.buildActivity(LauncherActivity::class.java, launch)
    shadowOf(controller.get()).setIsTaskRoot(taskRoot)
    val launcher = controller.create().get()
    shadowOf(Looper.getMainLooper()).idle()
    val started = shadowOf(app).nextStartedActivity
    assertEquals(NativeCoreActivity::class.java.name, started.component?.className)
    return launcher to started
  }

  private val newTask = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK

  /** A frontend's game (RetroDS's LAUNCH): the game's window starts with no animation, the launcher goes with none. */
  @Test fun aFrontendsGameOpensWithoutTheSlide() {
    val (launcher, started) = launchGame(taskRoot = false)
    started.noAnimation()
    assertTrue(launcher.isFinishing)
    launcher.noTransition(Activity.OVERRIDE_TRANSITION_CLOSE)
  }

  /**
   * Started inside the frontend's task (RetroDS: LAUNCH without NEW_TASK): the game stays in that
   * task, so its Exit is a close inside it, with no animation, not a switch between tasks (#87).
   */
  @Test fun inTheFrontendsTaskTheGameStaysThere() {
    val (_, started) = launchGame(taskRoot = false)
    assertEquals(0, started.flags and newTask)
  }

  /** Started in RetroDX's own task (Cocoon, ES-DE, adb: NEW_TASK): the game alone in it, as upstream does. */
  @Test fun inItsOwnTaskTheGameIsAloneThere() {
    val (_, started) = launchGame(taskRoot = true)
    assertEquals(newTask, started.flags and newTask)
    started.noAnimation()
  }

  /** The handoff's window (none of its own): no slide as it opens or as it answers. */
  @Test fun theHandoffsWindowHasNoSlide() {
    val setup = Intent(app, HandoffActivity::class.java)
      .setAction(Handoff.ACTION_SETUP)
      .putExtra(Handoff.EXTRA_VERSION, Handoff.VERSION + 1) /* answered at once: unsupported */
    val handoff = Robolectric.buildActivity(HandoffActivity::class.java, setup).setup().get()
    assertTrue(handoff.isFinishing)
    handoff.noTransition(Activity.OVERRIDE_TRANSITION_OPEN)
    handoff.noTransition(Activity.OVERRIDE_TRANSITION_CLOSE)
  }
}
