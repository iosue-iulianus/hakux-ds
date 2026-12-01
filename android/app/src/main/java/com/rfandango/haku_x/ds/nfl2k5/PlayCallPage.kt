package com.rfandango.haku_x.ds.nfl2k5

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.rfandango.haku_x.ds.Pad

/** A line page key's action: nobody picked yet, so it asks for a receiver. */
const val PICK = "pick a receiver"

/** The page's background, the game's play-call navy (between screens, the page shows it alone). */
val PAGE_COLOUR = Color.rgb(0x12, 0x16, 0x30)

/**
 * The play-call page on the second screen: what the game's play-call screen
 * offers now, each a tap that presses the game's own button for it.
 *
 * - packages and plays (the defense's line call and coverage too): three
 *   cards, X, A and B, a tap each; keys for the page, Back (Y) a level up
 * - a formation: the one on show (tap: A, pick it), pips and arrows for the
 *   formation within the page (left, right), keys for the page
 *
 * In the game's own look: its flat colours (sampled from its play-call
 * screen), its lettering and sprites read from the player's disc
 * ([GameArt]; Android's own until they have loaded). Inside each card the
 * game's play art: its turf, players, routes, blocks, runs and zones
 * ([Framing], [PlayArt]); around them the page's own layout ([PageLayout]).
 */
class PlayCallPage(context: Context) {

  /** A card is a formation or a play; a key moves around the screen. */
  class Target(
    val name: String,
    val buttons: Int,
    val parts: PageLayout.Card? = null,
    /** presses in sequence instead of [buttons] (the line page's actions) */
    val steps: List<Pad.Step>? = null,
    /** the line page: a receiver to pick for a hot route or a block (no press) */
    val select: PlayCall.Button? = null,
    /** the page's own: "audible" opens the audibles, "close" goes back to the line (no press) */
    val action: String? = null,
    /** the line page: the hot route this key calls for the receiver picked */
    val route: PreSnap.Route? = null,
  ) {
    val rect = RectF()
    val card: Boolean get() = parts != null
  }

  private companion object {
    /** Frames after a screen comes up before its cards' art is kept, and the last frame it is cut again (about a third of a second). */
    const val SETTLE = 2L
    const val KEEP_FRAMES = 10L
    /** ms a sent hot route waits for the game to hold it (NFL-16) */
    const val CONFIRM = 1500L

    /* the game's play-call colours */
    val NAVY = Color.rgb(0x21, 0x21, 0x57)
    val MAROON = Color.rgb(0x57, 0x21, 0x21)
    val SLATE = Color.rgb(0x39, 0x40, 0x4A)
    val PRESSED = Color.rgb(0x60, 0x6C, 0x88)
    val BOX = Color.rgb(87, 87, 87) /* the play art's linemen and quarterback */
    val GOLD = Color.rgb(0xD7, 0xBF, 0x4F) /* the key player strip's lettering */
    val HOT_YELLOW = Color.rgb(0xF5, 0xD5, 0x20) /* a hot route (the owner: the game's routes, in yellow) */
    val SLATE_TEXT = Color.rgb(0x80, 0x88, 0x94) /* a key with nothing to do yet */
    val PANEL_PRESSED = Color.argb(0x50, 0xFF, 0xFF, 0xFF) /* a card of the game's panel held down */
    /* the game's card art's shapes (its clips, frame pixels, on the Duo and the PC) */
    val DEFAULT_ASPECT = mapOf(
      "formation offense" to 584f / 134f, "formation defense" to 584f / 134f,
      "plays offense" to 192f / 115f, "plays defense" to 192f / 134f,
    )
    const val BUTTON_SCALE = 1.25f
    const val ARTS = 48 /* cards' art kept (about 350 KB each) */ /* the page's button markers over the game's art, against the game's own size */
    /* the stadium's turf under the play art: its two greens and its grey lines, sampled from the game's cards */
    val TURF_LIGHT = Color.rgb(54, 76, 30)
    val TURF_DARK = Color.rgb(39, 59, 14)
    val TURF_LINE = Color.rgb(128, 128, 128)
    val TURF_END = Color.rgb(32, 50, 12)
    /* the play art's lines: the key player's route or run, the line's blocks, the zones, the shadow under them */
    val ROUTE_RED = Color.rgb(150, 0, 0)
    val BLOCK_GREY = Color.rgb(170, 170, 170)
    val ZONE = Color.argb(0xA0, 0x7A, 0x1E, 0x14)
    val ZONE_EDGE = Color.rgb(0xA8, 0x10, 0x10)
    val SHADOW = Color.argb(0xB0, 0, 0, 0)

    const val YARD = 91.44f /* cm */

    /* the sprites' content within their 32-pixel cells of playcall_icons */
    val RING_BOX = android.graphics.Rect(1, 1, 31, 31)
  }



  private var w = 0f
  private var h = 0f
  private var targets: List<Target> = emptyList()
  private var shown: PlayCall.State? = null
  var pressed: Target? = null

  /**
   * The game's own panel, cut from its frame (the play-call split: the GPU
   * keeps it off the top screen), or null: the page draws its own cards. Its
   * pixels change in place as new frames come; a new bitmap lays the page out
   * again.
   */
  var panel: Bitmap? = null
    set(v) {
      if (v !== field) {
        field = v
        shown = null
      }
    }
  private var panelShown = false

  /**
   * The play cards' art in [panel] (its pixels, left to right: [Split.cardsIn]).
   * When there is one for each card, each card's field shows its own, cut
   * from the game's frame, in the page's own layout; else the whole panel.
   */
  var cells: List<Split.Rect> = emptyList()
    set(v) {
      if (v != field) {
        if (v.size != field.size || v.firstOrNull()?.aspect != field.firstOrNull()?.aspect) shown = null
        field = v
      }
    }
  private var cellsShown = false

  /**
   * The game's art is on its way (the split just came on): the cards keep its
   * shape and stay empty until it lands, instead of the page's own art.
   */
  var expectGame = false
    set(v) {
      if (v != field) {
        field = v
        shown = null
      }
    }

  /**
   * The game's art of each card seen in play calling, by formation and play
   * (and side): the line page shows the play called in it, the audibles'
   * cards theirs, before (or without) the game drawing them again.
   */
  class Art(val bitmap: Bitmap, val marks: List<Split.Mark>, val flipped: Boolean)

  private val arts = object : LinkedHashMap<String, Art>(16, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Art>?) = size > ARTS
  }
  /** The game's panel frames shown so far (PagePresentation counts each new one): when a screen's art has settled. */
  var panelFrame = 0L
  /* the screen whose art is being kept, the frame it came up at, the frame last cut */
  private var keptFor: Pair<PlayCall.State, List<Split.Rect>>? = null
  private var keptSince = 0L
  private var keptAt = -1L

  private fun artKey(formation: String?, play: String?, defense: Boolean) = "${if (defense) "D" else "O"}|$formation|$play"

  /**
   * The game's art of each card on show, kept: cut out of the panel from the
   * [SETTLE]th frame after the screen came up and again on each new frame up
   * to [KEEP_FRAMES], the last one kept. The game's memory names the new
   * screen's cards a frame or two before it draws them: a cut at once kept
   * the line call's cards under the coverage's names (device, Dec 1, 2026:
   * 4-3's 2 Hard and Weak Blast 1 showed Fan's and Razor Left's rushes at
   * the line, with the right art the next time).
   */
  private fun keepArts(s: PlayCall.State) {
    val game = panel ?: return
    if (!cellsShown) return
    val screen = s to cells
    if (keptFor != screen) {
      keptFor = screen
      keptSince = panelFrame
      keptAt = -1L
    }
    val age = panelFrame - keptSince
    if (age < SETTLE || age > KEEP_FRAMES || keptAt == panelFrame) return
    keptAt = panelFrame
    val defense = s.spots?.all { it.y >= 0 } ?: (s.team == 1)
    for ((i, cell) in cells.withIndex()) {
      val name = s.items.getOrNull(i) ?: continue
      val formation = if (s.screen == PlayCall.Screen.FORMATIONS) null else s.formation
      if (cell.x < 0 || cell.y < 0 || cell.x + cell.w > game.width || cell.y + cell.h > game.height) continue
      val crop = Bitmap.createBitmap(game, cell.x, cell.y, cell.w, cell.h)
      val marks = this.marks.filter {
        val mx = it.at.x + it.at.w / 2
        val my = it.at.y + it.at.h / 2
        mx >= cell.x && my >= cell.y && mx < cell.x + cell.w && my < cell.y + cell.h
      }.map { it.copy(at = it.at.copy(x = it.at.x - cell.x, y = it.at.y - cell.y)) }
      arts[artKey(formation, name, defense)] = Art(crop, marks, s.flipped)
    }
  }

  /**
   * The game's art kept for a play (or formation) of this side, if any: by
   * formation and play, else the last kept of that name on that side (the
   * defense's coverage screen names another formation than the line does).
   */
  fun art(formation: String?, play: String?, defense: Boolean): Art? {
    arts[artKey(formation, play, defense)]?.let { return it }
    if (play.isNullOrEmpty()) return null
    val side = if (defense) "D|" else "O|"
    return arts.entries.lastOrNull { it.key.startsWith(side) && it.key.endsWith("|$play") }?.value
  }

  /**
   * A play card's field as the game drew it before its art (this down's:
   * the ball's spot, its way), and how the game's art places players on it
   * ([Split.Calib], fitted from its markers): the page's own art goes over
   * it where the game has no card of its own to show (an audible never
   * seen, a play no screen drew).
   */
  class GameField(val bitmap: Bitmap, val calib: Split.Calib?, val ballZ: Float?, val direction: Int)

  /** The game's field by side (defense true) and screen (its cards' camera differs), this down's. */
  val gameFields = HashMap<Pair<Boolean, PlayCall.Screen>, GameField>()

  private fun gameField(defense: Boolean, ballZ: Float?, direction: Int, screen: PlayCall.Screen = PlayCall.Screen.PLAYS): GameField? =
    gameFields[defense to screen]?.takeIf { f ->
      f.direction == direction && ballZ != null && f.ballZ != null && Math.abs(f.ballZ - ballZ) < 1f
    }

  /** The game's art's shape by kind of card, as last seen. */
  private val seenAspect = HashMap<String, Float>()

  private fun artKind(s: PlayCall.State): String {
    val defense = s.spots?.all { it.y >= 0 } ?: (s.team == 1)
    return (if (s.screen == PlayCall.Screen.FORMATIONS) "formation" else "plays") + (if (defense) " defense" else " offense")
  }

  /** The button markers the GPU left out of [panel] (its pixels): the page draws its own there. */
  var marks: List<Split.Mark> = emptyList()

  private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
  private val image = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
  private val ink = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
  private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = Color.BLACK
    style = Paint.Style.STROKE
    strokeWidth = 6f
  }
  private val pipEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = Color.BLACK
    style = Paint.Style.STROKE
    strokeWidth = 3f
  }
  /* Android's own lettering until the game's is read */
  private val fallback = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    textAlign = Paint.Align.LEFT
    isFakeBoldText = true
  }

  fun size(width: Int, height: Int) {
    w = width.toFloat()
    h = height.toFloat()
    shown = null
    lineShown = null
    matchPage.size(width, height)
  }

  /**
   * The match, in a game (null: Practice, or unread): the score strip across
   * the top of the play-call and line pages (NFL-22), the keys giving up its
   * room. Its coming or going lays the page out again.
   */
  var match: Match? = null
    set(v) {
      if ((v == null) != (field == null)) {
        shown = null
        lineShown = null
      }
      field = v
    }
  private val matchPage = MatchPage()

  /**
   * The page's colour scheme (NFL-24): its ground, title band, the line under
   * it, its keys and the strip. The cards keep the game's own colours (the
   * name bars navy for a pass, maroon for a run; the key player's slate strip).
   */
  var colours: Colours = Colours.of(PageSettings.Scheme.BLACK)
    set(v) {
      field = v
      matchPage.colours = v
    }
  private val stripH: Float get() = if (match != null) PageLayout.STRIP else 0f

  /** The strip over whatever the page drew. */
  private fun drawStrip(c: Canvas) {
    val m = match ?: return
    matchPage.strip(c, m, PageLayout.Box(0f, 0f, w, PageLayout.STRIP))
  }

  /** The targets for this state, laid out (again only when the state changes). */
  private fun layout(s: PlayCall.State) {
    if (s == shown) return
    shown = s
    val formation = s.screen == PlayCall.Screen.FORMATIONS
    /* where everything goes: [PageLayout] (tested in PageLayoutTest); round the game's panel when there is one */
    val cardCount = if (formation) 1 else minOf(3, s.items.size)
    /* formations and packages: the page's own (bigger) cards over the game's field (the owner) */
    val own = s.screen != PlayCall.Screen.PLAYS
    cellsShown = !own && panel != null && !s.audible && cells.size == cardCount
    /* the game's art's shape: this panel's, else the last seen for this kind of card, else as measured on the Duo */
    val kind = artKind(s)
    if (cellsShown) seenAspect[kind] = cells[0].aspect
    val artAspect = seenAspect[kind] ?: DEFAULT_ASPECT.getValue(kind)
    val gameArt = !own && (cellsShown || expectGame)
    val game = panel?.takeIf { !own && !s.audible && !cellsShown && it.width > 0 && it.height > 0 }
    panelShown = game != null
    val page = if (game != null)
      PageLayout.panel(w, h, game.width.toFloat() / game.height, cards = if (formation) 1 else 3, arrows = formation && s.subs > 1, keys = 3, strip = stripH)
    else PageLayout.of(
      w, h, cards = if (formation) 1 else 3, arrows = formation && s.subs > 1, keys = if (s.audible) 1 else 3,
      fieldAspect = if (gameArt && !formation) artAspect else Framing.PLAY_FIELD_ASPECT,
      formationAspect = if (gameArt && formation) artAspect else null,
      strip = stripH,
    )
    val t = ArrayList<Target>()
    if (page.arrows.size == 2) {
      t += Target("<", Pad.LEFT).also { set(it.rect, page.arrows[0]) }
      t += Target(">", Pad.RIGHT).also { set(it.rect, page.arrows[1]) }
    }
    listOf(Pad.X, Pad.A, Pad.B).take(if (formation) 1 else 3).forEachIndexed { i, b ->
      if (i < s.items.size) {
        val card = page.cards[i]
        /* an audible's card calls it: the game's audible menu (Y), then its button */
        val steps = if (s.audible) PreSnap.audible(i) else null
        t += Target(s.items[i], if (formation) Pad.A else b, card, steps = steps).also { set(it.rect, card.box) }
      }
    }
    val keys = if (s.depth == 0 && formation)
      listOf(Target("Page up", Pad.UP), Target("Pick", Pad.A), Target("Page down", Pad.DOWN))
    else listOf(Target("Page up", Pad.UP), Target("Back", Pad.Y), Target("Page down", Pad.DOWN))
    if (s.audible) {
      val back = Target("Back", 0, action = "close").also { set(it.rect, page.keys[0]) }
      titleTop = page.title.top
      titleBottom = page.title.bottom
      targets = t + back
      return
    }
    keys.forEachIndexed { i, k -> set(k.rect, page.keys[i]) }
    /* FLIP (Black), as the game's play-call screen offers it */
    if (s.screen != PlayCall.Screen.PACKAGES) t += Target("FLIP", Pad.BLACK).also { set(it.rect, page.flip) }
    titleTop = page.title.top
    titleBottom = page.title.bottom
    targets = t + keys
  }

  private var titleTop = 0f
  private var titleBottom = 0f

  private fun set(r: RectF, b: PageLayout.Box) = r.set(b.left, b.top, b.right, b.bottom)

  private fun rect(b: PageLayout.Box) = RectF(b.left, b.top, b.right, b.bottom)

  fun hit(s: PlayCall.State, x: Float, y: Float): Target? {
    layout(s)
    return targets.firstOrNull { it.rect.contains(x, y) }
  }

  fun draw(c: Canvas, s: PlayCall.State) {
    layout(s)
    c.drawColor(colours.page)
    if (panelShown) {
      drawPanel(c)
      drawStrip(c)
      return
    }
    /* the title band */
    fill.color = colours.title
    c.drawRect(0f, titleTop, w, titleBottom, fill)
    fill.color = colours.rule
    c.drawRect(0f, titleBottom, w, titleBottom + PageLayout.EDGE, fill)
    val title = when (s.screen) {
      PlayCall.Screen.PACKAGES -> "PACKAGE"
      PlayCall.Screen.FORMATIONS -> if (s.favorites) "FAVORITES" else "FORMATION"
      PlayCall.Screen.PLAYS -> if (s.favorites) "FAVORITES" else (s.formation ?: "PLAYS").uppercase()
    }
    /* on defense, the offense's package under the title (the game's OFFENSE CHOSE box, NFL-19) */
    val opp = s.opponent
    val band = titleBottom - titleTop
    val titleY = titleTop + if (opp != null) band * 0.38f else band / 2f
    text(c, title, w / 2f, titleY, if (opp != null) 1.5f else 2.0f, Color.WHITE, w * 0.4f)
    if (opp != null) {
      val (name, n) = opp
      val line = "vs %s   %d TE  %d RB  %d WR".format(name.uppercase(), n[0], n[1], n[2])
      text(c, line, w / 2f, titleTop + band * 0.78f, 1.1f, GOLD, w * 0.55f)
    }
    /* the page and how many: PAGE 1/12 (the owner, Dec 1, 2026) */
    val pageText = pageText(s)
    if (!s.audible) text(c, pageText, 40f + width(pageText, 1.1f) / 2f, titleY, 1.1f, Color.WHITE, w * 0.2f)
    /* no pips beside it: with many pages they ran into the title (the owner) */

    for (t in targets) {
      val down = t === pressed
      if (t.card) drawCard(c, s, t, down) else drawKey(c, t, down)
    }
    drawStrip(c)
    keepArts(s)
  }

  /* ---- the line page: before the snap, the game's own adjustments as taps ([PreSnap]) ---- */

  /** The receiver picked for a hot route or a block (the line page, offense). */
  var selected: PlayCall.Button? = null
  private var lineShown: PlayCall.Line? = null
  private var lineSelected: PlayCall.Button? = null
  private var lineTargets: List<Target> = emptyList()
  private var lineCard: PageLayout.Card? = null

  /**
   * The line's state as a plays card, to draw its field with the cards' own
   * code; the receivers the game holds a hot route or pass block for drawn
   * without their original assignment (their new one is drawn over it).
   */
  private fun lineState(l: PlayCall.Line) = PlayCall.State(
    team = l.team, screen = PlayCall.Screen.PLAYS, page = 0, pages = 1, depth = 1, sub = 0, subs = 1,
    formation = l.formation, items = listOf(l.call ?: ""), spots = l.spots,
    runs = listOf(l.play?.run == true),
    plays = listOf(l.play?.let { p -> if (l.hot.isEmpty()) p else p.copy(chains = p.chains.mapIndexed { i, c -> if (i in l.hot) emptyList() else c }) }),
    players = l.players, flipped = l.flipped,
    ballZ = l.ballZ, direction = l.direction, ballX = l.ballX, field = l.field,
  )

  /** The line's audibles as a plays page: three cards, each its own formation, calling the audible on its button. */
  fun audibleState(l: PlayCall.Line) = PlayCall.State(
    team = l.team, screen = PlayCall.Screen.PLAYS, page = 0, pages = 1, depth = 1, sub = 0, subs = 1,
    formation = "Audible", items = l.audibles, spots = l.spots,
    runs = l.audiblePlays.map { it?.run == true }, plays = l.audiblePlays, players = l.players,
    cardSpots = l.audibleSpots, cardFormations = l.audibleFormations, audible = true, ballZ = l.ballZ, direction = l.direction, ballX = l.ballX, field = l.field,
  )

  private fun layoutLine(l: PlayCall.Line) {
    if (l == lineShown && selected == lineSelected) return
    lineShown = l
    lineSelected = selected
    val t = ArrayList<Target>()
    val audible = Target("Audible", 0, action = "audible")
    if (!l.defense) {
      val page = PageLayout.line(w, h, rows = 3, cols = 3, keys = 3, fieldAspect = lineAspect(l), strip = stripH)
      lineCard = page.card
      titleTop = page.title.top
      titleBottom = page.title.bottom
      /* the receivers to pick, then the routes and the block for him */
      val receivers = l.spots.orEmpty().filter { it.button != null }.sortedBy { PreSnap.button(it.button!!) }
      val buttons = listOf(PlayCall.Button.A, PlayCall.Button.B, PlayCall.Button.X, PlayCall.Button.Y, PlayCall.Button.L)
      val sel = selected
      val spot = receivers.firstOrNull { it.button == sel }
      /* the stick's left and right as the game sees them: mirrored with the play */
      val x = spot?.let { if (l.flipped) -it.x else it.x } ?: 0
      /* with nobody picked a key presses nothing: it asks for a receiver instead (PICK) */
      val ask = if (sel == null) PICK else null
      val routes = PreSnap.Route.values().map { r ->
        Target(r.label, 0, steps = sel?.let { PreSnap.hotRoute(it, x, r) } ?: emptyList(), action = ask, route = r)
      }
      /* the receiver picked on the card (a tap on him; a drag from him draws his route): his block and eight routes */
      val cells = listOf(Target("Pass block", 0, steps = sel?.let { PreSnap.passBlock(it) } ?: emptyList(), action = ask)) + routes
      cells.take(page.grid.size).forEachIndexed { i, c -> set(c.rect, page.grid[i]); t += c }
      val keys = listOf(audible, Target("Flip play", 0, steps = PreSnap.flipPlay), Target("Flip routes", 0, steps = PreSnap.flipRoutes))
      keys.forEachIndexed { i, k -> set(k.rect, page.keys[i]); t += k }
    } else {
      val page = PageLayout.line(w, h, rows = 3, cols = 4, keys = 1, fieldAspect = lineAspect(l), strip = stripH)
      lineCard = page.card
      titleTop = page.title.top
      titleBottom = page.title.bottom
      /* each row inward before outward, as the backs' Inside, Outside (the owner, Dec 1, 2026) */
      val shifts = listOf(PreSnap.Shift.LEFT, PreSnap.Shift.RIGHT, PreSnap.Shift.PINCH, PreSnap.Shift.SPREAD)
      val rows = listOf(
        shifts.map { s -> Target("Line " + s.label, 0, steps = PreSnap.line(s)) },
        shifts.map { s -> Target("LB " + (if (s == PreSnap.Shift.PINCH) "In" else s.label), 0, steps = PreSnap.linebackers(s)) },
        PreSnap.Cover.values().map { c -> Target("DB " + c.label, 0, steps = PreSnap.backs(c)) },
      ).flatten()
      rows.forEachIndexed { i, c -> set(c.rect, page.grid[i]); t += c }
      set(audible.rect, page.keys[0])
      t += audible
    }
    lineTargets = t
  }

  /** A route key tapped with no receiver picked: the title asks for one and every receiver is ringed, until one is. */
  var asking = false

  /** A hot route sent: [receiver]'s new [route], sent at [at] ([clock]'s ms). */
  data class Hot(val receiver: PlayCall.Button, val route: PreSnap.Route, val at: Long = 0L)

  /**
   * The hot route sent this play, and the drag in progress. It is drawn as
   * asked for until the game holds it (then the game's is drawn), for at
   * most [CONFIRM] ms; after that, not taken (NFL-16). One a play, as the
   * game's: a new one replaces it.
   */
  var hot: Hot? = null

  /** The time, ms, for a sent hot route's wait (the page's clock; a test's own). */
  var clock: () -> Long = { android.os.SystemClock.uptimeMillis() }

  /** A hot route sent for [receiver] now; the ms after which, not held by the game, it is not taken. */
  fun send(receiver: PlayCall.Button, route: PreSnap.Route): Long {
    hot = Hot(receiver, route, clock())
    return CONFIRM
  }

  /** Whether [hot] has had its time and the game holds no such route for its receiver. */
  fun notTaken(l: PlayCall.Line): Boolean {
    val h = hot ?: return false
    return clock() - h.at >= CONFIRM && !taken(l, h)
  }

  private fun taken(l: PlayCall.Line, h: Hot): Boolean =
    l.hot.any { (place, g) -> l.spots?.getOrNull(place)?.button == h.receiver && g.route == h.route }
  var drag: List<Pair<Float, Float>>? = null

  /** The line card's field: the game's art's shape when it is shown. */
  private fun lineAspect(l: PlayCall.Line): Float =
    (lineArt(l)?.bitmap ?: gameField(l.defense, l.ballZ, l.direction)?.takeIf { it.calib != null }?.bitmap)?.let { it.width.toFloat() / it.height }
      ?: Framing.PLAY_FIELD_ASPECT

  /** The game's art of the play called at the line, if play calling showed it. */
  private fun lineArt(l: PlayCall.Line): Art? = art(l.formation, l.call, l.defense)

  /** Where each receiver is drawn on the line card (as [drawField] places him, or the game's art has him), by his button. */
  fun receivers(l: PlayCall.Line): Map<PlayCall.Button, Pair<Float, Float>> {
    layoutLine(l)
    val card = lineCard ?: return emptyMap()
    lineArt(l)?.let { a -> artButtons(a, rect(card.field), l.flipped).takeIf { it.isNotEmpty() }?.let { return it } }
    return l.spots.orEmpty().filter { it.button != null }.associate { p -> p.button!! to spotAt(l, p) }
  }

  /** Where a player is drawn on the line card as [drawField] places him. */
  private fun spotAt(l: PlayCall.Line, p: PlayCall.Spot): Pair<Float, Float> {
    val r = lineCard?.field ?: return 0f to 0f
    val f = Framing.of(r.width, r.height, false, l.defense)
    val seen = f.sprite * 0.5f * 23f / 32f
    val x = if (l.flipped) -p.x else p.x
    return (r.centerX + x * f.sx).coerceIn(r.left + seen, r.right - seen) to
      (r.top + f.lineFromTop - f.up(p.y.toFloat())).coerceIn(r.top + seen, r.bottom - seen)
  }

  /** Every player on the line card: the receivers where they are drawn, the rest where [drawField] places them. */
  private fun players(l: PlayCall.Line): List<Pair<Float, Float>> =
    receivers(l).values.toList() + l.spots.orEmpty().filter { it.button == null }.map { spotAt(l, it) }

  /** The receiver under a touch on the line card, if any. */
  fun receiverAt(l: PlayCall.Line, x: Float, y: Float): PlayCall.Button? {
    if (l.defense) return null
    val reach = (lineCard?.field?.width ?: return null) * 0.07f
    return receivers(l).entries.filter { (_, p) -> Math.hypot((p.first - x).toDouble(), (p.second - y).toDouble()) < reach }
      .minByOrNull { (_, p) -> Math.hypot((p.first - x).toDouble(), (p.second - y).toDouble()) }?.key
  }

  /** His spot across as the stick sees it (mirrored with the play). */
  fun receiverX(l: PlayCall.Line, b: PlayCall.Button): Int =
    l.spots.orEmpty().firstOrNull { it.button == b }?.let { if (l.flipped) -it.x else it.x } ?: 0

  fun hitLine(l: PlayCall.Line, x: Float, y: Float): Target? {
    layoutLine(l)
    return lineTargets.firstOrNull { it.rect.contains(x, y) }
  }

  fun drawLine(c: Canvas, l: PlayCall.Line) {
    layoutLine(l)
    c.drawColor(colours.page)
    fill.color = colours.title
    c.drawRect(0f, titleTop, w, titleBottom, fill)
    fill.color = colours.rule
    c.drawRect(0f, titleBottom, w, titleBottom + PageLayout.EDGE, fill)
    drawStrip(c)
    val title = when {
      l.defense -> "DEFENSIVE ADJUSTMENTS"
      asking && selected == null -> "TAP A RECEIVER"
      notTaken(l) -> "HOT ROUTE NOT TAKEN"
      else -> "HOT ROUTES"
    }
    text(c, title, w / 2f, (titleTop + titleBottom) / 2f, 1.8f, Color.WHITE, w * 0.6f)
    val card = lineCard ?: return
    drawCallCard(c, l, card, live = true)
    for (t in lineTargets) {
      val down = t === pressed
      val picked = t.select != null && t.select == selected
      fill.color = if (down || picked) PRESSED else if (t.select != null) colours.pick else colours.panel
      c.drawRect(t.rect, fill)
      c.drawRect(t.rect, outline)
      val icon = t.select?.let { buttonIcon(it) }
      if (icon != null) {
        val k = minOf(t.rect.height(), t.rect.width()) * 0.8f
        c.drawBitmap(icon, null, RectF(t.rect.centerX() - k / 2f, t.rect.centerY() - k / 2f, t.rect.centerX() + k / 2f, t.rect.centerY() + k / 2f), image)
      } else {
        val dim = t.steps?.isEmpty() == true /* a route with no receiver picked */
        wrapped(c, t.name, t.rect, 1.15f, if (dim) SLATE_TEXT else Color.WHITE)
      }
    }
  }

  /** The call's card as the line page draws it (the game's art or the page's own, the hot routes the game holds, the bar); [live]: also the route being sent or drawn and the pick. */
  private fun drawCallCard(c: Canvas, l: PlayCall.Line, card: PageLayout.Card, live: Boolean) {
    val e = PageLayout.EDGE
    fill.color = Color.BLACK
    c.drawRect(card.box.left - e, card.box.top - e, card.box.right + e, card.box.bottom + e, fill)
    /* the game's art of the play as kept, the new route drawn over it (leaving the old one out is #61); else the page's own, without it */
    val kept = lineArt(l)
    if (kept != null) drawArt(c, kept, rect(card.field), l.flipped) else drawField(c, lineState(l), rect(card.field), 0)
    /* the hot routes called, drawn as the game draws its routes (its line, shadow and arrowhead) in yellow, and a route being drawn */
    val at = receivers(l)
    val f = Framing.of(card.field.width, card.field.height, false, false)
    val field = rect(card.field)
    val lw = field.width() * 0.009f
    /* kept inside the card, its arrowhead with it (a wideout's out ran off the edge) */
    val m = lw * 3f
    fun place(px: Float, py: Float, dx: Float, dy: Float) =
      (px + dx * f.sx).coerceIn(field.left + m, field.right - m) to (py - dy * f.sy).coerceIn(field.top + m, field.bottom - m)
    fun mark(pts: List<Pair<Float, Float>>, label: String, route: Boolean) {
      if (route) {
        c.save()
        c.clipRect(field)
        routeLine(c, pts, lw, HOT_YELLOW)
        c.restore()
      }
      /* its name inside the card, clear of its line and arrow and the players (issue #4) */
      val maxW = field.width() * 0.4f
      val box = RouteLabel.place(
        pts, minOf(width(label, 0.9f), maxW) + 8f, labelHeight(0.9f),
        RouteLabel.Box(field.left, field.top, field.right, field.bottom), listOf(pts), players(l), f.sprite, gap = lw * 2.4f,
      )
      text(c, label, box.centerX, box.centerY, 0.9f, HOT_YELLOW, maxW)
    }
    /* what the game holds: each receiver's hot route as it will run it (its own legs), or his pass block */
    for ((place, g) in l.hot) {
      val spot = l.spots?.getOrNull(place) ?: continue
      val (px, py) = spot.button?.let { at[it] } ?: spotAt(l, spot)
      val side = if (l.flipped) -1f else 1f
      if (g.block || g.legs.isEmpty()) {
        mark(listOf(px to py), if (g.block) "Pass Block" else g.route?.label ?: "", route = false)
        continue
      }
      val legs = PlayArt.route(g.legs, spot.x.toFloat(), spot.y.toFloat())
      val pts = legs.map { (x, y) -> place(px, py, side * (x - spot.x), y - spot.y) }
      mark(pts, g.route?.label ?: "", route = true)
    }
    if (live) {
      /* a route sent and not yet held by the game: as asked for, until it is or its time is up */
      hot?.takeIf { h -> !taken(l, h) && clock() - h.at < CONFIRM }?.let { (b, route) ->
        val (px, py) = at[b] ?: return@let
        val out = if (receiverX(l, b) >= 0) 1f else -1f
        mark(PreSnap.shape(route).map { (x, y) -> place(px, py, out * x, y) }, route.label, route = true)
      }
      drag?.takeIf { it.size > 1 }?.let { d -> routeLine(c, d, lw, HOT_YELLOW, arrow = false) }
      /* the picked receiver ringed; asked for one, all of them */
      val ringed = selected?.let { listOf(it) } ?: if (asking && !l.defense) at.keys.toList() else emptyList()
      for (b in ringed) at[b]?.let { (px, py) ->
        markWhite.strokeWidth = 4f
        markWhite.color = GOLD
        c.drawCircle(px, py, f.sprite * 0.45f, markWhite)
        markWhite.color = Color.WHITE
      }
    }
    run {
      /* the call in effect on the card's bar: maroon for a run, as the game's */
      fill.color = if (!l.defense && l.play?.run == true) MAROON else NAVY
      c.drawRect(rect(card.bar), fill)
      text(c, l.call ?: "", card.bar.centerX, card.bar.centerY, 1.4f, Color.WHITE, card.bar.width - 30f)
    }
  }

  /**
   * The last play (NFL-25): the strip, LAST PLAY, the call's card as the line
   * page had it at the snap (no keys: nothing to press), and its result
   * beside it: the headline, FIRST DOWN in gold, the next down.
   */
  fun drawLastPlay(c: Canvas, l: PlayCall.Line, r: LastPlay.Result) {
    layoutLine(l)
    c.drawColor(colours.page)
    fill.color = colours.title
    c.drawRect(0f, titleTop, w, titleBottom, fill)
    fill.color = colours.rule
    c.drawRect(0f, titleBottom, w, titleBottom + PageLayout.EDGE, fill)
    drawStrip(c)
    text(c, "LAST PLAY", w / 2f, (titleTop + titleBottom) / 2f, 1.8f, Color.WHITE, w * 0.6f)
    val card = lineCard ?: return
    drawCallCard(c, l, card, live = false)
    val box = RectF(card.box.right + PageLayout.GAP * 1.5f, card.box.top, w - PageLayout.GAP, card.box.bottom)
    fill.color = colours.panel
    c.drawRect(box, fill)
    c.drawRect(box, outline)
    val pad = PageLayout.GAP
    val third = box.height() / 3f
    /* the result in its parts, a line each, centred (the owner, Dec 1, 2026) */
    val head = RectF(box.left + pad, box.top + pad, box.right - pad, box.top + third * 1.4f)
    val lh = labelHeight(1.6f) * 0.95f
    var y = head.centerY() - lh * (r.lines.size - 1) / 2f
    for ((i, l) in r.lines.withIndex()) {
      text(c, l, head.centerX(), y, 1.6f, if (i in r.gold) GOLD else Color.WHITE, head.width())
      y += lh
    }
    /* the kicker under it, in the gold the game's strip names players in */
    r.player?.let { text(c, it, head.centerX(), y + lh * 0.15f, 1.2f, GOLD, head.width()) }
    if (r.firstDown) text(c, "FIRST DOWN", box.centerX(), box.top + third * 1.8f, 1.3f, GOLD, box.width() - 2f * pad)
    r.next?.let { wrapped(c, it, RectF(box.left + pad, box.top + third * 2.1f, box.right - pad, box.bottom - pad), 1.2f, Color.WHITE) }
  }

  /** The page's number and the count, as the title band shows them: "PAGE 1/12". */
  fun pageText(s: PlayCall.State): String = "PAGE %d/%d".format(s.page + 1, s.pages)

  private fun drawCard(c: Canvas, s: PlayCall.State, t: Target, down: Boolean) {
    val r = t.rect
    val parts = t.parts ?: return
    val e = PageLayout.EDGE
    /* black round the card and between its parts, as the game's */
    fill.color = Color.BLACK
    c.drawRect(r.left - e, r.top - e, r.right + e, r.bottom + e, fill)
    /* the key player strip: the game's slate band, the play's key player in it in the game's gold ("Dillon 28") */
    parts.strip?.let {
      val band = rect(it)
      fill.color = SLATE
      c.drawRect(band, fill)
      val i = targets.filter { t -> t.card }.indexOf(t)
      val who = if (s.screen == PlayCall.Screen.PLAYS) s.keyPlayer(i) else null
      if (who != null) text(c, "%s  %d".format(who.name, who.number), band.centerX(), band.centerY(), band.height() / 50f, GOLD, band.width() - 24f)
    }
    val field = rect(parts.field)
    val cell = if (cellsShown) cells.getOrNull(targets.filter { it.card }.indexOf(t)) else null
    val game = panel
    val i = targets.filter { it.card }.indexOf(t)
    val kept = if (cell == null && s.screen == PlayCall.Screen.PLAYS)
      art(s.cardFormations?.getOrNull(i) ?: s.formation, s.items.getOrNull(i), s.spots?.all { it.y >= 0 } ?: (s.team == 1)) else null
    when {
      cell != null && game != null -> drawCell(c, game, cell, field)
      kept != null -> drawArt(c, kept, field, s.flipped)
      expectGame && s.screen == PlayCall.Screen.PLAYS -> {
        fill.color = Color.BLACK
        c.drawRect(field, fill)
      }
      else -> drawField(c, s, field, targets.filter { it.card }.indexOf(t))
    }
    /* a package's personnel, as the game shows it: TE, RB and WR with their counts */
    s.personnel?.getOrNull(targets.filter { it.card }.indexOf(t))?.let { n ->
      val labels = listOf("TE", "RB", "WR")
      val colW = field.width() / 3f
      for (i in 0 until 3) {
        val cx = field.left + colW * (i + 0.5f)
        text(c, labels[i], cx, field.top + field.height() * 0.35f, 1.4f, Color.WHITE, colW)
        text(c, n[i].toString(), cx, field.top + field.height() * 0.62f, 2.6f, Color.WHITE, colW)
      }
    }
    val label = rect(parts.bar)
    /* a play's bar as the game's: maroon for a run, navy for a pass (and the defense's calls); formations' and packages' in the scheme's (NFL-24) */
    val run = s.runs?.getOrNull(targets.filter { it.card }.indexOf(t)) == true
    fill.color = when {
      down -> PRESSED
      s.screen != PlayCall.Screen.PLAYS -> colours.band
      run -> MAROON
      else -> NAVY
    }
    c.drawRect(label, fill)
    if (s.screen == PlayCall.Screen.FORMATIONS) {
      val nameY = if (s.subs > 1) label.top + 44f else label.centerY() - 4f
      text(c, t.name, label.centerX(), nameY, 1.6f, Color.WHITE, label.width() - 40f)
      /* the formations of this page, a pip each, as the game's pips */
      if (s.subs > 1) pips(c, s.sub, s.subs, label.centerX(), label.bottom - 28f, 26f, alignRight = false)
    } else {
      val orb = minOf(label.height() * 0.5f, 104f)
      val icon = GameArt.icons?.get(
        when (t.buttons) {
          Pad.X -> GameArt.Icon.X
          Pad.A -> GameArt.Icon.A
          Pad.B -> GameArt.Icon.B
          else -> GameArt.Icon.Y
        }
      )
      val ob = RectF(label.left + 12f, label.centerY() - orb / 2f, label.left + 12f + orb, label.centerY() + orb / 2f)
      if (icon != null) c.drawBitmap(icon, null, ob, image) else {
        fill.color = when (t.buttons) {
          Pad.X -> Color.rgb(0x20, 0x5C, 0xD8)
          Pad.A -> Color.rgb(0x2C, 0xA8, 0x34)
          else -> Color.rgb(0xD0, 0x20, 0x20)
        }
        c.drawCircle(ob.centerX(), ob.centerY(), orb / 2f - 6f, fill)
      }
      val area = RectF(ob.right + 6f, label.top, label.right - 8f, label.bottom)
      wrapped(c, t.name, area, 1.6f, Color.WHITE)
    }
  }

  /** n pips, the current one lit; centred on cx (or ending at cx), on the line cy. */
  private fun pips(c: Canvas, current: Int, n: Int, cx: Float, cy: Float, size: Float, alignRight: Boolean) {
    val gap = size * 0.45f
    val total = n * size + (n - 1) * gap
    var x = if (alignRight) cx - total else cx - total / 2f
    for (i in 0 until n) {
      val r = RectF(x, cy - size / 2f, x + size, cy + size / 2f)
      fill.color = if (i == current) Color.WHITE else SLATE
      c.drawRect(r, fill)
      c.drawRect(r, pipEdge)
      x += size + gap
    }
  }

  private fun buttonIcon(b: PlayCall.Button): Bitmap? = GameArt.icons?.get(
    when (b) {
      PlayCall.Button.A -> GameArt.Icon.A
      PlayCall.Button.B -> GameArt.Icon.B
      PlayCall.Button.X -> GameArt.Icon.X
      PlayCall.Button.Y -> GameArt.Icon.Y
      PlayCall.Button.L -> GameArt.Icon.L
    }
  )

  /* the players, drawn as the game's markers are, crisp at any size */

  private val markEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = Color.BLACK
    style = Paint.Style.STROKE
    strokeCap = Paint.Cap.ROUND
  }
  private val markWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = Color.WHITE
    style = Paint.Style.STROKE
    strokeCap = Paint.Cap.ROUND
  }
  private val ringInside = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(0xA0, 0x10, 0x18, 0x08) }

  /** A back, a receiver, the quarterback: a white ring, a see-through dark inside (room for his number). */
  private fun drawRing(c: Canvas, x: Float, y: Float, r: Float) {
    c.drawCircle(x, y, r, ringInside)
    markEdge.strokeWidth = r * 0.42f
    c.drawCircle(x, y, r * 0.86f, markEdge)
    markWhite.strokeWidth = r * 0.22f
    c.drawCircle(x, y, r * 0.86f, markWhite)
  }

  /** The game's play art's lineman or quarterback: a grey box (87, 87, 87), its black edge shared with the next. */
  private fun drawGreyBox(c: Canvas, r: RectF) {
    fill.color = BOX
    c.drawRect(r, fill)
    markEdge.strokeWidth = r.width() * 0.16f
    markEdge.strokeCap = Paint.Cap.SQUARE
    c.drawRect(r, markEdge)
    markEdge.strokeCap = Paint.Cap.ROUND
  }

  /** An offensive lineman: a white square with a black edge. */
  private fun drawBlock(c: Canvas, x: Float, y: Float, half: Float) {
    fill.color = Color.WHITE
    val r = RectF(x - half, y - half, x + half, y + half)
    c.drawRoundRect(r, half * 0.2f, half * 0.2f, fill)
    markEdge.strokeWidth = half * 0.28f
    c.drawRoundRect(r, half * 0.2f, half * 0.2f, markEdge)
  }

  /** A defender: a bold white x with a black edge. */
  private fun drawCross(c: Canvas, x: Float, y: Float, half: Float) {
    for ((paint, w) in listOf(markEdge to half * 0.75f, markWhite to half * 0.42f)) {
      paint.strokeWidth = w
      c.drawLine(x - half, y - half, x + half, y + half, paint)
      c.drawLine(x - half, y + half, x + half, y - half, paint)
    }
  }

  /** Kept art in a field (mirrored when the play's flip has changed since), the page's buttons on it. */
  private fun drawArt(c: Canvas, art: Art, field: RectF, flipped: Boolean) {
    val whole = Split.Rect(0, 0, art.bitmap.width, art.bitmap.height)
    if (flipped == art.flipped) {
      drawCell(c, art.bitmap, whole, field, art.marks)
      return
    }
    c.save()
    c.scale(-1f, 1f, field.centerX(), field.centerY())
    val mirrored = art.marks.map { it.copy(at = it.at.copy(x = art.bitmap.width - it.at.x - it.at.w)) }
    drawCell(c, art.bitmap, whole, field, emptyList())
    c.restore()
    drawButtons(c, mirrored, whole, field)
  }

  /** Where a cell lands in a field: its shape kept, centred. */
  private fun cellDst(cell: Split.Rect, field: RectF): RectF {
    val k = minOf(field.width() / cell.w, field.height() / cell.h)
    val w = cell.w * k
    val h = cell.h * k
    return RectF(field.centerX() - w / 2f, field.centerY() - h / 2f, field.centerX() + w / 2f, field.centerY() + h / 2f)
  }

  /** The page's own buttons where the game's were in a cell (its sprites from the disc, a little larger). */
  private fun drawButtons(c: Canvas, marks: List<Split.Mark>, cell: Split.Rect, field: RectF) {
    val dst = cellDst(cell, field)
    val k = dst.width() / cell.w
    for (m in marks) {
      val mx = m.at.x + m.at.w / 2f
      val my = m.at.y + m.at.h / 2f
      if (mx < cell.x || my < cell.y || mx >= cell.x + cell.w || my >= cell.y + cell.h) continue
      val icon = m.button?.let { buttonIcon(it) } ?: continue
      val cx = dst.left + (mx - cell.x) * k
      val cy = dst.top + (my - cell.y) * k
      val r = m.at.w * k * BUTTON_SCALE / 2f
      c.drawBitmap(icon, null, RectF(cx - r, cy - r, cx + r, cy + r), image)
    }
  }

  /** Where each button's player is in a field showing kept art (the game's own places), mirrored with the flip. */
  fun artButtons(art: Art, field: RectF, flipped: Boolean): Map<PlayCall.Button, Pair<Float, Float>> {
    val whole = Split.Rect(0, 0, art.bitmap.width, art.bitmap.height)
    val dst = cellDst(whole, field)
    val k = dst.width() / whole.w
    return art.marks.filter { it.button != null }.associate { m ->
      val mx = m.at.x + m.at.w / 2f
      val x = if (flipped == art.flipped) mx else art.bitmap.width - mx
      m.button!! to (dst.left + x * k to dst.top + (m.at.y + m.at.h / 2f) * k)
    }
  }

  /** A card's art as the game drew it: its cell of the panel, in the card's field, its shape kept (black round it). */
  private fun drawCell(c: Canvas, game: Bitmap, cell: Split.Rect, field: RectF, marks: List<Split.Mark> = this.marks) {
    fill.color = Color.BLACK
    c.drawRect(field, fill)
    val k = minOf(field.width() / cell.w, field.height() / cell.h)
    val w = cell.w * k
    val h = cell.h * k
    val dst = RectF(field.centerX() - w / 2f, field.centerY() - h / 2f, field.centerX() + w / 2f, field.centerY() + h / 2f)
    c.drawBitmap(game, android.graphics.Rect(cell.x, cell.y, cell.x + cell.w, cell.y + cell.h), dst, image)
    drawButtons(c, marks, cell, field)
  }

  /** The game's panel as it is in its frame, its cards the targets; the page's own keys round it. */
  private fun drawPanel(c: Canvas) {
    val game = panel ?: return
    val cards = targets.filter { it.card }
    if (cards.isNotEmpty()) {
      val r = RectF(cards.first().rect.left, cards.first().rect.top, cards.last().rect.right, cards.first().rect.bottom)
      fill.color = Color.BLACK
      c.drawRect(r.left - PageLayout.EDGE, r.top - PageLayout.EDGE, r.right + PageLayout.EDGE, r.bottom + PageLayout.EDGE, fill)
      c.drawBitmap(game, null, r, image)
      pressed?.takeIf { it.card }?.let {
        fill.color = PANEL_PRESSED
        c.drawRect(it.rect, fill)
      }
    }
    for (t in targets) if (!t.card) drawKey(c, t, t === pressed)
  }

  private fun drawKey(c: Canvas, t: Target, down: Boolean) {
    fill.color = if (down) PRESSED else colours.panel
    c.drawRect(t.rect, fill)
    c.drawRect(t.rect, outline)
    val scale = if (t.name.length <= 1) 2.2f else 1.7f
    text(c, t.name, t.rect.centerX(), t.rect.centerY(), scale, Color.WHITE, t.rect.width() - 20f)
  }

  /**
   * A formation as the game's play art frames it: the ball in the middle,
   * about 10 yards ahead of the line and the backfield behind (the defense's
   * deep men ahead of it), yard lines every 5 yards, hash marks every yard,
   * depth drawn closer than width; players past the card's sides drawn at its
   * edge, as the game does.
   */
  private fun drawField(c: Canvas, s: PlayCall.State, r: RectF, card: Int) {
    c.save()
    c.clipRect(r)
    val spots = s.cardSpots?.getOrNull(card) ?: s.spots
    val defense = spots != null && spots.all { it.y >= 0 }
    /* the window of yards and the scales: [Framing] (rule NFL-7) */
    val gf = if (s.screen == PlayCall.Screen.PLAYS) gameField(defense, s.ballZ, s.direction)?.takeIf { it.calib != null } else null
    val f: Framing
    val ox: Float
    val oy: Float
    if (gf != null) {
      val cal = gf.calib!!
      /* the game's own field for this down, the page's art placed as the game places it */
      val whole = Split.Rect(0, 0, gf.bitmap.width, gf.bitmap.height)
      val dst = cellDst(whole, r)
      val k = dst.width() / whole.w
      fill.color = Color.BLACK
      c.drawRect(r, fill)
      c.drawBitmap(gf.bitmap, null, dst, image)
      ox = dst.left + cal.ox * k
      oy = dst.top + cal.oy * k
      f = Framing(cal.sx * k, cal.sy * k, oy - r.top, cal.sprite * k)
    } else {
      val widest = spots?.maxOfOrNull { kotlin.math.abs(it.x).toFloat() }
      f = Framing.of(r.width(), r.height(), s.screen == PlayCall.Screen.FORMATIONS, defense, widest)
      ox = r.centerX()
      oy = r.top + f.lineFromTop
      drawTurf(c, r, f, ox, oy, s.ballZ, s.direction, s.field, s.ballX)
    }
    if (spots != null) {
      val play = if (s.screen == PlayCall.Screen.PLAYS) s.plays?.getOrNull(card) else null
      /* a flipped play: its art and its players mirrored across, as the game draws it */
      val art = play?.let { PlayArt.of(spots, it, defense) }?.let { if (s.flipped) it.mirrored() else it }
      if (art != null) drawArt(c, r, f, art, ox, oy)
      drawPlayers(c, s, r, f, if (s.flipped) spots.map { it.copy(x = -it.x) } else spots, defense, ox, oy, card)
    }
    c.restore()
  }

  /**
   * The stadium's turf as the game shows it under its play art, at the
   * turf's own scale ([Framing]): mowing bands 5 yards deep in its two
   * greens, the light one centred on the line of scrimmage; grey yard lines
   * every 5 yards (one on the line); grey hash marks every yard; the end
   * zones in the game's own art for this game's field ([EndZones]), once read.
   */
  private val turfPaint = Paint(Paint.FILTER_BITMAP_FLAG)

  /**
   * The game's lighting on the turf ([Lighting]): the page's own field (its
   * turf, numbers, logo, end zones) scaled by it; null: as the textures are.
   */
  var turfTint: FloatArray? = null
    set(v) {
      field = v
      val f = v?.let { Lighting.filter(it) }
      turfPaint.colorFilter = f
      endZoneArt.colorFilter = f
    }

  /**
   * The yard numbers (10 to 50 to 10) on both sides of the field, each two
   * digits straddling its yard line, read from the nearer sideline: on the
   * card's right their tops face left and they read up the card; on its left
   * the other way round.
   */
  private fun drawNumbers(c: Canvas, r: RectF, nums: Bitmap, ox: Float, f: Framing, yAt: (Float) -> Float) {
    val high = EndZones.NUMBER_HIGH * f.turfX                   /* across the card */
    val centre = EndZones.NUMBER_CENTRE * f.turfX
    for (k in -4..4) {
      val label = 50 - kotlin.math.abs(k) * 10
      val y = yAt(k * 10f * YARD)
      val digits = listOf(label / 10, 0)
      for (side in intArrayOf(1, -1)) {
        val cx = ox + side * centre
        if (cx + high < r.left || cx - high > r.right) continue
        /* along the card each digit's width (its texels' shape at its height), the two either side of the line */
        var along = 0f
        val widths = digits.mapIndexed { i, d ->
          val g = EndZones.DIGIT.getValue(d)
          val w = (if (d == 0 && i == 1) 2 * g.width() else g.width()) * EndZones.NUMBER_HIGH / g.height() * EndZones.DEEP * f.turfY
          along += w
          w
        }
        val gap = EndZones.NUMBER_GAP * f.turfY
        if (y + along + gap < r.top || y - along - gap > r.bottom) continue
        c.save()
        c.translate(cx, y)
        /* right side: reading up the card, tops to the left (-90); left side: down the card, tops right (+90) */
        c.rotate(if (side > 0) -90f else 90f)
        /* now x runs along the reading direction, y down the glyph; the line at x 0 */
        var x = -(widths[0] + gap / 2f)
        for ((i, d) in digits.withIndex()) {
          val g = EndZones.DIGIT.getValue(d)
          val w = widths[i]
          if (d == 0) {
            val half = w / 2f
            c.drawBitmap(nums, g, RectF(x, -high / 2f, x + half, high / 2f), endZoneArt)
            c.save()
            c.scale(-1f, 1f, x + half * 1.5f, 0f)
            c.drawBitmap(nums, g, RectF(x + half, -high / 2f, x + w, high / 2f), endZoneArt)
            c.restore()
          } else {
            c.drawBitmap(nums, g, RectF(x, -high / 2f, x + w, high / 2f), endZoneArt)
          }
          x += w + gap
        }
        c.restore()
      }
    }
  }

  private fun drawTurf(
    c: Canvas, r: RectF, f: Framing, ballOx: Float, oy: Float, ballZ: Float?, dir: Int, field: EndZones.Field?, ballX: Float? = null,
  ) {
    /* the field's middle across: the ball sits on its hash, the middle off to the side (the offense's way turns it) */
    val ox = ballOx + (ballX ?: 0f) * dir * f.turfX
    /* the field along z (cm from midfield) at a height on the card: up the card is the way the offense goes */
    val z0 = ballZ ?: 0f
    fun zAt(y: Float) = z0 + dir * (oy - y) / f.turfY
    fun yAt(z: Float) = oy - (z - z0) * dir * f.turfY
    val five = 5f * YARD
    val goal = 50f * YARD
    val zTop = zAt(r.top)
    val zBottom = zAt(r.bottom)
    val art = if (ballZ != null) field?.let { GameArt.endZones(it) } else null
    val turf = art?.turf
    if (turf != null) {
      /* the stadium's own turf texture, a texel 7 cm */
      val shader = android.graphics.BitmapShader(turf, android.graphics.Shader.TileMode.REPEAT, android.graphics.Shader.TileMode.REPEAT)
      shader.setLocalMatrix(android.graphics.Matrix().apply { setScale(7f * f.turfX, 7f * f.turfY); postTranslate(ox, oy) })
      turfPaint.shader = shader
      c.drawRect(r, turfPaint)
    } else {
      /* mowing bands on the field's own 5-yard lines (light and dark by the line's number); the end zones darker */
      var k = Math.floor((minOf(zTop, zBottom) / five).toDouble()).toInt()
      while (k * five < maxOf(zTop, zBottom)) {
        val a = yAt(k * five)
        val b = yAt((k + 1) * five)
        val inEnd = kotlin.math.abs((k + 0.5f) * five) > goal
        fill.color = if (inEnd) TURF_END else if (Math.floorMod(k, 2) == 0) TURF_LIGHT else TURF_DARK
        c.drawRect(r.left, maxOf(minOf(a, b), r.top), r.right, minOf(maxOf(a, b), r.bottom), fill)
        k++
      }
    }
    /* the midfield logo, centred on the 50 */
    art?.logo?.let { logo ->
      val y = yAt(0f)
      val hx = EndZones.LOGO / 2f * f.turfX
      val hy = EndZones.LOGO / 2f * EndZones.DEEP * f.turfY
      if (y + hy > r.top && y - hy < r.bottom) {
        /* read from the sideline, as the game paints it: turned a quarter (its top to the card's left, the offense going -z) */
        c.save()
        c.translate(ox, y)
        c.rotate(90f * dir)
        c.scale(hy / hx, hx / hy) /* the quarter turn keeps the squash along the field */
        c.drawBitmap(logo, null, RectF(-hx, -hy, hx, hy), endZoneArt)
        c.restore()
      }
    }
    /* the yard numbers along both sidelines, read from their sideline (tops toward the middle) */
    art?.numbers?.let { nums -> drawNumbers(c, r, nums, ox, f, ::yAt) }
    /* the end zones' own art, as the stadium (or each team) paints them ([EndZones]) */
    if (art != null) for (south in booleanArrayOf(false, true)) {
      val box = EndZones.box(south, ox, f.turfX, ::yAt)
      if (box.bottom <= r.top || box.top >= r.bottom) continue
      c.save()
      if (!box.upright) c.rotate(180f, (box.left + box.right) / 2f, (box.top + box.bottom) / 2f)
      c.drawBitmap(if (south) art.south else art.north, null, RectF(box.left, box.top, box.right, box.bottom), endZoneArt)
      c.restore()
    }
    turfLine.strokeWidth = maxOf(1.5f, r.width() * 0.005f)
    val tick = r.width() * 0.012f
    var yd = Math.floor((minOf(zTop, zBottom) / YARD).toDouble()).toInt()
    while (yd * YARD <= maxOf(zTop, zBottom)) {
      val z = yd * YARD
      val y = yAt(z)
      val onField = kotlin.math.abs(z) <= goal + 1f
      if (yd % 5 == 0 && onField) {
        /* the lines every 5 yards as the game's turf shows them; the goal lines bright */
        turfLine.color = if (kotlin.math.abs(z) > goal - 1f) Color.WHITE else TURF_LINE
        c.drawLine(r.left, y, r.right, y, turfLine)
        turfLine.color = TURF_LINE
      } else if (onField) {
        for (hx in floatArrayOf(-0.5f, 0.5f)) {
          val x = ox + hx * Framing.HASH_APART * f.turfX
          c.drawLine(x - tick, y, x + tick, y, turfLine)
        }
      }
      yd++
    }
  }

  private val turfLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TURF_LINE }
  private val endZoneArt = Paint(Paint.FILTER_BITMAP_FLAG)

  private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeCap = Paint.Cap.ROUND
    strokeJoin = Paint.Join.ROUND
  }
  private val head = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
  private val zoneFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ZONE }
  private val zoneEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = ZONE_EDGE
    style = Paint.Style.STROKE
  }

  /** A route as the game's art draws one: its dark shadow, the line, an arrowhead at its end. */
  private fun routeLine(c: Canvas, pts: List<Pair<Float, Float>>, w: Float, colour: Int, arrow: Boolean = true) {
    if (pts.size < 2) return
    for (pass in 0 until 2) {
      val shadow = pass == 0
      val d = if (shadow) w * 0.6f else 0f
      val ink = if (shadow) SHADOW else colour
      stroke.color = ink
      stroke.strokeWidth = w
      val path = android.graphics.Path()
      path.moveTo(pts[0].first + d, pts[0].second + d)
      for (i in 1 until pts.size) path.lineTo(pts[i].first + d, pts[i].second + d)
      c.drawPath(path, stroke)
      if (!arrow) continue
      val (ex, ey) = pts.last()
      val (bx, by) = pts[pts.size - 2]
      val len = Math.hypot((ex - bx).toDouble(), (ey - by).toDouble()).toFloat()
      if (len < 0.5f) continue
      val ux = (ex - bx) / len
      val uy = (ey - by) / len
      val a = w * 2.6f
      val hw = w * 1.6f
      head.color = ink
      val tri = android.graphics.Path()
      tri.moveTo(ex + ux * a * 0.6f + d, ey + uy * a * 0.6f + d)
      tri.lineTo(ex - ux * a * 0.4f - uy * hw + d, ey - uy * a * 0.4f + ux * hw + d)
      tri.lineTo(ex - ux * a * 0.4f + uy * hw + d, ey - uy * a * 0.4f - ux * hw + d)
      tri.close()
      c.drawPath(tri, head)
    }
  }

  /** A play's art ([PlayArt]) under its players: zones, then lines with their arrows and bars, each with the game's dark shadow. */
  private fun drawArt(c: Canvas, r: RectF, f: Framing, art: PlayArt.Art, ox: Float, oy: Float) {
    fun px(x: Float) = ox + x * f.sx
    fun py(y: Float) = oy - f.up(y)
    val w = r.width() * 0.009f
    zoneEdge.strokeWidth = w * 0.8f
    for (z in art.zones) {
      /* the game's zones: ovals 0.72 as tall as wide */
      val cy = py(z.y)
      val k = z.rx * f.sx * 0.72f
      val o = RectF(px(z.x) - z.rx * f.sx, cy - k, px(z.x) + z.rx * f.sx, cy + k)
      c.drawOval(o, zoneFill)
      c.drawOval(o, zoneEdge)
    }
    for (pass in 0 until 2) for (st in art.strokes) {
      val pts = st.points.map { (x, y) -> px(x) to py(y) }
      if (pts.size < 2) continue
      val shadow = pass == 0
      val d = if (shadow) w * 0.6f else 0f
      val colour = if (shadow) SHADOW else when (st.ink) {
        PlayArt.Ink.WHITE -> Color.WHITE
        PlayArt.Ink.RED -> ROUTE_RED
        PlayArt.Ink.GREY -> BLOCK_GREY
      }
      stroke.color = colour
      stroke.strokeWidth = w
      val path = android.graphics.Path()
      path.moveTo(pts[0].first + d, pts[0].second + d)
      for (i in 1 until pts.size) path.lineTo(pts[i].first + d, pts[i].second + d)
      c.drawPath(path, stroke)
      val (ex, ey) = pts.last()
      val (bx, by) = pts[pts.size - 2]
      val len = Math.hypot((ex - bx).toDouble(), (ey - by).toDouble()).toFloat()
      if (len < 0.5f) continue
      val ux = (ex - bx) / len
      val uy = (ey - by) / len
      if (st.arrow) {
        val a = w * 2.6f
        val hw = w * 1.6f
        head.color = colour
        val tri = android.graphics.Path()
        tri.moveTo(ex + ux * a * 0.6f + d, ey + uy * a * 0.6f + d)
        tri.lineTo(ex - ux * a * 0.4f - uy * hw + d, ey - uy * a * 0.4f + ux * hw + d)
        tri.lineTo(ex - ux * a * 0.4f + uy * hw + d, ey - uy * a * 0.4f - ux * hw + d)
        tri.close()
        c.drawPath(tri, head)
      }
      if (st.bar) {
        val hw = w * 2.2f
        c.drawLine(ex - uy * hw + d, ey + ux * hw + d, ex + uy * hw + d, ey - ux * hw + d, stroke)
      }
    }
  }

  /**
   * The players as the game's art draws them ([Framing]): on plays, the
   * receivers as their buttons' orbs, the defense as x's, others as white
   * squares, each sprite its whole playcall_icons cell at the game's size,
   * and the offense's line and quarterback as grey boxes at the players'
   * scale; on the formation card, everyone a ring (the number inside, to
   * come). Players past the card's sides at its edge, as the game's.
   */
  private fun drawPlayers(
    c: Canvas, s: PlayCall.State, r: RectF, f: Framing, spots: List<PlayCall.Spot>, defense: Boolean, ox: Float, oy: Float, card: Int,
  ) {
    val plays = s.screen == PlayCall.Screen.PLAYS
    val icons = GameArt.icons
    val boxHalf = f.unit * 0.5f
    val cellHalf = f.sprite * 0.5f
    /* a run's card has no buttons: its players white squares, as the game's */
    val run = plays && s.runs?.getOrNull(card) == true
    for ((place, p) in spots.withIndex()) {
      val orb = if (plays && !run) p.button?.let { buttonIcon(it) } else null
      val box = plays && !defense && orb == null && (p.slot in 1..5 || p.slot == 0)
      val icon = when {
        box -> null
        orb != null -> null
        plays && defense -> GameArt.Icon.CROSS
        plays -> GameArt.Icon.SQUARE
        else -> GameArt.Icon.RING
      }
      /* how far the marker shows round its centre (a sprite's cell is mostly clear) */
      val seen = when {
        box -> boxHalf
        orb != null -> cellHalf * 23f / 32f
        icon == GameArt.Icon.CROSS -> cellHalf * 12f / 32f
        icon == GameArt.Icon.SQUARE -> cellHalf * 10f / 32f
        plays -> cellHalf
        else -> f.ringRadius
      }
      /* on plays the players on the line are centred on it, as the game's; on the formation card they touch it from their side */
      val onLine = if (plays) 0f else (if (defense) -seen else seen)
      val px = (ox + p.x * f.sx).coerceIn(r.left + seen, r.right - seen)
      /* the quarterback under center: his box right under the center's, as the game draws it (not in the gun) */
      val y = if (box && p.slot == 0 && p.y > -300) oy + 2f * boxHalf else oy - f.up(p.y.toFloat()) + onLine
      val py = y.coerceIn(r.top + seen, r.bottom - seen)
      when {
        box -> drawGreyBox(c, RectF(px - boxHalf, py - boxHalf, px + boxHalf, py + boxHalf))
        orb != null -> c.drawBitmap(orb, null, RectF(px - cellHalf, py - cellHalf, px + cellHalf, py + cellHalf), image)
        plays -> {
          val bmp = icons?.get(icon!!)
          if (bmp != null) c.drawBitmap(bmp, null, RectF(px - cellHalf, py - cellHalf, px + cellHalf, py + cellHalf), image)
          else if (defense) drawCross(c, px, py, seen) else drawBlock(c, px, py, seen)
        }
        else -> {
          c.drawCircle(px, py, seen * 0.9f, ringInside)
          icons?.get(GameArt.Icon.RING)?.let { c.drawBitmap(it, RING_BOX, RectF(px - seen, py - seen, px + seen, py + seen), image) }
            ?: drawRing(c, px, py, seen)
          /* his jersey number inside, as the game's formation screen */
          s.players?.getOrNull(place)?.let { text(c, it.number.toString(), px, py, seen / 22f, Color.WHITE, seen * 1.5f) }
        }
      }
    }
  }

  /* lettering: the game's font8 at scale (1: its own pixels), else Android's at the same size */

  private fun width(s: String, scale: Float): Float {
    GameArt.font?.let { return it.width(s, scale) }
    fallback.textSize = 22f * scale
    return fallback.measureText(s)
  }

  /** A line of lettering's height at scale. */
  private fun labelHeight(scale: Float): Float = GameArt.font?.let { it.line * scale } ?: (22f * scale)

  /** s centred on (cx, cy), shrunk to fit max. */
  private fun text(c: Canvas, s: String, cx: Float, cy: Float, scale: Float, colour: Int, max: Float) {
    var k = scale
    val wd = width(s, k)
    if (wd > max) k *= max / wd
    val f = GameArt.font
    if (f != null) {
      ink.color = colour
      f.draw(c, s, cx - f.width(s, k) / 2f, cy - f.line * k * 0.5f, k, ink)
    } else {
      fallback.color = colour
      fallback.textSize = 22f * k
      c.drawText(s, cx - fallback.measureText(s) / 2f, cy + fallback.textSize * 0.35f, fallback)
    }
  }

  /** s in r, centred, wrapped at spaces into lines that fit (two at most, shrunk if need be). */
  private fun wrapped(c: Canvas, s: String, r: RectF, scale: Float, colour: Int) {
    val max = r.width() - 12f
    val lines = ArrayList<String>()
    var cur = ""
    for (word in s.split(' ')) {
      val next = if (cur.isEmpty()) word else "$cur $word"
      if (cur.isNotEmpty() && width(next, scale) > max) {
        lines += cur
        cur = word
      } else cur = next
    }
    if (cur.isNotEmpty()) lines += cur
    if (lines.size > 2) {
      lines[1] = lines.drop(1).joinToString(" ")
      while (lines.size > 2) lines.removeAt(2)
    }
    val lh = (GameArt.font?.line?.toFloat() ?: 28f) * scale * 0.95f
    var y = r.centerY() - lh * (lines.size - 1) / 2f
    for (l in lines) {
      text(c, l, r.centerX(), y, scale, colour, max)
      y += lh
    }
  }
}
