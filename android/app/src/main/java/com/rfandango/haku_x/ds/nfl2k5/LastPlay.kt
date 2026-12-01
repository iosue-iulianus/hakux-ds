package com.rfandango.haku_x.ds.nfl2k5

import kotlin.math.roundToInt

/**
 * The last play's result (NFL-25), from the match as the line page last
 * read it (before the snap) and the match after the whistle. Pure, tested
 * (LastPlayTest). The game moves its down to the next spot by the whistle
 * (device, Nov 30, 2026: a touchdown's try already set, the points added),
 * so a score is told by the points, the ball changing hands by the team
 * with it (a turnover by the offense's Turnovers count going up: not a punt
 * or downs), and only then the yards by the ball's spot.
 */
object LastPlay {
  /**
   * What the page says: [headline] the result, [firstDown] when it made one,
   * [next] the next down as the scorebug words it; [lines] the headline in
   * its parts, a line each (the owner, Dec 1, 2026: "53 YARD" / "FIELD GOAL" / "OAK").
   */
  data class Result(
    val headline: String,
    val firstDown: Boolean,
    val next: String?,
    val lines: List<String> = listOf(headline),
    /** the kicker on a kick's score or miss ("Janikowski 11", as the game's strip names him) */
    val player: String? = null,
    /** the [lines] in gold: the big moment's own words (a score, a turnover), as FIRST DOWN (the owner, Dec 1, 2026) */
    val gold: Set<Int> = emptySet(),
  )

  /** The words that name a big moment, drawn in gold. */
  val GOLD_WORDS = setOf("TOUCHDOWN", "FIELD GOAL", "SAFETY", "TURNOVER", "EXTRA POINT", "2-POINT", "CONVERSION")

  /** [fieldGoal]: the play was called from the Field Goal formation (a miss scores nothing); [kicker]: the kicker at the line. */
  fun result(before: Match, after: Match, fieldGoal: Boolean = false, kicker: String? = null): Result {
    val next = next(after)
    val off = before.possession ?: return Result("", false, next)
    val def = 1 - off
    val offCode = before.side(off).code
    val defCode = before.side(def).code
    val gained = after.side(off).score - before.side(off).score
    val allowed = after.side(def).score - before.side(def).score
    val tryPlay = before.phase == TRY
    val turnover = turnover(before, after, off)
    /* the result in its parts, a line each on the page */
    fun yardsLine(y: Int?) = y?.let { listOf("$it YARD") } ?: emptyList()
    val lines = when {
      gained >= 6 -> yardsLine(touchdownYards(before)) + listOf("TOUCHDOWN", offCode)
      allowed >= 6 -> (if (turnover) listOf("TURNOVER,") else emptyList()) + listOf("TOUCHDOWN", defCode)
      gained == 3 -> yardsLine(fieldGoalYards(before)) + listOf("FIELD GOAL", offCode)
      tryPlay && gained == 1 -> listOf("EXTRA POINT", "GOOD")
      tryPlay && gained == 2 -> listOf("2-POINT", "CONVERSION", "GOOD")
      allowed == 2 -> listOf("SAFETY", defCode)
      tryPlay -> listOf("NO GOOD")
      fieldGoal && gained == 0 && allowed == 0 -> yardsLine(fieldGoalYards(before)) + listOf("FIELD GOAL", "NO GOOD")
      after.possession != null && after.possession != off ->
        (if (turnover) listOf("TURNOVER,") else emptyList()) + listOf("${after.side(after.possession).code} BALL")
      else -> yards(before, after)?.let { y ->
        when {
          y > 0 -> listOf("$y YARD GAIN")
          y < 0 -> listOf("${-y} YARD LOSS")
          else -> listOf("NO GAIN")
        }
      } ?: emptyList()
    }
    val headline = lines.joinToString(" ")
    val sameOffense = gained == 0 && allowed == 0 && !tryPlay && after.possession == off
    val firstDown = sameOffense && after.down == 1 && before.down != null && (yards(before, after) ?: 0) > 0
    /* the kicker named on a kick: a field goal or a try's kick, made or not */
    val kick = (gained == 3 || (fieldGoal && gained == 0 && allowed == 0) || (tryPlay && gained == 1) || (tryPlay && fieldGoal && gained == 0))
    val shown = lines.map { it.removeSuffix(",") }
    /* gold for a score or a turnover only: a missed kick's FIELD GOAL stays white */
    val scored = gained > 0 || allowed > 0 || turnover
    val gold = if (scored) shown.indices.filter { shown[it] in GOLD_WORDS }.toSet() else emptySet()
    return Result(headline, firstDown, next, shown, kicker.takeIf { kick }, gold)
  }

  /** The offense ([off]) gave the ball away on the play: its Turnovers count went up (device, Nov 30, 2026: Gamecast's). */
  fun turnover(before: Match, after: Match, off: Int): Boolean {
    val b = before.side(off).stats?.turnovers ?: return false
    val a = after.side(off).stats?.turnovers ?: return false
    return a > b
  }

  /**
   * An offense's touchdown's yards: from the ball's spot before the snap to
   * the goal line it goes toward, rounded up as the scorebug counts the spot
   * (a touchdown from the NO 38 is 38 yards, the game's "for 38 yards.
   * TOUCHDOWN!"); null without the spot or on a try.
   */
  fun touchdownYards(before: Match): Int? {
    if (before.phase == TRY) return null
    val ball = before.ball ?: return null
    val way = before.way ?: return null
    return Match.yards(Match.GOAL - ball * way).takeIf { it in 1..100 }
  }

  /**
   * A field goal's distance as the game gives it: the spot (as the scorebug
   * counts it) plus 17, the end zone's 10 and the hold's 7 (PC, Dec 1, 2026:
   * "37 Yard Attempt" from the JAX 20, the ball exactly 20.0 yards out).
   */
  fun fieldGoalYards(before: Match): Int? = touchdownYards(before)?.let { it + FIELD_GOAL_ADDS }

  /** Yards from the ball's spot before the snap to after the whistle, the offense's way; null without both spots. */
  fun yards(before: Match, after: Match): Int? {
    val b = before.ball ?: return null
    val a = after.ball ?: return null
    val way = before.way ?: return null
    return ((a - b) * way / Match.YARD).roundToInt()
  }

  /** The next down as the scorebug words it ("3rd & 4, DAL 31"), the try, or null. */
  private fun next(m: Match): String? = when {
    m.phase == TRY -> "EXTRA POINT"
    m.downText != null && m.spot != null -> "${m.downText}, ${m.spot}"
    else -> m.downText
  }

  /** The match's phase on a try (device, Nov 30, 2026: 3 from a touchdown's whistle). */
  const val TRY = 3

  /** The end zone and the hold, on top of the spot (the game's "37 Yard Attempt" from the 20). */
  const val FIELD_GOAL_ADDS = 17

  /** The Field Goal formation's name, as the game's playbooks give it (the USA release). */
  const val FIELD_GOAL = "Field Goal"
}
