package com.rfandango.haku_x.ds.nfl2k5

import android.graphics.Bitmap
import android.graphics.Canvas
import com.rfandango.haku_x.ds.nfl2k5.PlayCall.Spot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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

  private fun page(m: Match, kind: PageFlow.Break?, resume: Boolean): Bitmap {
    PageRender.gameArt()
    val p = MatchPage()
    p.size(PageRender.W, PageRender.H)
    val b = Bitmap.createBitmap(PageRender.W, PageRender.H, Bitmap.Config.ARGB_8888)
    p.draw(Canvas(b), m, p.title(kind, m), resume)
    return b
  }

  @Test
  fun thePausePage() {
    val b = page(match, null, resume = true)
    PageRender.save(b, PageRender.out().resolve("match-pause.png"))
    /* the key drawn where a tap finds it */
    val p = MatchPage().apply { size(PageRender.W, PageRender.H) }
    val k = p.resumeKey()!!
    assertNotEquals(PAGE_COLOUR, b.getPixel(k.left.toInt() + 10, k.centerY().toInt()))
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
    val b = Bitmap.createBitmap(PageRender.W, PageRender.H, Bitmap.Config.ARGB_8888)
    page.draw(Canvas(b), s)
    PageRender.save(b, PageRender.out().resolve("match-strip-plays.png"))
    /* the strip's dark band across the top, the title's navy under it */
    assertNotEquals(PAGE_COLOUR, b.getPixel(4, 4))

    val form = s.copy(screen = PlayCall.Screen.FORMATIONS, depth = 0, items = listOf("I Pro"), formation = null, runs = null, subs = 3)
    val f = Bitmap.createBitmap(PageRender.W, PageRender.H, Bitmap.Config.ARGB_8888)
    page.draw(Canvas(f), form)
    PageRender.save(f, PageRender.out().resolve("match-strip-formation.png"))

    val line = PlayCall.Line(team = 0, defense = false, formation = "I Pro", call = "Strong Iso", play = null, spots = iPro, audibles = emptyList(), players = null, flipped = false)
    val l = Bitmap.createBitmap(PageRender.W, PageRender.H, Bitmap.Config.ARGB_8888)
    page.drawLine(Canvas(l), line)
    PageRender.save(l, PageRender.out().resolve("match-strip-line.png"))
  }
}
