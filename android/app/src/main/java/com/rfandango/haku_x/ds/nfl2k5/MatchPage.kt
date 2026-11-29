package com.rfandango.haku_x.ds.nfl2k5

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/**
 * The match drawn in the play-call page's look (its navy, slate and gold,
 * the game's font8 from the disc): the pause page with its RESUME key
 * (NFL-20, NFL-21), the break pages (NFL-23) and the score strip the
 * play-call and line pages carry (NFL-22). Read by [Match]; laid out by
 * [PageLayout.match].
 */
class MatchPage {
  private companion object {
    val NAVY = Color.rgb(0x21, 0x21, 0x57)
    val SLATE = Color.rgb(0x39, 0x40, 0x4A)
    val SLATE_DARK = Color.rgb(0x2A, 0x30, 0x38)
    val PRESSED = Color.rgb(0x60, 0x6C, 0x88)
    val GOLD = Color.rgb(0xD7, 0xBF, 0x4F)
    val PIP_OFF = Color.rgb(0x20, 0x24, 0x2A)
    val STRIP_BG = Color.rgb(0x08, 0x08, 0x10)
    val DIM = Color.rgb(0xA8, 0xB0, 0xBC)
  }

  private var w = 0f
  private var h = 0f
  private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
  private val ink = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
  private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = Color.BLACK
    style = Paint.Style.STROKE
    strokeWidth = 6f
  }
  private val fallback = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFakeBoldText = true }
  private val arrow = Path()

  /** The RESUME key held down (drawn pressed). */
  var pressed = false

  fun size(width: Int, height: Int) {
    w = width.toFloat()
    h = height.toFloat()
  }

  /** The RESUME key's rectangle on the pause page. */
  fun resumeKey(): RectF? = PageLayout.match(w, h, key = true).key?.let { RectF(it.left, it.top, it.right, it.bottom) }

  /** The pause page (with RESUME) or a break page (no keys): [title] its band's. */
  fun draw(c: Canvas, m: Match, title: String, resume: Boolean) {
    val l = PageLayout.match(w, h, key = resume)
    c.drawColor(PAGE_COLOUR)
    fill.color = NAVY
    c.drawRect(0f, 0f, w, l.title.bottom, fill)
    fill.color = Color.BLACK
    c.drawRect(0f, l.title.bottom, w, l.title.bottom + PageLayout.EDGE, fill)
    text(c, title, w / 2f, l.title.centerY, 2.0f, Color.WHITE, w * 0.8f)

    /* the pregame has no stats: its teams and matchup in the middle of the page */
    val pregame = m.period == 0
    c.save()
    if (pregame) c.translate(0f, (l.stats.bottom - l.situation.bottom) / 2f)
    /* the teams: away left, home right, as the game's AWAY @ HOME */
    for (i in 0..1) team(c, m, i, l.teams[i])
    val gap = (l.teams[0].right + l.teams[1].left) / 2f
    text(c, "@", gap, l.teams[0].centerY, 1.6f, DIM, PageLayout.GAP * 2f)

    /* the situation: the quarter and clock; the down and the ball's spot */
    val s = l.situation
    fill.color = NAVY
    c.drawRect(s.left, s.top, s.right, s.bottom, fill)
    val clock = if (pregame) "${m.away.code} @ ${m.home.code}" else "${m.quarter}   ${m.clockText}"
    val down = listOfNotNull(m.downText, m.spot).joinToString("   ")
    if (down.isEmpty()) text(c, clock, s.centerX, s.centerY, 1.7f, Color.WHITE, s.width - 40f)
    else {
      text(c, clock, s.left + s.width * 0.25f, s.centerY, 1.7f, Color.WHITE, s.width * 0.45f)
      text(c, down, s.left + s.width * 0.7f, s.centerY, 1.7f, GOLD, s.width * 0.55f)
    }

    c.restore()
    if (!pregame) stats(c, m, l.stats)

    l.key?.let { k ->
      fill.color = if (pressed) PRESSED else SLATE
      c.drawRect(k.left, k.top, k.right, k.bottom, fill)
      c.drawRect(k.left, k.top, k.right, k.bottom, outline)
      text(c, "RESUME", k.centerX, k.centerY, 1.9f, Color.WHITE, k.width - 30f)
    }
  }

  /** A team's box: its code, its score in gold, its timeouts as pips, a gold arrow when it has the ball. */
  private fun team(c: Canvas, m: Match, i: Int, b: PageLayout.Box) {
    val t = m.side(i)
    fill.color = SLATE
    c.drawRect(b.left, b.top, b.right, b.bottom, fill)
    c.drawRect(b.left, b.top, b.right, b.bottom, outline)
    val codeX = b.left + b.width * 0.32f
    val scoreX = b.left + b.width * 0.74f
    text(c, t.code, codeX, b.top + b.height * 0.4f, 2.6f, Color.WHITE, b.width * 0.4f)
    text(c, t.score.toString(), scoreX, b.centerY, 3.6f, GOLD, b.width * 0.4f)
    /* the timeouts left: three pips (more if the game gives more), lit for each left */
    val pips = maxOf(3, t.timeouts)
    val pw = b.width * 0.06f
    val ph = b.height * 0.1f
    val total = pips * pw + (pips - 1) * pw * 0.5f
    var x = codeX - total / 2f
    val y = b.top + b.height * 0.74f
    for (k in 0 until pips) {
      fill.color = if (k < t.timeouts) GOLD else PIP_OFF
      c.drawRect(x, y - ph / 2f, x + pw, y + ph / 2f, fill)
      x += pw * 1.5f
    }
    if (m.possession == i) {
      val ax = b.left + b.width * 0.07f
      val ay = b.top + b.height * 0.4f
      val r = b.height * 0.12f
      triangle(c, ax, ay, r)
    }
  }

  private fun triangle(c: Canvas, x: Float, y: Float, r: Float) {
    arrow.reset()
    arrow.moveTo(x - r * 0.6f, y - r)
    arrow.lineTo(x + r * 0.8f, y)
    arrow.lineTo(x - r * 0.6f, y + r)
    arrow.close()
    fill.color = GOLD
    c.drawPath(arrow, fill)
  }

  /** The team stats as the game's Gamecast lists them: away's value, the stat, home's value. */
  private fun stats(c: Canvas, m: Match, b: PageLayout.Box) {
    val a = m.away.stats
    val hm = m.home.stats
    if (a == null || hm == null) return
    val rows = listOf(
      Triple("1st Downs", a.firstDowns.toString(), hm.firstDowns.toString()),
      Triple("Total Yards", a.total.toString(), hm.total.toString()),
      Triple("Passing Yards", a.passing.toString(), hm.passing.toString()),
      Triple("Rushing Yards", a.rushing.toString(), hm.rushing.toString()),
      Triple("3rd Downs", "${a.thirdMade}-${a.thirdTried}", "${hm.thirdMade}-${hm.thirdTried}"),
      Triple("Penalties", "${a.penalties}-${a.penaltyYards}", "${hm.penalties}-${hm.penaltyYards}"),
    )
    val rh = b.height / rows.size
    val scale = minOf(1.5f, rh / ((GameArt.font?.line ?: 28).toFloat() * 1.2f))
    rows.forEachIndexed { k, (name, av, hv) ->
      val top = b.top + k * rh
      fill.color = if (k % 2 == 0) SLATE else SLATE_DARK
      c.drawRect(b.left, top, b.right, top + rh, fill)
      val cy = top + rh / 2f
      text(c, av, b.left + b.width * 0.14f, cy, scale, Color.WHITE, b.width * 0.2f)
      text(c, name, b.centerX, cy, scale, DIM, b.width * 0.5f)
      text(c, hv, b.right - b.width * 0.14f, cy, scale, Color.WHITE, b.width * 0.2f)
    }
  }

  /**
   * The score strip (NFL-22) in [b]: the teams and scores at the left (the
   * team with the ball marked), the quarter and clock in the middle, the
   * down and the ball's spot at the right.
   */
  fun strip(c: Canvas, m: Match, b: PageLayout.Box) {
    fill.color = STRIP_BG
    c.drawRect(b.left, b.top, b.right, b.bottom, fill)
    fill.color = Color.BLACK
    c.drawRect(b.left, b.bottom - PageLayout.EDGE, b.right, b.bottom, fill)
    val cy = b.top + (b.height - PageLayout.EDGE) / 2f
    val scale = 1.35f
    /* each team: a gold arrow when it has the ball, its code, its score */
    var x = b.left + 14f
    for (i in 0..1) {
      val t = m.side(i)
      if (m.possession == i) triangle(c, x + 8f, cy, b.height * 0.2f)
      x += 26f
      x += left(c, t.code, x, cy, scale, Color.WHITE) + 14f
      x += left(c, t.score.toString(), x, cy, scale, GOLD) + 30f
    }
    val clock = if (m.period == 0) m.quarter else "${m.quarter}  ${m.clockText}"
    text(c, clock, b.left + b.width * 0.52f, cy, scale, Color.WHITE, b.width * 0.2f)
    val down = listOfNotNull(m.downText, m.spot).joinToString("   ")
    if (down.isNotEmpty()) right(c, down, b.right - 24f, cy, scale, GOLD)
  }

  /* lettering: the game's font8 at scale, else Android's at the same size */

  private fun width(s: String, scale: Float): Float {
    GameArt.font?.let { return it.width(s, scale) }
    fallback.textSize = 22f * scale
    return fallback.measureText(s)
  }

  /** s from x (its left), centred on cy; its width back. */
  private fun left(c: Canvas, s: String, x: Float, cy: Float, scale: Float, colour: Int): Float {
    val wd = width(s, scale)
    text(c, s, x + wd / 2f, cy, scale, colour, Float.MAX_VALUE)
    return wd
  }

  private fun right(c: Canvas, s: String, x: Float, cy: Float, scale: Float, colour: Int) {
    val wd = width(s, scale)
    text(c, s, x - wd / 2f, cy, scale, colour, Float.MAX_VALUE)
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

  /** The pause page's title band, and a break's (NFL-23). */
  fun title(kind: PageFlow.Break?, m: Match): String = when (kind) {
    null -> "PAUSED"
    PageFlow.Break.PREGAME -> "PREGAME"
    PageFlow.Break.PERIOD_END -> periodEnd(m)
  }
}

/** A quarter's end as the break page names it (NFL-23). */
fun periodEnd(m: Match): String {
  val tied = m.away.score == m.home.score
  return when {
    m.period == 1 -> "END OF 1ST QUARTER"
    m.period == 2 -> "HALFTIME"
    m.period == 3 -> "END OF 3RD QUARTER"
    m.period == 4 && tied -> "END OF REGULATION"
    m.period >= 5 && tied -> "END OF OVERTIME"
    else -> "FINAL"
  }
}
