package com.rfandango.haku_x.ds.nfl2k5

/**
 * How a card frames the field (rule NFL-7 in ds/docs/nfl2k5.md): the scales
 * across and in depth, in pixels a centimetre, where the line of scrimmage
 * lies from the field's top, and the size the game's sprites are drawn at.
 * Pure arithmetic, tested on its own.
 *
 * The plays: as the game's play art draws them (measured on the PC
 * harness's captures, Nov 28, 2026: tools/check-nfl2k5.sh):
 * - one scale across and in depth (square in the game's own pixels; the
 *   PC's 16:9 picture had stretched it), the card [GAME_ACROSS] cm wide:
 *   the line's boxes, 152 cm apart, 4.3 % of the card's width (the
 *   wideouts, 13.7 m out, 39 % of it from the middle);
 * - the line of scrimmage 59.5 % down the field on offense (the line's
 *   boxes and the players on it centred on it), 68 % on defense;
 * - every playcall_icons sprite drawn as its whole 32-texel cell at one
 *   size, [SPRITE] of the card's width (the orbs' 23 texels then about
 *   12 % of it, as the game's);
 * - the defense's depth at 0.9 of its across scale (its linebackers, its
 *   zones and the deep thirds off the card's top as the game's);
 * - the turf behind is the stadium's own, much closer than the players: about
 *   its lines every 10 yards [TURF_TEN] of the card's height apart (a
 *   hash tick each yard between: the Away 10's goal line where the game
 *   draws it), its hash marks (564 cm apart) [TURF_HASHES] of its width.
 *
 * The formation card (wide): depth at 0.6 of the across scale of about
 * 12 m either side, the offense from just ahead of the line to its
 * backfield, the defense the line low; the window centred in the card.
 */
data class Framing(
  val sx: Float, val sy: Float, val lineFromTop: Float, val sprite: Float, val perspective: Float = 0f,
  /** The turf's own scales, pixels a centimetre across and in depth (the stadium's field, closer than the players). */
  val turfX: Float = sx, val turfY: Float = sy,
) {
  /**
   * Pixels up the card from the line for a depth of d cm (up the card:
   * downfield on offense, deep on defense): the game's play art draws in
   * perspective, depth squeezed as it goes away ([PERSPECTIVE]).
   */
  fun up(d: Float): Float = if (perspective > 0f) d * sy / (1f + d / perspective) else d * sy

  /** The line's spacing on the card, in pixels (152 cm). */
  val unit: Float get() = 152f * sx
  val squareHalf: Float get() = unit * 0.36f
  val ringRadius: Float get() = unit * 0.5f
  val crossHalf: Float get() = unit * 0.65f
  val orbHalf: Float get() = maxOf(unit * 0.95f, 14f)

  companion object {
    const val YARD = 91.44f /* cm */
    const val ACROSS = 3100f /* cm shown across the formation card */
    /** cm across a play card, as the game's play art (its boxes 152 cm apart, 4.7 % of a card). */
    const val GAME_ACROSS = 3540f
    /** A playcall_icons cell (32 texels) drawn on a play card: this share of the card's width. */
    const val SPRITE = 0.167f
    /** The line of scrimmage from a play card's field top, as a share of its height. */
    const val OFFENSE_LINE = 0.595f
    const val DEFENSE_LINE = 0.68f
    /** The turf on a play card: 10 yards (its lines' spacing) this share of its height; the hash marks this share of its width apart. */
    const val TURF_TEN = 0.395f
    const val TURF_HASHES = 0.53f
    const val HASH_APART = 564f /* cm, the hash marks' two columns */

    /** The defense's depth, to its across scale (its deep thirds then off the card's top, as the game's). */
    const val DEFENSE_DEPTH = 0.9f

    /**
     * A play card's field, width to height: the game's play cells' shape as
     * the Duo shows them (about 430 x 300 at 1920 x 1080: 1.43; the PC's
     * captures, 185 x 124 game pixels: 1.49).
     */
    const val PLAY_FIELD_ASPECT = 1.45f

    /** The formation card's window of yards: (ahead of the line, behind it). */
    fun window(defense: Boolean): Pair<Float, Float> = if (defense) 14f to 2f else 2.5f to 9f

    /** The formation card's depth to its across scale (the owner: 0.78 looked a little squashed). */
    const val FORMATION_DEPTH = 0.9f

    /** Room kept past the widest player's ring on the formation card, cm. */
    const val FORMATION_PAD = 60f

    /**
     * [widest]: on the formation card, the widest player's distance from the
     * ball (cm): the card zoomed so he sits just inside its side, his ring
     * whole with a little room ([FORMATION_PAD]); not past twice [ACROSS]'s
     * scale (a tight formation), nor wider than [ACROSS] shows.
     */
    fun of(width: Float, height: Float, formationCard: Boolean, defense: Boolean, widest: Float? = null): Framing {
      if (!formationCard) {
        val s = width / GAME_ACROSS
        return Framing(
          s, if (defense) s * DEFENSE_DEPTH else s, height * if (defense) DEFENSE_LINE else OFFENSE_LINE, width * SPRITE,
          turfX = width * TURF_HASHES / HASH_APART, turfY = height * TURF_TEN / (10f * YARD),
        )
      }
      val (ahead, behind) = window(defense)
      val base = width / ACROSS
      /* half the card holds the widest player, half his ring (0.675 of the line's spacing) and the room */
      val sx = widest?.let { ((width / 2f) / (it + 152f * 0.675f + FORMATION_PAD)).coerceIn(base, base * 2f) } ?: base
      val fit = height / ((ahead + behind) * YARD)
      val sy = minOf(sx * FORMATION_DEPTH, fit)
      val line = (height - (ahead + behind) * YARD * sy) / 2f + ahead * YARD * sy
      /* the turf as the play cards' (closer than the players), to the card's size */
      return Framing(sx, sy, line, ringSprite(sx), turfX = width * TURF_HASHES / HASH_APART, turfY = height * TURF_TEN / (10f * YARD))
    }

    /** The formation card's rings: a ring cell as wide as the line's spacing and a third. */
    private fun ringSprite(sx: Float) = 152f * sx * 1.35f
  }
}
