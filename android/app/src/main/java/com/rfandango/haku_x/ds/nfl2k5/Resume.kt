package com.rfandango.haku_x.ds.nfl2k5

import com.rfandango.haku_x.ds.Pad

/**
 * The pause page's RESUME (rule NFL-21): the game's own presses until its
 * pause ends, never a memory write. Which press closes the pause depends on
 * the screen the player is on, and the page can't see that, only the pause
 * count (device, Nov 29, 2026):
 *
 * - Start's menu: B resumes (Start too);
 * - Gamecast, Options: B backs out to the menu (Start does nothing);
 * - a replay: Start closes it to the menu (B does nothing).
 *
 * So B, then Start, in turn, [gap] ms apart, while the game is still paused,
 * [MAX] presses at most. Pure: the page asks [step] what to press.
 */
class Resume(private val gap: Long = GAP) {
  var active = false
    private set
  private var presses = 0
  private var lastAt = 0L

  fun start() {
    active = true
    presses = 0
  }

  /** The buttons to press at [now] (ms), or 0: none now (the game resumed, or wait). */
  fun step(paused: Boolean, now: Long): Int {
    if (!active) return 0
    if (!paused || presses >= MAX) {
      active = false
      return 0
    }
    if (presses > 0 && now - lastAt < gap) return 0
    lastAt = now
    return if (presses++ % 2 == 0) Pad.B else Pad.START
  }

  companion object {
    const val GAP = 700L
    const val MAX = 6
  }
}
