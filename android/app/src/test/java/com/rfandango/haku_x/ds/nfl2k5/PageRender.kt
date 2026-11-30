package com.rfandango.haku_x.ds.nfl2k5

import android.graphics.Bitmap
import android.graphics.Canvas
import java.io.File
import java.io.FileOutputStream
import org.robolectric.RuntimeEnvironment

/**
 * The play-call page drawn on the host (Robolectric's native graphics: the
 * page's own Canvas drawing, as on the Duo), at the Duo's bottom screen's
 * size (or another bottom screen's: -Dds.size=WxH, e.g. 1240x1080 for the
 * AYN Thor). For the screenshot tests and the PC harness's check.
 */
object PageRender {
  private val size = System.getProperty("ds.size")?.split("x")?.mapNotNull { it.trim().toIntOrNull() }?.takeIf { it.size == 2 }
  val W = size?.get(0) ?: 1280
  val H = size?.get(1) ?: 960

  /**
   * The colour scheme renders are drawn in: Navy unless -Dds.scheme=BLACK.
   * The goldens hold the reading and the layout; the scheme is NFL-24's own
   * (its renders in MatchPageRenderTest), so they stay in one scheme.
   */
  val scheme: Colours = Colours.of(
    System.getProperty("ds.scheme")?.let { v -> PageSettings.Scheme.entries.firstOrNull { it.name.equals(v, ignoreCase = true) } }
      ?: PageSettings.Scheme.NAVY,
  )

  /** The game's art from the disc image named by -Dds.disc, once (renders without it use the page's own lettering). */
  fun gameArt(): Boolean {
    if (GameArt.font != null) return true
    val disc = System.getProperty("ds.disc")?.let(::File)?.takeIf { it.isFile } ?: return false
    GameData.openFile(disc) { GameArt.read(it) }
    GameArt.useHostDisc(disc)
    return GameArt.font != null && GameArt.icons != null
  }

  fun render(s: PlayCall.State): Bitmap {
    val page = PlayCallPage(RuntimeEnvironment.getApplication())
    page.colours = scheme
    val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
    page.size(W, H)
    page.draw(Canvas(bmp), s)
    return bmp
  }

  fun renderLine(l: PlayCall.Line, selected: PlayCall.Button? = PlayCall.Button.B): Bitmap {
    val page = PlayCallPage(RuntimeEnvironment.getApplication())
    page.colours = scheme
    val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
    page.size(W, H)
    page.selected = if (l.defense) null else selected
    page.clock = { 0L } /* the sample route just sent: drawn as asked for */
    if (!l.defense && selected != null) page.hot = PlayCallPage.Hot(selected, PreSnap.Route.SLANT) /* a sample hot route, to look at its mark */
    page.drawLine(Canvas(bmp), l)
    return bmp
  }

  /** The pause page (paused) or the break page for the match ([PageFlow.breakOf]; none: the pause page all the same). */
  fun renderMatch(m: Match, paused: Boolean): Bitmap {
    val page = MatchPage()
    page.colours = scheme
    val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
    page.size(W, H)
    val kind = if (paused) null else PageFlow.breakOf(m)
    page.draw(Canvas(bmp), m, page.title(kind, m), resume = kind == null)
    return bmp
  }

  fun save(b: Bitmap, file: File) {
    file.parentFile?.mkdirs()
    FileOutputStream(file).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
  }

  /** Where renders go to be looked at: -Dds.out, else build/ds-render. */
  fun out(): File = File(System.getProperty("ds.out") ?: "build/ds-render")
}
