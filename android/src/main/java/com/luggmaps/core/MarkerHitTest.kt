package com.luggmaps.core

import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// Finds the marker a tap meant from the pixels each marker draws. The maps
// SDKs take taps on a marker image's transparent parts (such as room left for
// a shadow), and Android's SDK around the image too, so a tap meant for one
// marker can open another.
object MarkerHitTest {
  // A pixel at least this opaque takes taps; a soft shadow doesn't
  const val MIN_ALPHA = 64

  // How far from a marker's opaque pixels a tap still opens it, in dp
  const val SLOP_DP = 10f

  class Candidate<T>(val marker: T, val zIndex: Float, val distance: Float, val wrapperIndex: Int = 0)

  class Tap(val x: Float, val y: Float)

  class TapRecorder {
    private var point: Tap? = null
    private var endedAt: Long? = null

    fun begin(x: Float, y: Float) {
      point = Tap(x, y)
      endedAt = null
    }

    fun end(time: Long) {
      endedAt = time
    }

    fun discard() {
      point = null
    }

    fun take(now: Long): Tap? {
      val tap = point
      discard()
      // The SDK may wait for a possible double tap before reporting a click.
      val end = endedAt ?: return null
      return if (now - end <= 500L) tap else null
    }
  }

  // The SDK turns a rasterized marker's image with the marker. A live view
  // (rasterize={false}) is drawn over the map upright, whatever the marker's
  // rotation.
  fun drawnRotation(rasterize: Boolean, markerRotation: Float): Float = if (rasterize) markerRotation else 0f

  // A tap's offset (dx, dy) from a marker's anchor on the screen, turned back
  // by the marker's clockwise `rotation` in degrees into the marker's frame
  fun unrotate(dx: Float, dy: Float, rotation: Float): Pair<Float, Float> {
    if (rotation == 0f) return dx to dy
    val radians = Math.toRadians(-rotation.toDouble())
    val c = cos(radians)
    val s = sin(radians)
    return (dx * c - dy * s).toFloat() to (dx * s + dy * c).toFloat()
  }

  // The cells of an image's row or column within `slop` of `position`. A cell
  // whose far edge is exactly `slop` away counts.
  fun cellRange(count: Int, cellSize: Float, position: Float, slop: Float): IntRange {
    if (count <= 0 || cellSize <= 0f) return IntRange.EMPTY
    val first = max(0, ceil((position - slop) / cellSize).toInt() - 1)
    val last = min(count - 1, floor((position + slop) / cellSize).toInt())
    return first..last
  }

  // Distance from (x, y) to the nearest opaque cell of a columns x rows image
  // drawn with cells of cellWidth x cellHeight, or null when none is within
  // `slop`. 0 when (x, y) is on an opaque cell.
  fun distanceToOpaque(
    columns: Int,
    rows: Int,
    cellWidth: Float,
    cellHeight: Float,
    x: Float,
    y: Float,
    slop: Float,
    isOpaque: (Int, Int) -> Boolean
  ): Float? {
    var best = Float.MAX_VALUE
    for (j in cellRange(rows, cellHeight, y, slop)) {
      val top = j * cellHeight
      val dy = max(0f, max(top - y, y - (top + cellHeight)))
      if (dy >= best) continue
      for (i in cellRange(columns, cellWidth, x, slop)) {
        val left = i * cellWidth
        val dx = max(0f, max(left - x, x - (left + cellWidth)))
        val distance = sqrt(dx * dx + dy * dy)
        if (distance < best && distance <= slop && isOpaque(i, j)) {
          if (distance == 0f) return 0f
          best = distance
        }
      }
    }
    return if (best == Float.MAX_VALUE) null else best
  }

  // Live views draw above the map (child 0) in wrapper order. Only markers
  // inside the map share the SDK's zIndex and preferred marker.
  fun <T> pick(candidates: List<Candidate<T>>, preferred: T? = null): T? {
    var best: Candidate<T>? = null
    for (candidate in candidates) {
      val current = best
      best = if (current == null || beats(candidate, current, preferred)) candidate else current
    }
    return best?.marker
  }

  private fun <T> beats(candidate: Candidate<T>, current: Candidate<T>, preferred: T?): Boolean {
    val onTap = candidate.distance == 0f
    val currentOnTap = current.distance == 0f
    if (onTap != currentOnTap) return onTap
    if (!onTap && candidate.distance != current.distance) return candidate.distance < current.distance
    if (candidate.wrapperIndex != current.wrapperIndex) return candidate.wrapperIndex > current.wrapperIndex
    if (candidate.zIndex != current.zIndex) return candidate.zIndex > current.zIndex
    if (current.marker == preferred) return false
    return true
  }
}
