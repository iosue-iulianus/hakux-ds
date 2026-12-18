package com.rfandango.haku_x.ds.handoff

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.DocumentsContract
import org.robolectric.RuntimeEnvironment
import com.rfandango.haku_x.GpuDriverHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The handoff's format (ds/docs/handoff.md): paths to the picker's documents, the request, the answer. */
@RunWith(RobolectricTestRunner::class)
class HandoffTest {
  private fun tree(id: String): Uri = DocumentsContract.buildTreeDocumentUri(Handoff.EXTERNAL_STORAGE, id)

  /** HO-2: the manifest's meta-data, what another app reads, is the code's version. */
  @Test fun manifestCarriesTheVersion() {
    val app = RuntimeEnvironment.getApplication()
    val meta = app.packageManager.getApplicationInfo(app.packageName, PackageManager.GET_META_DATA).metaData
    assertEquals(Handoff.VERSION, meta.getInt(Handoff.META_VERSION, 0))
  }

  @Test fun pathsOnThePhoneAreThePrimaryVolumes() {
    assertEquals("primary:ROMs/xbox", Handoff.documentId("/storage/emulated/0/ROMs/xbox"))
    assertEquals("primary:ROMs/xbox", Handoff.documentId("/sdcard/ROMs/xbox/"))
    assertEquals("primary:ROMs/xbox", Handoff.documentId("/storage/self/primary//ROMs/./xbox"))
    assertEquals("primary:ROMs/xbox", Handoff.documentId("/storage/emulated/0/ROMs/x/../xbox"))
    assertEquals("primary:", Handoff.documentId("/storage/emulated/0"))
  }

  @Test fun pathsOnAnSdCardAreItsVolumes() {
    assertEquals("ABCD-1234:xbox/games", Handoff.documentId("/storage/ABCD-1234/xbox/games"))
    assertEquals("ABCD-1234:", Handoff.documentId("/storage/ABCD-1234"))
  }

  /** HO-4: a path on no storage the picker opens. */
  @Test fun otherPathsHaveNoDocument() {
    assertNull(Handoff.documentId("ROMs/xbox"))
    assertNull(Handoff.documentId("/data/local/tmp/xbox"))
    assertNull(Handoff.documentId("/storage/emulated/10/xbox"))
    assertNull(Handoff.documentId("/storage/self"))
  }

  @Test fun documentsGoBackToPaths() {
    for (p in listOf("/storage/emulated/0/ROMs/xbox", "/storage/ABCD-1234/xbox", "/storage/emulated/0", "/storage/ABCD-1234")) {
      assertEquals(p, Handoff.path(Handoff.documentId(p)!!))
    }
    assertNull(Handoff.path("no-colon"))
  }

  @Test fun aFolderCoversItselfAndWhatIsInside() {
    assertTrue(Handoff.covers("primary:ROMs", "primary:ROMs"))
    assertTrue(Handoff.covers("primary:ROMs", "primary:ROMs/xbox/a.iso"))
    assertTrue(Handoff.covers("primary:", "primary:ROMs/xbox"))
    assertFalse(Handoff.covers("primary:ROMs", "primary:ROMs2/a.iso"))
    assertFalse(Handoff.covers("primary:ROMs", "ABCD-1234:ROMs/a.iso"))
    assertFalse(Handoff.covers("primary:ROMs/xbox", "primary:ROMs"))
  }

  /** HO-7: a path read through the games folder that holds it. */
  @Test fun aGamePathBecomesADocumentOfItsFolder() {
    val trees = listOf(tree("primary:Games/ps2"), tree("primary:ROMs/xbox"))
    val doc = Handoff.documentFor("/storage/emulated/0/ROMs/xbox/NFL.xiso.iso", trees)!!
    assertEquals("primary:ROMs/xbox/NFL.xiso.iso", DocumentsContract.getDocumentId(doc))
    assertEquals("primary:ROMs/xbox", DocumentsContract.getTreeDocumentId(doc))
    assertNull(Handoff.documentFor("/storage/emulated/0/Other/NFL.iso", trees))
    assertNull(Handoff.documentFor("/storage/emulated/0/ROMs/xbox/NFL.iso", listOf(Uri.parse("content://other.provider/tree/x"))))
  }

  @Test fun thePickerStartsAtTheFolder() {
    val start = Handoff.pickerStart("/storage/emulated/0/ROMs/xbox")!!
    assertEquals(Handoff.EXTERNAL_STORAGE, start.authority)
    assertEquals("primary:ROMs/xbox", DocumentsContract.getDocumentId(start))
    assertNull(Handoff.pickerStart("/data/xbox"))
  }

  @Test fun theRequestIsReadFromItsExtras() {
    val driver = Uri.parse("content://io.github.iosue_iulianus.retrods.files/drivers/Turnip.zip")
    val r = Handoff.request(Intent(Handoff.ACTION_SETUP)
      .putExtra(Handoff.EXTRA_VERSION, 1)
      .putExtra(Handoff.EXTRA_GAMES_FOLDER, "/storage/emulated/0/ROMs/xbox")
      .putExtra(Handoff.EXTRA_DRIVER, Handoff.DRIVER_PACKAGE)
      .setData(driver))
    assertEquals(Handoff.Request(1, "/storage/emulated/0/ROMs/xbox", null, Handoff.DRIVER_PACKAGE, driver), r)
    assertTrue(r.supported)
  }

  /** HO-3: absent, the version reads as 1; a newer one isn't supported. */
  @Test fun versions() {
    assertEquals(1, Handoff.request(Intent(Handoff.ACTION_SETUP)).version)
    assertFalse(Handoff.request(Intent(Handoff.ACTION_SETUP).putExtra(Handoff.EXTRA_VERSION, Handoff.VERSION + 1)).supported)
    val folderUri = tree("primary:ROMs/xbox")
    assertEquals(folderUri, Handoff.request(Intent().putExtra(Handoff.EXTRA_GAMES_FOLDER_URI, folderUri)).folderUri)
    assertNull(Handoff.request(Intent().putExtra(Handoff.EXTRA_GAMES_FOLDER, " ")).folderPath)
  }

  @Test fun driverRefusalsKeepTheirNames() {
    assertEquals("unreadable", Handoff.driverError(GpuDriverHelper.AddError.UNREADABLE))
    assertEquals("not_a_driver", Handoff.driverError(GpuDriverHelper.AddError.NOT_A_DRIVER))
    assertEquals("no_library", Handoff.driverError(GpuDriverHelper.AddError.NO_LIBRARY))
    assertEquals("api", Handoff.driverError(GpuDriverHelper.AddError.API))
    assertEquals("unpack", Handoff.driverError(GpuDriverHelper.AddError.UNPACK))
  }

  /** HO-6: applied, or what's missing. */
  @Test fun theAnswer() {
    val all = Handoff.answer(true, "/storage/emulated/0/ROMs/xbox", true, null, "Turnip")
    assertEquals(Handoff.STATUS_APPLIED, all.status)
    assertEquals(emptyList<String>(), all.missing)

    val declined = Handoff.answer(true, null, true, null, "system")
    assertEquals(Handoff.STATUS_INCOMPLETE, declined.status)
    assertEquals(listOf(Handoff.MISSING_FOLDER), declined.missing)

    /* no folder asked, but none readable: a game can't start */
    val none = Handoff.answer(false, null, false, null, "system")
    assertEquals(listOf(Handoff.MISSING_FOLDER), none.missing)

    val badDriver = Handoff.answer(false, null, true, "not_a_driver", "system")
    assertEquals(listOf(Handoff.MISSING_DRIVER), badDriver.missing)
    assertEquals("not_a_driver", badDriver.driverError)

    assertEquals(Handoff.STATUS_APPLIED, Handoff.answer(false, null, true, null, "system").status)
  }

  @Test fun theAnswerAsExtras() {
    val i = Handoff.answer(true, null, false, "api", "system").toIntent()
    assertEquals(Handoff.VERSION, i.getIntExtra(Handoff.EXTRA_VERSION, 0))
    assertEquals(Handoff.STATUS_INCOMPLETE, i.getStringExtra(Handoff.EXTRA_STATUS))
    assertEquals(listOf("games_folder", "driver"), i.getStringArrayExtra(Handoff.EXTRA_MISSING)!!.toList())
    assertEquals("api", i.getStringExtra(Handoff.EXTRA_DRIVER_ERROR))
    assertEquals("system", i.getStringExtra(Handoff.EXTRA_DRIVER))
    assertFalse(i.hasExtra(Handoff.EXTRA_GAMES_FOLDER))

    val u = Handoff.unsupported().toIntent()
    assertEquals(Handoff.STATUS_UNSUPPORTED, u.getStringExtra(Handoff.EXTRA_STATUS))
    assertEquals(0, u.getStringArrayExtra(Handoff.EXTRA_MISSING)!!.size)
  }

  /** HO-10: render_scale, an int from 1 to 4; anything else refused with its reason, never guessed. */
  @Test fun theRenderScaleIsReadStrictly() {
    fun req(i: Intent) = Handoff.request(i)
    for (n in 1..4) {
      val r = req(Intent().putExtra(Handoff.EXTRA_RENDER_SCALE, n))
      assertEquals(n, r.renderScale)
      assertNull(r.renderScaleError)
    }
    val absent = req(Intent().putExtra(Handoff.EXTRA_DRIVER, "system"))
    assertNull(absent.renderScale)
    assertNull(absent.renderScaleError)
    for (n in listOf(0, 5, -1, 100)) {
      val r = req(Intent().putExtra(Handoff.EXTRA_RENDER_SCALE, n))
      assertNull(r.renderScale)
      assertEquals(Handoff.RENDER_SCALE_ERROR_OUT_OF_RANGE, r.renderScaleError)
    }
    val text = req(Intent().putExtra(Handoff.EXTRA_RENDER_SCALE, "3"))
    assertNull(text.renderScale)
    assertEquals(Handoff.RENDER_SCALE_ERROR_NOT_AN_INT, text.renderScaleError)
    assertEquals(Handoff.RENDER_SCALE_ERROR_NOT_AN_INT, req(Intent().putExtra(Handoff.EXTRA_RENDER_SCALE, 3L)).renderScaleError)
    assertEquals(Handoff.RENDER_SCALE_ERROR_NOT_AN_INT, req(Intent().putExtra(Handoff.EXTRA_RENDER_SCALE, 3.0f)).renderScaleError)
    assertEquals(Handoff.RENDER_SCALE_ERROR_NOT_AN_INT, req(Intent().putExtra(Handoff.EXTRA_RENDER_SCALE, null as String?)).renderScaleError)
  }

  /** HO-10 in the answer: a refused render_scale is missing, with its reason; the scale in use always told. */
  @Test fun theRenderScaleInTheAnswer() {
    val ok = Handoff.answer(false, null, true, null, "system", renderScaleInUse = 3)
    assertEquals(Handoff.STATUS_APPLIED, ok.status)
    val i = ok.toIntent()
    assertEquals(3, i.getIntExtra(Handoff.EXTRA_RENDER_SCALE, 0))
    assertFalse(i.hasExtra(Handoff.EXTRA_RENDER_SCALE_ERROR))

    val bad = Handoff.answer(false, null, true, null, "system", Handoff.RENDER_SCALE_ERROR_OUT_OF_RANGE, 1)
    assertEquals(Handoff.STATUS_INCOMPLETE, bad.status)
    assertEquals(listOf(Handoff.MISSING_RENDER_SCALE), bad.missing)
    val j = bad.toIntent()
    assertEquals("out_of_range", j.getStringExtra(Handoff.EXTRA_RENDER_SCALE_ERROR))
    assertEquals(1, j.getIntExtra(Handoff.EXTRA_RENDER_SCALE, 0))
    assertTrue(bad.describe().contains("render_scale_error=out_of_range"))
  }

  /** HO-13: show_fps, a boolean; anything else refused as not_a_boolean, never read as one. */
  @Test fun showFpsIsReadStrictly() {
    fun req(i: Intent) = Handoff.request(i)
    for (b in listOf(true, false)) {
      val r = req(Intent().putExtra(Handoff.EXTRA_SHOW_FPS, b))
      assertEquals(b, r.showFps)
      assertNull(r.showFpsError)
    }
    val absent = req(Intent().putExtra(Handoff.EXTRA_RENDER_SCALE, 3))
    assertNull(absent.showFps)
    assertNull(absent.showFpsError)
    for (i in listOf(
      Intent().putExtra(Handoff.EXTRA_SHOW_FPS, "true"),
      Intent().putExtra(Handoff.EXTRA_SHOW_FPS, 1),
      Intent().putExtra(Handoff.EXTRA_SHOW_FPS, 0L),
      Intent().putExtra(Handoff.EXTRA_SHOW_FPS, null as String?),
    )) {
      val r = req(i)
      assertNull(r.showFps)
      assertEquals(Handoff.SHOW_FPS_ERROR_NOT_A_BOOLEAN, r.showFpsError)
    }
    /* one refused, the other read: they are independent */
    val mixed = req(Intent().putExtra(Handoff.EXTRA_SHOW_FPS, true).putExtra(Handoff.EXTRA_RENDER_SCALE, "3"))
    assertEquals(true, mixed.showFps)
    assertEquals(Handoff.RENDER_SCALE_ERROR_NOT_AN_INT, mixed.renderScaleError)
  }

  /** HO-13 in the answer: a refused show_fps is missing, with its reason; the setting in use always told. */
  @Test fun showFpsInTheAnswer() {
    val ok = Handoff.answer(false, null, true, null, "system", renderScaleInUse = 3, showFpsInUse = true)
    assertEquals(Handoff.STATUS_APPLIED, ok.status)
    val i = ok.toIntent()
    assertTrue(i.hasExtra(Handoff.EXTRA_SHOW_FPS))
    assertEquals(true, i.getBooleanExtra(Handoff.EXTRA_SHOW_FPS, false))
    assertFalse(i.hasExtra(Handoff.EXTRA_SHOW_FPS_ERROR))
    /* off is told too, as a boolean, not left out */
    val off = Handoff.answer(false, null, true, null, "system", showFpsInUse = false).toIntent()
    assertTrue(off.hasExtra(Handoff.EXTRA_SHOW_FPS))
    assertEquals(false, off.getBooleanExtra(Handoff.EXTRA_SHOW_FPS, true))

    val bad = Handoff.answer(false, null, true, null, "system", renderScaleInUse = 2,
      showFpsError = Handoff.SHOW_FPS_ERROR_NOT_A_BOOLEAN, showFpsInUse = false)
    assertEquals(Handoff.STATUS_INCOMPLETE, bad.status)
    assertEquals(listOf(Handoff.MISSING_SHOW_FPS), bad.missing)
    val j = bad.toIntent()
    assertEquals("not_a_boolean", j.getStringExtra(Handoff.EXTRA_SHOW_FPS_ERROR))
    assertEquals(false, j.getBooleanExtra(Handoff.EXTRA_SHOW_FPS, true))
    assertTrue(bad.describe().contains("show_fps_error=not_a_boolean"))
    assertTrue(bad.describe().endsWith("show_fps=false"))

    /* a newer version's answer: the setting not known, so not told */
    assertFalse(Handoff.unsupported().toIntent().hasExtra(Handoff.EXTRA_SHOW_FPS))
  }
}
