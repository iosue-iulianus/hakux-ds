package com.rfandango.haku_x.ds.nfl2k5

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import com.rfandango.haku_x.ds.DsLog
import com.rfandango.haku_x.ds.Pad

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
 * ([GameArt]; Android's own until they have loaded), the owner's grass
 * (assets/ds/). Each card draws its formation as the game's play art does;
 * routes still to come.
 */
class PlayCallPage(context: Context) {

  /** A card is a formation or a play; a key moves around the screen. */
  class Target(val name: String, val buttons: Int, val parts: PageLayout.Card? = null) {
    val rect = RectF()
    val card: Boolean get() = parts != null
  }

  private companion object {
    /* the game's play-call colours */
    val PAGE = Color.rgb(0x12, 0x16, 0x30)
    val NAVY = Color.rgb(0x21, 0x21, 0x57)
    val MAROON = Color.rgb(0x57, 0x21, 0x21)
    val SLATE = Color.rgb(0x39, 0x40, 0x4A)
    val PRESSED = Color.rgb(0x60, 0x6C, 0x88)
    val LINE = Color.argb(0x90, 0xD8, 0xD8, 0xC8)
    val BOX = Color.rgb(87, 87, 87) /* the play art's linemen and quarterback */
    val GOLD = Color.rgb(0xD7, 0xBF, 0x4F) /* the key player strip's lettering */
    /* the play art's lines: the key player's route or run, the line's blocks, the zones, the shadow under them */
    val ROUTE_RED = Color.rgb(150, 0, 0)
    val BLOCK_GREY = Color.rgb(170, 170, 170)
    val ZONE = Color.argb(0xA0, 0x7A, 0x1E, 0x14)
    val ZONE_EDGE = Color.rgb(0xA8, 0x10, 0x10)
    val SHADOW = Color.argb(0xB0, 0, 0, 0)

    const val YARD = 91.44f /* cm */
    const val GRASS_BAND = 128f /* the grass asset: four bands of this height, each drawn as 5 yards */
    const val HASH = 282f /* cm either side of the ball */

    /* the sprites' content within their 32-pixel cells of playcall_icons */
    val RING_BOX = android.graphics.Rect(1, 1, 31, 31)
  }

  private val grass: Bitmap? = asset(context, "ds/grass.jpg")
  private val grassShader = grass?.let { BitmapShader(it, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT) }
  private val grassPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { shader = grassShader }
  private val grassMatrix = Matrix()

  private fun asset(context: Context, name: String): Bitmap? = try {
    context.assets.open(name).use { BitmapFactory.decodeStream(it) }
  } catch (e: java.io.IOException) {
    DsLog.i("page art $name: $e")
    null
  }

  private var w = 0f
  private var h = 0f
  private var targets: List<Target> = emptyList()
  private var shown: PlayCall.State? = null
  var pressed: Target? = null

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
  private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = LINE
    strokeWidth = 2f
  }
  private val scrimmage = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = Color.argb(0xE0, 0xF0, 0xF0, 0xE8)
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
  }

  /** The targets for this state, laid out (again only when the state changes). */
  private fun layout(s: PlayCall.State) {
    if (s == shown) return
    shown = s
    val formation = s.screen == PlayCall.Screen.FORMATIONS
    /* where everything goes: [PageLayout] (tested in PageLayoutTest) */
    val page = PageLayout.of(w, h, cards = if (formation) 1 else 3, arrows = formation && s.subs > 1, keys = 3)
    val t = ArrayList<Target>()
    if (page.arrows.size == 2) {
      t += Target("<", Pad.LEFT).also { set(it.rect, page.arrows[0]) }
      t += Target(">", Pad.RIGHT).also { set(it.rect, page.arrows[1]) }
    }
    listOf(Pad.X, Pad.A, Pad.B).take(if (formation) 1 else 3).forEachIndexed { i, b ->
      if (i < s.items.size) {
        val card = page.cards[i]
        t += Target(s.items[i], if (formation) Pad.A else b, card).also { set(it.rect, card.box) }
      }
    }
    val keys = if (s.depth == 0 && formation)
      listOf(Target("Page up", Pad.UP), Target("Pick", Pad.A), Target("Page down", Pad.DOWN))
    else listOf(Target("Page up", Pad.UP), Target("Back", Pad.Y), Target("Page down", Pad.DOWN))
    keys.forEachIndexed { i, k -> set(k.rect, page.keys[i]) }
    titleBottom = page.title.bottom
    targets = t + keys
  }

  private var titleBottom = 0f

  private fun set(r: RectF, b: PageLayout.Box) = r.set(b.left, b.top, b.right, b.bottom)

  private fun rect(b: PageLayout.Box) = RectF(b.left, b.top, b.right, b.bottom)

  fun hit(s: PlayCall.State, x: Float, y: Float): Target? {
    layout(s)
    return targets.firstOrNull { it.rect.contains(x, y) }
  }

  fun draw(c: Canvas, s: PlayCall.State) {
    layout(s)
    c.drawColor(PAGE)
    /* the title band */
    fill.color = NAVY
    c.drawRect(0f, 0f, w, titleBottom, fill)
    fill.color = Color.BLACK
    c.drawRect(0f, titleBottom, w, titleBottom + PageLayout.EDGE, fill)
    val title = when (s.screen) {
      PlayCall.Screen.PACKAGES -> "PACKAGE"
      PlayCall.Screen.FORMATIONS -> if (s.favorites) "FAVORITES" else "FORMATION"
      PlayCall.Screen.PLAYS -> if (s.favorites) "FAVORITES" else (s.formation ?: "PLAYS").uppercase()
    }
    val titleY = titleBottom / 2f
    text(c, title, w / 2f, titleY, 2.0f, Color.WHITE, w * 0.4f)
    /* the page, as the game shows it: PAGE n and a pip a page */
    val pageText = "PAGE %d".format(s.page + 1)
    text(c, pageText, 40f + width(pageText, 1.1f) / 2f, titleY, 1.1f, Color.WHITE, w * 0.2f)
    if (s.pages > 1) pips(c, s.page, s.pages, w - 30f, titleY, minOf(22f, w * 0.26f / (s.pages * 1.45f)), alignRight = true)

    for (t in targets) {
      val down = t === pressed
      if (t.card) drawCard(c, s, t, down) else drawKey(c, t, down)
    }
  }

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
      val key = if (s.screen == PlayCall.Screen.PLAYS) s.plays?.getOrNull(i)?.let { pl -> PlayArt.key(pl) } else null
      val who = key?.let { k -> s.players?.getOrNull(k) }
      if (who != null) text(c, "%s  %d".format(who.name, who.number), band.centerX(), band.centerY(), band.height() / 50f, GOLD, band.width() - 24f)
    }
    val field = rect(parts.field)
    drawField(c, s, field, targets.filter { it.card }.indexOf(t))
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
    /* the game's bars: maroon for a run, navy for a pass (and for formations, packages, the defense's calls) */
    val run = s.runs?.getOrNull(targets.filter { it.card }.indexOf(t)) == true
    fill.color = if (down) PRESSED else if (run) MAROON else NAVY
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

  private fun drawKey(c: Canvas, t: Target, down: Boolean) {
    fill.color = if (down) PRESSED else SLATE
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
    val spots = s.spots
    val defense = spots != null && spots.all { it.y >= 0 }
    /* the window of yards and the scales: [Framing] (rule NFL-7) */
    val f = Framing.of(r.width(), r.height(), s.screen == PlayCall.Screen.FORMATIONS, defense)
    val sx = f.sx
    val sy = f.sy
    val ox = r.centerX()
    val oy = r.top + f.lineFromTop
    /* the grass, its mowing bands on the 5-yard lines (a band edge on the line of scrimmage) */
    if (grassShader != null) {
      val k = 5f * YARD * sy / GRASS_BAND
      grassMatrix.setScale(k, k)
      grassMatrix.postTranslate(r.left, oy)
      grassShader.setLocalMatrix(grassMatrix)
      c.drawRect(r, grassPaint)
    } else {
      fill.color = Color.rgb(0x2A, 0x3F, 0x12)
      c.drawRect(r, fill)
    }
    /* yard lines every 5 yards and hash marks every yard, over the whole card */
    val yardPx = YARD * sy
    var yd = -Math.ceil(((r.bottom - oy) / yardPx).toDouble()).toInt()
    val top = Math.ceil(((oy - r.top) / yardPx).toDouble()).toInt()
    while (yd <= top) {
      val y = oy - yd * yardPx
      if (yd % 5 == 0 && yd != 0) c.drawLine(r.left, y, r.right, y, line)
      for (hx in floatArrayOf(-HASH, HASH)) c.drawLine(ox + hx * sx - 6f, y, ox + hx * sx + 6f, y, line)
      yd++
    }
    c.drawLine(r.left, oy, r.right, oy, scrimmage)
    if (spots != null) {
      val play = if (s.screen == PlayCall.Screen.PLAYS) s.plays?.getOrNull(card) else null
      if (play != null) drawArt(c, r, f, PlayArt.of(spots, play, defense), ox, oy)
      drawPlayers(c, s, r, f, spots, defense, ox, oy, card)
    }
    c.restore()
  }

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
