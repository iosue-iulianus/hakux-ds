package com.rfandango.haku_x.ds

import android.content.Context
import android.os.SystemClock
import java.io.File

/**
 * Guest RAM dumps for finding a game's state (RAM compared before and after
 * a change, as the player plays). `setprop debug.hakux.ds.dump <name>` (a
 * new value each time) copies all of guest RAM at once and writes it, off
 * the main thread, to files/ramdumps/<name>.bin in the app's external files
 * folder, with <name>.txt (the game's frame, the time):
 *
 *   adb pull /sdcard/Android/data/<application id>/files/ramdumps/
 *
 * A debugging tool: it only reads the game.
 */
class RamDump(private val context: Context) {

  private var last: String? = null

  /** From the page's tick: a dump when the property has a new value. */
  fun poll(memory: GameMemory?) {
    val v = Props.get("debug.hakux.ds.dump")
    if (last == null) { /* the value found at start isn't a request */
      last = v
      return
    }
    if (v == last) return
    last = v
    val name = v.filter { it.isLetterOrDigit() || it == '-' || it == '_' }
    if (name.isEmpty() || memory == null) return
    val t0 = SystemClock.elapsedRealtimeNanos()
    val frame = try {
      DsNative.nativeFrame()
    } catch (e: UnsatisfiedLinkError) {
      -1L
    }
    Thread { /* not on the main thread: the controller's events pass through it */
      try { /* a failure here must never take the game's process down */
        val copy = ByteArray(memory.size)
        memory.readPhys(0, copy)
        val copyUs = (SystemClock.elapsedRealtimeNanos() - t0) / 1000
        val dir = File(context.getExternalFilesDir(null), "ramdumps").apply { mkdirs() }
        File(dir, "$name.bin").writeBytes(copy)
        File(dir, "$name.txt").writeText("frame $frame\ntime ${System.currentTimeMillis()}\ncopy-us $copyUs\n")
        DsLog.i("RAM dump $name: frame $frame, copied in $copyUs us, written to ${dir.path}")
      } catch (e: Throwable) {
        DsLog.i("RAM dump $name failed: $e")
      }
    }.start()
  }
}

/** Android's system properties (read only), for the debugging switches set from adb. */
object Props {
  fun get(key: String): String = try {
    val sp = Class.forName("android.os.SystemProperties")
    sp.getMethod("get", String::class.java).invoke(null, key) as String
  } catch (e: ReflectiveOperationException) {
    ""
  }
}
