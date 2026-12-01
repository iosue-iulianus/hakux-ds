package com.rfandango.haku_x.ds.nfl2k5

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/**
 * NFL 2K5's regression suite on real memory snapshots (HarnessCheckTest):
 * the cases in `ds/tests/nfl2k5-cases.json`, each a snapshot from the
 * fixtures folder (outside the repository: the game's memory), what the
 * readers must decode from it and, optionally, an approved picture of the
 * page drawn from it. See ds/docs/nfl2k5.md, "The regression suite".
 */
object Regress {
  /** The renders a golden can be of: the play-call page, a team's line page or its audibles. */
  val RENDERS = listOf("page", "line0", "line1", "audible0", "audible1", "match")

  /** The readers a case can expect: the renders' and "read" (the play-call page's), less "page". */
  val READERS = listOf("read", "line0", "line1", "audible0", "audible1", "match")

  data class Golden(val render: String, val file: String, val tolerance: Int, val maxPixels: Int)

  data class Case(
    val id: String,
    val snap: String,
    val rules: List<String>,
    val gameShot: String?,
    val note: String?,
    /** reader ([READERS]) to its expected fields, or null: it must read nothing */
    val expect: Map<String, JSONObject?>,
    val golden: Golden?,
    /** "reader.field" to why it is known to decode wrong: reported, not failed, until it decodes right */
    val known: Map<String, String> = emptyMap(),
  )

  /** The manifest, found from the working directory up (Gradle runs tests in android/app). */
  fun manifest(): File {
    System.getProperty("ds.cases")?.let { return File(it) }
    var d: File? = File(System.getProperty("user.dir")).absoluteFile
    while (d != null) {
      val f = File(d, "ds/tests/nfl2k5-cases.json")
      if (f.isFile) return f
      d = d.parentFile
    }
    error("ds/tests/nfl2k5-cases.json not found above ${System.getProperty("user.dir")}")
  }

  fun cases(file: File): List<Case> {
    val root = JSONObject(file.readText())
    val arr = root.getJSONArray("cases")
    val seen = HashSet<String>()
    return (0 until arr.length()).map { i ->
      val c = arr.getJSONObject(i)
      val id = c.getString("id")
      require(seen.add(id)) { "case $id twice in ${file.name}" }
      val ex = c.optJSONObject("expect") ?: JSONObject()
      val expect = ex.keys().asSequence().associateWith { k ->
        require(k in READERS) { "case $id: no reader $k ($READERS)" }
        if (ex.isNull(k)) null else ex.getJSONObject(k)
      }
      val g = c.optJSONObject("golden")?.let { g ->
        val render = g.optString("render", "page")
        require(render in RENDERS) { "case $id: no render $render ($RENDERS)" }
        Golden(render, g.optString("file", "golden/$id.png"), g.optInt("tolerance", 0), g.optInt("maxPixels", 0))
      }
      Case(
        id = id,
        snap = c.getString("snap"),
        rules = c.optJSONArray("rules")?.let { r -> (0 until r.length()).map { r.getString(it) } } ?: emptyList(),
        gameShot = c.optString("gameShot").takeIf { it.isNotEmpty() },
        note = c.optString("note").takeIf { it.isNotEmpty() },
        expect = expect,
        golden = g,
        known = c.optJSONObject("known")?.let { k -> k.keys().asSequence().associateWith { k.getString(it) } } ?: emptyMap(),
      )
    }
  }

  /** Case ids matching a comma-separated list of globs (`*`, `?`). */
  fun matches(id: String, globs: String?): Boolean {
    if (globs.isNullOrBlank()) return false
    return globs.split(',').map { it.trim() }.filter { it.isNotEmpty() }.any { g ->
      Regex(g.split('*').joinToString(".*") { part -> part.split('?').joinToString(".") { Regex.escape(it) } }).matches(id)
    }
  }

  // ---- what the readers decoded, as plain values to compare ----

  private fun keyPlayers(plays: List<PlayArt.Play?>?, players: List<PlayCall.Player?>?, spots: List<PlayCall.Spot>?, flipped: Boolean): List<String?>? =
    plays?.map { p -> p?.let { PlayArt.keyPlace(it, spots, flipped) }?.let { players?.getOrNull(it) }?.let { "${it.name} ${it.number}" } }

  private fun keyPlayers(s: PlayCall.State): List<String?>? =
    s.plays?.indices?.map { k -> s.keyPlayer(k)?.let { "${it.name} ${it.number}" } }

  /** The hot routes and pass blocks the game holds, "B=Go ..." by the receivers' buttons in button order. */
  private fun hot(l: PlayCall.Line): String = l.hot.entries
    .map { (place, h) -> l.spots?.getOrNull(place)?.button to (h.route?.label ?: if (h.block) "Pass Block" else "?") }
    .sortedBy { it.first?.ordinal ?: 99 }.joinToString(" ") { "${it.first ?: "?"}=${it.second}" }

  /** Each receiver's button and his place among the eleven, "A=10 B=8 ..." in button order. */
  private fun receivers(spots: List<PlayCall.Spot>?): String? = spots?.withIndex()
    ?.filter { it.value.button != null }?.sortedBy { it.value.button!!.ordinal }
    ?.joinToString(" ") { "${it.value.button}=${it.index}" }

  fun fields(s: PlayCall.State): Map<String, Any?> = mapOf(
    "team" to s.team, "screen" to s.screen.name, "depth" to s.depth, "page" to s.page, "pages" to s.pages,
    "sub" to s.sub, "subs" to s.subs, "formation" to s.formation, "items" to s.items, "runs" to s.runs,
    "flipped" to s.flipped, "favorites" to s.favorites, "audible" to s.audible,
    "players" to s.players?.count { it != null }, "keyPlayers" to keyPlayers(s),
    "spots" to s.spots?.size, "receivers" to receivers(s.spots),
    "personnel" to s.personnel?.map { "${it[0]} TE ${it[1]} RB ${it[2]} WR" },
    "cardFormations" to s.cardFormations,
    "ballZ" to s.ballZ?.toDouble(), "ballX" to s.ballX?.toDouble(), "direction" to s.direction,
    "stadium" to s.field?.stadium,
  )

  /** The match (NFL-20, NFL-22), [paused] the pause count's: the scorebug's words, and each team's stats as one line. */
  fun fields(m: Match, paused: Boolean): Map<String, Any?> = mapOf(
    "away" to m.away.code, "home" to m.home.code, "score" to "${m.away.score}-${m.home.score}",
    "timeouts" to "${m.away.timeouts}-${m.home.timeouts}", "possession" to m.possession?.let { m.side(it).code },
    "quarter" to m.quarter, "clock" to m.clockText, "down" to m.downText, "spot" to m.spot, "phase" to m.phase,
    "paused" to paused, "awayStats" to m.away.stats?.let(::stats), "homeStats" to m.home.stats?.let(::stats),
  )

  /** A team's stats as the pause page lists them: "1st 4, yards 72, passing 69, rushing 3, 3rd 1-2, penalties 1-10". */
  fun stats(s: Match.Stats): String =
    "1st ${s.firstDowns}, yards ${s.total}, passing ${s.passing}, rushing ${s.rushing}, 3rd ${s.thirdMade}-${s.thirdTried}, penalties ${s.penalties}-${s.penaltyYards}"

  fun fields(l: PlayCall.Line): Map<String, Any?> = mapOf(
    "team" to l.team, "defense" to l.defense, "formation" to l.formation, "call" to l.call,
    "audibles" to l.audibles, "audibleFormations" to l.audibleFormations,
    "keyPlayer" to keyPlayers(listOf(l.play), l.players, l.spots, l.flipped)?.single(), "players" to l.players?.count { it != null },
    "spots" to l.spots?.size, "receivers" to receivers(l.spots), "flipped" to l.flipped, "hot" to hot(l),
    "ballZ" to l.ballZ?.toDouble(), "ballX" to l.ballX?.toDouble(), "direction" to l.direction,
    "stadium" to l.field?.stadium, "kicker" to l.kicker?.let { "${it.name} ${it.number}" },
  )

  // ---- comparing ----

  data class Check(val field: String, val expected: String, val actual: String, val ok: Boolean, val known: String? = null) {
    /** a known wrong field still wrong: not a failure */
    val tolerated: Boolean get() = !ok && known != null
  }

  private fun plain(v: Any?): Any? = when (v) {
    null, JSONObject.NULL -> null
    is JSONArray -> (0 until v.length()).map { plain(v.opt(it)) }
    is Float -> v.toDouble()
    else -> v
  }

  private fun show(v: Any?): String = when (v) {
    null -> "null"
    is String -> "\"$v\""
    is List<*> -> v.joinToString(", ", "[", "]") { show(it) }
    is Double -> if (v == Math.rint(v) && Math.abs(v) < 1e9) v.toLong().toString() + ".0" else v.toString()
    else -> v.toString()
  }

  /** Numbers within 0.05 of each other when either is fractional (the game's floats); everything else equal. */
  private fun same(e: Any?, a: Any?): Boolean = when {
    e == null || a == null -> e == null && a == null
    e is Number && a is Number ->
      if (e is Double || a is Double) Math.abs(e.toDouble() - a.toDouble()) <= 0.05 else e.toLong() == a.toLong()
    e is List<*> && a is List<*> -> e.size == a.size && e.indices.all { same(e[it], a[it]) }
    else -> e == a
  }

  /** Every expected field against the decoded ones; a field the readers don't have fails (a typo would pass otherwise). */
  fun compare(reader: String, expected: JSONObject?, actual: Map<String, Any?>?, known: Map<String, String> = emptyMap()): List<Check> =
    checks(reader, expected, actual).map { it.copy(known = known[it.field]) }

  private fun checks(reader: String, expected: JSONObject?, actual: Map<String, Any?>?): List<Check> {
    if (expected == null || actual == null) {
      return listOf(Check(reader, if (expected == null) "nothing read" else "a reading",
        if (actual == null) "nothing read" else "a reading", (expected == null) == (actual == null)))
    }
    return expected.keys().asSequence().sorted().map { k ->
      if (k !in actual) Check("$reader.$k", show(plain(expected.opt(k))), "no such field (${actual.keys.sorted().joinToString()})", false)
      else {
        val e = plain(expected.opt(k))
        val a = plain(actual[k])
        Check("$reader.$k", show(e), show(a), same(e, a))
      }
    }.toList()
  }

  // ---- pictures ----

  class Diff(val pixels: Int, val total: Int, val image: Bitmap?, val sizeMismatch: Boolean)

  /** Pixels whose channels differ by more than [tolerance]; the picture: the golden dimmed, those pixels red. */
  fun diff(actual: Bitmap, golden: Bitmap, tolerance: Int): Diff {
    if (actual.width != golden.width || actual.height != golden.height) return Diff(-1, 0, null, true)
    val w = actual.width
    val h = actual.height
    val a = IntArray(w * h).also { actual.getPixels(it, 0, w, 0, 0, w, h) }
    val g = IntArray(w * h).also { golden.getPixels(it, 0, w, 0, 0, w, h) }
    val out = IntArray(w * h)
    var n = 0
    for (i in a.indices) {
      val x = a[i]
      val y = g[i]
      val far = Math.abs(Color.red(x) - Color.red(y)) > tolerance || Math.abs(Color.green(x) - Color.green(y)) > tolerance ||
        Math.abs(Color.blue(x) - Color.blue(y)) > tolerance || Math.abs(Color.alpha(x) - Color.alpha(y)) > tolerance
      if (far) {
        n++
        out[i] = Color.RED
      } else {
        val l = (Color.red(y) * 30 + Color.green(y) * 59 + Color.blue(y) * 11) / 100 / 3 + 40
        out[i] = Color.rgb(l, l, l)
      }
    }
    return Diff(n, w * h, Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888), false)
  }

  fun load(f: File): Bitmap? = if (f.isFile) BitmapFactory.decodeFile(f.path) else null

  // ---- the report ----

  class Result(val case: Case) {
    val checks = ArrayList<Check>()
    val problems = ArrayList<String>()
    val notes = ArrayList<String>()
    /** title to image file name in the report's folder, in the order shown */
    val images = LinkedHashMap<String, String>()
    var skipped: String? = null
    val passed: Boolean get() = skipped == null && problems.isEmpty() && checks.all { it.ok || it.tolerated }
    val failed: Boolean get() = skipped == null && !passed

    fun summary(): String = buildString {
      append(case.id)
      for (c in checks.filter { !it.ok && !it.tolerated }) append("\n    ${c.field}: expected ${c.expected}, got ${c.actual}")
      for (p in problems) append("\n    $p")
    }
  }

  private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

  /** index.html (failures first) and summary.txt in [dir]. */
  fun report(dir: File, results: List<Result>, context: String) {
    dir.mkdirs()
    val failed = results.count { it.failed }
    val skipped = results.count { it.skipped != null }
    val passed = results.count { it.passed }
    File(dir, "summary.txt").writeText("cases ${results.size}\npassed $passed\nfailed $failed\nskipped $skipped\n" +
      results.filter { it.failed }.joinToString("") { "FAIL ${it.case.id}\n" })
    val html = StringBuilder()
    html.append("""<!doctype html><html><head><meta charset="utf-8"><title>NFL 2K5 regression</title><style>
      body{font:14px system-ui,sans-serif;background:#16171b;color:#ddd;margin:16px}
      h1{font-size:20px} .case{border:1px solid #333;border-radius:6px;margin:12px 0;padding:10px}
      .fail{border-color:#c33} .pass{border-color:#2a5} .skip{border-color:#777}
      .tag{font-weight:bold;padding:1px 6px;border-radius:4px;margin-right:6px}
      .fail .tag{background:#c33} .pass .tag{background:#2a5} .skip .tag{background:#666}
      table{border-collapse:collapse;margin:6px 0} td,th{padding:2px 8px;border-bottom:1px solid #2a2a2a;text-align:left;vertical-align:top}
      tr.bad td{color:#f88} tr.known td{color:#db6} .imgs{display:flex;flex-wrap:wrap;gap:10px} figure{margin:0} figcaption{color:#999;font-size:12px}
      img{max-width:420px;height:auto;border:1px solid #333;image-rendering:pixelated} .muted{color:#888}
      </style></head><body>""")
    html.append("<h1>NFL 2K5 regression: $passed passed, $failed failed, $skipped skipped</h1><p class=muted>${esc(context)}</p>")
    for (r in results.sortedBy { if (it.failed) 0 else if (it.skipped != null) 2 else 1 }) {
      val cls = if (r.failed) "fail" else if (r.skipped != null) "skip" else "pass"
      html.append("<div class=\"case $cls\"><span class=tag>${cls.uppercase()}</span><b>${esc(r.case.id)}</b> ")
      html.append("<span class=muted>${esc(r.case.snap)} &middot; ${esc(r.case.rules.joinToString(" "))}</span>")
      r.case.note?.let { html.append("<div class=muted>${esc(it)}</div>") }
      r.skipped?.let { html.append("<div>skipped: ${esc(it)}</div>") }
      for (p in r.problems) html.append("<div style=\"color:#f88\">${esc(p)}</div>")
      for (n in r.notes) html.append("<div class=muted>${esc(n)}</div>")
      if (r.checks.isNotEmpty()) {
        html.append("<table><tr><th>field</th><th>expected (the game)</th><th>decoded</th><th></th></tr>")
        for (c in r.checks.sortedBy { if (!it.ok && !it.tolerated) 0 else if (it.tolerated) 1 else 2 }) {
          val cls = if (c.ok) "" else if (c.tolerated) " class=known" else " class=bad"
          val why = if (c.tolerated) "known: " + c.known else ""
          html.append("<tr$cls><td>${esc(c.field)}</td><td>${esc(c.expected)}</td><td>${esc(c.actual)}</td><td>${esc(why)}</td></tr>")
        }
        html.append("</table>")
      }
      if (r.images.isNotEmpty()) {
        html.append("<div class=imgs>")
        for ((t, f) in r.images) html.append("<figure><a href=\"${esc(f)}\"><img src=\"${esc(f)}\"></a><figcaption>${esc(t)}</figcaption></figure>")
        html.append("</div>")
      }
      html.append("</div>")
    }
    html.append("</body></html>")
    File(dir, "index.html").writeText(html.toString())
  }
}
