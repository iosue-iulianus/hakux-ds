package com.rfandango.haku_x.ds.nfl2k5

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.rfandango.haku_x.ds.nfl2k5.PlayCall.Spot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The page drawn on the host: it draws, at the Duo's size, its renders kept in build/ds-render to look at. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlayCallPageRenderTest {
  private val iPro = listOf(
    Spot(0, -5, -185), Spot(1, 304, 0), Spot(2, -304, 0), Spot(3, 0, 0), Spot(4, 152, 0), Spot(5, -152, 0),
    Spot(6, 457, 0, PlayCall.Button.Y), Spot(8, 1371, -219, PlayCall.Button.B), Spot(7, -1371, 0, PlayCall.Button.L),
    Spot(9, 0, -502, PlayCall.Button.X), Spot(10, 0, -731, PlayCall.Button.A),
  )

  @Test
  fun offensePlaysDraw() {
    val s = PlayCall.State(
      team = 0, screen = PlayCall.Screen.PLAYS, page = 0, pages = 4, depth = 1, sub = 0, subs = 1,
      formation = "I Pro", items = listOf("90 Z Speed Under", "Strong Iso", "50 Double Post"), spots = iPro,
      runs = listOf(false, true, false),
    )
    PageRender.gameArt()
    val b = PageRender.render(s)
    PageRender.save(b, PageRender.out().resolve("offense-plays.png"))
    assertEquals(PageRender.W, b.width)
  }

  /** End zone art built here: the end's colour, a white bar along its top (the end line's side) and its letter at the left. */
  private fun endArt(colour: Int, letter: String): Bitmap {
    val b = Bitmap.createBitmap(768, 128, Bitmap.Config.ARGB_8888)
    val c = Canvas(b)
    c.drawColor(colour)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 90f }
    c.drawRect(0f, 0f, 768f, 16f, p)
    c.drawText(letter, 300f, 110f, p)
    return b
  }

  @Test
  fun theEndZoneAheadDrawsUprightPastTheGoalLine() {
    val field = EndZones.Field.of("s07ad.iff", "07hdn.iff", "16adn.iff")!!
    GameArt.setEndZones(field, EndZones.Art(north = endArt(Color.rgb(40, 60, 160), "N"), south = endArt(Color.rgb(160, 40, 40), "S")))
    val s = PlayCall.State(
      team = 0, screen = PlayCall.Screen.PLAYS, page = 0, pages = 4, depth = 1, sub = 0, subs = 1,
      formation = "I Pro", items = listOf("90 Z Speed Under", "Strong Iso", "50 Double Post"), spots = iPro,
      runs = listOf(false, true, false), ballZ = -45f * Framing.YARD, direction = -1, field = field,
    )
    PageRender.gameArt()
    val b = PageRender.render(s)
    PageRender.save(b, PageRender.out().resolve("offense-goal-line.png"))
    /* Away 5: the north end zone (blue) from 5 yards up the first card to its top, upright: the white end-line bar at the top */
    val f = PageLayout.of(PageRender.W.toFloat(), PageRender.H.toFloat(), cards = 3, arrows = false, keys = 3).cards[0].field
    fun at(dx: Float, dy: Float) = b.getPixel((f.left + dx * (f.right - f.left)).toInt(), (f.top + dy * (f.bottom - f.top)).toInt())
    val blue = at(0.05f, 0.3f)
    assertEquals(40f, Color.red(blue).toFloat(), 12f)
    assertEquals(160f, Color.blue(blue).toFloat(), 12f)
    val bar = at(0.05f, 0.01f)
    assertTrue(Color.red(bar) > 220 && Color.green(bar) > 220 && Color.blue(bar) > 220)
    /* the field of play below the goal line: grass, not the art */
    assertTrue(Color.green(at(0.05f, 0.5f)) > Color.blue(at(0.05f, 0.5f)))
  }

  /** A made yard-number texture: each digit's cell filled with its own grey, the rest clear. */
  private fun madeNumbers(): Bitmap {
    val b = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
    val c = Canvas(b)
    val p = Paint()
    for ((d, r) in EndZones.DIGIT) {
      p.color = Color.rgb(200 + d * 10, 200 + d * 10, 200 + d * 10)
      c.drawRect(r, p)
    }
    return b
  }

  /** A card's field drawn, not left blank: many colours, the turf's green over its red and blue (sampled every 3 pixels). */
  private fun assertTurf(what: String, b: Bitmap, f: PageLayout.Box) {
    val colours = HashSet<Int>()
    var r = 0L
    var g = 0L
    var bl = 0L
    for (y in f.top.toInt() until f.bottom.toInt() step 3) for (x in f.left.toInt() until f.right.toInt() step 3) {
      val px = b.getPixel(x, y)
      colours += px
      r += Color.red(px)
      g += Color.green(px)
      bl += Color.blue(px)
    }
    assertTrue("$what: the field drawn (${colours.size} colours)", colours.size >= 12)
    assertTrue("$what: the turf's green over red and blue ($r, $g, $bl)", g > r && g > bl)
  }

  @Test
  fun theStadiumsTurfNumbersAndMidfieldLogo() {
    val field = EndZones.Field.of("s07dd.iff", "07hdn.iff", "17adn.iff")!!
    val turf = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).also { it.eraseColor(Color.rgb(30, 110, 50)) }
    val logo = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).also { it.eraseColor(Color.rgb(20, 40, 200)) }
    /* with -Dds.disc the stadium's own textures (real art: the exact colours below can't hold, the structure must) */
    val local = PageRender.gameArt() && System.getProperty("ds.disc") != null
    if (!local) {
      GameArt.setEndZones(field, EndZones.Art(north = endArt(Color.BLUE, "N"), south = endArt(Color.RED, "S"),
        turf = turf, numbers = madeNumbers(), logo = logo))
    }
    // a formation at midfield, then a play card at the 40
    val s = PlayCall.State(
      team = 0, screen = PlayCall.Screen.FORMATIONS, page = 0, pages = 10, depth = 0, sub = 0, subs = 6,
      formation = null, items = listOf("I Pro"), spots = iPro, ballZ = 0f, direction = 1, field = field,
    )
    val b = PageRender.render(s)
    PageRender.save(b, PageRender.out().resolve("formation-midfield.png"))
    val p = PageRender.render(s.copy(screen = PlayCall.Screen.PLAYS, depth = 1, subs = 1, formation = "I Pro",
      items = listOf("90 Z Speed Under", "Strong Iso", "50 Double Post"), ballZ = 10f * Framing.YARD))
    PageRender.save(p, PageRender.out().resolve("plays-40.png"))
    val hashed = PageRender.render(s.copy(ballX = 282f, direction = -1))
    PageRender.save(hashed, PageRender.out().resolve("formation-hash.png"))
    val l = PageLayout.of(PageRender.W.toFloat(), PageRender.H.toFloat(), cards = 1, arrows = true, keys = 3)
    val f = l.cards[0].field
    val card = PageLayout.of(PageRender.W.toFloat(), PageRender.H.toFloat(), cards = 3, arrows = false, keys = 3).cards[0].field
    assertTurf("the formation at midfield", b, f)
    assertTurf("the formation on a hash", hashed, f)
    assertTurf("a play card at the 40", p, card)
    if (local) return /* the exact colours are the made art's */
    val fr = Framing.of(f.width, f.height, true, false, widest = iPro.maxOf { kotlin.math.abs(it.x).toFloat() })
    // the logo centred on the 50 (the ball's line here), the turf the stadium's beside it
    val line = (f.top + fr.lineFromTop).toInt()
    assertEquals(Color.rgb(20, 40, 200), b.getPixel(f.centerX.toInt() + 40, line - 5))
    assertEquals(Color.rgb(30, 110, 50), b.getPixel((f.centerX + 0.7f * EndZones.LOGO * fr.turfX).toInt(), line - 5))
    // the ball on a hash (282 cm, the offense going -z): the field's middle, its logo, off to the left
    val mid = f.centerX - 282f * fr.turfX
    assertEquals(Color.rgb(20, 40, 200), hashed.getPixel(mid.toInt(), line - 5))
    assertEquals(Color.rgb(30, 110, 50), hashed.getPixel((mid + 0.7f * EndZones.LOGO * fr.turfX).toInt(), line - 5))
    // a play card (wider: the numbers at its sides), the 40's numbers either side of the field
    val pf = Framing.of(card.width, card.height, false, false)
    val nx = EndZones.NUMBER_CENTRE * pf.turfX
    val y40 = (card.top + pf.lineFromTop + 10f * Framing.YARD * pf.turfY).toInt() /* the 40, 10 yards behind */
    var greys = 0
    for (dy in -40..40) for (sx in intArrayOf(-1, 1)) {
      val x = (card.centerX + sx * nx).toInt().coerceIn(card.left.toInt(), card.right.toInt() - 1)
      val px = p.getPixel(x, y40 + dy)
      if (Color.red(px) >= 200 && Color.red(px) == Color.green(px)) greys++
    }
    assertTrue("the 40's digits at the card's sides ($greys)", greys > 10)
  }

  @Test
  fun onDefenseTheOffensesPackageUnderTheTitle() {
    val s = PlayCall.State(
      team = 1, screen = PlayCall.Screen.PLAYS, page = 0, pages = 5, depth = 1, sub = 0, subs = 1,
      formation = "4-3", items = listOf("Spear 3", "2 Hard", "Force Fire 0"), spots = null,
      opponent = "Queens" to intArrayOf(0, 2, 3),
    )
    val b = PageRender.render(s)
    PageRender.save(b, PageRender.out().resolve("defense-offense-chose.png"))
    val band = PageLayout.of(PageRender.W.toFloat(), PageRender.H.toFloat(), cards = 3, arrows = false, keys = 3).title
    // the gold line in the band's lower part
    var gold = 0
    for (y in (band.bottom * 0.65f).toInt() until (band.bottom * 0.92f).toInt()) for (x in 300 until 980) {
      val p = b.getPixel(x, y)
      if (Color.red(p) > 180 && Color.green(p) > 150 && Color.blue(p) < 140) gold++
    }
    assertTrue("the offense's package in gold ($gold)", gold > 200)
    // without one, none
    val plain = PageRender.render(s.copy(opponent = null))
    var none = 0
    for (y in (band.bottom * 0.65f).toInt() until (band.bottom * 0.92f).toInt()) for (x in 300 until 980) {
      val p = plain.getPixel(x, y)
      if (Color.red(p) > 180 && Color.green(p) > 150 && Color.blue(p) < 140) none++
    }
    assertEquals(0, none)
  }

  @Test
  fun thePageAndHowMany() {
    /* the owner, Dec 1, 2026: PAGE 1/12, not PAGE 1 */
    val page = PlayCallPage(RuntimeEnvironment.getApplication())
    val s = PlayCall.State(
      team = 0, screen = PlayCall.Screen.FORMATIONS, page = 0, pages = 12, depth = 0, sub = 0, subs = 3,
      formation = null, items = listOf("I Pro"), spots = null,
    )
    assertEquals("PAGE 1/12", page.pageText(s))
    assertEquals("PAGE 12/12", page.pageText(s.copy(page = 11)))
  }
}
