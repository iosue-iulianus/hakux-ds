package com.rfandango.haku_x.ds.settings

/**
 * Where the selection goes on a page of Settings (#89), as on RetroDS's pages: Up and Down through
 * the rows, passing over the greyed-out ones, then down to the keys along the bottom (Back,
 * Advanced); Left and Right along the keys. Positions: the rows 0 until rows.size, then the keys.
 */
class PageCursor(private val enabled: List<Boolean>, private val keys: Int) {
  private val rows = enabled.size
  val size get() = rows + keys

  /** The first row that can be chosen, else the first key. */
  fun first(): Int = enabled.indexOfFirst { it }.takeIf { it >= 0 } ?: rows

  fun isKey(at: Int) = at >= rows

  fun down(at: Int): Int {
    if (isKey(at)) return at
    for (i in at + 1 until rows) if (enabled[i]) return i
    return if (keys > 0) rows else at
  }

  fun up(at: Int): Int {
    val from = if (isKey(at)) rows else at
    for (i in from - 1 downTo 0) if (enabled[i]) return i
    return at
  }

  fun left(at: Int): Int = if (isKey(at) && at > rows) at - 1 else at

  fun right(at: Int): Int = if (isKey(at) && at < size - 1) at + 1 else at

  /** A position kept from before the rows changed (a row gone, the page shorter): one that still is. */
  fun clamp(at: Int): Int = when {
    at in 0 until rows && enabled[at] -> at
    at in rows until size -> at
    else -> first()
  }
}
