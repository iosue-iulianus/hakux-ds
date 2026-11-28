package com.rfandango.haku_x.ds.nfl2k5

/**
 * Where the play-call split (the GPU's: hw/xbox/hle/ds_split.h) finds things
 * in NFL 2K5's frame, and what the top screen keeps. The frame is 720 x 480,
 * its picture the 640 x 448 at (40, 16) the Duo shows. Two layouts:
 *
 * - Practice: the 3D view fills the frame, the panel across its top (from
 *   the PC's frames, FINDINGS.md session 9). The top screen: the frame
 *   before its overlay.
 * - A game: the game draws its 3D view in a window at the top right beside
 *   its LAST PLAY box, the score bar along the top, the panel along the
 *   bottom (from the Duo's top screen, Nov 28, 2026). The owner's choice:
 *   the top screen shows the window scaled up to the whole picture with the
 *   score bar over it where it was; LAST PLAY goes; the panel goes to the
 *   bottom screen.
 */
object Split {
  data class Rect(val x: Int, val y: Int, val w: Int, val h: Int) {
    val aspect: Float get() = w.toFloat() / h
  }

  data class Layout(
    val name: String,
    val panel: Rect,
    /** the game's 3D window and where it goes on top (null: the frame as it is) */
    val window: Rect? = null,
    val to: Rect? = null,
    /** the finished frame's pieces put back on top (the score bar) */
    val keep: List<Rect> = emptyList(),
  ) {
    /** The 20 ints the core takes (DsNative.nativeSplit). */
    fun ints(): IntArray {
      val none = Rect(0, 0, 0, 0)
      return listOf(panel, window ?: none, to ?: none, keep.getOrNull(0) ?: none, keep.getOrNull(1) ?: none)
        .flatMap { listOf(it.x, it.y, it.w, it.h) }.toIntArray()
    }
  }

  /** The whole picture the Duo shows. */
  val PICTURE = Rect(40, 16, 640, 448)

  /* the panel spans about (10, 56) to (612, 245) of the picture on the PC's frames; two pixels kept round it */
  val PRACTICE = Layout("practice", panel = Rect(48, 70, 606, 193))

  /* measured on the Duo's top screen (1920 x 1080 for the picture: 3 x 2.41 a frame pixel) */
  val GAME = Layout(
    "game",
    panel = Rect(122, 262, 458, 181),
    window = Rect(327, 92, 248, 176),
    to = PICTURE,
    keep = listOf(Rect(122, 47, 458, 37)),
  )

  /** Practice plays on its own field (stadium 32: `s32ad.iff`); a game on a club's. */
  fun of(field: EndZones.Field?): Layout = if (field?.stadium?.startsWith("s32") == true) PRACTICE else GAME
}
