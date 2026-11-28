package com.rfandango.haku_x.ds

import android.content.Context
import android.os.SystemClock
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Snapshot tapes: the game's memory at several moments in a row, for the
 * host's sequence tests (SequencePlaybackTest) and the regression suite's
 * fixtures. `setprop debug.hakux.ds.dumpseq NAME[:COUNT[:FRAMES]]` (a new
 * value each time) takes COUNT snapshots (default 10, at most [MAX]) at
 * least FRAMES of the game's frames apart (default 30), into
 * files/ramdumps/NAME/000.snap, 001.snap ... in the app's external files
 * folder, with index.txt (each snapshot's game frame and time):
 *
 *   adb pull /sdcard/Android/data/<application id>/files/ramdumps/NAME/
 *
 * Each snapshot is HXSNAP2 ([GameMemory.writeSnapshot]): physical RAM and
 * the page table, read by guest address on the host like the PC harness's.
 * A copy of RAM takes some milliseconds on its own thread and the game is
 * never stopped; the write follows, so snapshots come at least FRAMES apart,
 * further when the storage is slow (index.txt has the real frames). Unset,
 * nothing runs. A debugging tool: it only reads the game.
 */
class SnapTape(private val context: Context) {
  data class Request(val name: String, val count: Int, val every: Int)

  companion object {
    const val MAX = 120
    private const val PROP = "debug.hakux.ds.dumpseq"
    /** no new game frame for this long: the tape stops (the game left, or stopped) */
    private const val STALL_MS = 10_000L

    /** NAME[:COUNT[:FRAMES]], or null when it isn't one (the name: letters, digits, - and _). */
    fun parse(v: String): Request? {
      val parts = v.trim().split(':')
      val name = parts[0].filter { it.isLetterOrDigit() || it == '-' || it == '_' }
      if (name.isEmpty() || parts.size > 3) return null
      val count = parts.getOrNull(1)?.toIntOrNull() ?: if (parts.size > 1) return null else 10
      val every = parts.getOrNull(2)?.toIntOrNull() ?: if (parts.size > 2) return null else 30
      if (count !in 1..MAX || every < 1) return null
      return Request(name, count, every)
    }

    /** index.txt's line for one snapshot. */
    fun indexLine(i: Int, frame: Long, ms: Long, copyUs: Long, writeMs: Long) =
      "%03d.snap frame=%d ms=%d copy-us=%d write-ms=%d".format(i, frame, ms, copyUs, writeMs)
  }

  private var last: String? = null
  @Volatile private var running = false

  /** From the page's tick: a tape when the property has a new value. */
  fun poll(memory: GameMemory?) {
    val v = Props.get(PROP)
    if (last == null) { /* the value found at start isn't a request */
      last = v
      return
    }
    if (v == last) return
    last = v
    if (v.isEmpty() || memory == null) return
    val req = parse(v)
    if (req == null) {
      DsLog.i("snapshot tape: '$v' isn't NAME[:COUNT[:FRAMES]] (COUNT 1 to $MAX)")
      return
    }
    if (running) {
      DsLog.i("snapshot tape ${req.name}: another is still recording")
      return
    }
    running = true
    Thread({ record(memory, req) }, "hakuX-ds-tape").start()
  }

  private fun frame(): Long = try {
    DsNative.nativeFrame()
  } catch (e: UnsatisfiedLinkError) {
    -1L
  }

  private fun record(m: GameMemory, req: Request) {
    try { /* a failure here must never take the game's process down */
      val dir = File(context.getExternalFilesDir(null), "ramdumps/${req.name}").apply { mkdirs() }
      val ram = ByteArray(m.size)
      val index = StringBuilder("# hakuX DS snapshot tape ${req.name}: ${req.count} snapshots, ${req.every} frames apart at least\n")
      var next = frame()
      for (i in 0 until req.count) {
        val waitFrom = SystemClock.uptimeMillis()
        var f = frame()
        while (f in 0 until next) {
          if (SystemClock.uptimeMillis() - waitFrom > STALL_MS) {
            DsLog.i("snapshot tape ${req.name}: the game's frames stopped at $f, $i of ${req.count} taken")
            File(dir, "index.txt").writeText(index.toString())
            return
          }
          Thread.sleep(2)
          f = frame()
        }
        val t0 = SystemClock.elapsedRealtimeNanos()
        val ms = SystemClock.uptimeMillis()
        m.readPhys(0, ram)
        val pages = m.mappedPages()
        val copyUs = (SystemClock.elapsedRealtimeNanos() - t0) / 1000
        val t1 = SystemClock.uptimeMillis()
        BufferedOutputStream(FileOutputStream(File(dir, "%03d.snap".format(i))), 1 shl 20).use { GameMemory.writeSnapshot(it, pages, ram) }
        index.append(indexLine(i, f, ms, copyUs, SystemClock.uptimeMillis() - t1)).append('\n')
        next = f + req.every
      }
      File(dir, "index.txt").writeText(index.toString())
      DsLog.i("snapshot tape ${req.name}: ${req.count} snapshots in ${dir.path}")
    } catch (e: Throwable) {
      DsLog.i("snapshot tape ${req.name} failed: $e")
    } finally {
      running = false
    }
  }
}
