package com.rfandango.haku_x.ds.nfl2k5

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.rfandango.haku_x.ds.Pad

/**
 * The play-call page on the second screen: what the game's play-call screen
 * offers now, each a tap that presses the game's own button for it.
 *
 * - formations: the formation on show (tap: A, pick it), arrows for the
 *   page (up, down) and the formation within it (left, right)
 * - plays (and the defense's coverage): the three plays, X, A and B, a tap
 *   each; arrows for the page, Back (Y) to the formations
 *
 * The game's names and button colours; each card draws its formation as
 * the game's play art does (players from the game's own formation record),
 * routes still to come.
 */
class PlayCallPage {

  /** A card is a formation or a play; a key moves around the screen. */
  class Target(val name: String, val buttons: Int, val card: Boolean = false) {
    val rect = RectF()
  }

  private var w = 0f
  private var h = 0f
  private var targets: List<Target> = emptyList()
  private var shown: PlayCall.State? = null
  var pressed: Target? = null

  private val bg = Color.rgb(0x0C, 0x16, 0x2A)
  private val band = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0x1C, 0x2E, 0x52) }
  private val card = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0x22, 0x4A, 0x2A) }
  private val cardDown = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0x3A, 0x7A, 0x44) }
  private val key = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0x34, 0x3C, 0x50) }
  private val keyDown = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0x60, 0x6C, 0x88) }
  private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = Color.rgb(0xE0, 0xE4, 0xEC)
    style = Paint.Style.STROKE
    strokeWidth = 4f
  }
  private val badge = Paint(Paint.ANTI_ALIAS_FLAG)
  private val head = text(52f, bold = true)
  private val headRight = text(40f, bold = true).apply { textAlign = Paint.Align.RIGHT }
  private val name = text(46f, bold = true)
  private val small = text(32f, bold = false).apply { color = Color.rgb(0xB8, 0xC0, 0xD0) }
  private val keyText = text(40f, bold = true)
  private val playName = text(36f, bold = true)
  private val grass = Paint().apply { color = Color.rgb(0x2E, 0x55, 0x22) }
  private val yardLine = Paint().apply {
    color = Color.argb(0x90, 0xE8, 0xE8, 0xE8)
    strokeWidth = 3f
  }
  private val scrimmage = Paint().apply {
    color = Color.rgb(0xF0, 0xF0, 0xF0)
    strokeWidth = 4f
  }
  private val player = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
  private val playerEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = Color.BLACK
    style = Paint.Style.STROKE
    strokeWidth = 3f
  }
  private val nameBar = Paint().apply { color = Color.rgb(0x1C, 0x2E, 0x52) }

  private fun text(size: Float, bold: Boolean) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = Color.WHITE
    textSize = size
    textAlign = Paint.Align.CENTER
    isFakeBoldText = bold
  }

  /* the game's button colours */
  private fun colour(buttons: Int) = when (buttons) {
    Pad.X -> Color.rgb(0x20, 0x5C, 0xD8)
    Pad.A -> Color.rgb(0x2C, 0xA8, 0x34)
    Pad.B -> Color.rgb(0xD0, 0x20, 0x20)
    Pad.Y -> Color.rgb(0xE8, 0xC0, 0x10)
    else -> Color.GRAY
  }

  private fun letter(buttons: Int) = when (buttons) {
    Pad.X -> "X"
    Pad.A -> "A"
    Pad.B -> "B"
    Pad.Y -> "Y"
    else -> ""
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
    val t = ArrayList<Target>()
    val top = h * 0.17f
    val cardsBottom = h * 0.70f
    val keysTop = h * 0.76f
    val keysBottom = h * 0.95f
    val gap = 24f
    if (s.screen == PlayCall.Screen.FORMATIONS) {
      val side = if (s.subs > 1) 150f else 0f
      if (s.subs > 1) {
        t += Target("<", Pad.LEFT).also { it.rect.set(gap, top, gap + side - gap, cardsBottom) }
        t += Target(">", Pad.RIGHT).also { it.rect.set(w - side, top, w - gap, cardsBottom) }
      }
      t += Target(s.items[0], Pad.A, card = true).also { it.rect.set(gap + side, top, w - gap - side, cardsBottom) }
    } else {
      val cw = (w - gap * 4) / 3
      listOf(Pad.X, Pad.A, Pad.B).forEachIndexed { i, b ->
        if (i < s.items.size) {
          val l = gap + i * (cw + gap)
          t += Target(s.items[i], b, card = true).also { it.rect.set(l, top, l + cw, cardsBottom) }
        }
      }
    }
    val keys = if (s.screen == PlayCall.Screen.FORMATIONS)
      listOf(Target("Page up", Pad.UP), Target("Pick (A)", Pad.A), Target("Page down", Pad.DOWN))
    else listOf(Target("Page up", Pad.UP), Target("Back (Y)", Pad.Y), Target("Page down", Pad.DOWN))
    val kw = (w - gap * (keys.size + 1)) / keys.size
    keys.forEachIndexed { i, k ->
      val l = gap + i * (kw + gap)
      k.rect.set(l, keysTop, l + kw, keysBottom)
    }
    targets = t + keys
  }

  fun hit(s: PlayCall.State, x: Float, y: Float): Target? {
    layout(s)
    return targets.firstOrNull { it.rect.contains(x, y) }
  }

  fun draw(c: Canvas, s: PlayCall.State) {
    layout(s)
    c.drawColor(bg)
    c.drawRect(0f, 0f, w, h * 0.13f, band)
    val title = when (s.screen) {
      PlayCall.Screen.FORMATIONS -> "FORMATION"
      PlayCall.Screen.PLAYS -> (s.formation ?: "PLAYS").uppercase()
      PlayCall.Screen.COVERAGE -> (s.formation ?: "").uppercase() + "  COVERAGE"
    }
    c.drawText(title, w / 2f, h * 0.085f, head)
    c.drawText("PAGE %d / %d".format(s.page + 1, s.pages), w - 28f, h * 0.085f, headRight)

    for (t in targets) {
      val down = t === pressed
      if (t.card) {
        c.drawRoundRect(t.rect, 24f, 24f, if (down) cardDown else card)
        c.drawRoundRect(t.rect, 24f, 24f, edge)
        val bar = if (s.screen == PlayCall.Screen.FORMATIONS) 120f else 150f
        val field = RectF(t.rect.left + 12f, t.rect.top + 12f, t.rect.right - 12f, t.rect.bottom - bar)
        drawFormation(c, s.spots, field)
        val label = RectF(t.rect.left + 12f, t.rect.bottom - bar, t.rect.right - 12f, t.rect.bottom - 12f)
        c.drawRect(label, nameBar)
        if (s.screen == PlayCall.Screen.FORMATIONS) {
          drawWrapped(c, t.name, label, name)
          if (s.subs > 1) c.drawText("%d of %d".format(s.sub + 1, s.subs), label.right - 90f, label.bottom - 14f, small)
        } else {
          val r = 30f
          badge.color = colour(t.buttons)
          c.drawCircle(label.left + r + 10f, label.top + r + 10f, r, badge)
          c.drawText(letter(t.buttons), label.left + r + 10f, label.top + r + 10f + 12f, keyText)
          drawWrapped(c, t.name, RectF(label.left + 2 * r + 16f, label.top, label.right, label.bottom), playName)
        }
      } else {
        c.drawRoundRect(t.rect, 20f, 20f, if (down) keyDown else key)
        c.drawText(t.name, t.rect.centerX(), t.rect.centerY() + 14f, keyText)
      }
    }
  }

  /**
   * A formation as the game's play art draws it: the line of scrimmage
   * across the middle, yard lines every 5 yards, the offense below the line
   * (behind it), the defense above; the offensive line as squares.
   */
  private fun drawFormation(c: Canvas, spots: List<PlayCall.Spot>?, r: RectF) {
    c.drawRect(r, grass)
    if (spots.isNullOrEmpty()) return
    val defense = spots.all { it.y >= 0 }
    val margin = 200f /* cm */
    var minX = spots.minOf { it.x }.toFloat() - margin
    var maxX = spots.maxOf { it.x }.toFloat() + margin
    val minY = minOf(spots.minOf { it.y }.toFloat(), 0f) - margin
    val maxY = maxOf(spots.maxOf { it.y }.toFloat(), 0f) + margin
    /* never narrower than the line plus a little, so a tight formation isn't blown up */
    if (maxX - minX < 1800f) {
      val cx = (maxX + minX) / 2f
      minX = cx - 900f
      maxX = cx + 900f
    }
    val scale = minOf(r.width() / (maxX - minX), r.height() / (maxY - minY))
    val ox = r.centerX() - (minX + maxX) / 2f * scale
    val oy = r.centerY() + (minY + maxY) / 2f * scale /* screen y = oy - y * scale */
    c.save()
    c.clipRect(r)
    val yard5 = 457.2f
    var y = Math.floor((minY / yard5).toDouble()).toFloat() * yard5
    while (y <= maxY) {
      if (y != 0f) c.drawLine(r.left, oy - y * scale, r.right, oy - y * scale, yardLine)
      y += yard5
    }
    c.drawLine(r.left, oy, r.right, oy, scrimmage)
    val size = maxOf(10f, 60f * scale)
    for (p in spots) {
      val px = ox + p.x * scale
      val py = oy - p.y * scale
      if (!defense && p.slot in 1..5) {
        c.drawRect(px - size, py - size, px + size, py + size, player)
        c.drawRect(px - size, py - size, px + size, py + size, playerEdge)
      } else {
        c.drawCircle(px, py, size, player)
        c.drawCircle(px, py, size, playerEdge)
      }
    }
    c.restore()
  }

  /** Text centred in r, wrapped at spaces to its width. */
  private fun drawWrapped(c: Canvas, s: String, r: RectF, p: Paint) {
    val max = r.width() - 32f
    val lines = ArrayList<String>()
    var line = ""
    for (word in s.split(' ')) {
      val next = if (line.isEmpty()) word else "$line $word"
      if (line.isNotEmpty() && p.measureText(next) > max) {
        lines += line
        line = word
      } else line = next
    }
    if (line.isNotEmpty()) lines += line
    val lh = p.textSize * 1.15f
    var y = r.centerY() - lh * (lines.size - 1) / 2f + p.textSize * 0.35f
    for (l in lines) {
      c.drawText(l, r.centerX(), y, p)
      y += lh
    }
  }
}
