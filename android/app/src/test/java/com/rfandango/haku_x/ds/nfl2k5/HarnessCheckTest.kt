package com.rfandango.haku_x.ds.nfl2k5

import com.rfandango.haku_x.ds.GameMemory
import java.io.File
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The game's real memory, read and drawn by the fork's own [PlayCall] and
 * page (with the game's art when -Dds.disc names the player's disc). Both
 * tests are skipped without snapshots: they are the game's memory, never in
 * the repository.
 *
 * - [casesHold], the regression suite (ds/tools/check-nfl2k5.sh): each case
 *   of ds/tests/nfl2k5-cases.json, its snapshot from -Dds.snapshots or
 *   -Dds.fixtures, must decode as its `expect` says and draw as its approved
 *   golden (in the fixtures). A report with every case's fields and
 *   pictures goes to build/ds-regress/index.html (-Dds.report), failures
 *   first. -Dds.only=GLOB,... runs some cases; -Dds.updateGolden=GLOB,...
 *   approves the matching cases' renders as their goldens (never all unless
 *   asked with `*`).
 * - [snapshotsDrawn], for exploring (the PC harness's check): every
 *   snapshot in -Dds.snapshots drawn as NAME-page.png and NAME-state.txt
 *   beside it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HarnessCheckTest {
  private fun dir(key: String) = System.getProperty(key)?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.isDirectory }

  @Test
  fun snapshotsDrawn() {
    val dir = dir("ds.snapshots")
    assumeTrue("no -Dds.snapshots", dir != null)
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
        PageRender.save(PageRender.render(PlayCallPage(RuntimeEnvironment.getApplication()).audibleState(l)), File(dir, "$name-audible$team.png"))
      }
    }
  }

  @Test
  fun casesHold() {
    val fixtures = dir("ds.fixtures")
    val snapshots = dir("ds.snapshots")
    assumeTrue("no -Dds.fixtures or -Dds.snapshots", fixtures != null || snapshots != null)
    val art = PageRender.gameArt() && System.getProperty("ds.disc") != null
    val only = System.getProperty("ds.only")?.takeIf { it.isNotBlank() }
    val update = System.getProperty("ds.updateGolden")?.takeIf { it.isNotBlank() }
    val report = File(System.getProperty("ds.report") ?: "build/ds-regress")
    report.deleteRecursively()
    report.mkdirs()
    val manifest = Regress.manifest()
    val cases = Regress.cases(manifest).filter { only == null || Regress.matches(it.id, only) }
    assumeTrue("no case matches -Dds.only=$only", cases.isNotEmpty())
    val results = cases.map { run(it, fixtures, snapshots, art, update, report) }
    val context = "manifest ${manifest.path}; snapshots ${snapshots ?: "-"}; fixtures ${fixtures ?: "-"}; " +
      (if (art) "the game's art from ${System.getProperty("ds.disc")}" else "no disc: the page's own lettering, goldens not compared")
    Regress.report(report, results, context)
    val failed = results.filter { it.failed }
    println("NFL 2K5 regression: ${results.count { it.passed }} passed, ${failed.size} failed, " +
      "${results.count { it.skipped != null }} skipped; report ${File(report, "index.html").absolutePath}")
    if (failed.isNotEmpty()) {
      fail("${failed.size} of ${results.size} cases failed (report: ${File(report, "index.html").absolutePath}):\n" +
        failed.joinToString("\n") { "  " + it.summary() })
    }
  }

  private fun run(c: Regress.Case, fixtures: File?, snapshots: File?, art: Boolean, update: String?, report: File): Regress.Result {
    val r = Regress.Result(c)
    val snap = listOfNotNull(snapshots, fixtures).map { File(it, c.snap) }.firstOrNull { it.isFile }
    if (snap == null) {
      /* the fixtures are the suite's: a case missing from them fails; a folder of fresh captures need not hold every case */
      if (fixtures != null) r.problems += "snapshot ${c.snap} isn't in $fixtures" else r.skipped = "${c.snap} isn't in $snapshots"
      return r
    }
    val m = try {
      GameMemory.snapshot(snap.readBytes())
    } catch (e: IllegalArgumentException) {
      r.problems += "${snap.name}: ${e.message}"
      return r
    }
    val page = PlayCallPage(RuntimeEnvironment.getApplication())
    val state = PlayCall.read(m)
    val lines = (0..1).map { PlayCall.readLine(m, it) }
    val match = Match.read(m)
    fun decoded(reader: String): Map<String, Any?>? = when (reader) {
      "read" -> state?.let { Regress.fields(it) }
      "match" -> match?.let { Regress.fields(it, PlayCall.paused(m)) }
      "line0", "line1" -> lines[reader.last() - '0']?.let { Regress.fields(it) }
      else -> lines[reader.last() - '0']?.let { Regress.fields(page.audibleState(it)) }
    }
    for ((reader, expected) in c.expect) r.checks += Regress.compare(reader, expected, decoded(reader), c.known)
    /* a known wrong field that decodes right now, or one never checked: the entry is stale */
    for ((field, why) in c.known) {
      val check = r.checks.firstOrNull { it.field == field }
      if (check == null) r.problems += "known $field isn't one of the case's expected fields"
      else if (check.ok) r.problems += "known $field decodes right now ($why): take it out of the case's known"
    }

    /* the pictures: the game's own, the render, the golden and their difference */
    c.gameShot?.let { g ->
      listOfNotNull(snapshots, fixtures).map { File(it, g) }.firstOrNull { it.isFile }?.let {
        it.copyTo(File(report, "${c.id}-game.png"), overwrite = true)
        r.images["the game"] = "${c.id}-game.png"
      } ?: r.notes.add("game picture $g not found")
    }
    val which = c.golden?.render ?: if (state != null) "page" else listOf("line0", "line1").firstOrNull { lines[it.last() - '0'] != null }
      ?: if (match != null) "match" else null
    val render = try {
      when (which) {
        null -> null
        "page" -> state?.let { PageRender.render(it) }
        "match" -> match?.let { PageRender.renderMatch(it, PlayCall.paused(m)) }
        "line0", "line1" -> lines[which.last() - '0']?.let { PageRender.renderLine(it, selected = null) }
        else -> lines[which.last() - '0']?.let { PageRender.render(page.audibleState(it)) }
      }
    } catch (e: RuntimeException) {
      r.problems += "drawing $which threw $e"
      null
    }
    if (render == null) {
      if (c.golden != null) r.problems += "nothing to draw for the golden's render ${c.golden.render}"
      return r
    }
    PageRender.save(render, File(report, "${c.id}-render.png"))
    r.images["the page ($which)"] = "${c.id}-render.png"
    val g = c.golden ?: return r
    if (!art) {
      r.notes += "golden not compared: no -Dds.disc (goldens are drawn with the game's art)"
      return r
    }
    if (fixtures == null) {
      r.notes += "golden not compared: no -Dds.fixtures"
      return r
    }
    val file = File(fixtures, g.file)
    if (Regress.matches(c.id, update)) {
      PageRender.save(render, file)
      r.notes += "golden approved: ${file.path}"
    }
    val golden = Regress.load(file)
    if (golden == null) {
      r.notes += "no golden yet (${g.file}): look at the render, then approve it with --update ${c.id}"
      return r
    }
    file.copyTo(File(report, "${c.id}-golden.png"), overwrite = true)
    r.images["approved"] = "${c.id}-golden.png"
    val d = Regress.diff(render, golden, g.tolerance)
    if (d.sizeMismatch) {
      r.problems += "render ${render.width}x${render.height}, golden ${golden.width}x${golden.height}"
    } else {
      d.image?.let { PageRender.save(it, File(report, "${c.id}-diff.png")) }
      r.images["difference (red: ${d.pixels} pixels)"] = "${c.id}-diff.png"
      if (d.pixels > g.maxPixels) r.problems += "${d.pixels} pixels differ from the golden (allowed ${g.maxPixels}, tolerance ${g.tolerance})"
    }
    return r
  }
}
