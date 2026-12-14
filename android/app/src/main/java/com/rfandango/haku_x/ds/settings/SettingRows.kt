package com.rfandango.haku_x.ds.settings

import android.content.Context
import android.net.Uri
import com.rfandango.haku_x.R
import com.rfandango.haku_x.data.AppPrefs
import com.rfandango.haku_x.ui.settings.ASPECTS
import com.rfandango.haku_x.ui.settings.CABLES
import com.rfandango.haku_x.ui.settings.FORMATS
import com.rfandango.haku_x.ui.settings.LANGUAGES
import com.rfandango.haku_x.ui.settings.NET_MODES
import com.rfandango.haku_x.ui.settings.SCALES
import com.rfandango.haku_x.ui.settings.THEMES
import com.rfandango.haku_x.ui.settings.UPSCALERS
import com.rfandango.haku_x.ui.settings.aspectLabel
import com.rfandango.haku_x.ui.settings.cableLabel
import com.rfandango.haku_x.ui.settings.formatLabel
import com.rfandango.haku_x.ui.settings.languageName
import com.rfandango.haku_x.ui.settings.netModeLabel
import com.rfandango.haku_x.ui.settings.themeLabel
import com.rfandango.haku_x.ui.settings.upscaleLabel
import com.rfandango.haku_x.ui.theme.AppTheme

/*
 * RetroDX's Settings (#89, ds/docs/settings.md): its rows, out of the screen that draws them. A row
 * is a value stepped in place (StepRow: Left and Right, A, or a tap step it, as RetroDS's rows) or
 * an action (ActionRow: A or a tap opens what it names). Each row reads and writes AppPrefs, the
 * file the core reads at a game's start, as hakuX's menu did: nothing about a setting changes but
 * where it is.
 */

/** What an action row opens; the screen does it (RetroDxSettings). */
enum class Act {
  GPU_DRIVER, CONTROLS, GAMES_FOLDER, HARD_DISK, UPDATES, ADVANCED,
  CONTROLLERS, ON_SCREEN_CONTROLS,
  CLOCK, MIGRATE, REPLACE_FOLDER, ADD_FOLDER, INSIGNIA, INSIGNIA_DNS, LAN_PEERS, KAI_ENGINE,
  EXPORT_LOGS, UPSTREAM, NONE,
}

sealed class SettingRow(val id: String) {
  abstract fun label(c: Context, p: AppPrefs): String

  /** The value at the right of the row; null: none. */
  abstract fun value(c: Context, p: AppPrefs): String?

  /** What the row is for, under the rows while it's chosen; null: none. */
  abstract fun note(c: Context, p: AppPrefs): String?

  /** False: greyed out and passed over, its note saying why. */
  open val enabled: Boolean get() = true
}

/** A setting stepped through its choices, round from the last to the first. */
class StepRow<T>(
  id: String,
  private val labelRes: Int,
  val choices: List<T>,
  val read: (AppPrefs) -> T,
  private val write: (Context, AppPrefs, T) -> Unit,
  private val name: (Context, T) -> String,
  private val noteText: (Context, AppPrefs) -> String? = { _, _ -> null },
) : SettingRow(id) {
  override fun label(c: Context, p: AppPrefs) = c.getString(labelRes)
  override fun value(c: Context, p: AppPrefs) = name(c, read(p))
  override fun note(c: Context, p: AppPrefs) = noteText(c, p)

  /** The choice by steps from the one set now (1 the next, -1 the one before), written. */
  fun step(c: Context, p: AppPrefs, by: Int) {
    val now = choices.indexOf(read(p)).coerceAtLeast(0)
    write(c, p, choices[(now + by).mod(choices.size)])
  }
}

/** A row that opens something: another page, a screen, a picker, a dialog. */
class ActionRow(
  id: String,
  val act: Act,
  private val labelText: (Context, AppPrefs) -> String,
  private val valueText: (Context, AppPrefs) -> String? = { _, _ -> null },
  private val noteText: (Context, AppPrefs) -> String? = { _, _ -> null },
  override val enabled: Boolean = true,
  /** The folder a REPLACE_FOLDER row is; removable: one of several. */
  val folder: Uri? = null,
  val removable: Boolean = false,
) : SettingRow(id) {
  override fun label(c: Context, p: AppPrefs) = labelText(c, p)
  override fun value(c: Context, p: AppPrefs) = valueText(c, p)
  override fun note(c: Context, p: AppPrefs) = noteText(c, p)
}

/** A heading over Advanced's rows and the rows under it. */
class RowGroup(val titleRes: Int, val rows: List<SettingRow>)

/** What the rows need to know about the phone and the app, given by the screen (and the tests). */
data class SettingsEnv(
  /** This device's recommended render scale (RecommendedSettings), or null. */
  val recommendedScale: Int?,
  /** The driver in use, by its name. */
  val driverLabel: String,
  /** The driver in use with its version, for the row's note; null: none. */
  val driverDetail: String? = null,
  /** Other drivers can be loaded (adrenotools). */
  val customDrivers: Boolean,
  /** The games folders and their names (Storage.folderLabel). */
  val folders: List<Pair<Uri, String>>,
  /** A debug build: the debug rows (stutter monitor, console drive timing). */
  val debug: Boolean,
  /** The xemu-based release's data is here: its migration can run again. */
  val previousVersion: Boolean,
  /** RetroDX's version (Updates.installedVersion). */
  val version: String,
  /** The handoff's version (Handoff.VERSION). */
  val handoffVersion: Int,
  /** The console's clock as Settings shows it (the phone's, or set by hand). */
  val clockLabel: String,
  /** Looking for an update now. */
  val checkingUpdate: Boolean = false,
)

private fun onOff(c: Context, on: Boolean) = c.getString(if (on) R.string.ds_settings_on else R.string.ds_settings_off)
private val ON_OFF = listOf(false, true)
private fun Context.nextStart(text: String) = text + " " + getString(R.string.settings_applies_next_start)

private fun cableShort(v: String) = when (v) {
  AppPrefs.AV_STANDARD -> R.string.ds_settings_av_standard
  AppPrefs.AV_SVIDEO -> R.string.ds_settings_av_svideo
  else -> R.string.ds_settings_av_hdtv
}

private fun scaleName(c: Context, v: Int) = if (v == 1) c.getString(R.string.settings_scale_native) else "${v}x"

private fun toggle(
  id: String, label: Int, read: (AppPrefs) -> Boolean, write: (AppPrefs, Boolean) -> Unit, note: (Context) -> String?,
) = StepRow(id, label, ON_OFF, read, { _, p, v -> write(p, v) }, ::onOff, { c, _ -> note(c) })

private fun choice(
  id: String, label: Int, choices: List<String>, read: (AppPrefs) -> String, write: (AppPrefs, String) -> Unit,
  name: (String) -> Int, note: (Context) -> String?,
) = StepRow(id, label, choices, read, { _, p, v -> write(p, v) }, { c, v -> c.getString(name(v)) }, { c, _ -> note(c) })

/** Settings' first page: what players change (the owner's six, and updates). */
fun frontRows(env: SettingsEnv): List<SettingRow> = listOf(
  StepRow(
    "render_scale", R.string.ds_settings_resolution, SCALES, { it.renderScale }, { _, p, v -> p.renderScale = v },
    { c, v -> if (v == env.recommendedScale) c.getString(R.string.ds_scale_option_short, scaleName(c, v)) else scaleName(c, v) },
    { c, p ->
      val rec = env.recommendedScale?.let { c.getString(R.string.ds_scale_recommended, scaleName(c, it)) }
      c.nextStart(listOfNotNull(c.getString(R.string.settings_scale_value, p.renderScale) + ".", rec).joinToString(" "))
    },
  ),
  ActionRow(
    "gpu_driver", Act.GPU_DRIVER, { c, _ -> c.getString(R.string.ds_settings_driver) },
    { _, _ -> env.driverLabel },
    { c, _ ->
      if (env.customDrivers) listOfNotNull(env.driverDetail?.let { "$it." }, c.getString(R.string.ds_settings_driver_desc)).joinToString(" ")
      else c.getString(R.string.settings_gpu_driver_not_supported)
    },
    enabled = env.customDrivers,
  ),
  toggle("show_fps", R.string.ds_settings_show_fps, { it.showFps }, { p, v -> p.showFps = v }) {
    it.getString(R.string.settings_show_fps_desc)
  },
  ActionRow(
    "controls", Act.CONTROLS, { c, _ -> c.getString(R.string.settings_section_controls) },
    noteText = { c, _ -> c.getString(R.string.ds_settings_controls_desc) },
  ),
  ActionRow(
    "games_folder", Act.GAMES_FOLDER, { c, _ -> c.getString(R.string.ds_settings_games_folder) },
    { c, _ -> env.folders.firstOrNull()?.second ?: c.getString(R.string.ds_settings_not_set) },
    { c, _ -> c.getString(R.string.ds_settings_games_folder_desc) },
  ),
  ActionRow(
    "hard_disk", Act.HARD_DISK, { c, _ -> c.getString(R.string.ds_settings_hard_disk) },
    noteText = { c, _ -> c.getString(R.string.hdd_settings_desc) },
  ),
  ActionRow(
    "updates", Act.UPDATES, { c, _ -> c.getString(R.string.settings_update_check) },
    { c, _ -> if (env.checkingUpdate) c.getString(R.string.settings_update_checking) else env.version },
    { c, _ -> c.getString(R.string.settings_update_check_desc, env.version) },
  ),
)

/** The Controls page the first page's Controls opens. */
fun controlsRows(): List<SettingRow> = listOf(
  ActionRow(
    "controllers", Act.CONTROLLERS, { c, _ -> c.getString(R.string.controllers_title) },
    noteText = { c, _ -> c.getString(R.string.controllers_settings_desc) },
  ),
  ActionRow(
    "on_screen_controls", Act.ON_SCREEN_CONTROLS, { c, _ -> c.getString(R.string.settings_overlay) },
    noteText = { c, _ -> c.getString(R.string.settings_overlay_desc) },
  ),
)

/** Advanced: everything else hakuX's menu had, under its headings, nothing removed. */
fun advancedGroups(env: SettingsEnv, prefs: AppPrefs): List<RowGroup> = listOf(
  RowGroup(
    R.string.settings_section_graphics,
    listOf(
      toggle("fxaa", R.string.settings_fxaa, { it.fxaa }, { p, v -> p.fxaa = v }) {
        it.nextStart(it.getString(R.string.settings_fxaa_desc))
      },
      choice("upscale", R.string.settings_upscale, UPSCALERS, { it.upscaleFilter }, { p, v -> p.upscaleFilter = v }, ::upscaleLabel) {
        it.nextStart(it.getString(R.string.settings_upscale_desc))
      },
      toggle("async_shaders", R.string.settings_async_shaders, { it.asyncShaders }, { p, v -> p.asyncShaders = v }) {
        it.nextStart(it.getString(R.string.settings_async_shaders_desc))
      },
      toggle("prebuild_shaders", R.string.settings_prebuild_shaders, { it.prebuildShaders }, { p, v -> p.prebuildShaders = v }) {
        it.nextStart(it.getString(R.string.settings_prebuild_shaders_desc))
      },
    ),
  ),
  RowGroup(
    R.string.settings_section_display,
    listOfNotNull(
      StepRow(
        "theme", R.string.settings_theme, THEMES, { it.theme }, { c, _, v -> AppTheme.set(c, v) },
        { c, v -> c.getString(themeLabel(v)) },
      ),
      toggle("uncapped", R.string.settings_uncap, { it.uncapped }, { p, v -> p.uncapped = v }) {
        it.nextStart(it.getString(R.string.settings_uncap_desc))
      },
      StepRow(
        "aspect", R.string.settings_aspect, ASPECTS, { it.aspectRatio }, { _, p, v -> p.aspectRatio = v },
        { c, v -> c.getString(if (v == "auto") R.string.ds_settings_aspect_auto else aspectLabel(v)) },
        { c, p -> c.nextStart(c.getString(aspectLabel(p.aspectRatio)) + ".") },
      ),
      if (env.debug) {
        toggle("show_hitches", R.string.settings_show_hitches, { it.showHitches }, { p, v -> p.showHitches = v }) {
          it.getString(R.string.settings_show_hitches_desc)
        }
      } else null,
    ),
  ),
  RowGroup(
    R.string.settings_section_console_video,
    listOf(
      choice("screen_format", R.string.settings_screen_format, FORMATS, { it.screenFormat }, { p, v -> p.screenFormat = v }, ::formatLabel) {
        it.getString(R.string.settings_console_video_desc)
      },
      toggle("480p", R.string.settings_480p, { it.video480p }, { p, v -> p.video480p = v }) { it.getString(R.string.settings_480p_desc) },
      toggle("720p", R.string.settings_720p, { it.video720p }, { p, v -> p.video720p = v }) { it.getString(R.string.settings_720p_desc) },
      toggle("1080i", R.string.settings_1080i, { it.video1080i }, { p, v -> p.video1080i = v }) { it.getString(R.string.settings_1080i_desc) },
      toggle("pal60", R.string.settings_pal60, { it.pal60 }, { p, v -> p.pal60 = v }) { it.getString(R.string.settings_pal60_desc) },
      StepRow(
        "av_cable", R.string.settings_av_cable, CABLES, { it.avPack }, { _, p, v -> p.avPack = v },
        { c, v -> c.getString(cableShort(v)) },
        { c, p -> c.getString(cableLabel(p.avPack)) + ". " + c.getString(R.string.settings_console_video_desc) },
      ),
    ),
  ),
  RowGroup(
    R.string.settings_section_console,
    listOfNotNull(
      StepRow(
        "language", R.string.settings_language, LANGUAGES, { it.language }, { _, p, v -> p.language = v }, ::languageName,
        { c, _ -> c.getString(R.string.settings_language_desc) },
      ),
      ActionRow(
        "clock", Act.CLOCK, { c, _ -> c.getString(R.string.settings_clock) }, { _, _ -> env.clockLabel },
        { c, _ -> c.getString(R.string.settings_clock_desc) },
      ),
      if (env.debug) {
        toggle("console_timing", R.string.settings_console_timing, { it.consoleTiming }, { p, v -> p.consoleTiming = v }) {
          it.nextStart(it.getString(R.string.settings_console_timing_desc))
        }
      } else null,
      if (env.previousVersion) {
        ActionRow(
          "migrate", Act.MIGRATE, { c, _ -> c.getString(R.string.settings_migrate) },
          noteText = { c, _ -> c.getString(R.string.settings_migrate_desc) },
        )
      } else null,
    ),
  ),
  RowGroup(
    R.string.ds_settings_games_folders,
    env.folders.map { (uri, name) ->
      ActionRow(
        "folder:$uri", Act.REPLACE_FOLDER, { _, _ -> name }, { _, _ -> null },
        { c, _ ->
          c.getString(if (env.folders.size > 1) R.string.ds_settings_folder_desc_remove else R.string.ds_settings_folder_desc)
        },
        folder = uri, removable = env.folders.size > 1,
      )
    } + ActionRow(
      "add_folder", Act.ADD_FOLDER, { c, _ -> c.getString(R.string.settings_games_folder_add) },
      noteText = { c, _ -> c.getString(R.string.settings_games_folder_add_desc) },
    ),
  ),
  RowGroup(R.string.settings_section_network, networkRows(prefs)),
  RowGroup(
    R.string.settings_section_logs,
    listOf(
      ActionRow(
        "export_logs", Act.EXPORT_LOGS, { c, _ -> c.getString(R.string.settings_export_logs) },
        noteText = { c, _ -> c.getString(R.string.settings_export_logs_desc) },
      ),
    ),
  ),
  RowGroup(
    R.string.ds_about_section,
    listOf(
      ActionRow(
        "about", Act.NONE, { c, _ -> c.getString(R.string.ds_about_app, env.version) },
        noteText = { c, _ -> c.getString(R.string.ds_about_app_desc, env.handoffVersion) },
      ),
      ActionRow(
        "upstream", Act.UPSTREAM, { c, _ -> c.getString(R.string.ds_about_based) },
        { _, _ -> UPSTREAM_URL.removePrefix("https://") },
        { c, _ -> c.getString(R.string.ds_about_based_desc, UPSTREAM_URL.removePrefix("https://")) },
      ),
    ),
  ),
)

/** Network's rows: the connection, Insignia's setup, and the address the connection uses. */
private fun networkRows(prefs: AppPrefs): List<SettingRow> = listOfNotNull(
  ActionRow(
    "insignia", Act.INSIGNIA, { c, _ -> c.getString(R.string.insignia_title) },
    noteText = { c, _ -> c.getString(R.string.insignia_settings_desc) },
  ),
  StepRow(
    "network_mode", R.string.settings_network_mode, NET_MODES, { it.networkMode }, { _, p, v -> p.networkMode = v },
    { c, v -> c.getString(netModeLabel(v)) },
    { c, _ -> c.nextStart(c.getString(R.string.settings_network_desc)) },
  ),
  when (prefs.networkMode) {
    AppPrefs.NET_INSIGNIA -> ActionRow(
      "insignia_dns", Act.INSIGNIA_DNS, { c, _ -> c.getString(R.string.settings_network_insignia_dns) },
      { c, p -> p.insigniaDns.ifBlank { c.getString(R.string.settings_network_insignia_dns_default, AppPrefs.INSIGNIA_DNS) } },
      { c, _ -> c.getString(R.string.settings_network_insignia_dns_desc) },
    )
    AppPrefs.NET_LAN -> ActionRow(
      "lan_peers", Act.LAN_PEERS, { c, _ -> c.getString(R.string.settings_network_peers) },
      { c, p -> p.lanPeers.ifBlank { c.getString(R.string.settings_network_peers_none) } },
      { c, _ -> c.getString(R.string.settings_network_peers_desc) },
    )
    AppPrefs.NET_KAI -> ActionRow(
      "kai_engine", Act.KAI_ENGINE, { c, _ -> c.getString(R.string.settings_network_kai) },
      { c, p -> p.kaiEngine.ifBlank { c.getString(R.string.settings_network_kai_none) } },
      { c, _ -> c.getString(R.string.settings_network_kai_desc) },
    )
    else -> null
  },
)

/** Upstream hakuX, the app RetroDX is based on (#77): About's link. */
const val UPSTREAM_URL = "https://github.com/rfandango/hakuX"
