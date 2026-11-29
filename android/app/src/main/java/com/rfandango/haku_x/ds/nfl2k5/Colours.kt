package com.rfandango.haku_x.ds.nfl2k5

import android.graphics.Color

/**
 * The colours of the page's own pages and of the play-call and line pages
 * round their cards, by scheme (NFL-24). [band] is the
 * situation band's ground; [down] and [downInk] the down and spot's box and
 * lettering (Black: the game's scorebug gold box, black figures).
 */
data class Colours(
  val page: Int,
  val title: Int,
  val rule: Int,
  val band: Int,
  val bandInk: Int,
  val down: Int,
  val downInk: Int,
  val panel: Int,
  val row: Int,
  val rowAlt: Int,
  val strip: Int,
  /** the line page's receiver keys, apart from its action keys */
  val pick: Int,
) {
  companion object {
    val GOLD = Color.rgb(0xD7, 0xBF, 0x4F)
    private val SLATE = Color.rgb(0x39, 0x40, 0x4A)
    private val SLATE_DARK = Color.rgb(0x2A, 0x30, 0x38)
    private val NAVY = Color.rgb(0x21, 0x21, 0x57)

    fun of(s: PageSettings.Scheme): Colours = when (s) {
      /* black ground, the game's slate grey, its scorebug gold */
      PageSettings.Scheme.BLACK -> Colours(
        page = Color.BLACK, title = Color.rgb(0x10, 0x10, 0x12), rule = GOLD,
        band = SLATE, bandInk = Color.WHITE, down = GOLD, downInk = Color.BLACK,
        panel = SLATE, row = SLATE, rowAlt = SLATE_DARK, strip = Color.BLACK, pick = SLATE_DARK,
      )
      /* the play-call screen's navy */
      PageSettings.Scheme.NAVY -> Colours(
        page = PAGE_COLOUR, title = NAVY, rule = Color.BLACK,
        band = NAVY, bandInk = Color.WHITE, down = NAVY, downInk = GOLD,
        panel = SLATE, row = SLATE, rowAlt = SLATE_DARK, strip = Color.rgb(0x08, 0x08, 0x10), pick = NAVY,
      )
    }
  }
}
