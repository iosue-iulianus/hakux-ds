package com.rfandango.haku_x.ds.handoff

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.rfandango.haku_x.GpuDriverHelper

/**
 * The handoff (ds/docs/handoff.md): another app (RetroDS) gives hakuX DS its games folder and
 * graphics driver (HandoffActivity) and starts a game in it (LauncherActivity). Its names, the
 * paths' mapping to the folder picker's documents, and the answer: no Android state here.
 */
object Handoff {
  /** HO-2: the handoff's version; the manifest's meta-data META_VERSION says the same. */
  const val VERSION = 1
  const val META_VERSION = "io.github.iosue_iulianus.hakux.ds.HANDOFF_VERSION"

  const val ACTION_SETUP = "io.github.iosue_iulianus.hakux.ds.action.SETUP"
  const val ACTION_LAUNCH = "io.github.iosue_iulianus.hakux.ds.action.LAUNCH"

  const val EXTRA_VERSION = "handoff_version"
  const val EXTRA_GAMES_FOLDER = "games_folder"
  const val EXTRA_GAMES_FOLDER_URI = "games_folder_uri"
  const val EXTRA_DRIVER = "driver"
  /** HO-7: a launch's disc image as a path (ES-DE's and RetroDS's name; rom_path, hakuX's). */
  val EXTRAS_ROM = listOf("rom", "rom_path")

  const val DRIVER_SYSTEM = "system"
  const val DRIVER_PACKAGE = "package"

  const val EXTRA_STATUS = "status"
  const val EXTRA_MISSING = "missing"
  const val EXTRA_DRIVER_ERROR = "driver_error"

  const val STATUS_APPLIED = "applied"
  const val STATUS_INCOMPLETE = "incomplete"
  const val STATUS_UNSUPPORTED = "unsupported_version"

  const val MISSING_FOLDER = "games_folder"
  const val MISSING_DRIVER = "driver"

  const val DRIVER_ERROR_UNSUPPORTED_GPU = "unsupported_gpu"
  const val DRIVER_ERROR_NO_PACKAGE = "no_package"
  const val DRIVER_ERROR_UNKNOWN_CHOICE = "unknown_choice"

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
   * HO-7: a disc image's path as a document hakuX DS may read, through the games folder that holds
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
  ) {
    val supported get() = version <= VERSION
  }

  @Suppress("DEPRECATION")
  fun request(intent: Intent): Request = Request(
    version = intent.getIntExtra(EXTRA_VERSION, 1),
    folderPath = intent.getStringExtra(EXTRA_GAMES_FOLDER)?.takeIf { it.isNotBlank() },
    folderUri = intent.getParcelableExtra(EXTRA_GAMES_FOLDER_URI) as? Uri,
    driver = intent.getStringExtra(EXTRA_DRIVER)?.takeIf { it.isNotBlank() },
    driverUri = intent.data,
  )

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
  ) {
    fun toIntent(): Intent = Intent().apply {
      putExtra(EXTRA_VERSION, VERSION)
      putExtra(EXTRA_STATUS, status)
      putExtra(EXTRA_MISSING, missing.toTypedArray())
      if (driverError != null) putExtra(EXTRA_DRIVER_ERROR, driverError)
      if (gamesFolder != null) putExtra(EXTRA_GAMES_FOLDER, gamesFolder)
      if (driver != null) putExtra(EXTRA_DRIVER, driver)
    }

    /** The log's line (adb logcat -s hakuX-ds). */
    fun describe(): String =
      "status=$status missing=$missing" + (driverError?.let { " driver_error=$it" } ?: "") +
        " games_folder=$gamesFolder driver=$driver"
  }

  /** A request newer than this hakuX DS: nothing applied. */
  fun unsupported(): Answer = Answer(STATUS_UNSUPPORTED)

  /**
   * The answer: folderAsked (a folder was in the request) and folderApplied (the path now readable,
   * null when not), anyFolder (hakuX DS can read some games folder), the driver's refusal (null:
   * none, or none asked) and the driver in use.
   */
  fun answer(
    folderAsked: Boolean,
    folderApplied: String?,
    anyFolder: Boolean,
    driverError: String?,
    driverInUse: String?,
  ): Answer {
    val missing = buildList {
      if ((folderAsked && folderApplied == null) || !anyFolder) add(MISSING_FOLDER)
      if (driverError != null) add(MISSING_DRIVER)
    }
    return Answer(
      status = if (missing.isEmpty()) STATUS_APPLIED else STATUS_INCOMPLETE,
      missing = missing,
      driverError = driverError,
      gamesFolder = folderApplied,
      driver = driverInUse,
    )
  }
}
