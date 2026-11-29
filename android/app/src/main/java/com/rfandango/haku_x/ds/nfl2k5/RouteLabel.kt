package com.rfandango.haku_x.ds.nfl2k5

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/**
 * Where a hot route's name goes on the line page's card (issue #4: it was
 * put 22 px above the route's end and could sit on the route's own arrow,
 * or on another route). Page pixels throughout; pure, so it is tested on
 * the host without drawing.
 *
 * The places tried, in order: past the arrowhead along the last leg;
 * beside the last leg on the side the route turns from (away from its
 * stem), then on the other side; beside the route's end on either side;
 * the old place above the end; then, for a crowded card, beside every leg
 * and round the end, a little further out. Each is kept inside the card,
 * then the one crossing the fewest route pixels, players and names placed
 * before it wins (the first of equals).
 */
object RouteLabel {
  data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val centerX get() = (left + right) / 2f
    val centerY get() = (top + bottom) / 2f
    val width get() = right - left
    val height get() = bottom - top

    fun contains(x: Float, y: Float, pad: Float = 0f) = x >= left - pad && x <= right + pad && y >= top - pad && y <= bottom + pad

    fun overlaps(o: Box) = left < o.right && o.left < right && top < o.bottom && o.top < bottom
  }

  /**
   * The name's box ([w] x [h]) for the route drawn through [route]: kept
   * inside [field], clear of the [routes] drawn on the card (its own among
   * them), the [players]' sprites ([sprite] px across) and the names
   * already [taken]. [gap]: the space kept round the route's line and its
   * arrowhead.
   */
  fun place(
    route: List<Pair<Float, Float>>,
    w: Float,
    h: Float,
    field: Box,
    routes: List<List<Pair<Float, Float>>>,
    players: List<Pair<Float, Float>> = emptyList(),
    sprite: Float = 0f,
    taken: List<Box> = emptyList(),
    gap: Float = 8f,
  ): Box {
    val (ex, ey) = route.last()
    val (px, py) = if (route.size >= 2) route[route.size - 2] else ex to ey + 1f
    val len = hypot(ex - px, ey - py).let { if (it < 0.5f) 1f else it }
    val dx = (ex - px) / len
    val dy = (ey - py) / len
    /* the side away from the stem: the route turned from the other side */
    var nx = -dy
    var ny = dx
    if (route.size >= 3) {
      val (sx, sy) = route[route.size - 3]
      if ((sx - px) * nx + (sy - py) * ny > 0f) {
        nx = -nx
        ny = -ny
      }
    }
    /* how far a box's centre stands from a point to clear it by gap along (ux, uy) */
    fun clear(ux: Float, uy: Float) = gap + abs(ux) * w / 2f + abs(uy) * h / 2f
    val midX = (px + ex) / 2f
    val midY = (py + ey) / 2f
    val centres = ArrayList<Pair<Float, Float>>()
    centres += (ex + dx * clear(dx, dy)) to (ey + dy * clear(dx, dy))
    centres += (midX + nx * clear(nx, ny)) to (midY + ny * clear(nx, ny))
    centres += (midX - nx * clear(nx, ny)) to (midY - ny * clear(nx, ny))
    centres += (ex + nx * clear(nx, ny)) to (ey + ny * clear(nx, ny))
    centres += (ex - nx * clear(nx, ny)) to (ey - ny * clear(nx, ny))
    centres += ex to (ey - 22f)
    /* none of those clear (a crowded card): beside every leg, then round the end, a little further out */
    for (far in listOf(0f, h + gap)) {
      for (i in route.size - 1 downTo 1) {
        val (ax, ay) = route[i - 1]
        val (bx, by) = route[i]
        val l = hypot(bx - ax, by - ay).takeIf { it >= 0.5f } ?: continue
        val qx = -(by - ay) / l
        val qy = (bx - ax) / l
        for (t in listOf(0.5f, 0f, 1f)) for (side in listOf(1f, -1f)) {
          val k = side * (clear(qx, qy) + far)
          centres += (ax + (bx - ax) * t + qx * k) to (ay + (by - ay) * t + qy * k)
        }
      }
      for (a in 0 until 8) {
        val ux = kotlin.math.cos(a * Math.PI / 4).toFloat()
        val uy = kotlin.math.sin(a * Math.PI / 4).toFloat()
        val k = clear(ux, uy) + far
        centres += (ex + ux * k) to (ey + uy * k)
      }
    }
    val boxes = centres.map { (cx, cy) -> inside(Box(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f), field) }
    /* the least covered; of equals, the first (the nearest the route's end, in the order above) */
    return boxes.withIndex().minWith(compareBy({ cost(it.value, routes, players, sprite, taken, gap) }, { it.index })).value
  }

  /** The box moved (not shrunk) inside the field, as far as it fits. */
  fun inside(b: Box, field: Box): Box {
    val x = (b.left).coerceIn(field.left, max(field.left, field.right - b.width))
    val y = (b.top).coerceIn(field.top, max(field.top, field.bottom - b.height))
    return Box(x, y, x + b.width, y + b.height)
  }

  /** What a box covers: route pixels (sampled every 2 px, the line widened by half the gap), and much more for a player or a name. */
  fun cost(b: Box, routes: List<List<Pair<Float, Float>>>, players: List<Pair<Float, Float>>, sprite: Float, taken: List<Box>, gap: Float): Int {
    var n = 0
    for (r in routes) for (i in 1 until r.size) {
      val (ax, ay) = r[i - 1]
      val (bx, by) = r[i]
      val steps = max(1, (hypot(bx - ax, by - ay) / 2f).toInt())
      for (k in 0..steps) {
        val t = k.toFloat() / steps
        if (b.contains(ax + (bx - ax) * t, ay + (by - ay) * t, gap / 2f)) n++
      }
    }
    for ((x, y) in players) if (b.contains(x, y, sprite / 2f)) n += 200
    for (o in taken) if (b.overlaps(o)) n += 1000
    return n
  }
}
