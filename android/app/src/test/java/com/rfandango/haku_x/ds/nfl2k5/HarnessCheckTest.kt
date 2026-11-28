package com.rfandango.haku_x.ds.nfl2k5

import com.rfandango.haku_x.ds.GameMemory
import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The PC harness's check (tools/check-nfl2k5.sh): each memory snapshot in
 * -Dds.snapshots (pc/an/nav.py's capture: the game's memory with a
 * play-call screen up) read by the fork's own [PlayCall] and drawn by its
 * page with the game's art (-Dds.disc), as NAME-page.png and NAME-state.txt
 * beside the game's own picture. Skipped without snapshots: they are the
 * game's memory, never in the repository.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HarnessCheckTest {
  @Test
  fun snapshotsDrawn() {
    val dir = System.getProperty("ds.snapshots")?.let(::File)
    assumeTrue("no -Dds.snapshots", dir != null && dir.isDirectory)
    PageRender.gameArt()
    val snaps = dir!!.listFiles { f -> f.name.endsWith(".snap") }!!.sortedBy { it.name }
    for (f in snaps) {
      val name = f.name.removeSuffix(".snap")
      val m = GameMemory.snapshot(f.readBytes())
      val s = PlayCall.read(m)
      File(dir, "$name-state.txt").writeText((s?.toString() ?: "no play-call screen") + "\n" + Probe.of(m, s))
      if (s != null) PageRender.save(PageRender.render(s), File(dir, "$name-page.png"))
      /* at the line: both sides' pages */
      if (s == null) for (team in 0..1) PlayCall.readLine(m, team)?.let { l ->
        PageRender.save(PageRender.renderLine(l), File(dir, "$name-line$team.png"))
        PageRender.save(PageRender.render(PlayCallPage(org.robolectric.RuntimeEnvironment.getApplication()).audibleState(l)), File(dir, "$name-audible$team.png"))
      }
    }
  }
}
