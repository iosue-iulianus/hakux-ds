package com.rfandango.haku_x.ds.settings

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.rfandango.haku_x.LauncherActivity
import com.rfandango.haku_x.NativeCoreActivity
import com.rfandango.haku_x.data.hdd.Dashboard
import com.rfandango.haku_x.ds.DsLog
import com.rfandango.haku_x.input.InputCapture
import com.rfandango.haku_x.ui.controllers.ControllerMappingScreen
import com.rfandango.haku_x.ui.controllers.ControllersScreen
import com.rfandango.haku_x.ui.controls.ControlsEditorScreen
import com.rfandango.haku_x.ui.driver.GpuDriverScreen
import com.rfandango.haku_x.ui.hdd.HddScreen
import com.rfandango.haku_x.ui.insignia.InsigniaWizard
import com.rfandango.haku_x.ui.settings.SettingsScreen
import com.rfandango.haku_x.ui.setup.MigrateScreen
import com.rfandango.haku_x.ui.theme.AppTheme
import com.rfandango.haku_x.ui.theme.HakuXTheme
import com.rfandango.haku_x.ui.theme.appInDarkTheme

/**
 * RetroDX's Settings in a window of its own (#89, ds/docs/settings.md), on the second screen where
 * there is one (SettingsWindow chooses): Settings and the screens its rows open (the driver, the
 * hard disk, controllers, the on-screen controls, Insignia's setup), as the library had them. Back
 * on Settings' first page closes it: to the library on the top screen when it was opened from
 * there, else to the app that asked.
 */
open class SettingsActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    noTransition(open = true)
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
      HakuXTheme(dark) { SettingsHost(onClose = ::close, onLaunch = ::launchCore) }
    }
  }

  /* opened again while open (singleTask): the same window, its place kept */
  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
  }

  private fun close() {
    DsLog.i("settings: closed")
    if (intent.getBooleanExtra(SettingsWindow.EXTRA_BACK_TO_LIBRARY, false)) {
      // the library to the front on its screen: the pad goes to it again, and it looks at the games
      // folders afresh (it was paused and resumed: LibraryViewModel.onResume)
      SettingsWindow.start(
        this,
        Intent(this, LauncherActivity::class.java)
          .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NO_ANIMATION),
        Display.DEFAULT_DISPLAY,
      )
    } else {
      // another app's request (#88, HO-11): its task to the front again, the pad back to it
      SettingsWindow.returnTo(this, intent.getIntExtra(SettingsWindow.EXTRA_RETURN_TASK, SettingsWindow.NO_TASK))
    }
    finish()
    noTransition(open = false)
  }

  /**
   * Insignia's setup starting the dashboard or its Setup Assistant: the core on the top screen,
   * alone in the app's task as the library leaves it (LauncherActivity), Settings closed.
   */
  private fun launchCore(uri: String) {
    SettingsWindow.start(
      this,
      Intent(this, NativeCoreActivity::class.java)
        .putExtra(NativeCoreActivity.EXTRA_DVD_URI, uri)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
      Display.DEFAULT_DISPLAY,
    )
    finish()
  }

  @Suppress("DEPRECATION")
  private fun noTransition(open: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      overrideActivityTransition(if (open) OVERRIDE_TRANSITION_OPEN else OVERRIDE_TRANSITION_CLOSE, 0, 0)
    } else {
      overridePendingTransition(0, 0)
    }
  }

  /** The system bars' icons and the window behind Compose, light or dark as the app's theme is. */
  private fun windowTheme(dark: Boolean) {
    val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
    enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
    window.setBackgroundDrawable(ColorDrawable(if (dark) Color.BLACK else Color.WHITE))
  }

  /* Controllers' events to the controller settings first (InputCapture), as the library's. */
  override fun dispatchKeyEvent(event: KeyEvent): Boolean =
    InputCapture.dispatch(event) || super.dispatchKeyEvent(event)

  override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean =
    InputCapture.dispatch(event) || super.dispatchGenericMotionEvent(event)
}

/** Settings and the screens its rows open, as the library's routes had them. */
@Composable
private fun SettingsHost(onClose: () -> Unit, onLaunch: (String) -> Unit) {
  val nav = rememberNavController()
  NavHost(nav, startDestination = "settings") {
    composable("settings") {
      SettingsScreen(
        onBack = onClose,
        onEditControls = { nav.navigate("controls") },
        onControllers = { nav.navigate("controllers") },
        onHardDisk = { nav.navigate("hdd") },
        onGpuDriver = { nav.navigate("gpu_driver") },
        onMigrate = { nav.navigate("migrate") },
        onInsignia = { nav.navigate("insignia") },
      )
    }
    composable("controls") { ControlsEditorScreen(onClose = { nav.popBackStack() }) }
    composable("controllers") {
      ControllersScreen(onBack = { nav.popBackStack() }, onMap = { nav.navigate("mapping/$it") })
    }
    composable("mapping/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { entry ->
      ControllerMappingScreen(deviceId = entry.arguments?.getInt("id") ?: -1, onBack = { nav.popBackStack() })
    }
    composable("hdd") { HddScreen(onBack = { nav.popBackStack() }) }
    composable("gpu_driver") { GpuDriverScreen(onBack = { nav.popBackStack() }) }
    composable("migrate") { MigrateScreen(onDone = { nav.popBackStack() }) }
    composable("insignia") {
      InsigniaWizard(
        onBack = { nav.popBackStack() },
        onLaunchDashboard = { onLaunch(Dashboard.URI) },
        onLaunchSetup = { uri: Uri -> onLaunch(uri.toString()) },
      )
    }
  }
}

/**
 * Settings opened inside another app's task (the handoff's SETTINGS from RetroDS, #97,
 * SettingsWindow.openForRequest): SettingsActivity itself, in the standard launch mode and the
 * app's default affinity, as SettingsActivity's singleTask would put it in a task of its own
 * whatever the flags. Over the other app on its screen, the pad with it; closed, the other app is
 * under it again in the same task, without a slide.
 */
class SettingsInTaskActivity : SettingsActivity()
