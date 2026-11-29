package com.rfandango.haku_x.ds.nfl2k5

/**
 * Where the play-call split (the GPU's: hw/xbox/hle/ds_split.h) finds things
 * in NFL 2K5's frame, and what the top screen keeps. The frame is 720 x 480,
 * its picture the 640 x 448 at (40, 16) the Duo shows. Two layouts:
 *
 * - Practice: the 3D view fills the frame; the defense's panel across its
 *   top, the offense's along its bottom (from the PC's frames, FINDINGS.md
 *   session 9). The top screen: the frame before its overlay.
 * - A game: the game draws its 3D view in a window at the top right beside
 *   its LAST PLAY box, the score bar along the top, the panel along the
 *   bottom (from the Duo's top screen, Nov 28, 2026). The owner's choice:
 *   the top screen shows the window scaled up to the whole picture with the
 *   score bar over it where it was; LAST PLAY goes; the panel goes to the
 *   bottom screen.
 */
object Split {
  data class Rect(val x: Int, val y: Int, val w: Int, val h: Int) {
    val aspect: Float get() = w.toFloat() / h
  }

  data class Layout(
    val name: String,
    val panel: Rect,
    /** the game's 3D window and where it goes on top (null: the frame as it is) */
    val window: Rect? = null,
    val to: Rect? = null,
    /** the finished frame's pieces put back on top (the score bar) */
    val keep: List<Rect> = emptyList(),
  ) {
    /** The 20 ints the core takes (DsNative.nativeSplit). */
    fun ints(): IntArray {
      val none = Rect(0, 0, 0, 0)
      return listOf(panel, window ?: none, to ?: none, keep.getOrNull(0) ?: none, keep.getOrNull(1) ?: none)
        .flatMap { listOf(it.x, it.y, it.w, it.h) }.toIntArray()
    }
  }

  /**
   * A player's marker on a card, where the game drew it (the panel bitmap's
   * pixels): [button] for the five the GPU left out (the page draws its
   * own), null for the line's boxes, the defenders' X's and the rings (the
   * game's own, left in). In the order of the players' places.
   */
  data class Mark(val button: PlayCall.Button?, val at: Rect, val cell: Int = button?.ordinal ?: 5)

  /** The marks ([DsNative.nativeMarks]: the sheet's cell, x y w h, frame pixels) inside the panel, in its bitmap's pixels. */
  fun marksIn(marks: IntArray?, panel: Rect, w: Int, h: Int): List<Mark> {
    if (marks == null || panel.w <= 0 || panel.h <= 0) return emptyList()
    val kx = w.toFloat() / panel.w
    val ky = h.toFloat() / panel.h
    val buttons = listOf(PlayCall.Button.A, PlayCall.Button.B, PlayCall.Button.X, PlayCall.Button.Y, PlayCall.Button.L)
    return (0 until marks.size / 5).mapNotNull { i ->
      val cell = marks[5 * i]
      if (cell !in 0..7) return@mapNotNull null
      val b = buttons.getOrNull(cell)
      val r = Rect(marks[5 * i + 1], marks[5 * i + 2], marks[5 * i + 3], marks[5 * i + 4])
      val cx = r.x + r.w / 2
      val cy = r.y + r.h / 2
      if (cx < panel.x || cy < panel.y || cx >= panel.x + panel.w || cy >= panel.y + panel.h) return@mapNotNull null
      Mark(b, Rect(((r.x - panel.x) * kx).toInt(), ((r.y - panel.y) * ky).toInt(), (r.w * kx).toInt(), (r.h * ky).toInt()), cell)
    }
  }

  /**
   * Whether a panel's cards are settled: the same card rectangles in
   * [frames] reads in a row. While the game animates its panel (a play
   * picked: everything slides into the game's view) the cards' clips move
   * every frame; the page keeps the last settled panel meanwhile.
   */
  class Steady(private val frames: Int = 2) {
    private var last: List<Rect>? = null
    private var count = 0

    fun accept(cards: List<Rect>): Boolean {
      if (cards == last) count++ else {
        last = cards
        count = 1
      }
      return cards.isNotEmpty() && count >= frames
    }

    fun reset() {
      last = null
      count = 0
    }
  }

  /** The markers whose centres are inside [cell], in the cell's own pixels (its top left at 0, 0). */
  fun inCard(cell: Rect, marks: List<Mark>): List<Mark> = marks.filter {
    val mx = it.at.x + it.at.w / 2
    val my = it.at.y + it.at.h / 2
    mx >= cell.x && my >= cell.y && mx < cell.x + cell.w && my < cell.y + cell.h
  }.map { it.copy(at = it.at.copy(x = it.at.x - cell.x, y = it.at.y - cell.y)) }

  /**
   * A plays screen whose field couldn't be fitted, so its fit is tried
   * (and logged) once, not every read of the panel (issue #2: about 30
   * lines a second, device): tried again only when the screen or its first
   * card's markers change (markers drawn late, a fit then found).
   */
  class NoFit {
    private var state: PlayCall.State? = null
    private var marks: List<Mark>? = null

    fun retry(s: PlayCall.State, inCard: List<Mark>): Boolean = s != state || inCard != marks

    fun failed(s: PlayCall.State, inCard: List<Mark>) {
      state = s
      marks = inCard
    }
  }

  /**
   * How the game's play art places the field (pixels of a card's art):
   * a player x cm across (mirrored with the flip) at [ox] + x [sx], y cm
   * downfield (deep, on defense) at [oy] - y [sy]; its sprites [sprite]
   * pixels square.
   */
  data class Calib(val ox: Float, val sx: Float, val oy: Float, val sy: Float, val sprite: Float)

  /**
   * The game's placing, fitted from one card's markers (its pixels) and the
   * players' spots (cm): the receivers paired by their buttons, else
   * everyone by place order (the game draws the markers in it); a straight
   * line across and one in depth through their centres (least squares).
   * Null without a metre's spread each way.
   */
  fun fit(marks: List<Mark>, spots: List<PlayCall.Spot>, flipped: Boolean): Calib? {
    /* the receivers by their buttons (sure); without three of them, everyone by place */
    val byButton = marks.filter { it.button != null }.mapNotNull { m -> spots.firstOrNull { it.button == m.button }?.let { m to it } }
    val pairs = if (byButton.size >= 3) byButton else marks.zip(spots)
    val n = pairs.size
    if (n < 3) return null
    val xs = pairs.map { (_, p) -> (if (flipped) -p.x else p.x).toDouble() }
    val ys = pairs.map { (_, p) -> p.y.toDouble() }
    val us = pairs.map { (m, _) -> m.at.x + m.at.w / 2.0 }
    val vs = pairs.map { (m, _) -> m.at.y + m.at.h / 2.0 }
    fun line(a: List<Double>, b: List<Double>): Pair<Double, Double>? {
      val ma = a.average()
      val mb = b.average()
      val va = a.sumOf { (it - ma) * (it - ma) }
      if (va < 1e4) return null                  /* under a metre of spread */
      val k = a.indices.sumOf { (a[it] - ma) * (b[it] - mb) } / va
      return (mb - k * ma) to k
    }
    val (ox, sx) = line(xs, us) ?: return null
    val (oy, k) = line(ys, vs) ?: return null
    if (sx <= 0.0 || k >= 0.0) return null
    return Calib(ox.toFloat(), sx.toFloat(), oy.toFloat(), (-k).toFloat(), pairs.map { it.first.at.w }.average().toFloat())
  }

  /** The whole picture the Duo shows. */
  val PICTURE = Rect(40, 16, 640, 448)

  /* the panel spans about (10, 56) to (612, 245) of the picture on the PC's frames; two pixels kept round it */
  val PRACTICE = Layout("practice defense", panel = Rect(48, 70, 606, 193))

  /* the offense's panel along the bottom, as in a game (the PC's offense plays, session 9) */
  val PRACTICE_OFFENSE = Layout("practice offense", panel = Rect(45, 264, 606, 192))

  /*
   * Measured on the Duo's top screen: the presenter shows the picture at
   * 1440 x 1008 from (240, 36) of its 1920 x 1080, 2.25 screen pixels a frame
   * pixel (the pause menu's frame edges, Nov 28, 2026). The offense's play
   * calling: the 3D window at the top right (about 16:9), the panel along
   * the bottom, the score bar along the top.
   */
  val GAME = Layout(
    "game offense",
    panel = Rect(45, 264, 606, 192),
    window = Rect(316, 81, 331, 189),
    to = Rect(40, 57, 640, 366),
    keep = listOf(Rect(45, 34, 606, 38)),
  )

  /* the defense's: the panel at the top (where Practice has it), the 3D window at the bottom left beside the offense's personnel */
  val GAME_DEFENSE = Layout(
    "game defense",
    panel = Rect(47, 69, 603, 191),
    window = Rect(66, 267, 331, 189),
    to = Rect(40, 57, 640, 366),
    keep = listOf(Rect(45, 34, 606, 38)),
  )

  /**
   * The play cards' art in the panel's picture: of the overlay's clip
   * rectangles ([cells], frame pixels: the game draws each card's art in its
   * own), those inside the panel, in [bitmap]'s pixels ([w] x [h], the
   * panel at the render scale), left to right, top to bottom.
   */
  fun cardsIn(cells: IntArray?, panel: Rect, w: Int, h: Int, margin: Int = MARGIN): List<Rect> {
    if (cells == null || panel.w <= 0 || panel.h <= 0) return emptyList()
    val kx = w.toFloat() / panel.w
    val ky = h.toFloat() / panel.h
    return (0 until cells.size / 4).map { Rect(cells[4 * it], cells[4 * it + 1], cells[4 * it + 2], cells[4 * it + 3]) }
      .filter { it.x >= panel.x && it.y >= panel.y && it.x + it.w <= panel.x + panel.w && it.y + it.h <= panel.y + panel.h }
      .map {
        /* the margin above and below, inside the panel */
        val top = maxOf(it.y - margin, panel.y)
        val bottom = minOf(it.y + it.h + margin, panel.y + panel.h)
        Rect(((it.x - panel.x) * kx).toInt(), ((top - panel.y) * ky).toInt(), (it.w * kx).toInt(), ((bottom - top) * ky).toInt())
      }
      .sortedWith(compareBy({ it.y / 8 }, { it.x }))
  }

  /**
   * Frame pixels kept above and below a card's clip. None: the game's
   * button markers (which hang past a card's edges) are left out of the
   * panel and the page draws its own, so the card's art is its clip alone
   * (8 showed the game's strip and name bar at the edges).
   */
  const val MARGIN = 0

  /**
   * Practice plays on its own field (stadium 32: `s32ad.iff`); a game on a
   * club's, laid out by the side calling: the defense's screens show its
   * formations (every spot at or past the line), else the second caller.
   */
  fun of(s: PlayCall.State): Layout {
    val defense = s.spots?.all { it.y >= 0 } ?: (s.team == 1)
    return when {
      s.field?.stadium?.startsWith("s32") == true -> if (defense) PRACTICE else PRACTICE_OFFENSE
      defense -> GAME_DEFENSE
      else -> GAME
    }
  }
}
