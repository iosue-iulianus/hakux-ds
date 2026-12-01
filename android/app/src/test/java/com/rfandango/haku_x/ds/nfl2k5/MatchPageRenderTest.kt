package com.rfandango.haku_x.ds.nfl2k5

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.rfandango.haku_x.ds.nfl2k5.PlayCall.Spot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The pause page, the break pages and the score strip drawn on the host
 * (rules NFL-20, NFL-22, NFL-23), kept in build/ds-render to look at; with
 * -Dds.disc in the game's own lettering.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MatchPageRenderTest {
  private val ne = Match.Side("NE", 3, 3, Match.Stats(4, 69, 3, 1, 2, 1, 10))
  private val oak = Match.Side("OAK", 0, 2, Match.Stats(0, 0, 0, 0, 0, 6, 18))
  private val match = Match(1, 168.47f, 4, ne, oak, 1, 1, 10, false, "OAK 19")

  private fun page(m: Match, kind: PageFlow.Break?, resume: Boolean, scheme: PageSettings.Scheme = PageSettings.Scheme.BLACK): Bitmap {
    PageRender.gameArt()
    val p = MatchPage()
    p.colours = Colours.of(scheme)
    p.size(PageRender.W, PageRender.H)
    val b = Bitmap.createBitmap(PageRender.W, PageRender.H, Bitmap.Config.ARGB_8888)
    p.draw(Canvas(b), m, p.title(kind, m), resume)
    return b
  }

  @Test
  fun thePausePage() {
    val b = page(match, null, resume = true)
    PageRender.save(b, PageRender.out().resolve("match-pause.png"))
    PageRender.save(page(match, null, resume = true, scheme = PageSettings.Scheme.NAVY), PageRender.out().resolve("match-pause-navy.png"))
    /* each key drawn where a tap finds it (the Black scheme's ground is black) */
    val p = MatchPage().apply { size(PageRender.W, PageRender.H) }
    val keys = PageLayout.match(PageRender.W.toFloat(), PageRender.H.toFloat(), key = true).keys
    assertEquals(MatchPage.Key.SETTINGS, p.hitPause(keys[0].centerX, keys[0].centerY))
    assertEquals(MatchPage.Key.RESUME, p.hitPause(keys[1].centerX, keys[1].centerY))
    assertEquals(null, p.hitPause(5f, 5f))
    for (k in keys) assertNotEquals(Color.BLACK, b.getPixel(k.left.toInt() + 10, k.centerY.toInt()))
  }

  @Test
  fun theSettingsPage() {
    PageRender.gameArt()
    val p = MatchPage()
    p.size(PageRender.W, PageRender.H)
    val settings = PageSettings()
    val b = Bitmap.createBitmap(PageRender.W, PageRender.H, Bitmap.Config.ARGB_8888)
    p.drawSettings(Canvas(b), settings)
    PageRender.save(b, PageRender.out().resolve("match-settings.png"))
    val l = PageLayout.settings(PageRender.W.toFloat(), PageRender.H.toFloat(), PageSettings.all.map { it.choices.size })
    val navy = l.rows[0].choices[1]
    assertEquals(MatchPage.Key.choice(PageSettings.SCHEME, 1), p.hitSettings(navy.centerX, navy.centerY))
    assertEquals(MatchPage.Key.BACK, p.hitSettings(l.back.centerX, l.back.centerY))
    /* the choice in effect in gold */
    val black = l.rows[0].choices[0]
    assertEquals(Colours.GOLD, b.getPixel(black.left.toInt() + 8, black.top.toInt() + 8))
  }

  @Test
  fun theBreakPages() {
    PageRender.save(page(match.copy(period = 2, clock = 0f, down = null, toGo = null, spot = null), PageFlow.Break.PERIOD_END, false),
      PageRender.out().resolve("match-halftime.png"))
    val pre = match.copy(period = 0, clock = 300f, away = ne.copy(score = 0), possession = null, down = null, toGo = null, spot = null)
    val b = page(pre, PageFlow.Break.PREGAME, false)
    PageRender.save(b, PageRender.out().resolve("match-pregame.png"))
    assertEquals(PageRender.W, b.width)
  }

  private val iPro = listOf(
    Spot(0, -5, -185), Spot(1, 304, 0), Spot(2, -304, 0), Spot(3, 0, 0), Spot(4, 152, 0), Spot(5, -152, 0),
    Spot(6, 457, 0, PlayCall.Button.Y), Spot(8, 1371, -219, PlayCall.Button.B), Spot(7, -1371, 0, PlayCall.Button.L),
    Spot(9, 0, -502, PlayCall.Button.X), Spot(10, 0, -731, PlayCall.Button.A),
  )

  @Test
  fun theStripOnThePlaysAndTheLine() {
    PageRender.gameArt()
    val s = PlayCall.State(
      team = 0, screen = PlayCall.Screen.PLAYS, page = 0, pages = 4, depth = 1, sub = 0, subs = 1,
      formation = "I Pro", items = listOf("90 Z Speed Under", "Strong Iso", "50 Double Post"), spots = iPro,
      runs = listOf(false, true, false),
    )
    val page = PlayCallPage(RuntimeEnvironment.getApplication())
    page.size(PageRender.W, PageRender.H)
    page.match = match
    page.colours = Colours.of(PageSettings.Scheme.BLACK)
    val b = Bitmap.createBitmap(PageRender.W, PageRender.H, Bitmap.Config.ARGB_8888)
    page.draw(Canvas(b), s)
    PageRender.save(b, PageRender.out().resolve("match-strip-plays.png"))
    /* Black (NFL-24): the ground black round the cards, the pass bars still the game's navy and the run's maroon */
    assertEquals(Color.BLACK, b.getPixel(PageRender.W / 2, PageRender.H - 4))
    assertEquals(Color.rgb(0x57, 0x21, 0x21), b.getPixel(PageRender.W / 2, (PageRender.H * 0.72f).toInt()))

    val form = s.copy(screen = PlayCall.Screen.FORMATIONS, depth = 0, items = listOf("I Pro"), formation = null, runs = null, subs = 3)
    val f = Bitmap.createBitmap(PageRender.W, PageRender.H, Bitmap.Config.ARGB_8888)
    page.draw(Canvas(f), form)
    PageRender.save(f, PageRender.out().resolve("match-strip-formation.png"))

    val line = PlayCall.Line(team = 0, defense = false, formation = "I Pro", call = "Strong Iso", play = null, spots = iPro, audibles = emptyList(), players = null, flipped = false)
    val l = Bitmap.createBitmap(PageRender.W, PageRender.H, Bitmap.Config.ARGB_8888)
    page.drawLine(Canvas(l), line)
    PageRender.save(l, PageRender.out().resolve("match-strip-line.png"))
  }

  @Test
  fun thePlayClocksHeartbeat() {
    /* NFL-26: the border at the lub's peak over the line page, and the dip between the thumps */
    PageRender.gameArt()
    val page = PlayCallPage(RuntimeEnvironment.getApplication())
    page.size(PageRender.W, PageRender.H)
    page.match = match
    val line = PlayCall.Line(team = 0, defense = false, formation = "I Pro", call = "Strong Iso", play = null, spots = iPro, audibles = emptyList(), players = null, flipped = false)
    val b = Bitmap.createBitmap(PageRender.W, PageRender.H, Bitmap.Config.ARGB_8888)
    page.drawLine(Canvas(b), line)
    val plain = b.copy(Bitmap.Config.ARGB_8888, false)
    ClockBorder.draw(Canvas(b), PageRender.W.toFloat(), PageRender.H.toFloat(), PlayClock.pulse(40))
    PageRender.save(b, PageRender.out().resolve("play-clock-beat.png"))
    /* red at the edge, the page untouched in the middle */
    val edge = b.getPixel(1, PageRender.H / 2)
    assertTrue("red at the edge", Color.red(edge) > 0xC0 && Color.green(edge) < 0x30)
    /* past the glow's depth the page is as drawn */
    val x = (PageRender.W * PlayClock.GLOW_DEPTH).toInt() + 2
    for (y in listOf(PageRender.H / 4, PageRender.H / 2, PageRender.H * 3 / 4)) assertEquals("the page untouched at $x,$y", plain.getPixel(x, y), b.getPixel(x, y))
  }

  @Test
  fun theLastPlay() {
    /* NFL-25: the strip, LAST PLAY, the call's card, its result beside it */
    PageRender.gameArt()
    val page = PlayCallPage(RuntimeEnvironment.getApplication())
    page.size(PageRender.W, PageRender.H)
    page.match = match
    page.colours = Colours.of(PageSettings.Scheme.BLACK)
    val line = PlayCall.Line(team = 0, defense = false, formation = "I Pro", call = "Strong Iso", play = null, spots = iPro, audibles = emptyList(), players = null, flipped = false)
    val b = Bitmap.createBitmap(PageRender.W, PageRender.H, Bitmap.Config.ARGB_8888)
    page.drawLastPlay(Canvas(b), line, LastPlay.Result("12 YARD GAIN", firstDown = true, next = "1st & 10, OAK 31"))
    PageRender.save(b, PageRender.out().resolve("match-last-play.png"))
    /* the result's panel beside the card, in the scheme's colour */
    assertEquals(page.colours.panel, b.getPixel(PageRender.W - 30, PageRender.H / 2))

    val defense = listOf(
      Spot(0, -300, 100), Spot(1, -100, 100), Spot(2, 100, 100), Spot(3, 300, 100), Spot(4, -500, 400), Spot(5, 0, 400),
      Spot(6, 500, 400), Spot(7, -1200, 700), Spot(8, 1200, 700), Spot(9, -500, 1400), Spot(10, 500, 1400),
    )
    val d = PlayCall.Line(team = 1, defense = true, formation = "4-3", call = "2 Hard", play = null, spots = defense, audibles = emptyList(), players = null, flipped = false)
    val db = Bitmap.createBitmap(PageRender.W, PageRender.H, Bitmap.Config.ARGB_8888)
    page.drawLastPlay(Canvas(db), d, LastPlay.Result("53 YARD FIELD GOAL NE", firstDown = false, next = "KICKOFF", lines = listOf("53 YARD", "FIELD GOAL", "NE"), player = "Gostkowski 3", gold = setOf(1)))
    PageRender.save(db, PageRender.out().resolve("match-last-play-defense.png"))
  }
}
