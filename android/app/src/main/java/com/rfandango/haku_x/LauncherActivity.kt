package com.rfandango.haku_x

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.SideEffect
import com.rfandango.haku_x.data.AppPrefs
import com.rfandango.haku_x.data.Game
import com.rfandango.haku_x.data.PreviousVersion
import com.rfandango.haku_x.data.SaveStateStore
import com.rfandango.haku_x.data.Storage
import com.rfandango.haku_x.data.hdd.Dashboard
import com.rfandango.haku_x.data.hdd.HddStore
import com.rfandango.haku_x.ds.DsLog
import com.rfandango.haku_x.ds.NoAnimation
import com.rfandango.haku_x.ds.handoff.Handoff
import com.rfandango.haku_x.input.InputCapture
import com.rfandango.haku_x.ui.HakuXApp
import com.rfandango.haku_x.ui.theme.AppTheme
import com.rfandango.haku_x.ui.theme.HakuXTheme
import com.rfandango.haku_x.ui.theme.appInDarkTheme
import java.io.File

/**
 * The app's one screen host (Compose: setup, library, settings), and the
 * entry for frontends that launch a game directly (a VIEW intent with the
 * image, or a rom_path extra): those go straight to the core.
 */
class LauncherActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    /* RetroDX: no slide as it goes into the game (#87); its own opening is the launcher's or the frontend's */
    NoAnimation.onCreate(this, open = false)
    val prefs = AppPrefs(this)

    val usableFolders = prefs.gamesFolders.filter { Storage.hasReadPermission(this, it) }
    val folderReady = usableFolders.isNotEmpty()
    val lastGame = prefs.lastGameUri
    val lastGameUsable = prefs.lastGamePath?.let { File(it).isFile } == true ||
      (lastGame != null && (Storage.hasReadPermission(this, lastGame) || folderReady))
    prefs.dropStale(lastGameUsable, usableFolders)
    Thread { HddStore(this).deleteLeftovers() }.start()
    // the first start after the update from the xemu-based release: its data comes over first
    val needsMigration = !prefs.previousMigrated && PreviousVersion(this).find() != null

    /* a frontend's game: straight to the core when RetroDX can read it (RetroDX: a folder
     * set up is no longer needed for an image the frontend granted, ds/docs/handoff.md HO-7) */
    if (launchExternal()) {
      return
    }

    // Insignia's setup started the Setup Assistant or the dashboard, now closed: it opens again
    val openInsignia = prefs.insigniaWizardResume.also { if (it) prefs.insigniaWizardResume = false }

    AppTheme.load(this)
    var windowDark = AppTheme.isDark(this)
    windowTheme(windowDark)
    setContent {
      val dark = appInDarkTheme()
      if (dark != windowDark) {
        SideEffect {
          windowDark = dark
          windowTheme(dark)
        }
      }
      HakuXTheme(dark) {
        HakuXApp(
          needsMigration = needsMigration,
          needsSetup = !folderReady,
          onLaunchGame = { game: Game ->
            Log.i(TAG, "launch: path=${game.relativePath} uri=${game.uri} size=${game.sizeBytes}")
            Storage.persistPermission(this, game.uri)
            startCore(game.uri, game.relativePath, game.title, launchedExternally = false)
          },
          onLaunchState = { game: Game, store: SaveStateStore, slot: Int ->
            Log.i(TAG, "launch: path=${game.relativePath} into savestate slot $slot")
            Storage.persistPermission(this, game.uri)
            /* the state's frame on screen while the core starts (NativeCoreActivity holds it) */
            val held = RelaunchActivity.heldFrame(this)
            runCatching { store.thumb(slot).copyTo(held, overwrite = true) }.onFailure { held.delete() }
            startCore(game.uri, game.relativePath, game.title, launchedExternally = false,
                      state = store.state(slot).absolutePath)
          },
          onLaunchDashboard = {
            Log.i(TAG, "launch: the dashboard")
            /* not remembered as the last game: no disc */
            startActivity(NoAnimation.start(Intent(this, NativeCoreActivity::class.java)
              .putExtra(NativeCoreActivity.EXTRA_DVD_URI, Dashboard.URI)))
            finish()
            NoAnimation.afterFinish(this)
          },
          onLaunchSetup = { uri: Uri ->
            Log.i(TAG, "launch: $uri (Insignia's setup)")
            /* not a library game: not remembered as the last one */
            startActivity(NoAnimation.start(Intent(this, NativeCoreActivity::class.java)
              .putExtra(NativeCoreActivity.EXTRA_DVD_URI, uri.toString())))
            finish()
            NoAnimation.afterFinish(this)
          },
          openInsignia = openInsignia,
        )
      }
    }
  }

  /** The system bars' icons and the window behind Compose, light or dark as the app's theme is. */
  private fun windowTheme(dark: Boolean) {
    val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
    enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
    window.setBackgroundDrawable(ColorDrawable(if (dark) DARK_WINDOW else Color.WHITE))
  }

  /** The core runs in its own process; this one is done until the next launch. */
  private fun startCore(
    uri: Uri,
    relativePath: String?,
    title: String?,
    launchedExternally: Boolean,
    state: String? = null,
  ) {
    AppPrefs(this).rememberLaunch(uri, relativePath, title)
    /* RetroDX: no slide or light edge as the game's window opens (#87), a frontend's game included */
    startActivity(NoAnimation.start(Intent(this, NativeCoreActivity::class.java)).apply {
      putExtra(NativeCoreActivity.EXTRA_DVD_URI, uri.toString())
      putExtra(EXTRA_LAUNCHED_EXTERNALLY, launchedExternally)
      if (state != null) putExtra(NativeCoreActivity.EXTRA_LOADSTATE, state)
      /* a frontend's: the game alone in the app's task (a library left in it
       * goes), so that what's under it when it closes is the frontend. RetroDX:
       * unless the frontend started this launcher inside its own task (RetroDS's
       * LAUNCH, no NEW_TASK: this isn't its task's root); then the game stays
       * there, over the frontend, and its Exit is a close inside that task, which
       * has no animation (NoAnimation): back to another app's task, Android
       * slid the switch whatever RetroDX asked (#87, the Duo) */
      if (launchedExternally && !inCallersTask()) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    })
    finish()
    NoAnimation.afterFinish(this)
  }

  /** RetroDX: started by another app inside that app's task (its root is the app's own activity, #87). */
  private fun inCallersTask(): Boolean = !isTaskRoot

  /* A frontend's launch while the library is open (singleTop). */
  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    launchExternal()
  }

  /**
   * The game a frontend asked for, straight to the core; false: none asked, or one RetroDX
   * can't read (said in a message; the library or the setup opens instead).
   */
  private fun launchExternal(): Boolean {
    val asked = askedGame() ?: return false
    val external = externalGame(asked)
    DsLog.i("handoff: launch from ${referrer ?: "?"}: $asked -> ${external ?: "unreadable"}")
    if (external == null) {
      Toast.makeText(this, getString(R.string.ds_handoff_unreadable_game, File(asked).name), Toast.LENGTH_LONG).show()
      intent = Intent(this, LauncherActivity::class.java) /* said once: not again on a recreation */
      return false
    }
    Storage.persistPermission(this, external, write = false)
    startCore(external, null, null, launchedExternally = true)
    return true
  }

  /** The disc image the intent names: its data (a URI) or a path (Handoff.EXTRAS_ROM); null: none. */
  private fun askedGame(): String? {
    intent?.data?.let { return it.toString() }
    return Handoff.EXTRAS_ROM.firstNotNullOfOrNull { intent?.getStringExtra(it)?.takeIf(String::isNotBlank) }
  }

  /**
   * The asked game as a URI RetroDX can read: a content:// URI as given (the frontend's grant), a
   * path (or a file:// URI) as itself where readable, else through the games folder holding it
   * (HO-7); null: unreadable.
   */
  private fun externalGame(asked: String): Uri? {
    val uri = Uri.parse(asked)
    val path = when (uri.scheme) {
      null -> asked
      "file" -> uri.path ?: return null
      else -> return uri.takeIf { readable(it) }
    }
    val file = File(path)
    if (file.isFile && file.canRead()) return Uri.fromFile(file)
    val trees = contentResolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri }
    return Handoff.documentFor(path, trees)?.takeIf { readable(it) }
  }

  private fun readable(uri: Uri): Boolean =
    runCatching { contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false }.getOrDefault(false)

  /* Controllers' events to the controller settings first (InputCapture). */
  override fun dispatchKeyEvent(event: KeyEvent): Boolean =
    InputCapture.dispatch(event) || super.dispatchKeyEvent(event)

  override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean =
    InputCapture.dispatch(event) || super.dispatchGenericMotionEvent(event)

  companion object {
    private const val TAG = "hakuX-library"
    /** The dark theme's background (ui/theme Theme.kt), behind Compose. */
    private const val DARK_WINDOW = 0xFF121212.toInt()
    /** Set when a frontend launched the game (no library to go back to). */
    const val EXTRA_LAUNCHED_EXTERNALLY = "launched_externally"
  }
}
