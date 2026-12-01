package com.rfandango.haku_x.ds.nfl2k5

import com.rfandango.haku_x.ds.GameMemory

/**
 * What the page shows from one moment to the next in NFL 2K5, apart from
 * drawing it (no Android here: SequencePlaybackTest plays snapshot tapes
 * through it). PagePresentation reads the game through [watch] ten times a
 * second and draws whatever [show] says.
 *
 * - The side at the line: the one the player last called for, told by the
 *   called formation's spots (a defense's all at or past the line); the
 *   caller's team index alone showed the offense's page on defense.
 * - Between screens (the play call to the line, the line to the snap) neither
 *   is up for a few frames: the last page is held [hold] ms, then plain black
 *   (the owner). The test page never shows while NFL 2K5 runs.
 * - In a game ([Match]): paused, the pause page at once (NFL-20); once the
 *   hold has run out, the pregame and a quarter's end show their break page
 *   (NFL-23) instead of black. The play itself stays black; from the whistle
 *   until the next screen, the last play (NFL-25: the after-play phases,
 *   where the game's replays run), once a snap was seen from the line page.
 */
class PageFlow(private val hold: Long = HOLD) {
  /** What the game shows now: its play-call screen, or the call at the line on the side followed. */
  data class Seen(val call: PlayCall.State?, val line: PlayCall.Line?, val match: Match? = null, val paused: Boolean = false, val phase: Int? = null)

  /** What a break page is for (NFL-23). */
  enum class Break { PREGAME, PERIOD_END }

  sealed interface Show {
    /** a play-call screen; [held]: gone, kept on the page meanwhile */
    data class Call(val state: PlayCall.State, val held: Boolean) : Show
    data class Line(val line: PlayCall.Line, val held: Boolean) : Show
    object Black : Show
    /** the game paused in a game: its summary and RESUME (NFL-20) */
    data class Pause(val match: Match) : Show
    /** a break in a game: its summary, no keys (NFL-23) */
    data class Breaks(val match: Match, val kind: Break) : Show
    /** the play just run, after its whistle (NFL-25): the call as the line page had it at the snap, and its result */
    data class Last(val line: PlayCall.Line, val result: LastPlay.Result, val match: Match) : Show
    /** the test page (another game, or NFL 2K5 not yet recognised) */
    object Test : Show
  }

  var lastTeam = 0
    private set
  var lastDefense = false
    private set

  /** The game's state now, the side followed at the line kept from the last play-call screen. */
  fun watch(m: GameMemory): Seen {
    val s = PlayCall.read(m)
    if (s != null) {
      lastTeam = s.team
      lastDefense = s.spots?.all { it.y >= 0 } ?: (s.team == 1)
    }
    val line = if (s != null) null else
      (0..1).mapNotNull { PlayCall.readLine(m, it) }.firstOrNull { it.defense == lastDefense } ?: PlayCall.readLine(m, lastTeam)
    return Seen(s, line, Match.read(m), PlayCall.paused(m), PlayCall.phase(m))
  }

  private var heldCall: PlayCall.State? = null
  private var heldLine: PlayCall.Line? = null
  private var heldSince = -1L
  /* a break page kept on (NFL-23) and the clock it waits to see move */
  private var keptBreak: Show.Breaks? = null
  private var stillClock: Float? = null
  /* the last play (NFL-25): the line page's call and the match it last read, and whether the snap followed */
  private var lastLine: PlayCall.Line? = null
  private var lineMatch: Match? = null
  private var snapped = false

  /** Set by [show] when a hold begins: the page redraws once [hold] has run out. */
  var holdBegan = false
    private set

  /** What to draw at [now] (ms, any steady clock); [match], [paused] and the play's [phase] as [watch] read them. */
  fun show(call: PlayCall.State?, line: PlayCall.Line?, nfl2k5: Boolean, now: Long, match: Match? = null, paused: Boolean = false, phase: Int? = null): Show {
    holdBegan = false
    lastPlay(call, line, match, phase)
    if (paused || call != null || line != null) {
      keptBreak = null
      stillClock = null
    }
    if (paused && match != null && nfl2k5) {
      /* the pause is no screen change: no hold before it, none after (the next screen comes up afresh) */
      heldCall = null
      heldLine = null
      heldSince = -1L
      return Show.Pause(match)
    }
    if (call != null) {
      heldCall = call
      heldLine = null
      heldSince = -1L
      return Show.Call(call, held = false)
    }
    if (line != null) {
      heldLine = line
      heldCall = null
      heldSince = -1L
      return Show.Line(line, held = false)
    }
    if (!nfl2k5) return Show.Test
    if (heldSince < 0) {
      heldSince = now
      holdBegan = true
    }
    val c = heldCall
    val l = heldLine
    return when {
      now - heldSince <= hold && c != null -> Show.Call(c, held = true)
      now - heldSince <= hold && l != null -> Show.Line(l, held = true)
      else -> breakPage(match).let { b -> if (b == Show.Black) last(match, phase) ?: b else b }
    }
  }

  /* Follows the play for its last-play page: the line page's call and match up to the snap, a snap seen, a new screen clearing it. */
  private fun lastPlay(call: PlayCall.State?, line: PlayCall.Line?, match: Match?, phase: Int?) {
    when {
      call != null -> {
        lastLine = null
        lineMatch = null
        snapped = false
      }
      line != null -> {
        lastLine = line
        lineMatch = match
        snapped = false
      }
      lastLine != null && phase in SNAP -> snapped = true
    }
  }

  /** The last play's page, after the whistle of a play snapped from the line page, in a game; else null. */
  private fun last(match: Match?, phase: Int?): Show? {
    val l = lastLine ?: return null
    val before = lineMatch ?: return null
    if (!snapped || match == null || phase !in AFTER) return null
    val kicker = l.kicker?.let { "${it.name} ${it.number}" }
    return Show.Last(l, LastPlay.result(before, match, fieldGoal = l.formation.equals(LastPlay.FIELD_GOAL, ignoreCase = true), kicker = kicker), match)
  }

  /**
   * A break page, or black. The game sets the next period (its clock full)
   * while its quarter-break show is still on (device, Nov 29, 2026: period 2,
   * 5:00, a few seconds into the END OF 1ST QUARTER show): a break page stays
   * until a screen comes up, the game pauses, or the clock moves (the ball
   * live again).
   */
  private fun breakPage(match: Match?): Show {
    val kind = breakOf(match)
    if (match != null && kind != null) {
      return Show.Breaks(match, kind).also {
        keptBreak = it
        stillClock = null
      }
    }
    val kept = keptBreak ?: return Show.Black
    if (match == null) {
      keptBreak = null
      return Show.Black
    }
    val still = stillClock ?: match.clock.also { stillClock = it }
    if (match.clock == still) return kept
    keptBreak = null
    stillClock = null
    return Show.Black
  }

  companion object {
    /** The break a match is in, or null (the play, the huddle: black). */
    fun breakOf(m: Match?): Break? = when {
      m == null -> null
      m.period == 0 -> Break.PREGAME
      m.periodOver -> Break.PERIOD_END
      else -> null
    }

    /** ms a page is held once its screen has gone (the next comes within it) */
    const val HOLD = 1000L

    /** The play's phases (PlayCall.phase, device, Nov 30, 2026): 3 the snap, 4 the play; 5 after the whistle, 6 the after-play scenes and replays. */
    val SNAP = 3..4
    val AFTER = 5..6

    /** A new call at the line (an audible called, the other side's): the line page's picks, hot routes and audible cards go. */
    fun lineChanged(old: PlayCall.Line?, new: PlayCall.Line?): Boolean = new?.call != old?.call || new?.defense != old?.defense
  }
}
