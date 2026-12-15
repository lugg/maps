package com.luggmaps.core

import com.luggmaps.core.MarkerHitTest.Candidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MarkerHitTestTest {
  @Test
  fun completedTapIsConsumedOnce() {
    val recorder = MarkerHitTest.TapRecorder()
    recorder.begin(3f, 7f)
    recorder.end(1000)
    val tap = recorder.take(1300)!!
    assertEquals(3f, tap.x, 0f)
    assertEquals(7f, tap.y, 0f)
    assertNull(recorder.take(1301))
  }

  @Test
  fun cancelledOrExpiredTapCannotRedirectAnotherClick() {
    val recorder = MarkerHitTest.TapRecorder()
    recorder.begin(3f, 7f)
    recorder.discard()
    recorder.end(1000)
    assertNull(recorder.take(1010))

    recorder.begin(4f, 8f)
    recorder.end(2000)
    assertNull(recorder.take(2501))
  }

  @Test
  fun newTouchDoesNotInheritPreviousTapTime() {
    val recorder = MarkerHitTest.TapRecorder()
    recorder.begin(3f, 7f)
    recorder.end(1000)
    recorder.begin(4f, 8f)
    assertNull(recorder.take(1100))
  }

  // A 10 x 10 image, opaque in its 4 x 4 middle (cells 3..6), like a tile
  // with room left around it for a shadow
  private val tile = { i: Int, j: Int -> i in 3..6 && j in 3..6 }

  private fun distance(x: Float, y: Float, slop: Float = 2f, cell: Float = 1f): Float? =
    MarkerHitTest.distanceToOpaque(10, 10, cell, cell, x, y, slop, tile)

  @Test
  fun tapOnOpaquePixelIsZero() {
    assertEquals(0f, distance(5f, 5f)!!, 0f)
  }

  @Test
  fun tapOnTransparentPixelMeasuresToNearestOpaquePixel() {
    assertEquals(1.5f, distance(1.5f, 5f)!!, 0.0001f)
    assertEquals(0.5f, distance(7.5f, 5f)!!, 0.0001f)
  }

  @Test
  fun diagonalDistanceIsEuclidean() {
    assertEquals(1.4142f, distance(2f, 2f)!!, 0.0001f)
  }

  @Test
  fun tapBeyondSlopIsNull() {
    assertNull(distance(0.5f, 5f, slop = 2f))
    assertEquals(2.5f, distance(0.5f, 5f, slop = 3f)!!, 0.0001f)
  }

  @Test
  fun tapOutsideImageCountsWithinSlop() {
    val solid = { _: Int, _: Int -> true }
    assertEquals(3f, MarkerHitTest.distanceToOpaque(10, 10, 1f, 1f, -3f, 5f, 4f, solid)!!, 0.0001f)
    assertNull(MarkerHitTest.distanceToOpaque(10, 10, 1f, 1f, -5f, 5f, 4f, solid))
  }

  @Test
  fun cellsScaleToScreen() {
    // Drawn at 3 screen pixels per image pixel: the opaque middle spans 9..21
    assertEquals(0f, distance(15f, 15f, slop = 6f, cell = 3f)!!, 0f)
    assertEquals(4f, distance(5f, 15f, slop = 6f, cell = 3f)!!, 0.0001f)
  }

  @Test
  fun transparentImageIsNeverHit() {
    assertNull(MarkerHitTest.distanceToOpaque(10, 10, 1f, 1f, 5f, 5f, 10f) { _, _ -> false })
  }

  @Test
  fun cellRangeClampsToImage() {
    assertEquals(0..3, MarkerHitTest.cellRange(10, 1f, 1.5f, 2f))
    assertEquals(7..9, MarkerHitTest.cellRange(10, 1f, 9.5f, 2f))
    assertEquals(IntRange.EMPTY, MarkerHitTest.cellRange(10, 1f, -5f, 2f))
    assertEquals(IntRange.EMPTY, MarkerHitTest.cellRange(0, 1f, 0f, 2f))
  }

  @Test
  fun tapExactlySlopOutsideEachEdgeHits() {
    val solid = { _: Int, _: Int -> true }
    val at = { x: Float, y: Float -> MarkerHitTest.distanceToOpaque(40, 40, 1f, 1f, x, y, 10f, solid) }
    assertEquals(10f, at(-10f, 20f)!!, 0.0001f)
    assertEquals(10f, at(50f, 20f)!!, 0.0001f)
    assertEquals(10f, at(20f, -10f)!!, 0.0001f)
    assertEquals(10f, at(20f, 50f)!!, 0.0001f)
    assertNull(at(-10.01f, 20f))
    assertNull(at(50.01f, 20f))
    assertNull(at(20f, -10.01f))
    assertNull(at(20f, 50.01f))
  }

  @Test
  fun tapExactlySlopPastAnOpaqueCellEdgeInsideTheImageHits() {
    // Opaque in its left half: a tap at x = 30 is exactly 10 right of cell 19
    val leftHalf = { i: Int, _: Int -> i < 20 }
    assertEquals(10f, MarkerHitTest.distanceToOpaque(40, 40, 1f, 1f, 30f, 20f, 10f, leftHalf)!!, 0.0001f)
    assertEquals(19..39, MarkerHitTest.cellRange(40, 1f, 30f, 10f))
    assertNull(MarkerHitTest.distanceToOpaque(40, 40, 1f, 1f, 30.01f, 20f, 10f, leftHalf))
  }

  @Test
  fun markerDrawnAtTapBeatsNearerMarkerAbove() {
    val picked = MarkerHitTest.pick(listOf(Candidate("above", 10f, 3f), Candidate("below", 5f, 0f)))
    assertEquals("below", picked)
  }

  @Test
  fun topMarkerDrawnAtTapWins() {
    val picked = MarkerHitTest.pick(listOf(Candidate("low", 1f, 0f), Candidate("high", 2f, 0f), Candidate("mid", 1.5f, 0f)))
    assertEquals("high", picked)
  }

  @Test
  fun liveViewAboveMapWinsOverSdkPickAndZIndex() {
    val raster = Candidate("raster", 10f, 0f)
    val live = Candidate("live", 0f, 0f, wrapperIndex = 1)
    assertEquals("live", MarkerHitTest.pick(listOf(live, raster), preferred = "raster"))
    assertEquals("live", MarkerHitTest.pick(listOf(raster, live), preferred = "raster"))
  }

  @Test
  fun liveViewsUseWrapperOrderOnlyOnDistanceTies() {
    val first = Candidate("first", 10f, 0f, wrapperIndex = 1)
    val second = Candidate("second", 0f, 0f, wrapperIndex = 2)
    val nearby = Candidate("nearby", 20f, 1f, wrapperIndex = 3)
    assertEquals("second", MarkerHitTest.pick(listOf(second, first, nearby), preferred = "first"))
  }

  @Test
  fun equalZIndexAtTapPrefersSdkPickThenLast() {
    val candidates = listOf(Candidate("first", 1f, 0f), Candidate("second", 1f, 0f), Candidate("third", 1f, 0f))
    assertEquals("second", MarkerHitTest.pick(candidates, preferred = "second"))
    assertEquals("third", MarkerHitTest.pick(candidates))
  }

  @Test
  fun withoutMarkerAtTapNearestWins() {
    val picked = MarkerHitTest.pick(listOf(Candidate("far", 10f, 8f), Candidate("near", 1f, 2f)))
    assertEquals("near", picked)
  }

  @Test
  fun equallyNearMarkersPickTopOne() {
    val picked = MarkerHitTest.pick(listOf(Candidate("low", 1f, 4f), Candidate("high", 2f, 4f)))
    assertEquals("high", picked)
  }

  @Test
  fun noCandidatesPicksNothing() {
    assertNull(MarkerHitTest.pick(emptyList<Candidate<String>>()))
  }

  @Test
  fun unrotateTurnsTapBackIntoMarkerFrame() {
    val (x, y) = MarkerHitTest.unrotate(0f, 30f, 90f)
    assertEquals(30f, x, 0.0001f)
    assertEquals(0f, y, 0.0001f)
    assertEquals(3f to 4f, MarkerHitTest.unrotate(3f, 4f, 0f))
  }

  @Test
  fun liveViewIsDrawnUpright() {
    assertEquals(90f, MarkerHitTest.drawnRotation(rasterize = true, markerRotation = 90f), 0f)
    assertEquals(0f, MarkerHitTest.drawnRotation(rasterize = false, markerRotation = 90f), 0f)
  }

  // An 80 x 20 bar anchored at its center, with the marker turned 90 degrees
  private fun barDistance(dx: Float, dy: Float, rasterize: Boolean): Float? {
    val rotation = MarkerHitTest.drawnRotation(rasterize, 90f)
    val (x, y) = MarkerHitTest.unrotate(dx, dy, rotation)
    return MarkerHitTest.distanceToOpaque(1, 1, 80f, 20f, x + 40f, y + 10f, 10f) { _, _ -> true }
  }

  @Test
  fun rasterizedBarTurnsWithMarker() {
    assertEquals(0f, barDistance(0f, 30f, rasterize = true)!!, 0f)
    assertNull(barDistance(30f, 0f, rasterize = true))
  }

  @Test
  fun liveBarStaysUpright() {
    assertEquals(0f, barDistance(30f, 0f, rasterize = false)!!, 0f)
    assertNull(barDistance(0f, 30f, rasterize = false))
  }
}
