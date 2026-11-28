package com.rfandango.haku_x.ds.nfl2k5

/**
 * How a card frames the field (rule NFL-7 in ds/docs/nfl2k5.md): the scales
 * across and in depth, in pixels a centimetre, and where the line of
 * scrimmage lies from the field's top. Pure arithmetic, tested on its own.
 *
 * - Across: about 15.5 m either side of the ball, so the wideouts (13.7 m
 *   out) sit just inside the edge and the slots apart from them; the line's
 *   spacing then about 5 % of the card's width, as on the game's cards.
 * - Markers in the game's proportions: orbs about 10 % of the card's width,
 *   the defenders' x's about 6.5 % (the Duo, Nov 28),
 *   the linemen's squares 0.72 of their spacing (gaps between), rings as
 *   wide as half the spacing either side.
 * - The plays (the game's play art): the window of yards fills the card's
 *   height, as the game shows it: offense 10 yards ahead of the line and 8
 *   behind, defense 13 ahead (its deep men) and 2 behind.
 * - The formation card (wide): depth at 0.6 of the across scale of about
 *   12 m either side (the game's proportion), the offense from just ahead
 *   of the line to its backfield, the defense the line low; the window
 *   centred in the card.
 */
data class Framing(val sx: Float, val sy: Float, val lineFromTop: Float) {
  /** The line's spacing on the card, in pixels (152 cm). */
  val unit: Float get() = 152f * sx
  val squareHalf: Float get() = unit * 0.36f
  val ringRadius: Float get() = unit * 0.5f
  val crossHalf: Float get() = unit * 0.65f
  val orbHalf: Float get() = maxOf(unit * 0.95f, 14f)

  companion object {
    const val YARD = 91.44f /* cm */
    const val ACROSS = 3100f /* cm shown across a card */
    /**
     * A play card's field, width to height: the game's play cells' shape as
     * the Duo shows them (about 430 x 300 at 1920 x 1080: 1.43; the PC's
     * 16:9 shots un-stretched agree, about 1.45; the owner: our play boxes
     * smaller than the game's at 1.7), so its window of yards draws at the
     * game's depth scale and the quarterback sits under the center.
     */
    const val PLAY_FIELD_ASPECT = 1.45f

    /** The window of yards shown: (ahead of the line, behind it). */
    fun window(formationCard: Boolean, defense: Boolean): Pair<Float, Float> = when {
      defense && formationCard -> 14f to 2f
      defense -> 13f to 2f
      formationCard -> 2.5f to 9f
      else -> 10f to 8f
    }

    fun of(width: Float, height: Float, formationCard: Boolean, defense: Boolean): Framing {
      val (ahead, behind) = window(formationCard, defense)
      val sx = width / ACROSS
      val fit = height / ((ahead + behind) * YARD)
      val sy = if (formationCard) minOf(width / 2400f * 0.6f, fit) else fit
      val line = (height - (ahead + behind) * YARD * sy) / 2f + ahead * YARD * sy
      return Framing(sx, sy, line)
    }
  }
}
