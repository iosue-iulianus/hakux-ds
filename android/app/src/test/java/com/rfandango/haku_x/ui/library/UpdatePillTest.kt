package com.rfandango.haku_x.ui.library

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.toArgb
import com.rfandango.haku_x.ui.theme.HakuXTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The library's top row with and without the green "Update available" pill, drawn on the host.
 * -Dds.out=DIR keeps the images, to look at.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UpdatePillTest {
  private val green = UpdatePillGreen.toArgb()

  private fun render(update: Boolean, dark: Boolean): Bitmap {
    val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
    activity.setContent {
      HakuXTheme(dark = dark) {
        Surface {   // the theme's colours for the icons, as the library's Scaffold gives them
          LibraryTopRow(query = "", onQueryChange = {}, update = update, onDashboard = {}, onUpdate = {}, onRefresh = {}, onOpenSettings = {})
        }
      }
    }
    val root = (activity.findViewById<ViewGroup>(android.R.id.content)).getChildAt(0)
    val w = activity.resources.displayMetrics.widthPixels
    root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
    root.layout(0, 0, root.measuredWidth, root.measuredHeight)
    val bmp = Bitmap.createBitmap(root.measuredWidth, root.measuredHeight, Bitmap.Config.ARGB_8888)
    bmp.eraseColor(if (dark) 0xFF101010.toInt() else 0xFFFFFFFF.toInt())
    root.draw(Canvas(bmp))
    System.getProperty("ds.out")?.let { dir ->
      File(dir).mkdirs()
      File(dir, "top-row-${w}px-${if (update) "update" else "none"}-${if (dark) "dark" else "light"}.png")
        .outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    return bmp
  }

  /** The columns with the pill's green in them: its left and right edges (or null). */
  private fun greenSpan(bmp: Bitmap): IntRange? {
    val px = IntArray(bmp.width * bmp.height).also { bmp.getPixels(it, 0, bmp.width, 0, 0, bmp.width, bmp.height) }
    val cols = (0 until bmp.width).filter { x -> (0 until bmp.height).count { y -> px[y * bmp.width + x] == green } > bmp.height / 4 }
    return if (cols.isEmpty()) null else cols.first()..cols.last()
  }

  /** The pill's width in dp, after checking it is there with an update only, right of the search field. */
  private fun pillWidthDp(dark: Boolean): Float {
    assertEquals("no pill without an update", null, greenSpan(render(update = false, dark = dark)))
    val bmp = render(update = true, dark = dark)
    val span = greenSpan(bmp)
    assertTrue("the pill is drawn", span != null)
    assertTrue("the pill sits in the row's right half", span!!.first > bmp.width / 2)
    return span.count() / RuntimeEnvironment.getApplication().resources.displayMetrics.density
  }

  // the Duo's screens and tablets: the words, wider than an icon button's 48 dp
  @Test @Config(qualifiers = "w1280dp-h720dp-mdpi") fun aWideScreen() {
    for (dark in listOf(true, false)) {
      val w = pillWidthDp(dark)
      assertTrue("the pill is $w dp wide", w > 100f)
    }
  }

  @Test @Config(qualifiers = "w600dp-h900dp-hdpi") fun theWidthItSaysItFrom() {
    assertTrue(pillWidthDp(dark = true) > 100f)
  }

  // a phone held upright: the icon only, a 44 dp circle, so the search field keeps room
  @Test @Config(qualifiers = "w360dp-h780dp-xxhdpi") fun aNarrowScreen() {
    val w = pillWidthDp(dark = true)
    assertTrue("the pill is $w dp wide", w in 40f..46f)
  }
}
