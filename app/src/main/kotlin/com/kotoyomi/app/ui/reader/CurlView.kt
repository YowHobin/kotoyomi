package com.kotoyomi.app.ui.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.withClip
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * Draws a sheet of paper rolling over from right to left, as if wrapped around an invisible cylinder
 * that moves across the page. Everything the sheet has already uncovered stays transparent, so the
 * live page shows through.
 */
class CurlView(context: Context) : View(context) {
  /** The sheet that turns. */
  var sheet: Bitmap? = null

  /** What lies under the sheet, or null to show the live page. */
  var under: Bitmap? = null

  var paperColor = Color.WHITE

  /** 0 when the sheet lies flat, 1 when it has turned completely. */
  var turned = 0f
    set(value) {
      field = value.coerceIn(0f, 1f)
      invalidate()
    }

  private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
  private val shade = Paint()
  private val source = Rect()
  private val target = RectF()

  override fun onDraw(canvas: Canvas) {
    under?.let { canvas.drawBitmap(it, 0f, 0f, null) }
    val sheet = sheet ?: return
    val width = width.toFloat()
    val height = height.toFloat()
    val radius = width * ROLL_RADIUS
    // The sheet is flat up to the fold and wrapped around the roll after it.
    val fold = width - turned * (width + radius)
    val lifted = width - fold
    if (lifted < 1f) {
      canvas.drawBitmap(sheet, 0f, 0f, null)
      return
    }
    val rollRight = fold + radius * sin(min(lifted / radius, HALF_TURN / 2))
    drawShadow(canvas, from = rollRight, to = rollRight + radius * 1.2f, strength = 70)

    if (fold > 0) {
      canvas.withClip(0f, 0f, fold, height) { drawBitmap(sheet, 0f, 0f, null) }
    }

    // The printed side, bending away.
    strips(from = 0f, to = min(lifted / radius, HALF_TURN / 2)) { start, end ->
      source.set((fold + radius * start).toInt(), 0, (fold + radius * end).toInt() + 1, sheet.height)
      source.right = min(source.right, sheet.width)
      target.set(fold + radius * sin(start), 0f, fold + radius * sin(end) + 1f, height)
      if (target.right > 0 && !source.isEmpty && source.left >= 0) {
        canvas.drawBitmap(sheet, source, target, bitmapPaint)
        shade.color = Color.argb((60 * sin(end)).toInt(), 0, 0, 0)
        canvas.drawRect(target, shade)
      }
    }

    // The back of the sheet, coming over the top of the roll and lying down on the page.
    val back = backColor()
    val flatBack = lifted - HALF_TURN * radius
    if (lifted > HALF_TURN / 2 * radius) {
      val edge = if (flatBack > 0) fold - flatBack else fold + radius * sin(lifted / radius)
      drawShadow(canvas, from = edge, to = edge - radius * 0.7f, strength = 50)
      if (flatBack > 0) {
        shade.color = back
        canvas.drawRect(fold - flatBack, 0f, fold + 1f, height, shade)
      }
      strips(from = HALF_TURN / 2, to = min(lifted / radius, HALF_TURN)) { start, end ->
        shade.color = ColorUtils.blendARGB(back, Color.BLACK, 0.28f * sin(start))
        canvas.drawRect(
          fold + radius * sin(end),
          0f,
          fold + radius * sin(start) + 1f,
          height,
          shade,
        )
      }
    }
  }

  private inline fun strips(from: Float, to: Float, draw: (start: Float, end: Float) -> Unit) {
    val step = HALF_TURN / STRIPS
    var angle = from
    while (angle < to) {
      val next = min(angle + step, to)
      draw(angle, next)
      angle = next
    }
  }

  /** Blank paper, slightly in the shade. Dark paper gets lighter, or the roll would not show. */
  private fun backColor(): Int {
    val dark = ColorUtils.calculateLuminance(paperColor) < 0.5
    return ColorUtils.blendARGB(paperColor, if (dark) Color.WHITE else Color.BLACK, 0.06f)
  }

  private fun drawShadow(canvas: Canvas, from: Float, to: Float, strength: Int) {
    shade.color = Color.BLACK
    shade.shader =
      LinearGradient(from, 0f, to, 0f, Color.argb(strength, 0, 0, 0), 0, Shader.TileMode.CLAMP)
    canvas.drawRect(min(from, to), 0f, maxOf(from, to), height.toFloat(), shade)
    shade.shader = null
  }

  private companion object {
    const val HALF_TURN = PI.toFloat()
    const val ROLL_RADIUS = 0.09f
    const val STRIPS = 36
  }
}
