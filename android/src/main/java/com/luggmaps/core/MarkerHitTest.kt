package com.luggmaps.core

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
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

  class Candidate<T>(val marker: T, val zIndex: Float, val distance: Float)

  // The cells of an image's row or column within `slop` of `position`
  fun cellRange(count: Int, cellSize: Float, position: Float, slop: Float): IntRange {
    if (count <= 0 || cellSize <= 0f) return IntRange.EMPTY
    val first = max(0, floor((position - slop) / cellSize).toInt())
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

  // A marker that draws at the tap wins: the top one by zIndex, and on equal
  // zIndex `preferred` (the SDK's pick), else the last. With none, the marker
  // with the nearest opaque pixel wins, the top one on a tie.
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
    if (candidate.zIndex != current.zIndex) return candidate.zIndex > current.zIndex
    if (current.marker == preferred) return false
    return true
  }
}
