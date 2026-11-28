package com.rfandango.haku_x.ds

/**
 * Player 1's buttons as the second screen presses them: each a press as the
 * player would make it, through the core's queue (native/ds/ds.h). While a
 * sequence plays the player's own controller is held back.
 */
object Pad {
  /* NC_PAD_* (native/dev/usb.h) */
  const val UP = 0x0001
  const val DOWN = 0x0002
  const val LEFT = 0x0004
  const val RIGHT = 0x0008
  const val START = 0x0010
  const val BACK = 0x0020
  const val LTHUMB = 0x0040
  const val RTHUMB = 0x0080

  /* analog buttons: NcPadState.analog's index, as bits above the digital ones */
  const val A = 1 shl 16
  const val B = 1 shl 17
  const val X = 1 shl 18
  const val Y = 1 shl 19
  const val BLACK = 1 shl 20
  const val WHITE = 1 shl 21
  const val LT = 1 shl 22
  const val RT = 1 shl 23

  /* the sticks, held fully with a step's buttons (NcDsStep.sticks): the right stick's x and y, then the left's */
  const val RS_RIGHT = 1 shl 24
  const val RS_LEFT = 2 shl 24
  const val RS_UP = 1 shl 26
  const val RS_DOWN = 2 shl 26
  const val LS_RIGHT = 1 shl 28
  const val LS_LEFT = 2 shl 28
  const val LS_UP = 1 shl 30
  const val LS_DOWN = 2 shl 30

  /** Frames a press is held and let go by default: about 50 ms each at 60 fps. */
  const val DOWN_FRAMES = 3
  const val UP_FRAMES = 3

  /** One press of buttons (digital and analog bits together). */
  class Step(val buttons: Int, val down: Int = DOWN_FRAMES, val up: Int = UP_FRAMES)

  /** Presses, one after another; false when the queue is full. */
  fun press(vararg steps: Step): Boolean {
    val v = IntArray(steps.size * 2)
    steps.forEachIndexed { i, s ->
      v[2 * i] = s.buttons
      v[2 * i + 1] = (s.down and 0xFF) or ((s.up and 0xFF) shl 8)
    }
    return try {
      DsNative.nativePress(v)
    } catch (e: UnsatisfiedLinkError) {
      false
    }
  }

  fun press(buttons: Int): Boolean = press(Step(buttons))

  /** Presses still queued or playing. */
  fun pending(): Int = try {
    DsNative.nativePending()
  } catch (e: UnsatisfiedLinkError) {
    0
  }
}
