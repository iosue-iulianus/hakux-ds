package com.rfandango.haku_x.ds.handoff

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.provider.DocumentsContract
import org.robolectric.RuntimeEnvironment
import com.rfandango.haku_x.GpuDriverHelper
import com.rfandango.haku_x.data.AppPrefs
import com.rfandango.haku_x.ds.DsPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.File

/** Setup requests answered by HandoffActivity (HO-3 to HO-6), on the host (no Qualcomm GPU). */
@RunWith(RobolectricTestRunner::class)
class HandoffActivityTest {
  private fun setup(vararg extras: Pair<String, Any>, data: Uri? = null): Intent =
    Intent(RuntimeEnvironment.getApplication(), HandoffActivity::class.java).apply {
      action = Handoff.ACTION_SETUP
      for ((k, v) in extras) when (v) {
        is Int -> putExtra(k, v)
        is String -> putExtra(k, v)
        is Long -> putExtra(k, v)
        else -> error("extra $k")
      }
      if (data != null) setData(data)
    }

  /** The request through the activity: its answer once it finished (the driver's work is off the main thread). */
  private fun answer(intent: Intent): Intent {
    val activity = Robolectric.buildActivity(HandoffActivity::class.java, intent).setup().get()
    val deadline = System.currentTimeMillis() + 10_000
    while (!activity.isFinishing && System.currentTimeMillis() < deadline) {
      shadowOf(Looper.getMainLooper()).idle()
      Thread.sleep(10)
    }
    assertTrue("answered", activity.isFinishing)
    val shadow = shadowOf(activity)
    assertEquals(Activity.RESULT_OK, shadow.resultCode)
    return shadow.resultIntent
  }

  @Test fun aNewerVersionChangesNothing() {
    val a = answer(setup(Handoff.EXTRA_VERSION to Handoff.VERSION + 1, Handoff.EXTRA_DRIVER to Handoff.DRIVER_SYSTEM))
    assertEquals(Handoff.STATUS_UNSUPPORTED, a.getStringExtra(Handoff.EXTRA_STATUS))
    assertEquals(Handoff.VERSION, a.getIntExtra(Handoff.EXTRA_VERSION, 0))
  }

  /** The system driver put in use: the driver installed is emptied, as Settings does. */
  @Test fun theSystemDriver() {
    val app = RuntimeEnvironment.getApplication()
    GpuDriverHelper.init(app)
    File(GpuDriverHelper.driverInstallDir, "meta.json").writeText("""{"name":"Turnip","libraryName":"libvulkan_freedreno.so"}""")
    assertEquals("Turnip", GpuDriverHelper.getActiveDriver()?.name)

    val a = answer(setup(Handoff.EXTRA_VERSION to 1, Handoff.EXTRA_DRIVER to Handoff.DRIVER_SYSTEM))
    assertEquals(Handoff.DRIVER_SYSTEM, a.getStringExtra(Handoff.EXTRA_DRIVER))
    assertEquals(null, GpuDriverHelper.getActiveDriver())
    /* chosen by the other app: the first start doesn't ask (#77) */
    assertTrue(DsPrefs(app).driverChosen)
    /* no games folder on this fresh install: still missing */
    assertEquals(Handoff.STATUS_INCOMPLETE, a.getStringExtra(Handoff.EXTRA_STATUS))
    assertEquals(listOf(Handoff.MISSING_FOLDER), a.getStringArrayExtra(Handoff.EXTRA_MISSING)!!.toList())
  }

  @Test fun aPackageWithoutData() {
    val a = answer(setup(Handoff.EXTRA_DRIVER to Handoff.DRIVER_PACKAGE))
    assertEquals(Handoff.DRIVER_ERROR_NO_PACKAGE, a.getStringExtra(Handoff.EXTRA_DRIVER_ERROR))
    assertEquals(false, DsPrefs(RuntimeEnvironment.getApplication()).driverChosen)
    assertTrue(Handoff.MISSING_DRIVER in a.getStringArrayExtra(Handoff.EXTRA_MISSING)!!)
  }

  /** The host has no GPU that loads a custom driver: the package is refused, the driver kept. */
  @Test fun aPackageOnAGpuWithoutCustomDrivers() {
    val a = answer(setup(Handoff.EXTRA_DRIVER to Handoff.DRIVER_PACKAGE, data = Uri.parse("content://example.files/Turnip.zip")))
    assertEquals(Handoff.DRIVER_ERROR_UNSUPPORTED_GPU, a.getStringExtra(Handoff.EXTRA_DRIVER_ERROR))
  }

  @Test fun anUnknownDriverChoice() {
    val a = answer(setup(Handoff.EXTRA_DRIVER to "turnip"))
    assertEquals(Handoff.DRIVER_ERROR_UNKNOWN_CHOICE, a.getStringExtra(Handoff.EXTRA_DRIVER_ERROR))
  }

  /** A path on no storage the picker opens: no picker, the folder missing. */
  @Test fun aFolderOffStorage() {
    val a = answer(setup(Handoff.EXTRA_GAMES_FOLDER to "/data/xbox"))
    assertEquals(listOf(Handoff.MISSING_FOLDER), a.getStringArrayExtra(Handoff.EXTRA_MISSING)!!.toList())
  }

  /** HO-4: a folder RetroDX can't read yet opens the system's folder picker there, and waits. */
  @Test fun aNewFolderOpensThePicker() {
    val activity = Robolectric.buildActivity(HandoffActivity::class.java,
      setup(Handoff.EXTRA_GAMES_FOLDER to "/storage/emulated/0/ROMs/xbox")).setup().get()
    val picker = shadowOf(activity).nextStartedActivityForResult.intent
    assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, picker.action)
    @Suppress("DEPRECATION")
    val start = picker.getParcelableExtra<Uri>(DocumentsContract.EXTRA_INITIAL_URI)!!
    assertEquals("primary:ROMs/xbox", DocumentsContract.getDocumentId(start))
    assertTrue("waits for the picker", !activity.isFinishing)
  }

  /** HO-10: a render scale from 1 to 4 is put in use (the game reads it at its next start) and told back. */
  @Test fun aRenderScale() {
    val app = RuntimeEnvironment.getApplication()
    val a = answer(setup(Handoff.EXTRA_VERSION to 1, Handoff.EXTRA_RENDER_SCALE to 3))
    assertEquals(3, AppPrefs(app).renderScale)
    assertEquals(3, a.getIntExtra(Handoff.EXTRA_RENDER_SCALE, 0))
    assertTrue(Handoff.MISSING_RENDER_SCALE !in a.getStringArrayExtra(Handoff.EXTRA_MISSING)!!)
  }

  /** HO-10: anything else is refused with its reason, the scale kept, the rest of the request applied. */
  @Test fun aRenderScaleRefused() {
    val app = RuntimeEnvironment.getApplication()
    AppPrefs(app).renderScale = 2
    val out = answer(setup(Handoff.EXTRA_RENDER_SCALE to 5, Handoff.EXTRA_DRIVER to Handoff.DRIVER_SYSTEM))
    assertEquals(Handoff.RENDER_SCALE_ERROR_OUT_OF_RANGE, out.getStringExtra(Handoff.EXTRA_RENDER_SCALE_ERROR))
    assertTrue(Handoff.MISSING_RENDER_SCALE in out.getStringArrayExtra(Handoff.EXTRA_MISSING)!!)
    assertEquals(Handoff.STATUS_INCOMPLETE, out.getStringExtra(Handoff.EXTRA_STATUS))
    assertEquals(2, out.getIntExtra(Handoff.EXTRA_RENDER_SCALE, 0))
    assertEquals(2, AppPrefs(app).renderScale)
    /* the driver in the same request still applied */
    assertTrue(DsPrefs(app).driverChosen)

    val text = answer(setup(Handoff.EXTRA_RENDER_SCALE to "3"))
    assertEquals(Handoff.RENDER_SCALE_ERROR_NOT_AN_INT, text.getStringExtra(Handoff.EXTRA_RENDER_SCALE_ERROR))
    val long = answer(setup(Handoff.EXTRA_RENDER_SCALE to 3L))
    assertEquals(Handoff.RENDER_SCALE_ERROR_NOT_AN_INT, long.getStringExtra(Handoff.EXTRA_RENDER_SCALE_ERROR))
    assertEquals(2, AppPrefs(app).renderScale)
  }
}
