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
 * - Between screens (the play call to the line, the line to the snap, a
 *   pause) neither is up for a few frames: the last page is held [hold] ms,
 *   then plain black (the owner). The test page never shows while NFL 2K5
 *   runs.
 */
class PageFlow(private val hold: Long = HOLD) {
  /** What the game shows now: its play-call screen, or the call at the line on the side followed. */
  data class Seen(val call: PlayCall.State?, val line: PlayCall.Line?)

  sealed interface Show {
    /** a play-call screen; [held]: gone, kept on the page meanwhile */
    data class Call(val state: PlayCall.State, val held: Boolean) : Show
    data class Line(val line: PlayCall.Line, val held: Boolean) : Show
    object Black : Show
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
    return Seen(s, line)
  }

  private var heldCall: PlayCall.State? = null
  private var heldLine: PlayCall.Line? = null
  private var heldSince = -1L

  /** Set by [show] when a hold begins: the page redraws once [hold] has run out. */
  var holdBegan = false
    private set

  /** What to draw at [now] (ms, any steady clock). */
  fun show(call: PlayCall.State?, line: PlayCall.Line?, nfl2k5: Boolean, now: Long): Show {
    holdBegan = false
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
      else -> Show.Black
    }
  }

  companion object {
    /** ms a page is held once its screen has gone (the next comes within it) */
    const val HOLD = 1000L

    /** A new call at the line (an audible called, the other side's): the line page's picks, hot routes and audible cards go. */
    fun lineChanged(old: PlayCall.Line?, new: PlayCall.Line?): Boolean = new?.call != old?.call || new?.defense != old?.defense
  }
}
