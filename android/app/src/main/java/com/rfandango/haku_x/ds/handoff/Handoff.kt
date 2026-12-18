package com.rfandango.haku_x.ds.handoff

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.rfandango.haku_x.GpuDriverHelper

/**
 * The handoff (ds/docs/handoff.md): another app (RetroDS) gives RetroDX its games folder and
 * graphics driver (HandoffActivity), starts a game in it (LauncherActivity) and opens its Settings
 * (SettingsRequestActivity). Its names, the paths' mapping to the folder picker's documents, and
 * the answer: no Android state here.
 */
object Handoff {
  /** HO-2: the handoff's version; the manifest's meta-data META_VERSION says the same. */
  const val VERSION = 1
  const val META_VERSION = "io.github.iosue_iulianus.retrodx.HANDOFF_VERSION"

  const val ACTION_SETUP = "io.github.iosue_iulianus.retrodx.action.SETUP"
  const val ACTION_LAUNCH = "io.github.iosue_iulianus.retrodx.action.LAUNCH"
  /** HO-11: RetroDX's own Settings, for another app (SettingsRequestActivity); not answered. */
  const val ACTION_SETTINGS = "io.github.iosue_iulianus.retrodx.action.SETTINGS"

  const val EXTRA_VERSION = "handoff_version"
  const val EXTRA_GAMES_FOLDER = "games_folder"
  const val EXTRA_GAMES_FOLDER_URI = "games_folder_uri"
  const val EXTRA_DRIVER = "driver"
  /** HO-10: the HLE GPU's render scale, an int from RENDER_SCALE_MIN to RENDER_SCALE_MAX (#84). */
  const val EXTRA_RENDER_SCALE = "render_scale"
  const val RENDER_SCALE_MIN = 1
  const val RENDER_SCALE_MAX = 4
  /** HO-13: Show FPS, the frame counter over the game, a boolean (#96). */
  const val EXTRA_SHOW_FPS = "show_fps"
  /** HO-7: a launch's disc image as a path (ES-DE's and RetroDS's name; rom_path, hakuX's). */
  val EXTRAS_ROM = listOf("rom", "rom_path")

  const val DRIVER_SYSTEM = "system"
  const val DRIVER_PACKAGE = "package"

  const val EXTRA_STATUS = "status"
  const val EXTRA_MISSING = "missing"
  const val EXTRA_DRIVER_ERROR = "driver_error"
  const val EXTRA_RENDER_SCALE_ERROR = "render_scale_error"
  const val EXTRA_SHOW_FPS_ERROR = "show_fps_error"

  const val STATUS_APPLIED = "applied"
  const val STATUS_INCOMPLETE = "incomplete"
  const val STATUS_UNSUPPORTED = "unsupported_version"

  const val MISSING_FOLDER = "games_folder"
  const val MISSING_DRIVER = "driver"
  const val MISSING_RENDER_SCALE = "render_scale"
  const val MISSING_SHOW_FPS = "show_fps"

  const val DRIVER_ERROR_UNSUPPORTED_GPU = "unsupported_gpu"
  const val DRIVER_ERROR_NO_PACKAGE = "no_package"
  const val DRIVER_ERROR_UNKNOWN_CHOICE = "unknown_choice"

  /** HO-10: render_scale given as another type than an int (a String "3", a long, ...). */
  const val RENDER_SCALE_ERROR_NOT_AN_INT = "not_an_int"
  /** HO-10: an int outside 1 to 4. */
  const val RENDER_SCALE_ERROR_OUT_OF_RANGE = "out_of_range"

  /** HO-13: show_fps given as another type than a boolean (a String "true", an int, ...). */
  const val SHOW_FPS_ERROR_NOT_A_BOOLEAN = "not_a_boolean"

  /** The system's storage provider: the folder picker's documents on the phone and its SD cards. */
  const val EXTERNAL_STORAGE = "com.android.externalstorage.documents"

  private const val PRIMARY = "primary"
  private val PRIMARY_ROOTS = listOf("/storage/emulated/0", "/sdcard", "/storage/self/primary", "/mnt/sdcard")
  private val VOLUME = Regex("^/storage/([^/]+)(/.*)?$")

  /** A path, without "." or "..", repeated or trailing slashes; null: not absolute. */
  private fun clean(path: String): String? {
    if (!path.startsWith("/")) return null
    val parts = ArrayDeque<String>()
    for (p in path.split('/')) {
      when (p) {
        "", "." -> {}
        ".." -> parts.removeLastOrNull()
        else -> parts.addLast(p)
      }
    }
    return "/" + parts.joinToString("/")
  }

  /**
   * The storage provider's document id for a path: /storage/emulated/0/ROMs/xbox is
   * primary:ROMs/xbox, an SD card's /storage/ABCD-1234/xbox is ABCD-1234:xbox. Null: a path on
   * no storage the folder picker opens (HO-4).
   */
  fun documentId(path: String): String? {
    val p = clean(path) ?: return null
    for (root in PRIMARY_ROOTS) {
      if (p == root) return "$PRIMARY:"
      if (p.startsWith("$root/")) return "$PRIMARY:" + p.removePrefix("$root/")
    }
    val m = VOLUME.matchEntire(p) ?: return null
    val volume = m.groupValues[1]
    if (volume == "emulated" || volume == "self") return null
    return "$volume:" + m.groupValues[2].removePrefix("/")
  }

  /** documentId's other way: the path a document id stands for; null: not the storage provider's. */
  fun path(documentId: String): String? {
    val colon = documentId.indexOf(':')
    if (colon <= 0) return null
    val volume = documentId.substring(0, colon)
    val rest = documentId.substring(colon + 1).trim('/')
    val root = if (volume == PRIMARY) PRIMARY_ROOTS[0] else "/storage/$volume"
    return if (rest.isEmpty()) root else "$root/$rest"
  }

  /** The folder treeId holds docId: the same document, or one inside it. */
  fun covers(treeId: String, docId: String): Boolean {
    if (treeId == docId) return true
    val base = if (treeId.endsWith(":") || treeId.endsWith("/")) treeId else "$treeId/"
    return docId.startsWith(base)
  }

  /** The folder (a tree URI of the storage provider's) among trees that holds path, or null. */
  fun treeFor(path: String, trees: List<Uri>): Uri? {
    val id = documentId(path) ?: return null
    return trees.firstOrNull { treeId(it)?.let { t -> covers(t, id) } == true }
  }

  /** A tree URI's document id, for the storage provider's trees only. */
  fun treeId(tree: Uri): String? {
    if (tree.authority != EXTERNAL_STORAGE) return null
    return runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull()
  }

  /**
   * HO-7: a disc image's path as a document RetroDX may read, through the games folder that holds
   * it (it can't read the path itself); null: in no folder of trees.
   */
  fun documentFor(path: String, trees: List<Uri>): Uri? {
    val tree = treeFor(path, trees) ?: return null
    val id = documentId(path) ?: return null
    return DocumentsContract.buildDocumentUriUsingTree(tree, id)
  }

  /** The folder picker's starting place for a path (HO-4), or null. */
  fun pickerStart(path: String): Uri? =
    documentId(path)?.let { DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE, it) }

  /** HO-3: what a request asks for. */
  data class Request(
    /** The version it is written for; absent, read as 1. */
    val version: Int,
    val folderPath: String?,
    val folderUri: Uri?,
    /** DRIVER_SYSTEM, DRIVER_PACKAGE, another value (unknown_choice) or null: unchanged. */
    val driver: String?,
    /** DRIVER_PACKAGE's package: the intent's data. */
    val driverUri: Uri?,
    /** HO-10: the render scale asked for (1 to 4), or null: none asked, or refused (renderScaleError). */
    val renderScale: Int? = null,
    /** HO-10: why render_scale was refused, or null. */
    val renderScaleError: String? = null,
    /** HO-13: Show FPS asked for, or null: none asked, or refused (showFpsError). */
    val showFps: Boolean? = null,
    /** HO-13: why show_fps was refused, or null. */
    val showFpsError: String? = null,
  ) {
    val supported get() = version <= VERSION
  }

  @Suppress("DEPRECATION")
  fun request(intent: Intent): Request {
    val extras = intent.extras
    val given = extras != null && extras.containsKey(EXTRA_RENDER_SCALE)
    val (scale, scaleError) = renderScale(if (given) extras!!.get(EXTRA_RENDER_SCALE) else NONE)
    val fpsGiven = extras != null && extras.containsKey(EXTRA_SHOW_FPS)
    val (fps, fpsError) = showFps(if (fpsGiven) extras!!.get(EXTRA_SHOW_FPS) else NONE)
    return Request(
      version = intent.getIntExtra(EXTRA_VERSION, 1),
      folderPath = intent.getStringExtra(EXTRA_GAMES_FOLDER)?.takeIf { it.isNotBlank() },
      folderUri = intent.getParcelableExtra(EXTRA_GAMES_FOLDER_URI) as? Uri,
      driver = intent.getStringExtra(EXTRA_DRIVER)?.takeIf { it.isNotBlank() },
      driverUri = intent.data,
      renderScale = scale,
      renderScaleError = scaleError,
      showFps = fps,
      showFpsError = fpsError,
    )
  }

  /** No such extra in the request (a null value counts as given, and is of no type asked for). */
  private val NONE = Any()

  /**
   * HO-10: render_scale's value as the request carries it: (the scale, null), (null, why it is
   * refused), or (null, null) when absent. Only an int from 1 to 4: a String or a long is refused,
   * not read as a number, so the other app learns its mistake.
   */
  internal fun renderScale(value: Any?): Pair<Int?, String?> = when {
    value === NONE -> null to null
    value !is Int -> null to RENDER_SCALE_ERROR_NOT_AN_INT
    value !in RENDER_SCALE_MIN..RENDER_SCALE_MAX -> null to RENDER_SCALE_ERROR_OUT_OF_RANGE
    else -> value to null
  }

  /**
   * HO-13: show_fps's value as the request carries it: (the setting, null), (null, why it is
   * refused), or (null, null) when absent. Only a boolean: a String "true" or an int 1 is refused,
   * not read as one, so the other app learns its mistake.
   */
  internal fun showFps(value: Any?): Pair<Boolean?, String?> = when {
    value === NONE -> null to null
    value !is Boolean -> null to SHOW_FPS_ERROR_NOT_A_BOOLEAN
    else -> value to null
  }

  /** A driver package's refusal, as the answer names it (HO-6). */
  fun driverError(error: GpuDriverHelper.AddError): String = error.name.lowercase()

  /** HO-6: the answer, from what is in place after the request. */
  data class Answer(
    val status: String,
    val missing: List<String> = emptyList(),
    val driverError: String? = null,
    /** The folder asked for (or the one picked instead), readable now, as a path. */
    val gamesFolder: String? = null,
    /** The driver in use: DRIVER_SYSTEM or its package's name. */
    val driver: String? = null,
    /** HO-10: why render_scale was refused, or null. */
    val renderScaleError: String? = null,
    /** HO-10: the render scale in use now (1 to 4), or null: not known (an unsupported request). */
    val renderScale: Int? = null,
    /** HO-13: why show_fps was refused, or null. */
    val showFpsError: String? = null,
    /** HO-13: Show FPS as it is now, or null: not known (an unsupported request). */
    val showFps: Boolean? = null,
  ) {
    fun toIntent(): Intent = Intent().apply {
      putExtra(EXTRA_VERSION, VERSION)
      putExtra(EXTRA_STATUS, status)
      putExtra(EXTRA_MISSING, missing.toTypedArray())
      if (driverError != null) putExtra(EXTRA_DRIVER_ERROR, driverError)
      if (gamesFolder != null) putExtra(EXTRA_GAMES_FOLDER, gamesFolder)
      if (driver != null) putExtra(EXTRA_DRIVER, driver)
      if (renderScaleError != null) putExtra(EXTRA_RENDER_SCALE_ERROR, renderScaleError)
      if (renderScale != null) putExtra(EXTRA_RENDER_SCALE, renderScale)
      if (showFpsError != null) putExtra(EXTRA_SHOW_FPS_ERROR, showFpsError)
      if (showFps != null) putExtra(EXTRA_SHOW_FPS, showFps)
    }

    /** The log's line (adb logcat -s hakuX-ds). */
    fun describe(): String =
      "status=$status missing=$missing" + (driverError?.let { " driver_error=$it" } ?: "") +
        " games_folder=$gamesFolder driver=$driver" +
        (renderScaleError?.let { " render_scale_error=$it" } ?: "") + " render_scale=$renderScale" +
        (showFpsError?.let { " show_fps_error=$it" } ?: "") + " show_fps=$showFps"
  }

  /** A request newer than this RetroDX: nothing applied. */
  fun unsupported(): Answer = Answer(STATUS_UNSUPPORTED)

  /**
   * The answer: folderAsked (a folder was in the request) and folderApplied (the path now readable,
   * null when not), anyFolder (RetroDX can read some games folder), the driver's refusal (null:
   * none, or none asked) and the driver in use, render_scale's refusal (null: none, or none asked)
   * and the render scale in use, show_fps's refusal and Show FPS as it is now.
   */
  fun answer(
    folderAsked: Boolean,
    folderApplied: String?,
    anyFolder: Boolean,
    driverError: String?,
    driverInUse: String?,
    renderScaleError: String? = null,
    renderScaleInUse: Int? = null,
    showFpsError: String? = null,
    showFpsInUse: Boolean? = null,
  ): Answer {
    val missing = buildList {
      if ((folderAsked && folderApplied == null) || !anyFolder) add(MISSING_FOLDER)
      if (driverError != null) add(MISSING_DRIVER)
      if (renderScaleError != null) add(MISSING_RENDER_SCALE)
      if (showFpsError != null) add(MISSING_SHOW_FPS)
    }
    return Answer(
      status = if (missing.isEmpty()) STATUS_APPLIED else STATUS_INCOMPLETE,
      missing = missing,
      driverError = driverError,
      gamesFolder = folderApplied,
      driver = driverInUse,
      renderScaleError = renderScaleError,
      renderScale = renderScaleInUse,
      showFpsError = showFpsError,
      showFps = showFpsInUse,
    )
  }
}
