package com.kotoyomi.app.ui.reader

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.provider.Settings
import android.util.TypedValue
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.FragmentContainerView
import com.kotoyomi.app.R
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * The sheet of paper being read: the book's text, a line with the page number, and the curl that
 * turns it.
 *
 * To turn forward, a picture of the old page curls away from the live next page. To turn back, a
 * picture of the previous page uncurls over a picture of the old one.
 */
@SuppressLint("ViewConstructor")
class PagesView(context: Context, private val scope: CoroutineScope) : FrameLayout(context) {
  val content = FragmentContainerView(context).apply { id = R.id.reader_pages }
  private val curl = CurlView(context).apply { isVisible = false }

  /** Shows the next or previous page at once. Returns false when there is none. */
  var showPage: suspend (forward: Boolean) -> Boolean = { false }

  /** Waits until the page that [showPage] moved to is loaded. */
  var awaitPage: suspend () -> Unit = {}

  /** Called when the page area changes size, such as after a rotation. */
  var onResized: () -> Unit = {}

  /** Whether swipes curl the page. When off, the content handles them itself. */
  var curlsPages = false

  var footer = ""
    set(value) {
      field = value
      invalidate()
    }

  /** Whether a ribbon hangs over the page. */
  var hasRibbon = false
    set(value) {
      if (field == value) return
      field = value
      invalidate()
    }

  private val ribbonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFB3261E.toInt() }
  private val ribbonPath = Path()

  private val footerPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      textAlign = Paint.Align.CENTER
      textSize =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f, resources.displayMetrics)
    }
  private var paperColor = Color.WHITE

  init {
    setWillNotDraw(false)
    addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    addView(curl, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
  }

  fun setColors(paper: Int, text: Int) {
    paperColor = paper
    curl.paperColor = paper
    footerPaint.color = text
    footerPaint.alpha = 170
    setBackgroundColor(paper)
  }

  /** How much of the top and bottom is not for the page. The ribbon and the footer go there. */
  private var topInset = 0
  private var bottomInset = 0

  /** Keeps the text away from the edges, and [margin] further from the top and bottom. */
  fun setPageInsets(left: Int, topInset: Int, right: Int, bottomInset: Int, margin: Int) {
    this.topInset = topInset
    this.bottomInset = bottomInset
    val top = topInset + margin
    val bottom = bottomInset + margin
    val current = content.layoutParams as LayoutParams
    if (
      current.leftMargin == left &&
        current.topMargin == top &&
        current.rightMargin == right &&
        current.bottomMargin == bottom
    )
      return
    content.updateLayoutParams<LayoutParams> { setMargins(left, top, right, bottom) }
  }

  override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
    super.onSizeChanged(w, h, oldw, oldh)
    if (oldw == 0) return
    // The pictures no longer fit the screen.
    turnJob?.cancel()
    finishTurn()
    onResized()
  }

  override fun onDraw(canvas: Canvas) {
    super.onDraw(canvas)
    drawFooter(canvas)
  }

  override fun drawChild(canvas: Canvas, child: View, drawingTime: Long): Boolean {
    val again = super.drawChild(canvas, child, drawingTime)
    // Above the text, but below a turning page.
    if (child === content) drawRibbon(canvas)
    return again
  }

  private fun drawRibbon(canvas: Canvas) {
    if (!hasRibbon) return
    val density = resources.displayMetrics.density
    val right = width - content.left - 22 * density
    val left = right - 18 * density
    val bottom = maxOf(topInset + 6 * density, 44 * density)
    ribbonPath.rewind()
    ribbonPath.moveTo(left, 0f)
    ribbonPath.lineTo(right, 0f)
    ribbonPath.lineTo(right, bottom)
    ribbonPath.lineTo((left + right) / 2, bottom - 8 * density)
    ribbonPath.lineTo(left, bottom)
    ribbonPath.close()
    canvas.drawPath(ribbonPath, ribbonPaint)
  }

  private fun drawFooter(canvas: Canvas) {
    val bottom = height - bottomInset
    canvas.drawText(footer, width / 2f, bottom + footerPaint.textSize * 1.4f, footerPaint)
  }

  // Turning

  private var turnJob: Job? = null
  private var animator: ValueAnimator? = null

  /** The direction of a tap made before the last page had finished turning. */
  private var next: Boolean? = null

  private val isTurning
    get() = turnJob != null

  /** Curls to the next or previous page, once any other page has finished turning. */
  fun turn(forward: Boolean) {
    if (isTurning) {
      next = forward
      animator?.end()
      return
    }
    turnJob = scope.launch {
      if (!animationsOn()) showPage(forward) else if (prepareTurn(forward)) settle(if (forward) 1f else 0f)
      finishTurn()
    }
  }

  /** Swaps the page behind a picture of the old one. */
  private suspend fun prepareTurn(forward: Boolean): Boolean {
    val old = takePicture()
    curl.under = null
    curl.sheet = old
    curl.turned = 0f
    curl.isVisible = true
    if (!showPage(forward)) return false
    awaitPage()
    awaitDrawn()
    if (!forward) {
      val previous = takePicture()
      curl.under = old
      curl.sheet = previous
      curl.turned = 1f
    }
    return true
  }

  /** People can turn animations off for the whole phone. */
  private fun animationsOn() =
    Settings.Global.getFloat(
      context.contentResolver,
      Settings.Global.ANIMATOR_DURATION_SCALE,
      1f,
    ) != 0f

  private suspend fun settle(goal: Float) {
    val distance = abs(goal - curl.turned)
    if (distance == 0f) return
    suspendCancellableCoroutine { continuation ->
      val animator = ValueAnimator.ofFloat(curl.turned, goal)
      this.animator = animator
      animator.duration = (TURN_MILLIS * distance).toLong().coerceAtLeast(120)
      animator.addUpdateListener {
        curl.turned = it.animatedValue as Float
        if (it.animatedFraction == 1f && continuation.isActive) continuation.resume(Unit)
      }
      continuation.invokeOnCancellation { animator.cancel() }
      animator.start()
    }
  }

  private fun finishTurn() {
    animator = null
    curl.isVisible = false
    curl.sheet = null
    curl.under = null
    drag = null
    velocity?.recycle()
    velocity = null
    turnJob = null
    next?.let {
      next = null
      turn(it)
    }
  }

  private fun takePicture(): Bitmap {
    val picture = createBitmap(width, height)
    val canvas = Canvas(picture)
    canvas.drawColor(paperColor)
    drawFooter(canvas)
    canvas.withTranslation(content.left.toFloat(), content.top.toFloat()) { content.draw(this) }
    drawRibbon(canvas)
    return picture
  }

  /**
   * The web view shows a new scroll position a few frames after being told. On a fast screen those
   * frames pass sooner than it can keep up with, so this also waits a minimum time.
   */
  private suspend fun awaitDrawn() {
    val start = SystemClock.uptimeMillis()
    var frames = 0
    while (frames < 3 || SystemClock.uptimeMillis() - start < DRAW_MILLIS) {
      suspendCancellableCoroutine { continuation ->
        postOnAnimation { if (continuation.isActive) continuation.resume(Unit) }
      }
      frames++
    }
  }

  // Swiping

  private class Drag(val forward: Boolean) {
    var distance = 0f
    var ready = false
    var released: Boolean? = null
  }

  private val slop = ViewConfiguration.get(context).scaledTouchSlop
  private var downX = 0f
  private var downY = 0f
  private var mayDrag = false
  private var drag: Drag? = null
  private var velocity: VelocityTracker? = null

  /** Whether a finger is on the page. */
  var isTouched = false
    private set

  override fun dispatchTouchEvent(event: MotionEvent): Boolean {
    isTouched =
      event.actionMasked != MotionEvent.ACTION_UP && event.actionMasked != MotionEvent.ACTION_CANCEL
    return super.dispatchTouchEvent(event)
  }

  override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
    when (event.actionMasked) {
      MotionEvent.ACTION_DOWN -> {
        downX = event.x
        downY = event.y
        mayDrag = curlsPages && animationsOn()
        // Fast readers should not have to wait for the page to land.
        animator?.end()
      }
      MotionEvent.ACTION_POINTER_DOWN -> mayDrag = false
      MotionEvent.ACTION_MOVE -> {
        val dx = event.x - downX
        val dy = event.y - downY
        // After a long press, moving the finger selects text.
        val holding = event.eventTime - event.downTime > ViewConfiguration.getLongPressTimeout()
        if (mayDrag && holding) mayDrag = false
        if (mayDrag && abs(dx) > slop && abs(dx) > abs(dy)) {
          if (!isTurning) startDrag(forward = dx < 0)
          return true
        }
      }
    }
    return false
  }

  @SuppressLint("ClickableViewAccessibility") // Taps go to the content.
  override fun onTouchEvent(event: MotionEvent): Boolean {
    val drag = drag ?: return true
    velocity?.addMovement(event)
    when (event.actionMasked) {
      MotionEvent.ACTION_MOVE -> {
        val dx = event.x - downX
        drag.distance = (if (drag.forward) -dx else dx).coerceAtLeast(0f)
        if (drag.ready) follow(drag)
      }
      MotionEvent.ACTION_UP,
      MotionEvent.ACTION_CANCEL -> release(drag, event.actionMasked == MotionEvent.ACTION_UP)
    }
    return true
  }

  private fun startDrag(forward: Boolean) {
    velocity = VelocityTracker.obtain()
    val drag = Drag(forward)
    this.drag = drag
    turnJob = scope.launch {
      if (!prepareTurn(forward)) {
        finishTurn()
        return@launch
      }
      drag.ready = true
      follow(drag)
      // The finger can already be gone after a quick flick.
      drag.released?.let { complete(drag, it) }
    }
  }

  private fun follow(drag: Drag) {
    val part = DRAG_REACH * drag.distance / width
    curl.turned = if (drag.forward) part else 1 - part
  }

  private fun release(drag: Drag, lifted: Boolean) {
    val speed =
      velocity?.run {
        computeCurrentVelocity(1000)
        if (drag.forward) -xVelocity else xVelocity
      } ?: 0f
    velocity?.recycle()
    velocity = null
    val flick = ViewConfiguration.get(context).scaledMinimumFlingVelocity * 4
    val turns = lifted && speed > -flick && (speed > flick || drag.distance > width * 0.25f)
    if (drag.released != null) return
    drag.released = turns
    if (drag.ready) turnJob = scope.launch { complete(drag, turns) }
  }

  private suspend fun complete(drag: Drag, turns: Boolean) {
    settle(if (turns == drag.forward) 1f else 0f)
    if (!turns) {
      // Put the old page back behind its picture before uncovering it.
      showPage(!drag.forward)
      awaitPage()
      awaitDrawn()
    }
    finishTurn()
  }

  private companion object {
    const val TURN_MILLIS = 480

    /** Just under three frames on a 60 fps screen. */
    const val DRAW_MILLIS = 40

    /** How far a finger crossing the whole screen turns the page. */
    const val DRAG_REACH = 0.75f
  }
}
