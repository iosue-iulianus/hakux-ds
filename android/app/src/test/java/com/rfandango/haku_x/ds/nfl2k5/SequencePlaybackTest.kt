package com.rfandango.haku_x.ds.nfl2k5

import com.rfandango.haku_x.ds.GameMemory
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Snapshot tapes played through [PageFlow] moment by moment, as the page
 * watches the game: the transitions between screens must hold.
 *
 * - The test page never shows while NFL 2K5 runs.
 * - At the line the page follows the side last called for (offense or
 *   defense), whichever team index called it.
 * - A gone page is held at most [PageFlow.HOLD], then black: nothing stale
 *   stays (a pause, the huddle, the frames between screens).
 * - Paused, nothing live is shown (the pause menu's buttons would get taps).
 * - A new call at the line (an audible) clears the line page's picks.
 *
 * Real tapes (debug.hakux.ds.dumpseq on the Duo, or PC snapshots in an
 * order) come from -Dds.sequences: each folder of NNN.snap, with index.txt
 * giving each one's time (`NNN.snap ... ms=T`), else 100 ms apart. The
 * synthetic tapes here run everywhere (CI).
 */
class SequencePlaybackTest {
  /** One moment of a tape: the game's memory at a time (ms). */
  class Frame(val ms: Long, val memory: GameMemory, val label: String)

  /** What the page showed at each moment, and what was wrong. */
  class Played(val shows: List<Pair<Frame, PageFlow.Show>>, val problems: List<String>)

  /**
   * Plays [tape]: the page's watch at each frame, a draw then and, when the
   * next frame is further than the hold, the redraw the page schedules when
   * its hold runs out.
   */
  private fun play(tape: List<Frame>, flow: PageFlow = PageFlow()): Played {
    val shows = ArrayList<Pair<Frame, PageFlow.Show>>()
    val problems = ArrayList<String>()
    var lastDefense: Boolean? = null
    var goneAt = -1L
    var lastLine: PlayCall.Line? = null
    for ((i, f) in tape.withIndex()) {
      val seen = try {
        flow.watch(f.memory)
      } catch (e: RuntimeException) {
        problems += "${f.label}: the watch threw $e"
        continue
      }
      seen.call?.let { lastDefense = it.spots?.all { p -> p.y >= 0 } ?: (it.team == 1) }
      val paused = f.memory.phys(0xA8BE00) >= 0 && f.memory.u32(0xA8BE00) != 0
      if (paused && (seen.call != null || seen.line != null)) problems += "${f.label}: a live page read while paused"
      /* the side at the line: the called side's line whenever the game has one */
      val ld = lastDefense
      if (seen.line != null && ld != null) {
        val wanted = (0..1).mapNotNull { PlayCall.readLine(f.memory, it) }.firstOrNull { it.defense == ld }
        if (wanted != null && seen.line.defense != ld) problems += "${f.label}: the line page for the ${if (seen.line.defense) "defense" else "offense"} after a ${if (ld) "defense" else "offense"} call"
      }
      if (seen.line != null && lastLine != null && seen.line.call != lastLine.call && !PageFlow.lineChanged(lastLine, seen.line)) {
        problems += "${f.label}: a new call at the line (${seen.line.call}) didn't clear the line page"
      }
      if (seen.line != null) lastLine = seen.line
      val times = listOf(f.ms) + (tape.getOrNull(i + 1)?.ms?.takeIf { it - f.ms > PageFlow.HOLD + 20 }?.let { listOf(f.ms + PageFlow.HOLD + 20) } ?: emptyList())
      for (t in times) {
        val s = flow.show(seen.call, seen.line, nfl2k5 = true, now = t, match = seen.match, paused = seen.paused, phase = seen.phase)
        shows += f to s
        val live = (s is PageFlow.Show.Call && !s.held) || (s is PageFlow.Show.Line && !s.held)
        if (live) goneAt = -1L else if (goneAt < 0) goneAt = t
        when {
          s is PageFlow.Show.Test -> problems += "${f.label} at $t ms: the test page in NFL 2K5"
          (s is PageFlow.Show.Call && s.held) || (s is PageFlow.Show.Line && s.held) ->
            if (t - goneAt > PageFlow.HOLD) problems += "${f.label} at $t ms: a page held ${t - goneAt} ms"
          paused && live -> problems += "${f.label}: a live page while paused"
          s is PageFlow.Show.Last && seen.phase in PageFlow.SNAP -> problems += "${f.label}: the last play during the play (NFL-25)"
        }
      }
    }
    return Played(shows, problems)
  }

  // ---- a synthetic game, laid out as the USA release keeps it (ds/docs/nfl2k5.md) ----

  private val book = 0x00B75A40
  private val names = 0x00C00000

  /** A guest's memory for one moment: [build] adds its screens to a game in play calling (phase 1), unpaused. */
  private fun moment(build: GuestRam.() -> Unit): GameMemory {
    val ram = GuestRam()
    ram.u32(0xA8BE00, 0).u32(0xB65C20, 1)
    for (t in 0..1) ram.u32(0xB70B4C + 0xD14 * t, book) /* each caller's playbook */
    ram.u32(book + 0xC, 0x59414C50)
    var next = names
    fun name(s: String): Int = next.also { ram.utf16(it, s); next += 2 * s.length + 4 }
    /* two formations: the offense's I Pro (backs behind the line) and the defense's 4-3 (all at or past it) */
    fun formation(at: Int, n: String, defense: Boolean) {
      ram.u32(at, name(n))
      if (!defense) listOf(10, 7, 9, 6, 8).forEachIndexed { i, p -> ram.u8(at + 8 + i, p) } else for (i in 0 until 5) ram.u8(at + 8 + i, 0xFF)
      for (i in 0 until 11) {
        val o = at + 0x1A + 14 * i
        ram.u8(o + 1, i shl 4)
        ram.u16(o + 2, 150 * (i - 5))
        ram.u16(o + 8, if (defense) 100 * (i % 4) else if (i >= 9) -500 else 0)
      }
    }
    formation(OFFENSE, "I Pro", defense = false)
    formation(DEFENSE, "4-3", defense = true)
    for ((k, n) in listOf("Strong Iso", "90 Double Out", "Weak Iso", "Base", "2 Hard", "Cover 1").withIndex()) {
      ram.u32(PLAYS + 0x60 * k, name(n))
    }
    ram.build()
    return ram.memory()
  }

  /** Team [team]'s plays screen up for [formation]. */
  private fun GuestRam.screen(team: Int, formation: Int) {
    val o = 0xD14 * team
    u32(0xB70B2C + o, 1).u32(0xB70090 + o, 1).u32(0xB700A8 + o, 3)
    for (k in 0 until 3) u32(0xB700B0 + o + 0x2C * k, play(k + if (formation == DEFENSE) 3 else 0))
    u32(0xB70B4C + o + 0x30, formation)
  }

  /** At the line: both teams' calls in effect; [offense] the team with the ball (its formation I Pro). */
  private fun GuestRam.line(offense: Int, offenseCall: Int = 0, coverage: Int = 4) {
    u32(0xB65C20, 2)
    for (t in 0..1) {
      val b = 0xAABCD0 + 0xD0 * t
      val o = t == offense
      u32(b + 0x18, if (o) OFFENSE else DEFENSE)
      u32(b + 0x1C, play(if (o) offenseCall else 3))
      u32(b + 0x20, play(if (o) offenseCall else coverage))
      for (k in 0 until 3) u32(b + 0x84 + 12 * k, play(k + if (o) 0 else 3)).u32(b + 0x84 + 12 * k + 8, if (o) OFFENSE else DEFENSE)
    }
  }

  private fun play(k: Int) = PLAYS + 0x60 * k

  private companion object {
    const val OFFENSE = 0x00B75A40 + 0x134
    const val DEFENSE = 0x00B75A40 + 0x134 + 0xB4
    const val PLAYS = 0x00C20000
  }

  // ---- the synthetic tapes ----

  @Test
  fun aDefensiveCallThenTheLineThenAPauseThenTheHuddle() {
    val tape = listOf(
      Frame(0, moment { screen(team = 1, formation = DEFENSE) }, "defense calls"),
      Frame(100, moment { screen(team = 1, formation = DEFENSE) }, "defense calls"),
      Frame(200, moment { }, "between screens"),
      Frame(300, moment { line(offense = 0) }, "at the line"),
      Frame(400, moment { line(offense = 0); u32(0xA8BE00, 1) }, "paused"),
      Frame(500, moment { line(offense = 0) }, "unpaused"),
      Frame(600, moment { line(offense = 0, coverage = 5) }, "a defensive audible"),
      Frame(700, moment { }, "the snap"),
      Frame(3000, moment { }, "the huddle"),
    )
    val p = play(tape)
    assertEquals(emptyList<String>(), p.problems)
    fun at(label: String) = p.shows.filter { it.first.label == label }.map { it.second }
    assertTrue(at("between screens").single() is PageFlow.Show.Call) /* the defense's page held */
    val line = at("at the line").single() as PageFlow.Show.Line
    assertTrue("the defense's adjustments, not the offense's hot routes", line.line.defense)
    assertTrue((at("paused").single() as PageFlow.Show.Line).held)
    assertEquals("Cover 1", (at("a defensive audible").single() as PageFlow.Show.Line).line.call)
    assertEquals(PageFlow.Show.Black, at("the snap").last()) /* the held line gone after its second */
    assertEquals(PageFlow.Show.Black, at("the huddle").single())
  }

  @Test
  fun theOffenseOnTheSecondTeamIndexKeepsTheOffensesPage() {
    /* team 1 has the ball: the side, not the index, picks the line page */
    val tape = listOf(
      Frame(0, moment { screen(team = 1, formation = OFFENSE) }, "offense calls"),
      Frame(100, moment { line(offense = 1) }, "at the line"),
      Frame(200, moment { line(offense = 1, offenseCall = 2) }, "an audible"),
    )
    val p = play(tape)
    assertEquals(emptyList<String>(), p.problems)
    val line = p.shows.first { it.first.label == "at the line" }.second as PageFlow.Show.Line
    assertFalse(line.line.defense)
    assertEquals(1, line.line.team)
    val audible = p.shows.first { it.first.label == "an audible" }.second as PageFlow.Show.Line
    assertTrue(PageFlow.lineChanged(line.line, audible.line))
  }

  @Test
  fun anotherGameShowsTheTestPageAndNFL2K5NeverDoes() {
    val flow = PageFlow()
    assertEquals(PageFlow.Show.Test, flow.show(null, null, nfl2k5 = false, now = 0))
    assertEquals(PageFlow.Show.Black, PageFlow().show(null, null, nfl2k5 = true, now = 0))
  }

  @Test
  fun thePlaybackCatchesAStalePage() {
    /* the checker itself: a page held five seconds through the huddle is caught */
    val tape = listOf(
      Frame(0, moment { line(offense = 0) }, "at the line"),
      Frame(100, moment { }, "the snap"),
      Frame(2000, moment { }, "the play"),
    )
    assertEquals(emptyList<String>(), play(tape).problems)
    val stale = play(tape, PageFlow(hold = 5000)).problems
    assertTrue(stale.toString(), stale.any { it.contains("held") })
  }

  // ---- real tapes ----

  /** A folder's snapshots in order, at index.txt's times (else 100 ms apart). */
  private fun tape(dir: File): List<Frame> {
    val index = File(dir, "index.txt").takeIf { it.isFile }?.readLines().orEmpty()
      .filter { it.isNotBlank() && !it.startsWith("#") }
      .associate { l -> l.substringBefore(' ') to (Regex("ms=(\\d+)").find(l)?.groupValues?.get(1)?.toLong()) }
    val snaps = dir.listFiles { f -> f.name.endsWith(".snap") }!!.sortedBy { it.name }
    val t0 = snaps.firstOrNull()?.let { index[it.name] } ?: 0L
    return snaps.mapIndexed { i, f ->
      Frame((index[f.name]?.minus(t0)) ?: (100L * i), GameMemory.snapshot(f.readBytes()), "${dir.name}/${f.name}")
    }
  }

  @Test
  fun realTapesHold() {
    val root = System.getProperty("ds.sequences")?.let(::File)?.takeIf { it.isDirectory }
    assumeTrue("no -Dds.sequences", root != null)
    val dirs = (root!!.listFiles { f -> f.isDirectory }!!.toList() + root).filter { d -> d.listFiles { f -> f.name.endsWith(".snap") }!!.isNotEmpty() }
    assumeTrue("no tapes in $root", dirs.isNotEmpty())
    val problems = dirs.sortedBy { it.name }.flatMap { d ->
      val p = play(tape(d))
      println("tape ${d.name}: ${p.shows.size} moments, " + p.shows.joinToString(" ") { (f, s) ->
        f.label.substringAfter('/').removeSuffix(".snap") + "=" + when (s) {
          is PageFlow.Show.Call -> (if (s.held) "held " else "") + "call(${s.state.team} ${s.state.formation ?: s.state.items.firstOrNull()})"
          is PageFlow.Show.Line -> (if (s.held) "held " else "") + "line(${if (s.line.defense) "defense" else "offense"} ${s.line.call})"
          PageFlow.Show.Black -> "black"
          PageFlow.Show.Test -> "TEST"
          is PageFlow.Show.Pause -> "pause(${s.match.quarter} ${s.match.clockText})"
          is PageFlow.Show.Breaks -> "break(${s.kind})"
          is PageFlow.Show.Last -> "last(${s.line.call}: ${s.result.headline})"
        }
      })
      p.problems
    }
    assertEquals(emptyList<String>(), problems)
  }
}
