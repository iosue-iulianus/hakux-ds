package com.rfandango.haku_x.ds.handoff

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.rfandango.haku_x.GpuDriverHelper
import com.rfandango.haku_x.R
import com.rfandango.haku_x.data.AppPrefs
import com.rfandango.haku_x.data.Storage
import com.rfandango.haku_x.ds.DsLog
import com.rfandango.haku_x.ds.DsPrefs
import com.rfandango.haku_x.ds.NoAnimation
import com.rfandango.haku_x.ds.ui.FirstStart

/**
 * Another app's setup request (ds/docs/handoff.md, HO-3 to HO-6): the games folder (through
 * Android's folder picker when RetroDX can't read it yet), the graphics driver (through
 * GpuDriverHelper, as Settings' GPU driver screen adds one), the render scale (HO-10), Show FPS
 * (HO-13), then the
 * answer. No window of its
 * own: the picker is the only thing shown, and only when needed.
 */
class HandoffActivity : ComponentActivity() {
  private lateinit var request: Handoff.Request
  /** The folder picker is open (kept across a recreation, so it doesn't open twice). */
  private var picking = false

  private val pickFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
    picking = false
    val applied = uri?.let { addFolder(it) }
    if (uri == null) DsLog.i("handoff: the folder picker was closed without a folder")
    applyDriver(applied)
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    NoAnimation.onCreate(this, open = true) /* no window of its own: no slide either way (#87) */
    request = Handoff.request(intent)
    picking = savedInstanceState?.getBoolean(KEY_PICKING) == true
    if (picking) return /* the picker's answer comes to pickFolder */
    DsLog.i("handoff: setup from ${callingPackage ?: "?"}: $request")
    if (!request.supported) {
      finishWith(Handoff.unsupported())
      return
    }
    applyFolder()
  }

  override fun onSaveInstanceState(outState: Bundle) {
    super.onSaveInstanceState(outState)
    outState.putBoolean(KEY_PICKING, picking)
  }

  /** HO-4: the folder asked for, at once when RetroDX can read it, else through the picker. */
  private fun applyFolder() {
    request.folderUri?.let { uri ->
      Storage.persistPermission(this, uri, write = false)
      applyDriver(if (Storage.hasReadPermission(this, uri)) addFolder(uri) else null)
      return
    }
    val path = request.folderPath ?: return applyDriver(null)
    val held = Handoff.treeFor(path, readableTrees())
    if (held != null) {
      addFolder(held)
      applyDriver(path)
      return
    }
    val start = Handoff.pickerStart(path)
    if (start == null) {
      DsLog.i("handoff: $path is on no storage the folder picker opens")
      applyDriver(null)
      return
    }
    Toast.makeText(this, R.string.ds_handoff_pick_folder, Toast.LENGTH_LONG).show()
    picking = true
    pickFolder.launch(start)
  }

  /** The folder trees RetroDX holds a read grant for. */
  private fun readableTrees(): List<Uri> =
    contentResolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri }

  /** A folder now readable joins the games folders; its path (or its URI, off the storage provider). */
  private fun addFolder(tree: Uri): String {
    Storage.persistPermission(this, tree)
    val prefs = AppPrefs(this)
    if (tree !in prefs.gamesFolders) prefs.gamesFolders = prefs.gamesFolders + tree
    prefs.setupComplete = true
    return Handoff.treeId(tree)?.let { Handoff.path(it) } ?: tree.toString()
  }

  /** HO-5, off the main thread (a package is copied and unpacked), then the answer. */
  private fun applyDriver(folderApplied: String?) {
    Thread {
      GpuDriverHelper.init(this)
      val error: String? = when (request.driver) {
        null -> null
        Handoff.DRIVER_SYSTEM -> {
          GpuDriverHelper.useSystemDriver()
          null
        }
        Handoff.DRIVER_PACKAGE -> {
          val uri = request.driverUri
          when {
            uri == null -> Handoff.DRIVER_ERROR_NO_PACKAGE
            !GpuDriverHelper.supportsCustomDriverLoading() -> Handoff.DRIVER_ERROR_UNSUPPORTED_GPU
            else -> GpuDriverHelper.addDriver(this, uri).error?.let(Handoff::driverError)
          }
        }
        else -> Handoff.DRIVER_ERROR_UNKNOWN_CHOICE
      }
      /* HO-10: the render scale, when one was asked for and is 1 to 4 (#84) */
      val prefs = AppPrefs(this)
      request.renderScale?.let { prefs.renderScale = it }
      /* HO-13: Show FPS, when asked for as a boolean (#96); the game reads it at its next start */
      request.showFps?.let { prefs.showFps = it }
      /* a driver chosen by the other app: the first start doesn't ask again (#77) */
      if (request.driver != null && error == null) DsPrefs(this).driverChosen = true
      val active = GpuDriverHelper.getActiveDriver()
      val inUse = if (active == null) Handoff.DRIVER_SYSTEM else active.name ?: active.libraryName ?: "custom"
      val anyFolder = prefs.gamesFolders.any { Storage.isFolderReady(this, it) }
      val folderAsked = request.folderPath != null || request.folderUri != null
      FirstStart.handoffApplied(this) /* RetroDX's first start, if open, looks again (#80) */
      val answer = Handoff.answer(
        folderAsked, folderApplied, anyFolder, error, inUse,
        renderScaleError = request.renderScaleError, renderScaleInUse = prefs.renderScale,
        showFpsError = request.showFpsError, showFpsInUse = prefs.showFps,
      )
      runOnUiThread { finishWith(answer) }
    }.start()
  }

  private fun finishWith(answer: Handoff.Answer) {
    DsLog.i("handoff: answer ${answer.describe()}")
    setResult(Activity.RESULT_OK, answer.toIntent())
    finish()
    NoAnimation.afterFinish(this)
  }

  companion object {
    private const val KEY_PICKING = "picking"
  }
}
