package com.rfandango.haku_x.ds.nfl2k5

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.rfandango.haku_x.ds.Pad
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The page round the game's own panel (the play-call split): the panel's
 * pixels drawn where its cards are, a tap on a card its button. The panel
 * here is made in the test (three coloured cards with their letters);
 * -Dds.panelImage draws a local picture instead, to look at.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PanelPageTest {
  private val colours = listOf(Color.rgb(200, 40, 40), Color.rgb(40, 160, 40), Color.rgb(40, 40, 200))

  /** A 606 x 193 panel of three cards, X A B, each its own colour. */
  private fun made(): Bitmap {
    val b = Bitmap.createBitmap(606, 193, Bitmap.Config.ARGB_8888)
    val c = Canvas(b)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 80f; color = Color.WHITE }
    for (i in 0 until 3) {
      p.color = colours[i]
      c.drawRect(i * 202f, 0f, (i + 1) * 202f, 193f, p)
      p.color = Color.WHITE
      c.drawText(listOf("X", "A", "B")[i], i * 202f + 75f, 125f, p)
    }
    return b
  }

  /** The screen [s] drawn over [frames] new panel frames, as the Duo's page sees it settle. */
  private fun settle(page: PlayCallPage, s: PlayCall.State, frames: Int = 4) {
    repeat(frames) {
      page.panelFrame++
      page.draw(Canvas(Bitmap.createBitmap(PageRender.W, PageRender.H, Bitmap.Config.ARGB_8888)), s)
    }
  }

  @Test
  fun theArtIsKeptFromTheSettledPanelNotTheFrameBefore() {
    /* device, Dec 1, 2026: memory names the coverage screen's cards a frame before the game draws them */
    val page = PlayCallPage(RuntimeEnvironment.getApplication())
    page.size(PageRender.W, PageRender.H)
    val panel = made()
    page.panel = panel
    page.cells = (0 until 3).map { Split.Rect(it * 202 + 10, 20, 182, 127) }
    val lineCalls = plays().copy(team = 1, formation = "4-3", items = listOf("Fan", "Razor Left", "Base"))
    settle(page, lineCalls)
    /* the coverage screen comes up: its names at once, the old cards still in the panel for a frame */
    val coverage = lineCalls.copy(depth = 2, items = listOf("Weak Blast 1", "2 Hard", "Force Fire 0"))
    settle(page, coverage, frames = 1)
    /* then the game draws the coverage cards: grey */
    Canvas(panel).drawColor(Color.GRAY)
    settle(page, coverage, frames = 4)
    val art = page.art("4-3", "2 Hard", true)!!
    assertEquals(Color.GRAY, art.bitmap.getPixel(20, 20))
  }

  private fun plays(screen: PlayCall.Screen = PlayCall.Screen.PLAYS) = PlayCall.State(
    team = 0, screen = screen, page = 0, pages = 4, depth = 1, sub = 0, subs = if (screen == PlayCall.Screen.FORMATIONS) 6 else 1,
    formation = "I Pro", items = if (screen == PlayCall.Screen.FORMATIONS) listOf("I Pro") else listOf("90 Z Speed Under", "Strong Iso", "50 Double Post"),
    spots = null,
  )

  @Test
  fun eachCardOfTheGamesPanelIsItsButton() {
    val page = PlayCallPage(RuntimeEnvironment.getApplication())
    page.size(PageRender.W, PageRender.H)
    val local = System.getProperty("ds.panelImage")?.let(::File)?.takeIf { it.isFile }
    page.panel = local?.let { BitmapFactory.decodeFile(it.path) } ?: made()
    val s = plays()
    val bmp = Bitmap.createBitmap(PageRender.W, PageRender.H, Bitmap.Config.ARGB_8888)
    page.draw(Canvas(bmp), s)
    PageRender.save(bmp, PageRender.out().resolve("panel-plays.png"))
    if (local != null) return
    // across the panel's top third, left to right: X, A, B, each over its own colour
    val y = 20f + (PageRender.W - 40f) / (606f / 193f) / 2f
    for ((i, b) in listOf(Pad.X, Pad.A, Pad.B).withIndex()) {
      val x = 20f + (PageRender.W - 40f) * (i + 0.2f) / 3f
      assertEquals(b, page.hit(s, x, y)!!.buttons)
      assertEquals(colours[i], bmp.getPixel(x.toInt(), y.toInt()))
    }
    // the keys still along the bottom
    assertEquals(Pad.Y, page.hit(s, PageRender.W / 2f, PageRender.H - 60f)!!.buttons)
  }

  @Test
  fun theFormationsScreenKeepsThePagesOwnLayoutWithAPanel() {
    val page = PlayCallPage(RuntimeEnvironment.getApplication())
    page.size(PageRender.W, PageRender.H)
    page.panel = made()
    val s = plays(PlayCall.Screen.FORMATIONS)
    val l = PageLayout.of(PageRender.W.toFloat(), PageRender.H.toFloat(), cards = 1, arrows = true, keys = 3)
    assertEquals(Pad.LEFT, page.hit(s, l.arrows[0].centerX, l.arrows[0].centerY)!!.buttons)
    assertEquals(Pad.RIGHT, page.hit(s, l.arrows[1].centerX, l.arrows[1].centerY)!!.buttons)
    assertEquals(Pad.A, page.hit(s, l.cards[0].field.centerX, l.cards[0].field.centerY)!!.buttons)
  }

  @Test
  fun withoutAPanelThePagesOwnCards() {
    val page = PlayCallPage(RuntimeEnvironment.getApplication())
    page.size(PageRender.W, PageRender.H)
    page.panel = made()
    val s = plays()
    val y = 20f + (PageRender.W - 40f) / (606f / 193f) / 2f
    assertEquals(Pad.X, page.hit(s, 100f, y)!!.buttons)
    page.panel = null
    // the page's own layout: the title band is where the panel's cards were
    assertNull(page.hit(s, 640f, 40f))
    assertTrue(page.hit(s, 640f, 500f)!!.card)
  }

  @Test
  fun eachCardsArtCutFromThePanelIntoThePagesOwnCards() {
    val page = PlayCallPage(RuntimeEnvironment.getApplication())
    page.size(PageRender.W, PageRender.H)
    val local = System.getProperty("ds.panelImage")?.let(::File)?.takeIf { it.isFile }
    page.panel = local?.let { BitmapFactory.decodeFile(it.path) } ?: made()
    // each card's art: a cell of the made panel, inside its third
    page.cells = if (local != null) System.getProperty("ds.panelCells")!!.split(";").map { c -> c.split(",").map { it.trim().toInt() } }.map { Split.Rect(it[0], it[1], it[2], it[3]) }
      else (0 until 3).map { Split.Rect(it * 202 + 10, 20, 182, 127) }
    val s = plays()
    val bmp = Bitmap.createBitmap(PageRender.W, PageRender.H, Bitmap.Config.ARGB_8888)
    page.draw(Canvas(bmp), s)
    PageRender.save(bmp, PageRender.out().resolve("panel-cells.png"))
    if (local != null) return
    // the page's own layout (its cards in the middle of the page), each card's field its own colour
    val layout = PageLayout.of(PageRender.W.toFloat(), PageRender.H.toFloat(), cards = 3, arrows = false, keys = 3)
    for ((i, card) in layout.cards.withIndex()) {
      val f = card.field
      assertEquals(colours[i], bmp.getPixel(f.centerX.toInt() - 60, f.centerY.toInt() - 40))
      assertEquals(listOf(Pad.X, Pad.A, Pad.B)[i], page.hit(s, f.centerX, f.centerY)!!.buttons)
    }
    // one cell too few: the whole panel instead
    page.cells = page.cells.take(2)
    val y = 20f + (PageRender.W - 40f) / (606f / 193f) / 2f
    assertEquals(Pad.X, page.hit(s, 100f, y)!!.buttons)
  }

  @Test
  fun formationsAreThePagesOwnBiggerCardNotTheGamesCut() {
    val page = PlayCallPage(RuntimeEnvironment.getApplication())
    page.size(PageRender.W, PageRender.H)
    page.panel = made()
    page.cells = listOf(Split.Rect(10, 30, 584, 134))
    val s = plays(PlayCall.Screen.FORMATIONS).copy(spots = listOf(PlayCall.Spot(0, -5, -185)))
    val bmp = Bitmap.createBitmap(PageRender.W, PageRender.H, Bitmap.Config.ARGB_8888)
    page.draw(Canvas(bmp), s)
    PageRender.save(bmp, PageRender.out().resolve("own-formation.png"))
    // the page's own layout (the card from title to keys) and its own turf, not the game's cut art
    val f = PageLayout.of(PageRender.W.toFloat(), PageRender.H.toFloat(), cards = 1, arrows = true, keys = 3).cards[0].field
    for (k in listOf(0.2f, 0.5f, 0.8f)) {
      val px = bmp.getPixel((f.left + k * f.width).toInt(), (f.top + 0.1f * f.height).toInt())
      assertTrue(px !in colours)
    }
  }

  @Test
  fun thePlayCalledShowsTheGamesArtAtTheLine() {
    val page = PlayCallPage(RuntimeEnvironment.getApplication())
    page.size(PageRender.W, PageRender.H)
    page.panel = made()
    page.cells = (0 until 3).map { Split.Rect(it * 202 + 10, 20, 182, 127) }
    // the A receiver's marker in the middle card
    page.marks = listOf(Split.Mark(PlayCall.Button.A, Split.Rect(202 + 80, 60, 20, 20)))
    val s = plays()
    settle(page, s)
    // at the line with the middle card's play: its art, its A receiver where the game had him
    val l = PlayCall.Line(team = 0, defense = false, formation = "I Pro", call = "Strong Iso", play = null,
      spots = listOf(PlayCall.Spot(10, 0, -731, PlayCall.Button.A)), audibles = listOf("", "", ""), players = null, flipped = false)
    val bmp = Bitmap.createBitmap(PageRender.W, PageRender.H, Bitmap.Config.ARGB_8888)
    page.drawLine(Canvas(bmp), l)
    PageRender.save(bmp, PageRender.out().resolve("line-art.png"))
    val f = PageLayout.line(PageRender.W.toFloat(), PageRender.H.toFloat(), rows = 3, cols = 3, keys = 3, fieldAspect = 182f / 127f).card.field
    assertEquals(colours[1], bmp.getPixel(f.left.toInt() + 10, f.top.toInt() + 10))
    val a = page.receivers(l)[PlayCall.Button.A]!!
    assertEquals(f.left + (282 - 212 + 10) * f.width / 182f, a.first, 1f)
    // a play never shown in play calling: the page's own art
    assertNull(page.art("I Pro", "Never Seen", false))
    // the play by name when the formation's name differs (the defense's coverage screen), on its own side only
    assertTrue(page.art("Another Name", "Strong Iso", false) != null)
    assertNull(page.art("Another Name", "Strong Iso", true))
  }

  @Test
  fun aPlayNeverSeenDrawnOnTheGamesFieldForThisDown() {
    val page = PlayCallPage(RuntimeEnvironment.getApplication())
    page.size(PageRender.W, PageRender.H)
    // the game's field: a made turf (one colour), placed 0.05 px a cm from its middle
    val turf = Color.rgb(20, 120, 40)
    val field = Bitmap.createBitmap(192, 115, Bitmap.Config.ARGB_8888).also { it.eraseColor(turf) }
    page.gameFields[false to PlayCall.Screen.PLAYS] = PlayCallPage.GameField(field, Split.Calib(96f, 0.05f, 70f, 0.05f, 30f), ballZ = 100f, direction = 1)
    val s = plays().copy(ballZ = 100f, direction = 1, spots = listOf(PlayCall.Spot(0, -5, -185), PlayCall.Spot(10, 0, -731, PlayCall.Button.A)))
    val bmp = Bitmap.createBitmap(PageRender.W, PageRender.H, Bitmap.Config.ARGB_8888)
    page.draw(Canvas(bmp), s)
    PageRender.save(bmp, PageRender.out().resolve("game-field.png"))
    val f = PageLayout.of(PageRender.W.toFloat(), PageRender.H.toFloat(), cards = 3, arrows = false, keys = 3).cards[1].field
    // the game's turf under the page's art (not the page's own greens)
    assertEquals(turf, bmp.getPixel(f.left.toInt() + 8, f.centerY.toInt()))
    // another down (the ball elsewhere): the page's own turf
    page.gameFields[false to PlayCall.Screen.PLAYS] = PlayCallPage.GameField(field, Split.Calib(96f, 0.05f, 70f, 0.05f, 30f), ballZ = 900f, direction = 1)
    page.draw(Canvas(bmp), s.copy(items = listOf("a", "b", "c")))
    assertTrue(bmp.getPixel(f.left.toInt() + 8, f.centerY.toInt()) != turf)
  }
}
