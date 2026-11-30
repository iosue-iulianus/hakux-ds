package com.rfandango.haku_x.ds.nfl2k5

import com.rfandango.haku_x.ds.GameMemory
import kotlin.math.abs
import kotlin.math.ceil

/**
 * The match as the game keeps it (score, clock, down, team stats), read from
 * its memory, never written: the pause page, the score strip and the break
 * pages (rules NFL-20 to NFL-23). The addresses are the USA release's .bss;
 * most were first named by 2K5Remade's notes (documentation only) and each
 * was checked against the game's own scorebug and Gamecast on the Duo
 * (ds/docs/nfl2k5.md, the measured table).
 *
 * Null unless every value passes its checks, and null outside a game:
 * Practice and the front end leave a last game's values in memory.
 */
data class Match(
  /** 0 the pregame show, 1 to 4 the quarters, 5 on overtime */
  val period: Int,
  /** seconds left in the period */
  val clock: Float,
  /** the game's phase: 0 pregame or the toss, 1 a safety kick, 2 a kickoff, 3 a try, 4 a scrimmage down */
  val phase: Int,
  val away: Side,
  val home: Side,
  /** the team with the ball: 0 away, 1 home, null neither */
  val possession: Int?,
  /** 1 to 4 on a scrimmage down, else null */
  val down: Int?,
  /** yards to go (rounded up, as the game's scorebug), null with no down */
  val toGo: Int?,
  /** the line to gain is the goal line ("& Goal") */
  val goal: Boolean,
  /** the ball's spot as the scorebug words it ("OAK 19", "50"), null with no down */
  val spot: String?,
  /** the ball's spot along the field (z, cm from midfield), null with no down: the last play's yards (NFL-25) */
  val ball: Float? = null,
  /** the way the offense goes in z (+1 or -1, toward its line to gain), null with no down */
  val way: Int? = null,
) {
  data class Side(val code: String, val score: Int, val timeouts: Int, val stats: Stats?)

  /** The game's Gamecast Team Stats, the ones the page shows. */
  data class Stats(
    val firstDowns: Int,
    val passing: Int,
    val rushing: Int,
    val thirdMade: Int,
    val thirdTried: Int,
    val penalties: Int,
    val penaltyYards: Int,
    /** the game's Turnovers: the team's own giveaways (the last play's TURNOVER, NFL-25) */
    val turnovers: Int = 0,
  ) {
    /** the game's Total Yards: passing and rushing (72 = 69 + 3 on its page) */
    val total: Int get() = passing + rushing
  }

  fun side(i: Int): Side = if (i == 0) away else home

  /** The quarter as the scorebug writes it: 1st to 4th, OT (OT2 ...). */
  val quarter: String get() = quarterName(period)

  /** The clock as m:ss, the seconds rounded up (as the scorebug: 168.47 s is 2:49). */
  val clockText: String get() = clockText(clock)

  /** "1st & 10", "3rd & Goal"; null with no scrimmage down. */
  val downText: String?
    get() {
      val d = down ?: return null
      val n = toGo ?: return null
      return "${ordinal(d)} & ${if (goal) "Goal" else n.toString()}"
    }

  /** The clock has run out in a quarter (its end: a break page). */
  val periodOver: Boolean get() = period >= 1 && clock <= 0f

  companion object {
    /* the match */
    private const val MODE = 0xA9288C /* u32: 3 in a game, 5 in Practice (0 the front end, 1 loading: 2K5Remade's notes) */
    private const val CLOCK = 0xE6028C /* ptr: the period's clock, f32 seconds left at +0x10; 0 no match */
    private const val PERIOD = 0xE602C4 /* u32: 0 pregame, 1 to 4, then overtime */
    private const val PERIOD_LENGTH = 0xE602B0 /* f32 seconds */
    private const val PHASE = 0xE602B4 /* u32: 4 a scrimmage down */
    private const val AWAY = 0xE5FC60 /* the away team's object */
    private const val HOME = 0xE5FC20 /* the home team's object */
    private const val POSSESSION = 0xE60280 /* ptr: the team object with the ball */
    private const val DOWNS = 0xE602EC /* ptr: +4 down, +0x18 the ball's z, +0x28 the line to gain's z (f32 cm) */
    private const val AWAY_BOOK = 0xB30810 /* UTF-16: the away team's playbook file, "NE-pb.iff" */
    private const val HOME_BOOK = 0xB307D0

    /* a team object */
    private const val SCORE = 0x08 /* ptr: u32 points, u32 timeouts left */
    private const val STATS = 0x18 /* ptr: the team's stats, below */

    /* the team's stats (the Gamecast page's) */
    private const val FIRST_DOWNS = 0x214 /* u32 */
    private const val PASSING = 0x128 /* i16 yards */
    /* f32: the yards the team allowed, rushing (its opponent's Rushing Yards; device, Nov 30, 2026: NO 29 and DAL
     * 40 as Gamecast showed them, where the i16 at +0x110 held 1 and -1; NE's 3 in the NE-OAK captures) */
    private const val RUSHING_ALLOWED = 0x20C
    private const val TURNOVERS = 0xF2 /* u8: the team's own giveaways (device, Nov 30, 2026: NO 2, DAL 4 as Gamecast); +0xF3 its takeaways */
    private const val THIRD_TRIED = 0x218 /* u32 */
    private const val THIRD_MADE = 0x21C /* u32 */
    private const val PENALTIES = 0x240 /* u32 */
    private const val PENALTY_YARDS = 0x244 /* f32 */

    const val GAME = 3
    private val NOT_GAMES = setOf(0, 1, 5) /* the front end, loading, Practice */

    const val YARD = 91.44f /* cm */
    /** the goal line's z either way, cm from midfield */
    const val GOAL = 50f * YARD

    /** The match now, or null: not in a game, or a value fails its check. */
    fun read(m: GameMemory): Match? = try {
      read0(m)
    } catch (e: IllegalArgumentException) { /* an address not mapped: no match */
      null
    }

    private fun read0(m: GameMemory): Match? {
      if (m.phys(MODE) < 0 || m.u32(MODE) in NOT_GAMES) return null
      val clockAt = m.u32(CLOCK)
      if (clockAt == 0) return null
      val clock = m.f32(clockAt + 0x10)
      val period = m.u32(PERIOD)
      val length = m.f32(PERIOD_LENGTH)
      if (period !in 0..12 || !(clock >= 0f && clock < 4000f) || !(length > 0f && length < 4000f)) return null
      val phase = m.u32(PHASE)
      if (phase !in 0..4) return null
      val away = side(m, AWAY, AWAY_BOOK, HOME) ?: return null
      val home = side(m, HOME, HOME_BOOK, AWAY) ?: return null
      val possession = when (m.u32(POSSESSION)) {
        AWAY -> 0
        HOME -> 1
        else -> null
      }
      val downs = m.u32(DOWNS)
      var down: Int? = null
      var toGo: Int? = null
      var goal = false
      var spot: String? = null
      var ballZ: Float? = null
      var way: Int? = null
      if (phase == 4 && downs != 0 && possession != null) {
        val d = m.u32(downs + 4)
        val ball = m.f32(downs + 0x18)
        val line = m.f32(downs + 0x28)
        if (d in 1..4 && abs(ball) <= GOAL + YARD && abs(line) <= GOAL + YARD && ball != line) {
          down = d
          toGo = yards(abs(line - ball))
          goal = abs(line) >= GOAL - 1f
          val offense = if (possession == 0) away.code else home.code
          val defense = if (possession == 0) home.code else away.code
          way = if (line > ball) 1 else -1
          spot = spot(ball, way, offense, defense)
          ballZ = ball
        }
      }
      return Match(period, clock, phase, away, home, possession, down, toGo, goal, spot, ballZ, way)
    }

    /** A team's side; its rushing yards are what [opponent] allowed. */
    private fun side(m: GameMemory, team: Int, book: Int, opponent: Int): Side? {
      val score = m.u32(team + SCORE)
      if (score == 0) return null
      val points = m.u32(score)
      val timeouts = m.u32(score + 4)
      if (points !in 0..250 || timeouts !in 0..9) return null
      val code = code(m.utf16(book, 16)) ?: return null
      return Side(code, points, timeouts, stats(m, m.u32(team + STATS), m.u32(opponent + STATS)))
    }

    private fun stats(m: GameMemory, at: Int, opponent: Int): Stats? = try {
      if (at == 0 || opponent == 0) null else {
        val s = Stats(
          firstDowns = m.u32(at + FIRST_DOWNS),
          passing = m.u16(at + PASSING).toShort().toInt(),
          rushing = m.f32(opponent + RUSHING_ALLOWED).let { if (it > -500f && it < 2000f) Math.round(it) else -1000 },
          thirdMade = m.u32(at + THIRD_MADE),
          thirdTried = m.u32(at + THIRD_TRIED),
          penalties = m.u32(at + PENALTIES),
          penaltyYards = m.f32(at + PENALTY_YARDS).let { if (it >= 0f && it < 2000f) Math.round(it) else -1 },
          turnovers = m.u8(at + TURNOVERS),
        )
        val ok = s.firstDowns in 0..200 && s.passing in -500..2000 && s.rushing in -500..2000 &&
          s.thirdTried in 0..100 && s.thirdMade in 0..s.thirdTried && s.penalties in 0..100 && s.penaltyYards >= 0 && s.turnovers in 0..50
        if (ok) s else null
      }
    } catch (e: IllegalArgumentException) {
      null
    }

    /** A team's code from its playbook file's name ("NE-pb.iff": NE), or null when it isn't one. */
    fun code(book: String?): String? {
      val c = book?.substringBefore('-', "") ?: return null
      return c.takeIf { it.length in 2..4 && it.all { ch -> ch in 'A'..'Z' || ch in '0'..'9' } }
    }

    /** Yards as the scorebug counts them: rounded up (27.77 is 28), a hair's float error forgiven. */
    fun yards(cm: Float): Int = maxOf(0, ceil(cm / YARD - 0.01f).toInt())

    /**
     * The ball's spot as the scorebug words it: the yard line counted from
     * the nearer goal, rounded up (OAK 18.3 shows OAK 19), named for the team
     * whose half it is: the offense's own when the ball is behind midfield
     * on its way ([direction] the way it goes in z, +1 or -1); 50 at midfield.
     */
    fun spot(ballZ: Float, direction: Int, offense: String, defense: String): String {
      val fromGoal = 50 - abs(ballZ) / YARD
      val line = maxOf(1, ceil(fromGoal - 0.01f).toInt())
      if (line >= 50) return "50"
      val own = (ballZ < 0) == (direction > 0)
      return "${if (own) offense else defense} $line"
    }

    fun quarterName(period: Int): String = when (period) {
      0 -> "Pregame"
      in 1..4 -> ordinal(period)
      5 -> "OT"
      else -> "OT${period - 4}"
    }

    fun clockText(seconds: Float): String {
      val s = maxOf(0, ceil(seconds - 0.001f).toInt())
      return "%d:%02d".format(s / 60, s % 60)
    }

    fun ordinal(n: Int): String = when (n) {
      1 -> "1st"
      2 -> "2nd"
      3 -> "3rd"
      else -> "${n}th"
    }
  }
}
