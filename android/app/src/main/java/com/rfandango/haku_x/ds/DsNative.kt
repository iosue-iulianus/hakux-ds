package com.rfandango.haku_x.ds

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
}
