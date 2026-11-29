package com.rfandango.haku_x.ds.nfl2k5

/**
 * Where the play-call page puts things on the second screen: the title band,
 * the cards and the keys under them. Pure arithmetic on the screen's size,
 * tested on its own (`PageLayoutTest`), as [Framing] is for the field.
 *
 * - Three cards across (packages and plays), as the game's: each, top to
 *   bottom, the key player strip (the game's slate band, the play's key
 *   player in it: "Dillon 28"; empty until that is read), the field in the
 *   game's play cells' shape ([Framing.PLAY_FIELD_ASPECT]) and the name bar.
 *   The cards fill the height between the title and the keys: what the
 *   field's shape leaves goes to the strip and a tall name bar.
 * - The formation card (one at a time): the same height, arrows either side
 *   (their room kept with one formation too, rule NFL-6).
 * - The keys: one row along the bottom, in the same place on every screen.
 */
object PageLayout {
  /** A rectangle in pixels (Android's RectF has no use in a JVM test). */
  data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
  }

  /** A card's parts: the whole (what a tap hits), the strip (three-card screens only), the field and the name bar. */
  data class Card(val box: Box, val strip: Box?, val field: Box, val bar: Box)

  data class Layout(val title: Box, val cards: List<Card>, val arrows: List<Box>, val keys: List<Box>, val flip: Box)

  /**
   * The line page (before the snap): the play's card on the left (its field
   * in the play cards' shape, its name bar), the actions on the right in a
   * grid ([rows] rows of [cols]), the keys along the bottom.
   */
  data class LineLayout(val title: Box, val card: Card, val grid: List<Box>, val keys: List<Box>)

  fun line(w: Float, h: Float, rows: Int, cols: Int, keys: Int, fieldAspect: Float = Framing.PLAY_FIELD_ASPECT, strip: Float = 0f): LineLayout {
    /* the score strip (NFL-22) over the title band, which gives up its room */
    val title = Box(0f, strip, w, maxOf(strip + MIN_TITLE, h * TITLE))
    val top = title.bottom + EDGE + GAP
    val keysBottom = h - GAP
    val keysTop = keysBottom - h * KEYS * 0.7f
    val bottom = keysTop - GAP * 2f
    val cardW = w * 0.56f
    val bar = 80f
    val fieldH = minOf(cardW / fieldAspect, bottom - top - bar - EDGE)
    val field = Box(GAP, top, GAP + cardW, top + fieldH)
    val barBox = Box(GAP, field.bottom + EDGE, GAP + cardW, field.bottom + EDGE + bar)
    val card = Card(Box(GAP, top, GAP + cardW, barBox.bottom), null, field, barBox)
    val gl = card.box.right + GAP * 1.5f
    val cw = (w - GAP - gl - GAP * (cols - 1)) / cols
    val rh = (bottom - top - GAP * (rows - 1)) / rows
    val grid = (0 until rows * cols).map { i ->
      val r = i / cols
      val k = i % cols
      Box(gl + k * (cw + GAP), top + r * (rh + GAP), gl + k * (cw + GAP) + cw, top + r * (rh + GAP) + rh)
    }
    val kw = (w - GAP * (keys + 1)) / keys
    val keyBoxes = (0 until keys).map { i -> Box(GAP + i * (kw + GAP), keysTop, GAP + i * (kw + GAP) + kw, keysBottom) }
    return LineLayout(title, card, grid, keyBoxes)
  }

  /**
   * The page around the game's own panel (the play-call split: the panel's
   * pixels from the game's frame, [aspect] its width over its height): the
   * panel across the top, its [cards] columns the cards (a tap on one is
   * its button, as on the page's own cards); under it the formation arrows
   * either side of FLIP; the keys along the bottom, where the page's own
   * layout has them. No title band: the panel has the game's.
   */
  fun panel(w: Float, h: Float, aspect: Float, cards: Int, arrows: Boolean, keys: Int, strip: Float = 0f): Layout {
    val keysBottom = h - GAP
    /* the score strip (NFL-22) across the top: the keys give up its room, the cards keep their size */
    val keysTop = keysBottom - h * KEYS + strip
    val kw = (w - GAP * (keys + 1)) / keys
    val keyBoxes = (0 until keys).map { i -> Box(GAP + i * (kw + GAP), keysTop, GAP + i * (kw + GAP) + kw, keysBottom) }
    /* the row between panel and keys: at least ROW high */
    val pw = w - 2f * GAP
    val ph = minOf(pw / aspect, keysTop - strip - 3f * GAP - ROW)
    val panel = Box(GAP, strip + GAP, GAP + ph * aspect, strip + GAP + ph)
    val shift = (w - panel.width) / 2f - GAP          /* centred when the height caps it */
    val box = Box(panel.left + shift, panel.top, panel.right + shift, panel.bottom)
    val cw = box.width / cards
    val cardBoxes = (0 until cards).map { i ->
      val c = Box(box.left + i * cw, box.top, box.left + (i + 1) * cw, box.bottom)
      Card(c, null, c, c)
    }
    val rowTop = box.bottom + GAP
    val rowBottom = keysTop - GAP
    val third = (w - GAP * 4f) / 3f
    val flip = Box(GAP * 2f + third, rowTop, GAP * 2f + third * 2f, rowBottom)
    val arrowBoxes = if (arrows) listOf(Box(GAP, rowTop, GAP + third, rowBottom), Box(w - GAP - third, rowTop, w - GAP, rowBottom)) else emptyList()
    return Layout(Box(0f, strip, w, strip), cardBoxes, arrowBoxes, keyBoxes, flip)
  }

  /**
   * The pause page and the break pages (NFL-20, NFL-23): the title band; the
   * two teams side by side (away left, home right, as the game's "AWAY @
   * HOME"); the situation (quarter, clock, down and spot) in a band; the team
   * stats' table filling the rest; [keys] (the pause page's): SETTINGS and
   * RESUME side by side in the middle of the keys' row, none on a break page.
   */
  data class MatchLayout(val title: Box, val teams: List<Box>, val situation: Box, val stats: Box, val keys: List<Box>)

  fun match(w: Float, h: Float, key: Boolean): MatchLayout {
    val title = Box(0f, 0f, w, h * TITLE)
    val keysBottom = h - GAP
    val keysTop = keysBottom - h * KEYS * 0.7f
    val kw = w * 0.3f
    val keyBoxes = if (key) listOf(
      Box(w / 2f - GAP - kw, keysTop, w / 2f - GAP, keysBottom),
      Box(w / 2f + GAP, keysTop, w / 2f + GAP + kw, keysBottom),
    ) else emptyList()
    val bottom = if (key) keysTop - GAP else h - GAP
    val top = title.bottom + EDGE + GAP
    val teamsH = h * 0.17f
    /* room between them for the game's @ */
    val half = (w - 2f * GAP - AT) / 2f
    val teams = listOf(Box(GAP, top, GAP + half, top + teamsH), Box(w - GAP - half, top, w - GAP, top + teamsH))
    val situation = Box(GAP, top + teamsH + GAP, w - GAP, top + teamsH + GAP + h * 0.075f)
    val stats = Box(GAP, situation.bottom + GAP, w - GAP, bottom)
    return MatchLayout(title, teams, situation, stats, keyBoxes)
  }

  /** A settings row: the setting's name at the left, its choices as keys across the rest. */
  data class SettingRow(val label: Box, val choices: List<Box>)

  /** The settings page (NFL-24): the title band, a row a setting ([choices] each one's count), BACK along the bottom. */
  data class SettingsLayout(val title: Box, val rows: List<SettingRow>, val back: Box)

  fun settings(w: Float, h: Float, choices: List<Int>): SettingsLayout {
    val title = Box(0f, 0f, w, h * TITLE)
    val keysBottom = h - GAP
    val keysTop = keysBottom - h * KEYS * 0.7f
    val back = Box(w / 2f - w * 0.15f, keysTop, w / 2f + w * 0.15f, keysBottom)
    val top = title.bottom + EDGE + GAP * 2f
    val rowH = minOf(SETTING_ROW, (keysTop - GAP - top) / maxOf(1, choices.size) - GAP)
    val split = GAP + (w - 2f * GAP) * 0.38f
    val rows = choices.mapIndexed { i, n ->
      val t = top + i * (rowH + GAP)
      val label = Box(GAP, t, split - GAP / 2f, t + rowH)
      val cw = (w - GAP - split - GAP / 2f - GAP * (n - 1)) / n
      SettingRow(label, (0 until n).map { k ->
        val l = split + GAP / 2f + k * (cw + GAP)
        Box(l, t, l + cw, t + rowH)
      })
    }
    return SettingsLayout(title, rows, back)
  }

  /** A settings row's height, at most. */
  const val SETTING_ROW = 130f

  /** The gap between the teams on the pause page, for the @. */
  const val AT = 70f

  /** The score strip's height (NFL-22), across the top of the play-call and line pages in a game. */
  const val STRIP = 56f
  /** The line page's title band's least height under the strip. */
  const val MIN_TITLE = 64f

  /** The panel page's middle row's least height. */
  const val ROW = 140f

  const val GAP = 20f
  /** The black edge between a card's parts and round it, as the game's. */
  const val EDGE = 5f
  const val TITLE = 0.12f /* of the height */
  const val KEYS = 0.22f /* of the height */
  const val ARROW = 110f /* a formation arrow's width */
  const val FORMATION_BAR = 120f
  /** The strip's share of what the field's shape leaves of a three-card card's height (the rest the name bar's). */
  const val STRIP_SHARE = 0.3f

  /**
   * The page for [cards] cards (3, or 1 for the formation card; [arrows]
   * with it) and [keys] keys; three cards' fields in [fieldAspect], the
   * formation card's in [formationAspect] (the game's art cut from its
   * frame: the cut's shape; null: the page's own, filling the height).
   */
  fun of(
    w: Float, h: Float, cards: Int, arrows: Boolean, keys: Int, fieldAspect: Float = Framing.PLAY_FIELD_ASPECT,
    formationAspect: Float? = null,
    strip: Float = 0f,
  ): Layout {
    /* the score strip (NFL-22) across the top: everything under it moves down, the keys give up the room */
    val title = Box(0f, strip, w, strip + h * TITLE)
    /* FLIP at the title band's right, where the game shows its own */
    val flip = Box(w - GAP - 190f, title.top + 20f, w - GAP, title.bottom - 20f)
    val top = title.bottom + EDGE + GAP
    val keysBottom = h - GAP
    val keysTop = keysBottom - h * KEYS + strip
    val bottom = keysTop - GAP * 2f
    val kw = (w - GAP * (keys + 1)) / keys
    val keyBoxes = (0 until keys).map { i -> Box(GAP + i * (kw + GAP), keysTop, GAP + i * (kw + GAP) + kw, keysBottom) }
    if (cards == 1 && formationAspect != null) {
      /* the formation card in the game's art's shape (it is wide): centred between title and keys */
      val l = GAP + ARROW
      val r = w - GAP - ARROW
      val fieldH = minOf((r - l) / formationAspect, bottom - top - FORMATION_BAR - EDGE)
      val cardH = fieldH + EDGE + FORMATION_BAR
      val t = top + (bottom - top - cardH) / 2f
      val field = Box(l, t, r, t + fieldH)
      val bar = Box(l, field.bottom + EDGE, r, t + cardH)
      val box = Box(l, t, r, bar.bottom)
      val arrowBoxes = if (arrows) listOf(Box(GAP, t, l - GAP, box.bottom), Box(r + GAP, t, w - GAP, box.bottom)) else emptyList()
      return Layout(title, listOf(Card(box, null, field, bar)), arrowBoxes, keyBoxes, flip)
    }
    if (cards == 1) {
      val l = GAP + ARROW
      val r = w - GAP - ARROW
      val box = Box(l, top, r, bottom)
      val bar = Box(l, bottom - FORMATION_BAR, r, bottom)
      val field = Box(l, top, r, bar.top - EDGE)
      val arrowBoxes = if (arrows) listOf(Box(GAP, top, l - GAP, bottom), Box(r + GAP, top, w - GAP, bottom)) else emptyList()
      return Layout(title, listOf(Card(box, null, field, bar)), arrowBoxes, keyBoxes, flip)
    }
    val cw = (w - GAP * (cards + 1)) / cards
    val height = bottom - top
    /* the field in the game's shape; strip and bar share the rest (the field shrinks only on a screen too short for both) */
    val minRest = 120f
    val fieldH = minOf(cw / fieldAspect, height - 2f * EDGE - minRest)
    val rest = height - 2f * EDGE - fieldH
    val stripH = rest * STRIP_SHARE
    val cardBoxes = (0 until cards).map { i ->
      val l = GAP + i * (cw + GAP)
      val r = l + cw
      val strip = Box(l, top, r, top + stripH)
      val field = Box(l, strip.bottom + EDGE, r, strip.bottom + EDGE + fieldH)
      val bar = Box(l, field.bottom + EDGE, r, bottom)
      Card(Box(l, top, r, bottom), strip, field, bar)
    }
    return Layout(title, cardBoxes, emptyList(), keyBoxes, flip)
  }
}
