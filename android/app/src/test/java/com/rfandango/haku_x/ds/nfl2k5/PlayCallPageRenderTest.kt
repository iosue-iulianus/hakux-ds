package com.rfandango.haku_x.ds.nfl2k5

import com.rfandango.haku_x.ds.nfl2k5.PlayCall.Spot
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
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
}
