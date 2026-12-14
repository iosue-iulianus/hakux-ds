package com.rfandango.haku_x.ds.settings

import android.content.Context
import android.net.Uri
import com.rfandango.haku_x.data.AppPrefs
import com.rfandango.haku_x.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * RetroDX's Settings (#89, ds/docs/settings.md): every row is where the owner put it, and each
 * stepped row writes its own setting to AppPrefs (the file the core reads at a game's start) and
 * nothing else's.
 */
@RunWith(RobolectricTestRunner::class)
class SettingRowsTest {
  private val app: Context get() = RuntimeEnvironment.getApplication()
  private lateinit var prefs: AppPrefs

  private val folderA = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3AROMs%2Fxbox")
  private val folderB = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3AGames")

  private fun env(
    folders: List<Pair<Uri, String>> = listOf(folderA to "xbox"),
    debug: Boolean = true,
    previous: Boolean = true,
    customDrivers: Boolean = true,
    checking: Boolean = false,
  ) = SettingsEnv(
    recommendedScale = 3,
    driverLabel = "Turnip Duo v5.1",
    driverDetail = "Turnip Duo v5.1 (Mesa 27.0.0)",
    customDrivers = customDrivers,
    folders = folders,
    debug = debug,
    previousVersion = previous,
    version = "dev-7",
    handoffVersion = 1,
    clockLabel = "The phone's time",
    checkingUpdate = checking,
  )

  /** Each stepped row's setting, as AppPrefs reads it: the row and nothing else changes it. */
  private val reads: Map<String, (AppPrefs) -> Any?> = mapOf(
    "render_scale" to { it.renderScale },
    "show_fps" to { it.showFps },
    "fxaa" to { it.fxaa },
    "upscale" to { it.upscaleFilter },
    "async_shaders" to { it.asyncShaders },
    "prebuild_shaders" to { it.prebuildShaders },
    "theme" to { it.theme },
    "uncapped" to { it.uncapped },
    "aspect" to { it.aspectRatio },
    "show_hitches" to { it.showHitches },
    "screen_format" to { it.screenFormat },
    "480p" to { it.video480p },
    "720p" to { it.video720p },
    "1080i" to { it.video1080i },
    "pal60" to { it.pal60 },
    "av_cable" to { it.avPack },
    "language" to { it.language },
    "console_timing" to { it.consoleTiming },
    "network_mode" to { it.networkMode },
  )

  @Before fun fresh() {
    app.getSharedPreferences(AppPrefs.NAME, Context.MODE_PRIVATE).edit().clear().commit()
    prefs = AppPrefs(app)
  }

  private fun allRows(e: SettingsEnv = env()) = frontRows(e) + controlsRows() + advancedGroups(e, prefs).flatMap { it.rows }

  private fun snapshot() = reads.mapValues { (_, read) -> read(AppPrefs(app)) }

  @Test fun theFirstPageIsTheOwnersSevenInOrder() {
    assertEquals(
      listOf("render_scale", "gpu_driver", "show_fps", "controls", "games_folder", "hard_disk", "updates"),
      frontRows(env()).map { it.id },
    )
    val acts = frontRows(env()).filterIsInstance<ActionRow>().associate { it.id to it.act }
    assertEquals(Act.GPU_DRIVER, acts["gpu_driver"])
    assertEquals(Act.CONTROLS, acts["controls"])
    assertEquals(Act.GAMES_FOLDER, acts["games_folder"])
    assertEquals(Act.HARD_DISK, acts["hard_disk"])
    assertEquals(Act.UPDATES, acts["updates"])
  }

  @Test fun controlsOpensBoth() {
    val rows = controlsRows().map { it as ActionRow }
    assertEquals(listOf(Act.CONTROLLERS, Act.ON_SCREEN_CONTROLS), rows.map { it.act })
  }

  @Test fun advancedHasEveryOtherRowUnderItsHeading() {
    val groups = advancedGroups(env(), prefs)
    assertEquals(
      listOf(
        "Graphics" to listOf("fxaa", "upscale", "async_shaders", "prebuild_shaders"),
        "Display" to listOf("theme", "uncapped", "aspect", "show_hitches"),
        "Console video" to listOf("screen_format", "480p", "720p", "1080i", "pal60", "av_cable"),
        "Console" to listOf("language", "clock", "console_timing", "migrate"),
        "Games folders" to listOf("folder:$folderA", "add_folder"),
        "Network" to listOf("insignia", "network_mode"),
        "Logs" to listOf("export_logs"),
        "About" to listOf("about", "upstream"),
      ),
      groups.map { app.getString(it.titleRes) to it.rows.map { r -> r.id } },
    )
  }

  @Test fun nothingOfHakuXsMenuIsMissing() {
    // hakuX's menu before #89: its settings and actions, every one somewhere on a page
    val hakuX = setOf(
      "render_scale", "gpu_driver", "show_fps", "controls", "games_folder", "hard_disk", "updates",
      "controllers", "on_screen_controls", "fxaa", "upscale", "async_shaders", "prebuild_shaders", "theme",
      "uncapped", "aspect", "show_hitches", "screen_format", "480p", "720p", "1080i", "pal60", "av_cable",
      "language", "clock", "console_timing", "migrate", "add_folder", "insignia", "network_mode", "export_logs",
      "about", "upstream",
    )
    val ids = allRows().map { it.id }.toSet()
    assertEquals(emptySet<String>(), hakuX - ids)
    assertEquals("each row once", allRows().size, allRows().map { it.id }.distinct().size)
  }

  @Test fun theDebugRowsAndTheMigrationOnlyWhereTheyWere() {
    val ids = allRows(env(debug = false, previous = false)).map { it.id }
    assertFalse("show_hitches" in ids)
    assertFalse("console_timing" in ids)
    assertFalse("migrate" in ids)
  }

  @Test fun everySteppedRowWritesItsOwnSettingAndNoOther() {
    val stepped = allRows().filterIsInstance<StepRow<*>>()
    assertEquals(reads.keys, stepped.map { it.id }.toSet())
    for (row in stepped) {
      val before = snapshot()
      row.step(app, prefs, 1)
      val after = snapshot()
      assertNotEquals("${row.id} changed nothing", before[row.id], after[row.id])
      assertEquals("${row.id} reads back what it wrote", row.read(AppPrefs(app)), after[row.id])
      for (other in reads.keys - row.id) assertEquals("${row.id} changed $other", before[other], after[other])
      row.step(app, prefs, -1)
      assertEquals("${row.id} steps back", before[row.id], snapshot()[row.id])
    }
  }

  @Test fun steppingGoesRoundTheChoices() {
    val scale = frontRows(env()).first { it.id == "render_scale" } as StepRow<*>
    prefs.renderScale = 4
    scale.step(app, prefs, 1)
    assertEquals(1, prefs.renderScale)
    scale.step(app, prefs, -1)
    assertEquals(4, prefs.renderScale)
    val fps = frontRows(env()).first { it.id == "show_fps" } as StepRow<*>
    prefs.showFps = false
    fps.step(app, prefs, 1)
    assertTrue(prefs.showFps)
    fps.step(app, prefs, 1)
    assertFalse(prefs.showFps)
  }

  @Test fun theThemeGoesThroughTheAppsTheme() {
    val theme = allRows().first { it.id == "theme" } as StepRow<*>
    theme.step(app, prefs, 1)
    assertEquals(AppPrefs.THEME_LIGHT, AppTheme.mode.value)
    assertEquals(AppPrefs.THEME_LIGHT, prefs.theme)
    AppTheme.set(app, AppPrefs.THEME_SYSTEM)
  }

  @Test fun theValuesShown() {
    val front = frontRows(env()).associateBy { it.id }
    prefs.renderScale = 3
    assertEquals("3x (recommended)", front.getValue("render_scale").value(app, prefs))
    prefs.renderScale = 1
    assertEquals("1x (native)", front.getValue("render_scale").value(app, prefs))
    prefs.showFps = false
    assertEquals("Off", front.getValue("show_fps").value(app, prefs))
    assertEquals("Turnip Duo v5.1", front.getValue("gpu_driver").value(app, prefs))
    assertTrue(front.getValue("gpu_driver").note(app, prefs)!!.startsWith("Turnip Duo v5.1 (Mesa 27.0.0)."))
    assertEquals("xbox", front.getValue("games_folder").value(app, prefs))
    assertEquals("dev-7", front.getValue("updates").value(app, prefs))
    assertNull(front.getValue("controls").value(app, prefs))
    val adv = advancedGroups(env(), prefs).flatMap { it.rows }.associateBy { it.id }
    prefs.aspectRatio = "auto"
    assertEquals("Auto", adv.getValue("aspect").value(app, prefs))
    prefs.avPack = AppPrefs.AV_HDTV
    assertEquals("HDTV (component)", adv.getValue("av_cable").value(app, prefs))
    assertTrue(adv.getValue("av_cable").note(app, prefs)!!.startsWith("HDTV (component): all modes."))
  }

  @Test fun whileLookingForAnUpdate() {
    val updates = frontRows(env(checking = true)).first { it.id == "updates" }
    assertEquals("Checking…", updates.value(app, prefs))
  }

  @Test fun noGamesFolderYet() {
    val folder = frontRows(env(folders = emptyList())).first { it.id == "games_folder" }
    assertEquals("Not set", folder.value(app, prefs))
    val rows = advancedGroups(env(folders = emptyList()), prefs).first { it.titleRes == com.rfandango.haku_x.R.string.ds_settings_games_folders }.rows
    assertEquals(listOf("add_folder"), rows.map { it.id })
  }

  @Test fun aFolderIsRemovableOnlyAsOneOfSeveral() {
    fun folderRows(e: SettingsEnv) =
      advancedGroups(e, prefs).flatMap { it.rows }.filterIsInstance<ActionRow>().filter { it.act == Act.REPLACE_FOLDER }
    assertEquals(listOf(false), folderRows(env()).map { it.removable })
    val two = folderRows(env(folders = listOf(folderA to "xbox", folderB to "Games")))
    assertEquals(listOf(folderA, folderB), two.map { it.folder })
    assertEquals(listOf(true, true), two.map { it.removable })
  }

  @Test fun theDriverRowGreyedWhereOtherDriversCantLoad() {
    val driver = frontRows(env(customDrivers = false)).first { it.id == "gpu_driver" }
    assertFalse(driver.enabled)
    assertTrue(driver.note(app, prefs)!!.contains("Adreno or Mali"))
    assertTrue(frontRows(env()).first { it.id == "gpu_driver" }.enabled)
  }

  @Test fun networkShowsTheAddressItsConnectionUses() {
    fun ids() = advancedGroups(env(), prefs).first { app.getString(it.titleRes) == "Network" }.rows.map { it.id }
    prefs.networkMode = AppPrefs.NET_OFF
    assertEquals(listOf("insignia", "network_mode"), ids())
    prefs.networkMode = AppPrefs.NET_INSIGNIA
    assertEquals(listOf("insignia", "network_mode", "insignia_dns"), ids())
    prefs.networkMode = AppPrefs.NET_LAN
    assertEquals(listOf("insignia", "network_mode", "lan_peers"), ids())
    prefs.networkMode = AppPrefs.NET_KAI
    assertEquals(listOf("insignia", "network_mode", "kai_engine"), ids())
  }
}
