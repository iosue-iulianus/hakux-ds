package com.rfandango.haku_x.ds.settings

import android.content.Intent
import android.net.Uri
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.focusable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.rfandango.haku_x.BuildConfig
import com.rfandango.haku_x.GpuDriverHelper
import com.rfandango.haku_x.R
import com.rfandango.haku_x.data.AppPrefs
import com.rfandango.haku_x.data.Logs
import com.rfandango.haku_x.data.PreviousVersion
import com.rfandango.haku_x.data.Storage
import com.rfandango.haku_x.data.Updates
import com.rfandango.haku_x.ds.devices.RecommendedSettings
import com.rfandango.haku_x.ds.handoff.Handoff
import com.rfandango.haku_x.ui.common.ChoiceDialog
import com.rfandango.haku_x.ui.common.ConfirmDialog
import com.rfandango.haku_x.ui.settings.TextDialog
import com.rfandango.haku_x.ui.settings.clockText
import com.rfandango.haku_x.ui.settings.driverLabel
import com.rfandango.haku_x.ui.settings.driverName
import com.rfandango.haku_x.ui.settings.pickClock
import com.rfandango.haku_x.ui.theme.appInDarkTheme
import com.rfandango.haku_x.ui.update.UpdateDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Settings' pages (#89): the first page, Advanced, and the Controls page the first page opens. */
enum class SettingsPage { FRONT, ADVANCED, CONTROLS }

/** What a page's rows do, given by the screen: step a setting, open an action, remove a folder, go back (B). */
private class PageHandlers(
  val step: (StepRow<*>, Int) -> Unit,
  val act: (ActionRow) -> Unit,
  val remove: (Uri?) -> Unit,
  val back: () -> Unit,
) {
  fun choose(r: SettingRow) {
    when (r) {
      is StepRow<*> -> step(r, 1)
      is ActionRow -> if (r.enabled) act(r)
    }
  }
}

/** The keys along a page's bottom: Back at the left, Advanced at the right on the first page. */
private enum class PageKey { BACK, ADVANCED }

/**
 * RetroDX's Settings (#89, ds/docs/settings.md): RetroDS's look and its way of working. One screen
 * for the library's gear and for another app (the handoff's SETTINGS, #88): its pages are inside
 * it, so Back on Advanced or Controls is the first page again, and Back on the first page is
 * [onBack]. The screens its rows open (the driver, the hard disk, controllers, Insignia's setup)
 * are the app's routes, given here as before.
 */
@Composable
fun RetroDxSettings(
  onBack: () -> Unit,
  onEditControls: () -> Unit,
  onControllers: () -> Unit,
  onHardDisk: () -> Unit,
  onGpuDriver: () -> Unit,
  onMigrate: () -> Unit,
  onInsignia: () -> Unit,
) {
  val context = LocalContext.current
  val prefs = remember { AppPrefs(context) }
  val scope = rememberCoroutineScope()
  val dark = appInDarkTheme()
  val colors = rdxColors(light = !dark)

  var page by rememberSaveable { mutableStateOf(SettingsPage.FRONT) }
  val selFront = rememberSaveable { mutableIntStateOf(0) }
  val selAdvanced = rememberSaveable { mutableIntStateOf(0) }
  val selControls = rememberSaveable { mutableIntStateOf(0) }
  /* Advanced's panes: the place in the groups' column (the groups, then Back), the group shown, the rows entered */
  val advGroupAt = rememberSaveable { mutableIntStateOf(0) }
  val advGroup = rememberSaveable { mutableIntStateOf(0) }
  val advInRows = rememberSaveable { mutableStateOf(false) }
  /* bumped when a setting changes or the screen is back in front: the values read again */
  var version by remember { mutableIntStateOf(0) }
  var status by remember { mutableStateOf<String?>(null) }
  var checking by remember { mutableStateOf(false) }
  var updateRelease by remember { mutableStateOf<Updates.Release?>(null) }
  var clockDialog by remember { mutableStateOf(false) }
  var textDialog by remember { mutableStateOf<Act?>(null) }
  var removing by remember { mutableStateOf<Uri?>(null) }
  var replacing by remember { mutableStateOf<Uri?>(null) }

  val previous by produceState(false) { value = withContext(Dispatchers.IO) { PreviousVersion(context).find() != null } }
  LifecycleResumeEffect(Unit) {
    version++
    onPauseOrDispose {}
  }

  val customDrivers = remember { GpuDriverHelper.init(context); GpuDriverHelper.supportsCustomDriverLoading() }
  val env = remember(version, previous, checking) {
    SettingsEnv(
      recommendedScale = RecommendedSettings.renderScaleForThisDevice(),
      driverLabel = if (customDrivers) driverName(context) else context.getString(R.string.settings_gpu_driver_system),
      driverDetail = if (customDrivers) driverLabel(context) else null,
      customDrivers = customDrivers,
      folders = prefs.gamesFolders.map { it to Storage.folderLabel(context, it) },
      debug = BuildConfig.DEBUG,
      previousVersion = previous,
      version = Updates.installedVersion(context),
      handoffVersion = Handoff.VERSION,
      clockLabel = clockText(context, prefs.clockOffset),
      checkingUpdate = checking,
    )
  }

  val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
    val old = replacing
    replacing = null
    if (uri != null) {
      Storage.persistPermission(context, uri)
      val folders = prefs.gamesFolders
      prefs.gamesFolders = if (old != null) folders.map { if (it == old) uri else it } else folders + uri
      if (old != null && old !in prefs.gamesFolders) Storage.releasePermission(context, old)
      version++
    }
  }
  val pickLogsFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
    if (uri != null) {
      status = context.getString(R.string.settings_export_logs_working)
      scope.launch {
        val name = withContext(Dispatchers.IO) { Logs.export(context, uri) }
        status = if (name != null) context.getString(R.string.settings_export_logs_done, name)
        else context.getString(R.string.settings_export_logs_failed)
      }
    }
  }

  fun checkUpdates() {
    if (checking) return
    checking = true
    status = null
    scope.launch {
      val found = runCatching { Updates.check(context) }
      checking = false
      found.onSuccess { release ->
        if (release != null) updateRelease = release
        else status = context.getString(R.string.update_none, Updates.installedVersion(context))
      }.onFailure {
        status = context.getString(R.string.update_check_failed, it.message ?: it.javaClass.simpleName)
      }
    }
  }

  fun act(row: ActionRow) {
    status = null
    when (row.act) {
      Act.GPU_DRIVER -> onGpuDriver()
      Act.CONTROLS -> { page = SettingsPage.CONTROLS; selControls.intValue = 0 }
      Act.GAMES_FOLDER -> { replacing = prefs.gamesFolders.firstOrNull(); pickFolder.launch(replacing) }
      Act.HARD_DISK -> onHardDisk()
      Act.UPDATES -> checkUpdates()
      Act.ADVANCED -> page = SettingsPage.ADVANCED
      Act.CONTROLLERS -> onControllers()
      Act.ON_SCREEN_CONTROLS -> onEditControls()
      Act.CLOCK -> clockDialog = true
      Act.MIGRATE -> onMigrate()
      Act.REPLACE_FOLDER -> { replacing = row.folder; pickFolder.launch(row.folder) }
      Act.ADD_FOLDER -> { replacing = null; pickFolder.launch(prefs.gamesFolders.lastOrNull()) }
      Act.INSIGNIA -> onInsignia()
      Act.INSIGNIA_DNS, Act.LAN_PEERS, Act.KAI_ENGINE -> textDialog = row.act
      Act.EXPORT_LOGS -> pickLogsFolder.launch(null)
      Act.UPSTREAM -> runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(UPSTREAM_URL))) }
      Act.NONE -> Unit
    }
  }

  fun step(row: StepRow<*>, by: Int) {
    status = null
    row.step(context, prefs, by)
    version++
  }

  fun leavePage() {
    status = null
    when {
      page == SettingsPage.ADVANCED && advInRows.value -> advInRows.value = false
      page == SettingsPage.FRONT -> onBack()
      else -> page = SettingsPage.FRONT
    }
  }
  /*
   * the system's Back as B: Advanced's rows to its groups, a page to the first page, the first page
   * closed through onBack (SettingsActivity.close: the library or the app that asked to the front
   * again; Android's own Back only finished the window, #88)
   */
  BackHandler { leavePage() }
  val focus = remember { FocusRequester() }
  /* the pad's keys, handled by the page shown (each sets it as it's drawn) */
  val onKey = remember { mutableStateOf<(Int) -> Boolean>({ false }) }
  val dialogOpen = clockDialog || textDialog != null || removing != null || updateRelease != null
  LaunchedEffect(page, dialogOpen) { if (!dialogOpen) runCatching { focus.requestFocus() } }
  val handlers = PageHandlers(::step, ::act, { removing = it }, ::leavePage)

  CompositionLocalProvider(LocalRdx provides colors) {
    Box(
      Modifier
        .fillMaxSize()
        .rdxBackground(colors)
        .focusRequester(focus)
        .focusable()
        .onPreviewKeyEvent { e -> e.type == KeyEventType.KeyDown && onKey.value(e.key.nativeKeyCode) },
    ) {
      RdxPanel(
        Modifier
          .safeDrawingPadding()
          .padding(horizontal = 20.dp, vertical = 10.dp)
          .widthIn(max = if (page == SettingsPage.ADVANCED) 760.dp else 660.dp)
          .fillMaxWidth()
          .fillMaxHeight()
          .align(Alignment.Center),
      ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
          Text(
            stringResource(
              when (page) {
                SettingsPage.FRONT -> R.string.ds_settings_title
                SettingsPage.ADVANCED -> R.string.ds_settings_advanced
                SettingsPage.CONTROLS -> R.string.settings_section_controls
              },
            ),
            style = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = colors.text),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp),
          )
          if (page == SettingsPage.ADVANCED) {
            AdvancedPanes(
              groups = remember(env, version) { advancedGroups(env, prefs) },
              prefs = prefs, version = version, status = status, onKey = onKey, h = handlers,
              groupAt = advGroupAt, shown = advGroup, inRows = advInRows, row = selAdvanced,
            )
          } else {
            val front = page == SettingsPage.FRONT
            RowsPage(
              rows = remember(page, env, version) { if (front) frontRows(env) else controlsRows() },
              keys = if (front) listOf(PageKey.BACK, PageKey.ADVANCED) else listOf(PageKey.BACK),
              prefs = prefs, version = version, status = status, onKey = onKey, h = handlers,
              sel = if (front) selFront else selControls,
              onPageKey = { k -> if (k == PageKey.BACK) leavePage() else { status = null; page = SettingsPage.ADVANCED } },
              page = page,
            )
          }
        }
      }
    }
  }

  if (clockDialog) {
    val offset = prefs.clockOffset
    ChoiceDialog(
      title = stringResource(R.string.settings_clock),
      options = listOf(
        false to stringResource(R.string.settings_clock_phone),
        true to stringResource(R.string.settings_clock_set_pick),
      ),
      current = offset != null,
      onPick = { set ->
        clockDialog = false
        if (set) {
          pickClock(context, dark, System.currentTimeMillis() + (offset ?: 0L)) {
            prefs.clockOffset = it - System.currentTimeMillis()
            version++
          }
        } else {
          prefs.clockOffset = null
          version++
        }
      },
      onDismiss = { clockDialog = false },
    )
  }
  textDialog?.let { which ->
    val (title, hint, value) = when (which) {
      Act.INSIGNIA_DNS -> Triple(R.string.settings_network_insignia_dns, AppPrefs.INSIGNIA_DNS, prefs.insigniaDns)
      Act.LAN_PEERS -> Triple(R.string.settings_network_peers, stringResource(R.string.settings_network_peers_hint), prefs.lanPeers)
      else -> Triple(R.string.settings_network_kai, stringResource(R.string.settings_network_kai_hint), prefs.kaiEngine)
    }
    TextDialog(
      title = stringResource(title),
      hint = hint,
      value = value,
      onDone = {
        val v = it.trim()
        when (which) {
          Act.INSIGNIA_DNS -> prefs.insigniaDns = v
          Act.LAN_PEERS -> prefs.lanPeers = v
          else -> prefs.kaiEngine = v
        }
        textDialog = null
        version++
      },
      onDismiss = { textDialog = null },
    )
  }
  removing?.let { f ->
    ConfirmDialog(
      title = stringResource(R.string.settings_games_folder_remove),
      text = stringResource(R.string.settings_games_folder_remove_text, Storage.folderPlace(context, f)),
      confirm = stringResource(R.string.settings_games_folder_remove_confirm),
      onConfirm = {
        prefs.gamesFolders = prefs.gamesFolders - f
        Storage.releasePermission(context, f)
        removing = null
        version++
      },
      onDismiss = { removing = null },
    )
  }
  updateRelease?.let { UpdateDialog(it, onDismiss = { updateRelease = null }) }
}

/** Scrolls so the line [at] (and [top], a heading over it) are in view, the least it can. */
private suspend fun reveal(list: LazyListState, top: Int, at: Int) {
  val info = list.layoutInfo
  val shown = info.visibleItemsInfo
  if (shown.isEmpty()) return
  val start = info.viewportStartOffset
  val end = info.viewportEndOffset
  val first = shown.firstOrNull { it.index == top }
  val item = shown.firstOrNull { it.index == at }
  when {
    // above the view, or its heading cut at the top: up to the heading
    first == null && top < shown.first().index -> list.animateScrollToItem(top)
    first != null && first.offset < start -> list.animateScrollBy((first.offset - start).toFloat())
    // below the view, or cut at the bottom: down until it shows whole
    item == null -> {
      list.scrollToItem(at)
      val placed = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == at } ?: return
      list.scrollBy(-(end - placed.size - placed.offset).toFloat())
    }
    item.offset + item.size > end -> list.animateScrollBy((item.offset + item.size - end).toFloat())
  }
}

/** The pad on a page of rows: Up and Down, Left and Right to step (or along the keys), A, B, X. */
private fun rowsKeys(
  code: Int, cursor: PageCursor, sel: Int, rows: List<SettingRow>, h: PageHandlers,
  onSel: (Int) -> Unit, choose: (Int) -> Unit,
): Boolean {
  when (code) {
    KeyEvent.KEYCODE_DPAD_UP -> onSel(cursor.up(sel))
    KeyEvent.KEYCODE_DPAD_DOWN -> onSel(cursor.down(sel))
    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
      val by = if (code == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1
      if (cursor.isKey(sel)) onSel(if (by < 0) cursor.left(sel) else cursor.right(sel))
      else (rows[sel] as? StepRow<*>)?.let { h.step(it, by) }
    }
    KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> choose(sel)
    KeyEvent.KEYCODE_BUTTON_B -> h.back()
    KeyEvent.KEYCODE_BUTTON_X -> (rows.getOrNull(sel) as? ActionRow)?.takeIf { it.removable }?.let { h.remove(it.folder) }
    else -> return false
  }
  return true
}

/** The rows, scrolled to keep the chosen one in view. */
@Composable
private fun RowList(
  rows: List<SettingRow>, sel: Int?, prefs: AppPrefs, version: Int, h: PageHandlers,
  onTapRow: (Int) -> Unit, modifier: Modifier, scrollKey: Any,
) {
  val list = rememberLazyListState()
  LaunchedEffect(scrollKey) { list.scrollToItem(0) }
  LaunchedEffect(sel, scrollKey) { if (sel != null && sel in rows.indices) reveal(list, sel, sel) }
  LazyColumn(state = list, modifier = modifier) {
    items(rows.size) { i ->
      SettingLine(
        row = rows[i], prefs = prefs, version = version, selected = i == sel,
        onTap = { back ->
          onTapRow(i)
          when (val r = rows[i]) {
            is StepRow<*> -> h.step(r, if (back) -1 else 1)
            is ActionRow -> if (r.enabled) h.act(r)
          }
        },
        onRemove = { h.remove((rows[i] as ActionRow).folder) },
      )
    }
  }
}

/** The chosen row's note, then what the last action did (RetroDS's pages). */
@Composable
private fun NoteArea(note: String?, status: String?) {
  val c = LocalRdx.current
  Column(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 14.dp, vertical = 4.dp)) {
    if (note != null) {
      Text(
        note, maxLines = 3, overflow = TextOverflow.Ellipsis,
        style = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = c.note, lineHeight = 17.sp),
      )
    }
    if (status != null) {
      Text(
        status, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp),
        style = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = c.value),
      )
    }
  }
}

/** A page of rows (the first page, Controls): the rows, the note, the keys along the bottom. */
@Composable
private fun ColumnScope.RowsPage(
  rows: List<SettingRow>, keys: List<PageKey>, prefs: AppPrefs, version: Int, status: String?,
  onKey: MutableState<(Int) -> Boolean>, h: PageHandlers, sel: MutableIntState,
  onPageKey: (PageKey) -> Unit, page: SettingsPage,
) {
  val context = LocalContext.current
  val cursor = PageCursor(rows.map { it.enabled }, keys.size)
  val at = cursor.clamp(sel.intValue)
  val onSel: (Int) -> Unit = { sel.intValue = it }
  fun choose(i: Int) = if (cursor.isKey(i)) onPageKey(keys[i - rows.size]) else h.choose(rows[i])
  // (the selection read as the key comes: several keys can come between two frames)
  onKey.value = { code -> rowsKeys(code, cursor, cursor.clamp(sel.intValue), rows, h, onSel, ::choose) }
  RowList(rows, at.takeIf { !cursor.isKey(it) }, prefs, version, h, onSel, Modifier.weight(1f).fillMaxWidth(), page)
  NoteArea(rows.getOrNull(at)?.note(context, prefs), status)
  Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
    keys.forEachIndexed { i, k ->
      BottomKey(
        stringResource(if (k == PageKey.BACK) R.string.common_back else R.string.ds_settings_advanced),
        selected = at == rows.size + i,
        wide = k == PageKey.ADVANCED,
      ) {
        onSel(rows.size + i)
        onPageKey(k)
      }
    }
  }
}

/**
 * Advanced in two panes, as RetroDS's Look and Feel: its groups down the left, Back under them; the
 * shown group's rows on the right, then the chosen row's note. Up and Down move in the groups,
 * Right or A goes into its rows; there Up and Down move, Left and Right step a setting, A chooses,
 * B (or Left on an action) comes back to the groups. B in the groups is the first page again.
 */
@Composable
private fun ColumnScope.AdvancedPanes(
  groups: List<RowGroup>, prefs: AppPrefs, version: Int, status: String?,
  onKey: MutableState<(Int) -> Boolean>, h: PageHandlers,
  groupAt: MutableIntState, shown: MutableIntState, inRows: MutableState<Boolean>, row: MutableIntState,
) {
  val context = LocalContext.current
  val c = LocalRdx.current
  val groupCursor = PageCursor(groups.map { g -> g.rows.any { it.enabled } }, 1)
  fun cursorOf(g: Int) = PageCursor(groups[g].rows.map { it.enabled }, 0)
  /* the places now (read again as each key comes: several keys can come between two frames) */
  fun gNow() = shown.intValue.coerceIn(0, groups.size - 1)
  fun gAtNow() = groupCursor.clamp(groupAt.intValue)
  fun rAtNow() = cursorOf(gNow()).clamp(row.intValue)
  fun moveGroup(to: Int) {
    groupAt.intValue = to
    if (!groupCursor.isKey(to) && to != gNow()) { shown.intValue = to; row.intValue = 0 }
  }
  fun enter() {
    val at = gAtNow()
    if (groupCursor.isKey(at)) return h.back()
    shown.intValue = at
    inRows.value = true
    row.intValue = cursorOf(at).first()
  }
  onKey.value = keys@{ code ->
    if (!inRows.value) {
      when (code) {
        KeyEvent.KEYCODE_DPAD_UP -> moveGroup(groupCursor.up(gAtNow()))
        KeyEvent.KEYCODE_DPAD_DOWN -> moveGroup(groupCursor.down(gAtNow()))
        KeyEvent.KEYCODE_DPAD_RIGHT -> if (!groupCursor.isKey(gAtNow())) enter()
        KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> enter()
        KeyEvent.KEYCODE_BUTTON_B -> h.back()
        KeyEvent.KEYCODE_DPAD_LEFT -> Unit
        else -> return@keys false
      }
      true
    } else {
      val rowsNow = groups[gNow()].rows
      if (code == KeyEvent.KEYCODE_DPAD_LEFT && rowsNow.getOrNull(rAtNow()) !is StepRow<*>) {
        inRows.value = false
        true
      } else {
        rowsKeys(code, cursorOf(gNow()), rAtNow(), rowsNow, h, { row.intValue = it }) { i -> h.choose(rowsNow[i]) }
      }
    }
  }
  val g = gNow()
  val gAt = gAtNow()
  val rows = groups[g].rows
  val rAt = rAtNow()
  Row(Modifier.weight(1f).fillMaxWidth().padding(bottom = 12.dp)) {
    Column(Modifier.width(IntrinsicSize.Max).widthIn(min = 120.dp).fillMaxHeight()) {
      Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        groups.forEachIndexed { i, grp ->
          GroupKey(
            stringResource(grp.titleRes),
            selected = !inRows.value && gAt == i,
            lit = (inRows.value || groupCursor.isKey(gAt)) && g == i,
            enabled = groupCursor.clamp(i) == i,
          ) {
            groupAt.intValue = i
            shown.intValue = i
            inRows.value = false
            row.intValue = 0
          }
        }
      }
      BottomKey(stringResource(R.string.common_back), selected = !inRows.value && groupCursor.isKey(gAt), wide = false) {
        groupAt.intValue = groups.size
        h.back()
      }
    }
    Box(Modifier.padding(horizontal = 8.dp).width(1.dp).fillMaxHeight().background(c.line))
    Column(Modifier.weight(1f).fillMaxHeight()) {
      RowList(
        rows, rAt.takeIf { inRows.value }, prefs, version, h,
        { i -> inRows.value = true; groupAt.intValue = g; row.intValue = i },
        Modifier.weight(1f).fillMaxWidth(), g,
      )
      NoteArea(rows.getOrNull(rAt)?.note(context, prefs), status)
    }
  }
}

/** A group in Advanced's left pane: chosen (the selected key), lit (its rows shown, entered), or plain text. */
@Composable
private fun GroupKey(label: String, selected: Boolean, lit: Boolean, enabled: Boolean, onTap: () -> Unit) {
  val c = LocalRdx.current
  val pulse = if (selected) rememberPulse() else 0f
  Box(
    Modifier
      .fillMaxWidth()
      .padding(vertical = 1.dp)
      .height(30.dp)
      .then(
        if (lit && !selected) Modifier.background(c.lit, RoundedCornerShape(15.dp)) else Modifier.rdxKey(c, selected, pulse, plain = false),
      )
      .pointerInput(label) { detectTapGestures { if (enabled) onTap() } }
      .padding(horizontal = 12.dp),
    contentAlignment = Alignment.CenterStart,
  ) {
    Text(
      label, maxLines = 1,
      style = TextStyle(
        fontFamily = Barlow, fontWeight = FontWeight.Bold, fontSize = 14.sp,
        color = when {
          selected || lit -> androidx.compose.ui.graphics.Color.White
          !enabled -> c.grey
          else -> c.text
        },
      ),
    )
  }
}

/** A row as RetroDS's: the label at the left, the value at the right with ‹ › (stepped) or › (opens). */
@Composable
private fun SettingLine(
  row: SettingRow,
  prefs: AppPrefs,
  version: Int,
  selected: Boolean,
  onTap: (back: Boolean) -> Unit,
  onRemove: () -> Unit,
) {
  val context = LocalContext.current
  val c = LocalRdx.current
  val pulse = if (selected) rememberPulse() else 0f
  val label = remember(row, version) { row.label(context, prefs) }
  val value = remember(row, version) { row.value(context, prefs) }
  val ink = when {
    selected -> androidx.compose.ui.graphics.Color.White
    !row.enabled -> c.grey
    else -> c.text
  }
  val valueInk = when {
    selected -> androidx.compose.ui.graphics.Color.White
    !row.enabled -> c.grey
    else -> c.value
  }
  val arrow = if (selected) androidx.compose.ui.graphics.Color.White else c.note
  val stepped = row is StepRow<*>
  val opens = row is ActionRow && row.act != Act.NONE
  val text = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Bold, fontSize = 15.sp)
  Box(
    Modifier
      .fillMaxWidth()
      .padding(vertical = 1.dp)
      .height(32.dp)
      .rdxKey(c, selected, pulse, plain = false)
      .pointerInput(row) { detectTapGestures { onTap(false) } },
  ) {
    Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(label, style = text.copy(color = ink), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
      Spacer(Modifier.width(12.dp))
      if (row is ActionRow && row.removable && selected) {
        Box(
          Modifier
            .padding(end = 10.dp)
            .height(24.dp)
            .rdxKey(c, selected = false, pulse = 0f)
            .pointerInput(row) { detectTapGestures { onRemove() } }
            .padding(horizontal = 10.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text("X  " + stringResource(R.string.ds_settings_remove), style = text.copy(fontSize = 12.sp, color = ink))
        }
      }
      if (stepped) {
        // a tap on ‹ steps back, as on RetroDS's rows (anywhere else on the row, forward)
        Text(
          "‹", style = text.copy(color = arrow, fontSize = 18.sp),
          modifier = Modifier.pointerInput(row) { detectTapGestures { onTap(true) } }.padding(start = 12.dp, end = 8.dp),
        )
      }
      if (value != null) {
        Text(
          value, style = text.copy(color = valueInk), maxLines = 1, overflow = TextOverflow.Ellipsis,
          modifier = Modifier.widthIn(max = 300.dp),
        )
      }
      if (stepped || opens) Text("›", style = text.copy(color = arrow, fontSize = 18.sp), modifier = Modifier.padding(start = 8.dp))
    }
  }
}

/** A key along the page's bottom (Back, Advanced). */
@Composable
private fun BottomKey(label: String, selected: Boolean, wide: Boolean, onTap: () -> Unit) {
  val c = LocalRdx.current
  val pulse = if (selected) rememberPulse() else 0f
  Box(
    Modifier
      .width(if (wide) 140.dp else 112.dp)
      .height(36.dp)
      .rdxKey(c, selected, pulse)
      .pointerInput(Unit) { detectTapGestures { onTap() } },
    contentAlignment = Alignment.Center,
  ) {
    Text(
      label,
      style = TextStyle(
        fontFamily = Barlow, fontWeight = FontWeight.Bold, fontSize = 15.sp,
        color = if (selected) androidx.compose.ui.graphics.Color.White else c.text,
      ),
    )
  }
}
