package com.luggmaps

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.view.accessibility.AccessibilityEvent
import androidx.core.graphics.createBitmap
import androidx.core.view.isNotEmpty
import com.facebook.react.views.view.ReactViewGroup
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.Marker
import com.luggmaps.core.MarkerHitTest
import com.luggmaps.events.MarkerDragEvent
import com.luggmaps.events.MarkerPressEvent
import com.luggmaps.extensions.dispatchEvent

interface LuggMarkerViewDelegate {
  fun markerViewDidUpdate(markerView: LuggMarkerView)
  fun markerViewDidLayout(markerView: LuggMarkerView)
  fun showCalloutForMarkerView(markerView: LuggMarkerView)
  fun hideCalloutForMarkerView(markerView: LuggMarkerView)
}

class LuggMarkerView(context: Context) : ReactViewGroup(context) {
  private var scaleUpdateRunnable: Runnable? = null
  private var iconRefreshRunnable: Runnable? = null
  private val redrawRunnable = Runnable { applyIconToMarker() }

  // The content view drawn at no less than full size, kept until it changes
  private var contentBitmap: Bitmap? = null
  private var contentBitmapWidth = 0
  private var contentBitmapHeight = 0

  var name: String? = null
    private set

  var latitude: Double = 0.0
    private set
  var longitude: Double = 0.0
    private set

  var title: String? = null
    private set
  var description: String? = null
    private set

  var delegate: LuggMarkerViewDelegate? = null
  var marker: Marker? = null

  var anchorX: Float = 0.5f
    private set
  var anchorY: Float = 1.0f
    private set

  var zIndex: Float = 0f
    private set

  var rotate: Float = 0f
    private set

  var scale: Float = 1f
    private set

  var scaleChanged: Boolean = false
    private set

  var opacity: Float = 1f
    private set

  var rasterize: Boolean = true
    private set

  var centerOnPress: Boolean = true
    private set

  var draggable: Boolean = false
    private set

  var isDragging: Boolean = false

  private var pathLatitudes = DoubleArray(0)
  private var pathLongitudes = DoubleArray(0)
  private var pathTimes = DoubleArray(0)
  private var pathRotations = DoubleArray(0)
  private var pathStartTime = 0.0
  private var pathLoop = false

  // The path position at the last updatePathPosition
  var pathLatitude: Double = 0.0
    private set
  var pathLongitude: Double = 0.0
    private set
  var pathRotation: Float = 0f
    private set

  val hasPath: Boolean
    get() = pathTimes.size >= 2 && pathTimes.size == pathLatitudes.size

  private val pathDuration: Double
    get() = pathTimes.last() - pathTimes.first()

  fun hasActivePath(now: Double): Boolean = hasPath && (pathLoop || now - pathStartTime < pathDuration)

  // A path overrides coordinate, and rotate when the path has rotations
  val displayLatitude: Double
    get() = if (hasPath) pathLatitude else latitude
  val displayLongitude: Double
    get() = if (hasPath) pathLongitude else longitude
  val displayRotation: Float
    get() = if (hasPath) pathRotation else rotate

  var didLayout: Boolean = false
    private set

  val hasCustomView: Boolean
    get() = contentView.isNotEmpty()

  val contentView: ReactViewGroup = ReactViewGroup(context)

  var onUpdate: (() -> Unit)? = null

  var calloutView: LuggCalloutView? = null
    private set

  val scaledContentHeight: Float
    get() {
      val (_, height) = measureContentBounds()
      return height * scale
    }

  private fun measureContentBounds(): Pair<Int, Int> {
    var maxWidth = 0
    var maxHeight = 0
    for (i in 0 until contentView.childCount) {
      val child = contentView.getChildAt(i)
      val childRight = child.left + child.width
      val childBottom = child.top + child.height
      if (childRight > maxWidth) maxWidth = childRight
      if (childBottom > maxHeight) maxHeight = childBottom
    }
    return Pair(maxWidth, maxHeight)
  }

  // Drawing runs the views' shadows on the CPU, so a drawing is kept until the
  // view changes, and scale changes resize it. It's drawn at no less than full
  // size, so shrinking stays sharp; growing past it stretches until
  // refreshIconLater draws again.
  private fun createContentBitmap(): BitmapDescriptor? {
    val (width, height) = measureContentBounds()
    if (width <= 0 || height <= 0) return null

    val scaledWidth = (width * scale).toInt()
    val scaledHeight = (height * scale).toInt()
    if (scaledWidth <= 0 || scaledHeight <= 0) return null

    var cached = contentBitmap
    if (cached == null || contentBitmapWidth != width || contentBitmapHeight != height) {
      val drawScale = maxOf(scale, 1f)
      cached = createBitmap((width * drawScale).toInt(), (height * drawScale).toInt())
      val canvas = Canvas(cached)
      canvas.scale(drawScale, drawScale)
      contentView.draw(canvas)
      contentBitmap = cached
      contentBitmapWidth = width
      contentBitmapHeight = height
    }

    val bitmap = if (cached.width == scaledWidth && cached.height == scaledHeight) {
      cached
    } else {
      Bitmap.createScaledBitmap(cached, scaledWidth, scaledHeight, true)
    }
    return BitmapDescriptorFactory.fromBitmap(bitmap)
  }

  private fun needsIconRedrawForScale(): Boolean {
    val cached = contentBitmap ?: return false
    val (width, height) = measureContentBounds()
    if (width <= 0 || height <= 0) return false
    val scaledWidth = (width * scale).toInt()
    val scaledHeight = (height * scale).toInt()
    return scaledWidth > cached.width || scaledHeight > cached.height
  }

  private fun invalidateIcon() {
    removeCallbacks(redrawRunnable)
    iconRefreshRunnable?.let { removeCallbacks(it) }
    iconRefreshRunnable = null
    contentBitmap = null
  }

  // Draws the content view again once scale settles above the cached bitmap's
  // resolution
  private fun refreshIconLater() {
    iconRefreshRunnable?.let { removeCallbacks(it) }
    val runnable = Runnable {
      iconRefreshRunnable = null
      if (!rasterize || !needsIconRedrawForScale()) return@Runnable
      invalidateIcon()
      applyIconToMarker()
    }
    iconRefreshRunnable = runnable
    postDelayed(runnable, ICON_REFRESH_DELAY_MS)
  }

  // Whether the marker shows: a live view is hidden until the map can place it
  val isDrawn: Boolean
    get() = opacity > 0f && (!hasCustomView || rasterize || contentView.visibility == View.VISIBLE)

  // Distance in screen pixels from a tap to the nearest opaque pixel the
  // marker draws, or null when none is within `slop`. (dx, dy) is the tap's
  // offset from the marker's anchor on the screen, turned back by the rotation
  // it's drawn at. A marker that isn't rasterized counts its bounds as opaque.
  fun hitDistance(dx: Float, dy: Float, slop: Float): Float? {
    val (width, height) = measureContentBounds()
    val w = width * scale
    val h = height * scale
    if (w <= 0f || h <= 0f) return null
    val x = dx + anchorX * w
    val y = dy + anchorY * h
    val bitmap = (if (rasterize) contentBitmap else null)
      ?: return MarkerHitTest.distanceToOpaque(1, 1, w, h, x, y, slop) { _, _ -> true }

    val cellWidth = w / bitmap.width
    val cellHeight = h / bitmap.height
    val columns = MarkerHitTest.cellRange(bitmap.width, cellWidth, x, slop)
    val rows = MarkerHitTest.cellRange(bitmap.height, cellHeight, y, slop)
    if (columns.isEmpty() || rows.isEmpty()) return null
    val stride = columns.last - columns.first + 1
    val pixels = IntArray(stride * (rows.last - rows.first + 1))
    bitmap.getPixels(pixels, 0, stride, columns.first, rows.first, stride, rows.last - rows.first + 1)
    return MarkerHitTest.distanceToOpaque(bitmap.width, bitmap.height, cellWidth, cellHeight, x, y, slop) { i, j ->
      Color.alpha(pixels[(j - rows.first) * stride + (i - columns.first)]) >= MarkerHitTest.MIN_ALPHA
    }
  }

  fun redraw() {
    invalidateIcon()
    if (rasterize && marker != null) post(redrawRunnable)
  }

  fun layoutContentView() {
    val (width, height) = measureContentBounds()
    val scaledWidth = (width * scale).toInt()
    val scaledHeight = (height * scale).toInt()

    contentView.scaleX = scale
    contentView.scaleY = scale
    contentView.pivotX = 0f
    contentView.pivotY = 0f

    contentView.measure(
      View.MeasureSpec.makeMeasureSpec(scaledWidth, View.MeasureSpec.EXACTLY),
      View.MeasureSpec.makeMeasureSpec(scaledHeight, View.MeasureSpec.EXACTLY)
    )
    contentView.layout(0, 0, scaledWidth, scaledHeight)
  }

  fun applyIconToMarker() {
    val m = marker ?: return
    val icon = if (hasCustomView) createContentBitmap() else null
    val visible = icon != null || !hasCustomView
    if (visible) m.setIcon(icon)
    if (m.isVisible != visible) m.isVisible = visible
  }

  fun applyScaleToMarker() {
    if (marker == null || !hasCustomView) return

    scaleUpdateRunnable?.let { removeCallbacks(it) }
    scaleUpdateRunnable = Runnable {
      if (marker == null) return@Runnable
      if (rasterize) {
        applyIconToMarker()
        if (needsIconRedrawForScale()) refreshIconLater()
      } else {
        layoutContentView()
        onUpdate?.invoke()
      }
    }
    post(scaleUpdateRunnable)
  }

  fun updateIcon(onAddMarker: () -> Unit) {
    if (!hasCustomView) return
    invalidateIcon()
    post {
      if (marker == null) {
        onAddMarker()
      } else if (rasterize) {
        applyIconToMarker()
      } else {
        layoutContentView()
        onUpdate?.invoke()
      }
    }
  }

  init {
    visibility = GONE
  }

  override fun addView(child: View, index: Int) {
    if (child is LuggCalloutView) {
      calloutView = child
    } else {
      contentView.addView(child, index)
      redraw()
    }
    didLayout = false
  }

  override fun removeView(child: View) {
    if (child is LuggCalloutView) {
      calloutView = null
    } else {
      contentView.removeView(child)
      redraw()
    }
    didLayout = false
  }

  override fun removeViewAt(index: Int) {
    val child = getChildAt(index)
    if (child is LuggCalloutView) {
      calloutView = null
    } else {
      contentView.removeViewAt(index)
      redraw()
    }
    didLayout = false
  }

  override fun removeViews(start: Int, count: Int) {
    for (i in (start until start + count).reversed()) {
      removeViewAt(i)
    }
  }

  override fun getChildCount(): Int = contentView.childCount + if (calloutView != null) 1 else 0

  override fun getChildAt(index: Int): View? {
    if (index < contentView.childCount) return contentView.getChildAt(index)
    if (index == contentView.childCount && calloutView != null) return calloutView
    return null
  }

  // no-op: avoid accessibility traversal of detached marker children
  override fun addChildrenForAccessibility(outChildren: ArrayList<View>) {}

  override fun dispatchPopulateAccessibilityEvent(event: AccessibilityEvent): Boolean = false

  override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
    super.onSizeChanged(w, h, oldw, oldh)
    didLayout = false
  }

  override fun onLayout(
    changed: Boolean,
    left: Int,
    top: Int,
    right: Int,
    bottom: Int
  ) {
    super.onLayout(changed, left, top, right, bottom)

    if (changed && !didLayout) {
      didLayout = true
      delegate?.markerViewDidLayout(this)
    }
  }

  fun setCoordinate(latitude: Double, longitude: Double) {
    this.latitude = latitude
    this.longitude = longitude
  }

  fun setTitle(title: String?) {
    this.title = title
  }

  fun setDescription(description: String?) {
    this.description = description
  }

  fun setAnchor(x: Double, y: Double) {
    anchorX = x.toFloat()
    anchorY = y.toFloat()
  }

  fun setZIndex(zIndex: Float) {
    this.zIndex = zIndex
  }

  fun setRotate(rotate: Float) {
    this.rotate = rotate
  }

  fun setScale(scale: Float) {
    scaleChanged = this.scale != scale
    this.scale = scale
  }

  fun clearScaleChanged() {
    scaleChanged = false
  }

  fun setOpacity(opacity: Float) {
    this.opacity = if (opacity.isNaN()) 1f else maxOf(0f, minOf(opacity, 1f))
  }

  fun setRasterize(rasterize: Boolean) {
    if (this.rasterize != rasterize) invalidateIcon()
    this.rasterize = rasterize
  }

  fun setCenterOnPress(centerOnPress: Boolean) {
    this.centerOnPress = centerOnPress
  }

  fun setDraggable(draggable: Boolean) {
    this.draggable = draggable
  }

  fun setPathCoordinates(latitudes: DoubleArray, longitudes: DoubleArray) {
    pathLatitudes = latitudes
    pathLongitudes = longitudes
  }

  fun setPathTimes(times: DoubleArray) {
    pathTimes = times
  }

  // Unwrapped so each segment turns the short way (350 then 10 is +20, not -340)
  fun setPathRotations(rotations: DoubleArray) {
    pathRotations = rotations.copyOf()
    for (i in 1 until pathRotations.size) {
      val previous = pathRotations[i - 1]
      pathRotations[i] = previous + ((((rotations[i] - previous) % 360) + 540) % 360) - 180
    }
  }

  fun setPathStartTime(startTime: Double) {
    pathStartTime = startTime
  }

  fun setPathLoop(loop: Boolean) {
    pathLoop = loop
  }

  // `now` is wall-clock epoch ms, the same clock as pathStartTime
  fun updatePathPosition(now: Double) {
    if (!hasPath) return
    val times = pathTimes
    val last = times.size - 1
    val duration = pathDuration
    val elapsed = now - pathStartTime
    val phase = if (pathLoop && duration > 0) {
      ((elapsed % duration) + duration) % duration
    } else {
      // Not coerceIn: it throws when unsorted times make the duration negative
      maxOf(0.0, minOf(elapsed, duration))
    }
    val time = times[0] + phase

    var index = 0
    var high = last - 1
    while (index < high) {
      val mid = (index + high + 1) ushr 1
      if (times[mid] <= time) index = mid else high = mid - 1
    }
    val span = times[index + 1] - times[index]
    val fraction = if (span > 0) (time - times[index]) / span else 0.0

    pathLatitude = pathLatitudes[index] + (pathLatitudes[index + 1] - pathLatitudes[index]) * fraction
    pathLongitude = pathLongitudes[index] + (pathLongitudes[index + 1] - pathLongitudes[index]) * fraction
    pathRotation = if (pathRotations.size == times.size) {
      (pathRotations[index] + (pathRotations[index + 1] - pathRotations[index]) * fraction).toFloat()
    } else {
      rotate
    }
  }

  fun emitPressEvent(x: Float, y: Float) {
    dispatchEvent(MarkerPressEvent(this, displayLatitude, displayLongitude, x, y))
  }

  fun emitDragStartEvent(x: Float, y: Float) {
    dispatchEvent(MarkerDragEvent(this, MarkerDragEvent.DRAG_START, latitude, longitude, x, y))
  }

  fun emitDragChangeEvent(x: Float, y: Float) {
    dispatchEvent(MarkerDragEvent(this, MarkerDragEvent.DRAG_CHANGE, latitude, longitude, x, y))
  }

  fun emitDragEndEvent(x: Float, y: Float) {
    dispatchEvent(MarkerDragEvent(this, MarkerDragEvent.DRAG_END, latitude, longitude, x, y))
  }

  fun showCallout() {
    delegate?.showCalloutForMarkerView(this)
  }

  fun hideCallout() {
    delegate?.hideCalloutForMarkerView(this)
  }

  fun setName(name: String?) {
    this.name = name
  }

  fun onAfterUpdateTransaction() {
    delegate?.markerViewDidUpdate(this)
  }

  fun onDropViewInstance() {
    scaleUpdateRunnable?.let { removeCallbacks(it) }
    scaleUpdateRunnable = null
    invalidateIcon()
    onUpdate = null
    didLayout = false
    calloutView = null
    delegate = null
    contentView.removeAllViews()
  }

  companion object {
    // Same settle delay as the iOS providers
    private const val ICON_REFRESH_DELAY_MS = 150L
  }
}
