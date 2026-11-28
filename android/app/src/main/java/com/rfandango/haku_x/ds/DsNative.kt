package com.rfandango.haku_x.ds

import android.graphics.Bitmap
import java.nio.ByteBuffer

/** The core's calls for the second screen (native/ds/ds_jni.c). */
object DsNative {
  /** Guest physical RAM, a direct buffer over the core's own view, or null before the game has booted. */
  @JvmStatic external fun nativeRam(): ByteBuffer?

  /** The guest's page table: a u32 a 4 KiB page, physical address or 1, 0 unmapped; null before boot. */
  @JvmStatic external fun nativePageTable(): ByteBuffer?

  /** The physical address behind a guest virtual address, or -1. */
  @JvmStatic external fun nativePhys(va: Int): Int

  /** The game's presented frames so far. */
  @JvmStatic external fun nativeFrame(): Long

  /** Presses for player 1, two ints a step: buttons | analog shl 16, down | up shl 8 (frames). */
  @JvmStatic external fun nativePress(steps: IntArray): Boolean

  /** Presses still queued or playing. */
  @JvmStatic external fun nativePending(): Int

  /**
   * The play-call split (hw/xbox/hle/ds_split.h): on, the GPU keeps the
   * game's 2D overlay off the top screen and copies the panel's rectangle of
   * each finished frame for [nativePanel]. [layout] ([com.rfandango.haku_x.ds.nfl2k5.Split.Layout.ints],
   * null: unchanged): the panel, the 3D window, its place on top, two kept
   * rectangles, x y w h each in the frame's pixels.
   */
  @JvmStatic external fun nativeSplit(on: Boolean, layout: IntArray?)

  /** The overlay's clip rectangles in the last split frame (the play cards' art among them): x y w h each, frame pixels. */
  @JvmStatic external fun nativeCells(): IntArray?

  /** The button markers the split left out of the last panel: button (0 A, 1 B, 2 X, 3 Y, 4 L), x y w h each, frame pixels. */
  @JvmStatic external fun nativeMarks(): IntArray?

  /** A play card's field before its art, into [bitmap] as [nativePanel]; [at] its clip (x y w h, frame pixels). */
  @JvmStatic external fun nativeField(bitmap: Bitmap?, at: IntArray): Long

  /** The newest panel into [bitmap] (ARGB_8888): its number (> 0); 0 nothing newer; -(w shl 16 or h) the size it needs. */
  @JvmStatic external fun nativePanel(bitmap: Bitmap?): Long
}
