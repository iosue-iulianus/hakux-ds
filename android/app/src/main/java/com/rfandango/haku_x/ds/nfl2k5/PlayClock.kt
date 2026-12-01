package com.rfandango.haku_x.ds.nfl2k5

import kotlin.math.exp
import kotlin.math.floor

/**
 * The play clock's last five seconds as heartbeats (NFL-26): which second
 * the game shows, when each of :05 to :01 begins, and the border's pulse.
 * Pure, tested (PlayClockTest); PagePresentation draws the border and
 * drives the motor.
 */
object PlayClock {
  /** The beats run from this second down to :01. */
  const val FROM = 5

  /** The second the game's play clock shows: whole seconds plus one (PC, Dec 1, 2026: 21.21 is :22, 3.00 is :04), 0 at the flag. */
  fun shown(clock: Float): Int = if (clock <= 0f) 0 else floor(clock).toInt() + 1

  /**
   * Follows the clock read after read and says when a beat begins: a new
   * second from :05 to :01, only while the clock counts down (a read below
   * the one before), on offense, unpaused. Each second beats once; the clock
   * set again for the next play starts afresh.
   */
  class Watch {
    private var last: Float? = null
    private var beaten = Int.MAX_VALUE

    /** The second whose beat begins with this read, or null. */
    fun update(clock: Float?, offense: Boolean, paused: Boolean): Int? {
      val before = last
      last = clock
      if (clock == null) return null
      if (before == null || clock > before) beaten = Int.MAX_VALUE /* a new play's clock */
      if (!offense || paused || before == null || clock >= before) return null
      val s = shown(clock)
      if (s !in 1..FROM || s >= beaten) return null
      beaten = s
      return s
    }
  }

  /** A beat's length on the border, ms (it fades out within its second). */
  const val BEAT_MS = 700L

  /* the two thumps, "lub" then a softer "dub", ms from the beat's start */
  private const val LUB = 0f
  private const val DUB = 220f

  /**
   * The border's strength [ms] into a beat, 0 to 1: two quick thumps that
   * fade (each a fast rise and an exponential fall), 0 once the beat is over.
   */
  fun pulse(ms: Long): Float {
    if (ms < 0 || ms >= BEAT_MS) return 0f
    val t = ms.toFloat()
    fun thump(at: Float, height: Float): Float {
      val d = t - at
      return when {
        d < 0f -> 0f
        d < 40f -> height * d / 40f
        else -> height * exp(-(d - 40f) / 110f)
      }
    }
    return maxOf(thump(LUB, 1f), thump(DUB, 0.7f)).coerceIn(0f, 1f)
  }

  /** How far in the border's glow reaches, as a share of the screen's width. */
  const val GLOW_DEPTH = 0.05f

  /** The glow's strength [t] of the way in (0 the edge, 1 its inner end): full at the edge, falling smoothly to 0, no steps (the owner, Dec 1, 2026). */
  fun falloff(t: Float): Float {
    val u = (1f - t).coerceIn(0f, 1f)
    return u * u * (3f - 2f * u) /* smoothstep: no kink where it ends */
  }

  /** The motor's double pulse: timings (ms, off then on in turn) and amplitudes, matching [pulse]'s thumps. */
  val VIBRATION_MS = longArrayOf(0, 70, 150, 50)
  val VIBRATION_AMPLITUDE = intArrayOf(0, 255, 0, 170)
}
