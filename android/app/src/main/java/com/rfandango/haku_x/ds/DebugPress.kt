package com.rfandango.haku_x.ds

/**
 * Presses from adb, for checking the page on the device without a hand on
 * the controller: `setprop debug.hakux.ds.press STEPS[#tag]` (a new value
 * each time; the tag only makes it new) queues STEPS into player 1's pad
 * through the same queue the page's taps use ([Pad]). STEPS is a comma list
 * of steps, each one or more button names joined by `+` (`DOWN,DOWN,A`,
 * `RS_UP+B`); a step may end in `/N` to hold it N frames (`A/30`). Android's
 * injected key events never reach the game (the core reads the controller
 * itself), hence this. A debugging tool: unset, nothing happens.
 */
class DebugPress {
  companion object {
    private const val PROP = "debug.hakux.ds.press"

    private val NAMES = mapOf(
      "UP" to Pad.UP, "DOWN" to Pad.DOWN, "LEFT" to Pad.LEFT, "RIGHT" to Pad.RIGHT,
      "START" to Pad.START, "BACK" to Pad.BACK, "LTHUMB" to Pad.LTHUMB, "RTHUMB" to Pad.RTHUMB,
      "A" to Pad.A, "B" to Pad.B, "X" to Pad.X, "Y" to Pad.Y,
      "BLACK" to Pad.BLACK, "WHITE" to Pad.WHITE, "LT" to Pad.LT, "RT" to Pad.RT,
      "RS_UP" to Pad.RS_UP, "RS_DOWN" to Pad.RS_DOWN, "RS_LEFT" to Pad.RS_LEFT, "RS_RIGHT" to Pad.RS_RIGHT,
      "LS_UP" to Pad.LS_UP, "LS_DOWN" to Pad.LS_DOWN, "LS_LEFT" to Pad.LS_LEFT, "LS_RIGHT" to Pad.LS_RIGHT,
    )

    /** The steps a value asks for, or null when it isn't one (an unknown name, a bad hold). */
    fun parse(v: String): List<Pad.Step>? {
      val seq = v.substringBefore('#').trim()
      if (seq.isEmpty()) return null
      return seq.split(',').map { step ->
        val hold = step.substringAfter('/', "").let { if (it.isEmpty()) Pad.DOWN_FRAMES else it.toIntOrNull() ?: return null }
        if (hold !in 1..255) return null
        var bits = 0
        for (n in step.substringBefore('/').split('+')) bits = bits or (NAMES[n.trim().uppercase()] ?: return null)
        Pad.Step(bits, down = hold)
      }
    }
  }

  private var last: String? = null

  /** From the page's watch: the presses when the property has a new value. */
  fun poll() {
    val v = Props.get(PROP)
    if (last == null) { /* the value found at start isn't a request */
      last = v
      return
    }
    if (v == last) return
    last = v
    if (v.isEmpty()) return
    val steps = parse(v)
    if (steps == null) {
      DsLog.i("debug press: '$v' isn't STEPS[#tag] (names ${NAMES.keys.joinToString(" ")})")
      return
    }
    val ok = Pad.press(*steps.toTypedArray())
    DsLog.i("debug press $v: ${if (ok) "queued" else "queue full"}")
  }
}
