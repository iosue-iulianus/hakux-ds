package com.rfandango.haku_x.ds.nfl2k5

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.rfandango.haku_x.ds.DsLog
import com.rfandango.haku_x.ds.Pad

/**
 * The play-call page on the second screen: what the game's play-call screen
 * offers now, each a tap that presses the game's own button for it.
 *
 * - formations: the formation on show (tap: A, pick it), arrows for the
 *   page (up, down) and the formation within it (left, right)
 * - plays (and the defense's coverage): the three plays, X, A and B, a tap
 *   each; keys for the page, Back (Y) to the formations
 *
 * In the game's own look: its flat colours (sampled from its play-call
 * screen), its lettering and sprites read from the player's disc
 * ([GameArt]; Android's own until they have loaded), the owner's grass and
 * tap glow (assets/ds/). Each card draws its formation as the game's play
 * art does; routes still to come.
 */
class PlayCallPage(context: Context) {

  /** A card is a formation or a play; a key moves around the screen. */
  class Target(val name: String, val buttons: Int, val card: Boolean = false) {
    val rect = RectF()
  }

  private companion object {
    /* the game's play-call colours */
    val PAGE = Color.rgb(0x12, 0x16, 0x30)
    val NAVY = Color.rgb(0x21, 0x21, 0x57)
    val MAROON = Color.rgb(0x57, 0x21, 0x21)
    val SLATE = Color.rgb(0x39, 0x40, 0x4A)
    val YELLOW = Color.rgb(0xE8, 0xC8, 0x48)
    val LINE = Color.argb(0x90, 0xD8, 0xD8, 0xC8)

    const val YARD = 91.44f /* cm */
    const val HASH = 282f /* cm either side of the ball */
  }

  private val grass: Bitmap? = asset(context, "ds/grass.jpg")
  private val glow: Bitmap? = asset(context, "ds/glow.png")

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
    val t = ArrayList<Target>()
    val top = h * 0.15f
    val cardsBottom = h * 0.76f
    val keysTop = h * 0.80f
    val keysBottom = h * 0.97f
    val gap = 20f
    if (s.screen == PlayCall.Screen.FORMATIONS) {
      val side = if (s.subs > 1) 130f else 0f
      if (s.subs > 1) {
        t += Target("<", Pad.LEFT).also { it.rect.set(gap, top, side, cardsBottom) }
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
      listOf(Target("Page up", Pad.UP), Target("Pick", Pad.A), Target("Page down", Pad.DOWN))
    else listOf(Target("Page up", Pad.UP), Target("Back", Pad.Y), Target("Page down", Pad.DOWN))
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
    c.drawColor(PAGE)
    /* the title band */
    fill.color = NAVY
    c.drawRect(0f, 0f, w, h * 0.12f, fill)
    fill.color = Color.BLACK
    c.drawRect(0f, h * 0.12f, w, h * 0.12f + 5f, fill)
    val title = when (s.screen) {
      PlayCall.Screen.FORMATIONS -> "FORMATION"
      PlayCall.Screen.PLAYS -> (s.formation ?: "PLAYS").uppercase()
      PlayCall.Screen.COVERAGE -> (s.formation ?: "").uppercase() + " COVERAGE"
    }
    text(c, title, w / 2f, h * 0.06f, 2.0f, Color.WHITE, w * 0.62f)
    val pageText = "PAGE %d / %d".format(s.page + 1, s.pages)
    text(c, pageText, w - 40f - width(pageText, 1.1f) / 2f, h * 0.06f, 1.1f, Color.WHITE, w * 0.2f)

    for (t in targets) {
      val down = t === pressed
      if (t.card) drawCard(c, s, t, down) else drawKey(c, t, down)
      if (down) glow?.let { g ->
        val r = RectF(t.rect)
        r.inset(-26f, -26f)
        c.drawBitmap(g, null, r, image)
      }
    }
  }

  private fun drawCard(c: Canvas, s: PlayCall.State, t: Target, down: Boolean) {
    val r = t.rect
    fill.color = Color.BLACK
    c.drawRect(r.left - 5f, r.top - 5f, r.right + 5f, r.bottom + 5f, fill)
    val bar = if (s.screen == PlayCall.Screen.FORMATIONS) 110f else 130f
    drawField(c, s, RectF(r.left, r.top, r.right, r.bottom - bar - 5f))
    val label = RectF(r.left, r.bottom - bar, r.right, r.bottom)
    fill.color = if (down) MAROON else NAVY
    c.drawRect(label, fill)
    if (s.screen == PlayCall.Screen.FORMATIONS) {
      text(c, t.name, label.centerX(), label.centerY() - 4f, 1.6f, Color.WHITE, label.width() - 40f)
      if (s.subs > 1) {
        val n = "%d of %d".format(s.sub + 1, s.subs)
        text(c, n, label.right - 30f - width(n, 0.8f) / 2f, label.bottom - 20f, 0.8f, YELLOW, 200f)
      }
    } else {
      val orb = 78f
      val icon = GameArt.icons?.get(
        when (t.buttons) {
          Pad.X -> GameArt.Icon.X
          Pad.A -> GameArt.Icon.A
          Pad.B -> GameArt.Icon.B
          else -> GameArt.Icon.Y
        }
      )
      val ob = RectF(label.left + 10f, label.centerY() - orb / 2f, label.left + 10f + orb, label.centerY() + orb / 2f)
      if (icon != null) c.drawBitmap(icon, null, ob, image) else {
        fill.color = when (t.buttons) {
          Pad.X -> Color.rgb(0x20, 0x5C, 0xD8)
          Pad.A -> Color.rgb(0x2C, 0xA8, 0x34)
          else -> Color.rgb(0xD0, 0x20, 0x20)
        }
        c.drawCircle(ob.centerX(), ob.centerY(), orb / 2f - 6f, fill)
      }
      val area = RectF(ob.right + 6f, label.top, label.right - 8f, label.bottom)
      wrapped(c, t.name, area, 1.15f, Color.WHITE)
    }
  }

  private fun drawKey(c: Canvas, t: Target, down: Boolean) {
    fill.color = if (down) NAVY else SLATE
    c.drawRect(t.rect, fill)
    c.drawRect(t.rect, outline)
    val scale = if (t.name.length <= 1) 2.2f else 1.35f
    text(c, t.name, t.rect.centerX(), t.rect.centerY(), scale, Color.WHITE, t.rect.width() - 20f)
  }

  /**
   * A formation as the game's play art frames it: the ball in the middle,
   * about 10 yards ahead of the line and the backfield behind (the defense's
   * deep men ahead of it), yard lines every 5 yards, hash marks every yard,
   * depth drawn closer than width; players past the card's sides drawn at its
   * edge, as the game does.
   */
  private fun drawField(c: Canvas, s: PlayCall.State, r: RectF) {
    c.save()
    c.clipRect(r)
    grass?.let { c.drawBitmap(it, null, r, image) } ?: run {
      fill.color = Color.rgb(0x2A, 0x3F, 0x12)
      c.drawRect(r, fill)
    }
    val spots = s.spots
    val defense = spots != null && spots.all { it.y >= 0 }
    val ahead = if (defense) 16f else 10f
    val behind = if (defense) 3f else 9f
    val sy = r.height() / ((ahead + behind) * YARD)
    val sx = minOf(sy / 0.6f, r.width() / 2400f)
    val ox = r.centerX()
    val oy = r.top + ahead * YARD * sy
    var yd = -behind.toInt()
    while (yd <= ahead) {
      val y = oy - yd * YARD * sy
      if (yd % 5 == 0 && yd != 0) c.drawLine(r.left, y, r.right, y, line)
      for (hx in floatArrayOf(-HASH, HASH)) c.drawLine(ox + hx * sx - 6f, y, ox + hx * sx + 6f, y, line)
      yd++
    }
    c.drawLine(r.left, oy, r.right, oy, scrimmage)
    if (spots != null) {
      val size = if (s.screen == PlayCall.Screen.FORMATIONS) 34f else 24f
      val icons = GameArt.icons
      for (p in spots) {
        val px = (ox + p.x * sx).coerceIn(r.left + size / 2f, r.right - size / 2f)
        val py = (oy - p.y * sy).coerceIn(r.top + size / 2f, r.bottom - size / 2f)
        val icon = when {
          defense -> GameArt.Icon.CROSS
          p.slot in 1..5 -> GameArt.Icon.SQUARE
          else -> GameArt.Icon.RING
        }
        val dst = RectF(px - size / 2f, py - size / 2f, px + size / 2f, py + size / 2f)
        val bmp = icons?.get(icon)
        if (bmp != null) c.drawBitmap(bmp, null, dst, image) else {
          fill.color = Color.WHITE
          if (icon == GameArt.Icon.SQUARE) c.drawRect(dst, fill) else c.drawCircle(px, py, size / 3f, fill)
        }
      }
    }
    c.restore()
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
