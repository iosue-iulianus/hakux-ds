package com.rfandango.haku_x.ds

import android.annotation.SuppressLint
import android.app.Presentation
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Display
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.rfandango.haku_x.NativeCoreActivity
import com.rfandango.haku_x.ds.nfl2k5.GameArt
import com.rfandango.haku_x.ds.nfl2k5.ClockBorder
import com.rfandango.haku_x.ds.nfl2k5.Colours
import com.rfandango.haku_x.ds.nfl2k5.Lighting
import com.rfandango.haku_x.ds.nfl2k5.Match
import com.rfandango.haku_x.ds.nfl2k5.MatchPage
import com.rfandango.haku_x.ds.nfl2k5.PICK
import com.rfandango.haku_x.ds.nfl2k5.PageFlow
import com.rfandango.haku_x.ds.nfl2k5.PageSettings
import com.rfandango.haku_x.ds.nfl2k5.PlayCall
import com.rfandango.haku_x.ds.nfl2k5.PlayCallPage
import com.rfandango.haku_x.ds.nfl2k5.PlayClock
import com.rfandango.haku_x.ds.nfl2k5.PreSnap
import com.rfandango.haku_x.ds.nfl2k5.Resume
import com.rfandango.haku_x.ds.nfl2k5.Split

/**
 * The second screen's window: a Presentation on the page's display.
 *
 * Not focusable: a touch here must not take key focus from the game's
 * activity, or the controller's buttons would come here instead of to the
 * game. Touches stay in this window (they never reach the game).
 *
 * In NFL 2K5 (USA), its play-call page while the game's play-call screen is
 * up (nfl2k5/). Otherwise a test page: the game's frame rate (logged once a
 * second, to compare with the page up and down), each touch raw and where
 * the page thinks it landed (on RetroDS, touches handled while another
 * view's coordinates were in effect came out scaled), the game's memory
 * read through the core (its XBE header), and buttons that press player 1's.
 */
class PagePresentation(context: Context, display: Display) : Presentation(context, display) {

  private lateinit var view: PageView
  private val handler = Handler(Looper.getMainLooper())
  private var memory: GameMemory? = null
  private var lastPending = 0
  private val dump = RamDump(context)
  private val tape = SnapTape(context)
  private val debugPress = DebugPress()
  /* the game's activity (this Presentation's own context is the display's) */
  private val activity = context
  private var nfl2k5 = false
  /* what the page shows from moment to moment: the side followed at the line, the hold between screens */
  private val flow = PageFlow()
  private var artShown = 0
  /* the pause page's RESUME: the game's own presses until its pause ends (NFL-21) */
  private val resume = Resume()

  /* the play-call split: the game's own panel on this page, off the top screen */
  private var splitOn = false
  /* the panel read into the back bitmap, shown from the front one once its cards are settled */
  private var panel: Bitmap? = null
  private var shownPanel: Bitmap? = null
  private val steady = Split.Steady()
  private var panelAt = 0L
  private var panels = 0
  private var lastCards = -1
  private var lastMarks = -1

  /** While the split is on: the newest panel, about 30 times a second; the page's own cards when none comes. */
  private val panelPoll = object : Runnable {
    override fun run() {
      if (!splitOn) return
      var r = DsNative.nativePanel(panel)
      if (r < 0) {
        val w = ((-r) shr 16).toInt()
        val h = ((-r) and 0xFFFF).toInt()
        panel = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        DsLog.i("split: panel ${w}x$h")
        r = DsNative.nativePanel(panel)
      }
      val now = SystemClock.uptimeMillis()
      if (r > 0) {
        panelAt = now
        panels++
        val p = panel!!
        val layout = splitLayout
        val cards = if (layout != null) Split.cardsIn(DsNative.nativeCells(), layout.panel, p.width, p.height) else emptyList()
        if (cards.size != lastCards) {
          DsLog.i("split: ${cards.size} cards in the panel $cards")
          lastCards = cards.size
        }
        val marks = if (layout != null) Split.marksIn(DsNative.nativeMarks(), layout.panel, p.width, p.height) else emptyList()
        if (marks.size != lastMarks) {
          DsLog.i("split: ${marks.size} button markers $marks")
          lastMarks = marks.size
        }
        /* only a settled panel: while the game animates it away (a play picked) the last one stays */
        if (steady.accept(cards)) {
          panel = shownPanel?.takeIf { it.width == p.width && it.height == p.height }
          shownPanel = p
          handler.removeCallbacks(giveUp)
          view.showPanel(p, cards, marks)
          view.expectGame(false)
          keepField(cards, marks)
        }
      } else if (now - panelAt > PANEL_STALE) {
        view.showPanel(null)
      }
      handler.postDelayed(this, PANEL_POLL)
    }
  }

  /* a play card's field before its art, read once a plays screen */
  private var fieldBmp: Bitmap? = null
  private var fieldFor: PlayCall.State? = null
  private val noFit = Split.NoFit()

  /** On a plays screen: the game's field for this down, and how its art places players (from the first card's markers). */
  private fun keepField(cards: List<Split.Rect>, marks: List<Split.Mark>) {
    val s = view.playCall ?: return
    if (s.screen == PlayCall.Screen.PACKAGES || s.audible || s == fieldFor || cards.isEmpty()) return
    val inCard = if (s.screen == PlayCall.Screen.PLAYS) Split.inCard(cards[0], marks) else emptyList()
    if (s.screen == PlayCall.Screen.PLAYS && !noFit.retry(s, inCard)) return
    val at = IntArray(4)
    var r = DsNative.nativeField(fieldBmp, at)
    if (r < 0) {
      fieldBmp = Bitmap.createBitmap(((-r) shr 16).toInt(), ((-r) and 0xFFFF).toInt(), Bitmap.Config.ARGB_8888)
      r = DsNative.nativeField(fieldBmp, at)
    }
    val bmp = fieldBmp ?: return
    if (r <= 0) return
    /* the game's lighting on its turf, from its own field against the texture: the page's field lit the same */
    val turf = s.field?.let { GameArt.endZones(it) }?.turf
    if (turf != null) Lighting.of(bmp, turf)?.let { k ->
      if (view.turfTint(k)) DsLog.i("split: turf lit ${k.toList()} (${s.field?.stadium})")
    }
    if (s.screen != PlayCall.Screen.PLAYS) {
      fieldFor = s
      return
    }
    val cell = cards[0]
    val spots = s.cardSpots?.getOrNull(0) ?: s.spots ?: if (s.screen == PlayCall.Screen.PACKAGES) emptyList() else {
      noFit.failed(s, inCard)
      return
    }
    /* the field's pixels to the card's: the same clip, maybe another scale */
    val k = bmp.width.toFloat() / cell.w
    /* packages place no players: no fit wanted */
    val calib = if (s.screen == PlayCall.Screen.PACKAGES) null
      else Split.fit(inCard.map { m -> m.copy(at = Split.Rect((m.at.x * k).toInt(), (m.at.y * k).toInt(), (m.at.w * k).toInt(), (m.at.h * k).toInt())) }, spots, s.flipped)
    if (calib == null && s.screen != PlayCall.Screen.PACKAGES) {
      noFit.failed(s, inCard)
      DsLog.i("split: field ${bmp.width}x${bmp.height} at ${at.toList()}: no fit from ${inCard.size} markers")
      return
    }
    fieldFor = s
    /* the side as the page tells it (drawField: the card's spots, none read: offense) */
    val defense = (s.cardSpots?.getOrNull(0) ?: s.spots)?.all { it.y >= 0 } ?: false
    view.keepField(defense, s.screen, PlayCallPage.GameField(bmp.copy(Bitmap.Config.ARGB_8888, false), calib, s.ballZ, s.direction))
    DsLog.i("split: field ${bmp.width}x${bmp.height} (${if (defense) "defense" else "offense"} ${s.screen}): $calib")
  }

  /** No game art came in time: the page's own cards. */
  private val giveUp = Runnable {
    DsLog.i("split: no settled panel in $EXPECT ms: the page's own cards")
    view.expectGame(false)
  }

  /** The split on while the game's play-call screen is up (debug.hakux.ds.split off: never), laid out for where the game is. */
  private var splitLayout: Split.Layout? = null

  private fun split(s: PlayCall.State?) {
    val want = s != null && Props.get("debug.hakux.ds.split") != "off"
    val layout = if (s != null) Split.of(s) else splitLayout
    if (want == splitOn && layout == splitLayout) return
    try {
      DsNative.nativeSplit(want, layout?.ints())
    } catch (e: UnsatisfiedLinkError) {
      splitOn = false
      return
    }
    val was = splitOn
    splitOn = want
    splitLayout = layout
    DsLog.i("split ${if (want) "on" else "off"} (${layout?.name}: panel ${layout?.panel})")
    if (want && !was) {
      steady.reset()
      panelAt = SystemClock.uptimeMillis()
      handler.removeCallbacks(panelPoll)
      handler.post(panelPoll)
    } else if (!want) {
      handler.removeCallbacks(panelPoll)
    }
    /* a new play-call screen: the game's art awaited (empty cards in its shape), the page's own if none comes */
    if (want && !was) {
      view.showPanel(null)
      view.expectGame(true)
      handler.removeCallbacks(giveUp)
      handler.postDelayed(giveUp, EXPECT)
    }
    if (!want) {
      handler.removeCallbacks(giveUp)
      view.expectGame(false)
    }
  }

  /** NFL 2K5's play-call screen, looked at 10 times a second (a few reads). */
  private val watch = object : Runnable {
    override fun run() {
      debugPress.poll()
      val m = memory
      if (m != null && nfl2k5) {
        val seen = flow.watch(m)
        val s = seen.call
        if (s != view.playCall) {
          if (s?.opponent?.first != view.playCall?.opponent?.first && s?.opponent != null) {
            DsLog.i("offense chose: ${s.opponent.first} ${s.opponent.second.toList()}")
          }
          if (s?.team == 1 && view.playCall?.team != 1) DsLog.i("callers' +0x14: ${PlayCall.chosenBoth(m)}")
          DsLog.i("play call: ${s ?: "none"}")
          view.playCall = s
        }
        split(s)
        /* at the line before the snap: the call in effect on the side the player last called for */
        val line = seen.line
        if (line != view.line) {
          if (line?.call != view.line?.call) DsLog.i("at the line: ${line?.call ?: "none"}")
          view.line = line
        }
        /* the match (the strip, the pause and break pages) and the pause; RESUME's next press, if one is due */
        if (seen.paused != view.paused) DsLog.i(if (seen.paused) "paused: ${seen.match ?: "no match"}" else "resumed")
        view.paused = seen.paused
        view.match = seen.match
        if (seen.phase != view.phase) DsLog.i("play phase: ${seen.phase}")
        view.phase = seen.phase
        view.playClock(PlayCall.playClock(m))
        val press = resume.step(seen.paused, SystemClock.uptimeMillis())
        if (press != 0) DsLog.i("resume: press ${if (press == Pad.B) "B" else "Start"}: ${if (Pad.press(press)) "queued" else "queue full"}")
        /* the game's lettering and sprites, then each game's end zones, arrive from the disc: redraw with them */
        if (artShown != GameArt.version) {
          artShown = GameArt.version
          view.invalidate()
        }
      }
      handler.postDelayed(this, 100)
    }
  }

  /** Once a second: the frame rate, the memory check, the queue. */
  private val tick = object : Runnable {
    override fun run() {
      val s = try {
        NativeCoreActivity.nativeGetFrameStats()
      } catch (e: UnsatisfiedLinkError) {
        null
      }
      val page = if (pageWanted()) "on" else "off"
      if (s != null && s.size >= 4) {
        val split = if (splitOn) " split %d panels".format(panels) else ""
        panels = 0
        DsLog.i("fps %.1f avg %.2f ms last %.2f ms pb %d page %s%s".format(s[0], s[1], s[2], s[3].toInt(), page, split))
        view.statsLine = "%.0f fps  %.1f ms".format(s[0], s[1])
      }
      /* debug.hakux.ds.page off: the page hidden, to measure the game
       * without it (setprop from adb) */
      if (page == "off" && view.visibility == View.VISIBLE) view.visibility = View.INVISIBLE
      if (page == "on" && view.visibility != View.VISIBLE) view.visibility = View.VISIBLE
      if (memory == null) {
        try {
          checkMemory()
        } catch (e: IllegalArgumentException) { /* not mapped yet: next second */
          DsLog.i("RAM check: ${e.message}")
        }
      }
      dump.poll(memory)
      tape.poll(memory)
      val pending = Pad.pending()
      if (pending != lastPending) {
        DsLog.i("presses pending: $pending (game frame ${frame()})")
        lastPending = pending
      }
      handler.postDelayed(this, 1000)
    }
  }

  private fun frame(): Long = try {
    DsNative.nativeFrame()
  } catch (e: UnsatisfiedLinkError) {
    -1
  }

  /**
   * The game's memory through the core: its XBE header (at 0x10000: "XBEH",
   * the certificate's address at +0x118, the title ID at the certificate's
   * +8), and what a read costs.
   */
  private fun checkMemory() {
    val m = GameMemory.open() ?: return
    if (m.phys(0x10000) < 0) return
    val magic = m.u32(0x10000)
    val cert = m.u32(0x10118)
    val title = m.u32(cert + 8)
    val version = m.u32(cert + 0xAC)
    val n = 10000
    var sum = 0
    val t0 = SystemClock.elapsedRealtimeNanos()
    for (i in 0 until n) sum += m.u32(0x10000 + (i and 0xFF) * 4)
    val perRead = (SystemClock.elapsedRealtimeNanos() - t0) / n
    val block = ByteArray(64 * 1024)
    val t1 = SystemClock.elapsedRealtimeNanos()
    m.read(0x10000, block)
    val perBlock = (SystemClock.elapsedRealtimeNanos() - t1) / 1000
    val tag = String(ByteArray(4) { ((magic ushr (8 * it)) and 0xFF).toByte() }, Charsets.ISO_8859_1)
    DsLog.i("RAM %d MiB; 0x10000 = %s, certificate 0x%08X, title ID %08X; u32 read %d ns, 64 KiB read %d us (sum %d)".format(
        m.size shr 20, tag, cert, title, perRead, perBlock, sum
      )
    )
    view.memoryLine = "RAM: %s, title %08X, %d ns a read".format(tag, title, perRead)
    nfl2k5 = title == PlayCall.TITLE_ID && version == PlayCall.VERSION
    view.nfl2k5 = nfl2k5
    if (nfl2k5) GameArt.load(activity)
    memory = m
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    window?.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    view = PageView(context, display.displayId, flow, onResume = {
      DsLog.i("resume tapped")
      resume.start()
    }) { name, buttons ->
      val ok = Pad.press(buttons)
      DsLog.i("press $name: ${if (ok) "queued" else "queue full"} (game frame ${frame()})")
    }
    setContentView(view)
  }

  override fun onStart() {
    super.onStart()
    handler.post(tick)
    handler.post(watch)
  }

  override fun onStop() {
    handler.removeCallbacks(tick)
    handler.removeCallbacks(watch)
    split(null)
    super.onStop()
  }

  /** debug.hakux.ds.page: anything but "off" shows the page. */
  private fun pageWanted(): Boolean = Props.get("debug.hakux.ds.page") != "off"
}

private const val PANEL_POLL = 33L /* ms */
private const val EXPECT = 1500L /* ms the page waits for the game's art before drawing its own */
private const val PANEL_STALE = 500L /* ms without a new panel: the page's own cards again */
private const val SETTINGS_PREFS = "hakux_ds_page" /* the page's own settings (NFL-24) */

/**
 * The page itself: drawn only when something on it changes, never every
 * frame (the game's GPU comes first); with the game's panel on it, at most
 * as often as a new one comes (about 30 times a second).
 */
@SuppressLint("ViewConstructor")
private class PageView(
  context: Context,
  private val displayId: Int,
  private val flow: PageFlow,
  private val onResume: () -> Unit,
  private val onPress: (String, Int) -> Unit,
) : View(context) {

  /** The match in a game (null: Practice, the front end): the strip, the pause and break pages. */
  var match: Match? = null
    set(v) {
      if (v != field) {
        field = v
        playPage.match = v
        invalidate()
      }
    }

  /** The play's phase (PlayCall.phase): the last play after the whistle (NFL-25). */
  var phase: Int? = null
    set(v) {
      if (v != field) {
        field = v
        invalidate()
      }
    }

  /** The game is paused: the pause page (NFL-20). */
  var paused = false
    set(v) {
      if (v != field) {
        field = v
        if (!v) settingsOpen = false /* the game ran on: the settings close with the pause */
        invalidate()
      }
    }
  private val matchPage = MatchPage()

  /* the page's own settings (NFL-24), kept in the app's own preferences; open over the pause page */
  private val prefs = context.getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)
  private val settings = PageSettings().apply { load { k -> prefs.getString(k, null) } }
  private var settingsOpen = false

  private fun applySettings() {
    val c = Colours.of(settings.scheme)
    matchPage.colours = c
    playPage.colours = c
  }

  /** A tap on the pause page or its settings: the key's action. */
  private fun pauseKey(key: String) {
    when (key) {
      MatchPage.Key.RESUME -> onResume()
      MatchPage.Key.SETTINGS -> settingsOpen = true
      MatchPage.Key.BACK -> settingsOpen = false
      else -> {
        val (k, i) = key.split(':').let { it[0] to it[1].toInt() }
        val s = PageSettings.all.first { it.key == k }
        if (settings.choose(s, i)) {
          prefs.edit().apply { settings.save { a, b -> putString(a, b) } }.apply()
          applySettings()
          DsLog.i("settings: ${s.label} ${s.choices[i]}")
        }
      }
    }
  }
  /* what was drawn last: a tap goes by it */
  private var drawn: PageFlow.Show? = null

  var statsLine = ""
    set(v) {
      if (v != field) {
        field = v
        invalidate()
      }
    }
  var memoryLine = "RAM: not yet"
    set(v) {
      if (v != field) {
        field = v
        invalidate()
      }
    }

  /** The line before the snap (no play-call screen up): the page offers the game's adjustments. */
  var line: PlayCall.Line? = null
    set(v) {
      if (PageFlow.lineChanged(field, v)) {
        playPage.selected = null
        playPage.asking = false
        playPage.hot = null
        audibles = false
      }
      if (v != field) {
        field = v
        playPage.pressed = null
        invalidate()
      }
    }

  /** The receiver a drag on the line card started from. */
  private var dragFrom: PlayCall.Button? = null

  /** The line's audibles shown (the Audible key), until Back, one is called, or the call changes. */
  private var audibles = false

  /** The game's play-call screen when one is up: the page shows it instead of the tests. */
  var playCall: PlayCall.State? = null
    set(v) {
      if (v != field) {
        field = v
        playPage.pressed = null
        invalidate()
      }
    }
  private val playPage = PlayCallPage(context)

  init {
    applySettings() /* after playPage: the strip takes the scheme too */
  }

  /** The game's lighting on the turf (channel scales); true if it changed. */
  fun turfTint(k: FloatArray): Boolean {
    val old = playPage.turfTint
    if (old != null && (0..2).all { kotlin.math.abs(old[it] - k[it]) < 0.03f }) return false
    playPage.turfTint = k
    invalidate()
    return true
  }

  /** The game's field for a side, this down's. */
  fun keepField(defense: Boolean, screen: PlayCall.Screen, f: PlayCallPage.GameField) {
    playPage.gameFields[defense to screen] = f
    invalidate()
  }

  /** The game's art is on its way: empty cards in its shape meanwhile. */
  fun expectGame(on: Boolean) {
    if (playPage.expectGame == on) return
    playPage.expectGame = on
    invalidate()
  }

  /** The game's panel (new pixels, or null: none) and its cards' art in it. */
  fun showPanel(b: Bitmap?, cards: List<Split.Rect> = emptyList(), marks: List<Split.Mark> = emptyList()) {
    if (b == null && playPage.panel == null) return
    playPage.panel = b
    if (b != null) playPage.panelFrame++
    playPage.cells = if (b == null) emptyList() else cards
    playPage.marks = if (b == null) emptyList() else marks
    invalidate()
  }

  private class Button(val name: String, val buttons: Int) {
    val rect = RectF()
  }

  private val buttons = listOf(
    Button("A", Pad.A), Button("B", Pad.B), Button("Up", Pad.UP), Button("Down", Pad.DOWN),
    Button("Left", Pad.LEFT), Button("Right", Pad.RIGHT), Button("Start", Pad.START),
  )
  private var pressed: Button? = null

  private var touchX = -1f
  private var touchY = -1f
  private var touchLine = "touch the page"
  private var moves = 0

  private val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = Color.WHITE
    textSize = 64f
    textAlign = Paint.Align.CENTER
    isFakeBoldText = true
  }
  private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = Color.rgb(0xB0, 0xB0, 0xB0)
    textSize = 32f
    textAlign = Paint.Align.CENTER
  }
  private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = Color.WHITE
    textSize = 36f
    textAlign = Paint.Align.CENTER
    isFakeBoldText = true
  }
  private val face = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0x40, 0x40, 0x48) }
  private val faceDown = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0xB0, 0x18, 0x18) }
  private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = Color.rgb(0xD0, 0x20, 0x20)
    style = Paint.Style.STROKE
    strokeWidth = 6f
  }

  override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
    playPage.size(w, h)
    matchPage.size(w, h)
    val gap = 16f
    val bw = (w - gap * (buttons.size + 1)) / buttons.size
    val top = h * 0.72f
    buttons.forEachIndexed { i, b ->
      val left = gap + i * (bw + gap)
      b.rect.set(left, top, left + bw, top + 140f)
    }
  }

  /** NFL 2K5 is running: the test page never shows; between its screens the last one is held, then black. */
  var nfl2k5 = false

  /* a held page goes once its hold has run out (PageFlow: the play call to the line, the line to the snap: a few frames apart) */
  private val unhold = Runnable { invalidate() }

  /* NFL-26: the play clock's last five seconds as heartbeats; the current beat's start (uptime ms), -1 none */
  private val clockWatch = PlayClock.Watch()
  private var beatAt = -1L

  /** A play clock read (the watch loop, ten a second): a new beat starts the border and the motor, as the settings say. */
  fun playClock(clock: Float?) {
    val offense = !flow.lastDefense && (phase ?: 1) in 0..2
    val beat = clockWatch.update(clock, offense, paused) ?: return
    val w = settings.clockWarning
    if (w == PageSettings.ClockWarning.OFF) return
    DsLog.i("play clock :%02d (%s)".format(beat, w.label))
    if (w.border) {
      beatAt = SystemClock.uptimeMillis()
      invalidate()
    }
    if (w.vibrate) heartbeat()
  }

  /** The Duo's own motor, a double pulse (the way hakuX gives it the game's rumble: media usage). */
  private fun heartbeat() {
    try {
      val vib = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java)
      if (vib == null || !vib.hasVibrator()) return
      val e = if (vib.hasAmplitudeControl()) VibrationEffect.createWaveform(PlayClock.VIBRATION_MS, PlayClock.VIBRATION_AMPLITUDE, -1)
        else VibrationEffect.createWaveform(PlayClock.VIBRATION_MS, -1)
      if (Build.VERSION.SDK_INT >= 33) vib.vibrate(e, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA))
      else @Suppress("DEPRECATION") vib.vibrate(e)
    } catch (e: Exception) {
      DsLog.i("play clock: no vibration (${e.message})")
    }
  }

  /** The beat's red border round the whole screen, over the page, redrawn each frame while it lasts. */
  private fun drawBeat(canvas: Canvas) {
    if (beatAt < 0) return
    val a = PlayClock.pulse(SystemClock.uptimeMillis() - beatAt)
    if (a <= 0f) {
      beatAt = -1L
      return
    }
    ClockBorder.draw(canvas, width.toFloat(), height.toFloat(), a)
    postInvalidateOnAnimation()
  }

  override fun onDraw(canvas: Canvas) {
    drawPage(canvas)
    drawBeat(canvas)
  }

  private fun drawPage(canvas: Canvas) {
    val show = flow.show(playCall, line, nfl2k5, SystemClock.uptimeMillis(), match, paused, phase)
    drawn = show
    if (flow.holdBegan) {
      removeCallbacks(unhold)
      postDelayed(unhold, PageFlow.HOLD + 20)
    }
    when (show) {
      is PageFlow.Show.Call -> return playPage.draw(canvas, show.state)
      is PageFlow.Show.Line -> return if (!show.held && audibles) playPage.draw(canvas, playPage.audibleState(show.line))
        else playPage.drawLine(canvas, show.line)
      PageFlow.Show.Black -> return canvas.drawColor(Color.BLACK) /* the owner: plain black between screens */
      is PageFlow.Show.Pause -> return if (settingsOpen) matchPage.drawSettings(canvas, settings)
        else matchPage.draw(canvas, show.match, matchPage.title(null, show.match), resume = true)
      is PageFlow.Show.Breaks -> return matchPage.draw(canvas, show.match, matchPage.title(show.kind, show.match), resume = false)
      is PageFlow.Show.Last -> return playPage.drawLastPlay(canvas, show.line, show.result)
      PageFlow.Show.Test -> {}
    }
    canvas.drawColor(Color.rgb(0x10, 0x10, 0x14))
    val cx = width / 2f
    canvas.drawText("hakuX DS", cx, height * 0.25f, title)
    canvas.drawText(statsLine, cx, height * 0.25f + 70f, small)
    canvas.drawText(memoryLine, cx, height * 0.25f + 120f, small)
    canvas.drawText(touchLine, cx, height * 0.25f + 170f, small)
    for (b in buttons) {
      canvas.drawRoundRect(b.rect, 20f, 20f, if (b === pressed) faceDown else face)
      canvas.drawText(b.name, b.rect.centerX(), b.rect.centerY() + 13f, label)
    }
    if (touchX >= 0f) canvas.drawCircle(touchX, touchY, 48f, ring)
  }

  @SuppressLint("ClickableViewAccessibility")
  override fun onTouchEvent(e: MotionEvent): Boolean {
    val a = e.actionMasked
    val log = a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_UP ||
      (a == MotionEvent.ACTION_MOVE && moves++ % 30 == 0)
    if (a == MotionEvent.ACTION_DOWN) moves = 0
    if (log) {
      DsLog.i("touch %s at %.0f,%.0f raw %.0f,%.0f view %dx%d display %d thread %s".format(
          MotionEvent.actionToString(a), e.x, e.y, e.rawX, e.rawY, width, height, displayId,
          Thread.currentThread().name
        )
      )
    }
    val call = playCall
    val atLine = line
    /* the pause page: SETTINGS and RESUME (NFL-21); the settings page over it: its choices and BACK (NFL-24) */
    if (drawn is PageFlow.Show.Pause) {
      when (a) {
        MotionEvent.ACTION_DOWN -> {
          val key = if (settingsOpen) matchPage.hitSettings(e.x, e.y) else matchPage.hitPause(e.x, e.y)
          matchPage.pressed = key
          key?.let { pauseKey(it) }
        }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> matchPage.pressed = null
      }
      invalidate()
      return true
    }
    when (a) {
      MotionEvent.ACTION_DOWN -> if (call != null) {
        playPage.pressed = playPage.hit(call, e.x, e.y)
        playPage.pressed?.let { onPress(it.name, it.buttons) }
      } else if (atLine != null && !audibles && playPage.receiverAt(atLine, e.x, e.y) != null) {
        /* a receiver on the card: a tap picks him, a drag from him draws his hot route */
        dragFrom = playPage.receiverAt(atLine, e.x, e.y)
        playPage.selected = dragFrom
        playPage.asking = false
        playPage.drag = listOf(e.x to e.y)
      } else if (atLine != null) {
        val t = if (audibles) playPage.hit(playPage.audibleState(atLine), e.x, e.y) else playPage.hitLine(atLine, e.x, e.y)
        playPage.pressed = t
        when {
          t == null -> {}
          t.action == "audible" -> audibles = true
          t.action == "close" -> audibles = false
          t.action == PICK -> {
            playPage.asking = true
            DsLog.i("line: ${t.name} with no receiver picked: asking for one")
          }
          t.select != null -> playPage.selected = t.select
          !t.steps.isNullOrEmpty() -> {
            val ok = Pad.press(*t.steps.toTypedArray())
            DsLog.i("line: ${t.name}: ${if (ok) "queued" else "queue full"}")
            /* a route key: the route drawn for the receiver picked, as a drag's is */
            val sel = playPage.selected
            /* redrawn once its wait is over: taken, or not (NFL-16) */
            if (ok && t.route != null && sel != null) postInvalidateDelayed(playPage.send(sel, t.route) + 50)
            if (audibles) audibles = false /* an audible called: back to the line */
          }
        }
      } else if (!nfl2k5) {
        /* the test page's buttons (in NFL 2K5 they aren't shown, so they press nothing) */
        pressed = buttons.firstOrNull { it.rect.contains(e.x, e.y) }
        pressed?.let { onPress(it.name, it.buttons) }
      }
      MotionEvent.ACTION_MOVE -> playPage.drag?.let { if (dragFrom != null) playPage.drag = it + (e.x to e.y) }
      MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
        val b = dragFrom
        val d = playPage.drag
        if (b != null && d != null && atLine != null && a == MotionEvent.ACTION_UP) {
          val route = PreSnap.routeFor(d + (e.x to e.y), playPage.receiverX(atLine, b))
          if (route != null) {
            val ok = Pad.press(*PreSnap.hotRoute(b, playPage.receiverX(atLine, b), route).toTypedArray())
            DsLog.i("line: hot route ${route.label} for $b: ${if (ok) "queued" else "queue full"}")
            if (ok) postInvalidateDelayed(playPage.send(b, route) + 50)
          }
        }
        dragFrom = null
        playPage.drag = null
        pressed = null
        playPage.pressed = null
      }
    }
    touchX = e.x
    touchY = e.y
    touchLine = "%.0f, %.0f  (raw %.0f, %.0f)".format(e.x, e.y, e.rawX, e.rawY)
    invalidate()
    return true
  }
}
