package com.kotoyomi.app.ui.theme

import android.content.Context
import android.os.Build
import android.view.Window
import androidx.core.content.ContextCompat
import com.kotoyomi.app.data.settings.FrameRate
import kotlin.math.abs
import kotlin.math.roundToInt

/** One way the screen can run. The [id] is 0 for a speed that Android makes by skipping frames. */
data class ScreenMode(val id: Int, val width: Int, val height: Int, val rate: Float) {
  val fps: Int
    get() = rate.roundToInt()
}

/** What each choice means on this phone. Both are the same on a screen with a single speed. */
data class ScreenRates(val standard: ScreenMode, val highest: ScreenMode) {
  val canChoose: Boolean
    get() = standard.fps != highest.fps

  fun modeFor(rate: FrameRate): ScreenMode =
    when (rate) {
      FrameRate.Standard -> standard
      FrameRate.Highest -> highest
    }
}

private const val STANDARD_RATE = 60f

/**
 * Only looks at modes as large as [current], since others would change the resolution.
 *
 * With [canSkipFrames], a screen that only lists 120 still offers 60 by showing every second frame.
 */
fun screenRates(
  current: ScreenMode,
  all: List<ScreenMode>,
  canSkipFrames: Boolean,
): ScreenRates {
  val modes =
    all.filter { it.width == current.width && it.height == current.height }.ifEmpty { listOf(current) }
  val slowest = modes.minBy { abs(it.rate - STANDARD_RATE) }
  val skips = canSkipFrames && slowest.fps > 60 && slowest.fps % 60 == 0
  return ScreenRates(
    standard = if (skips) slowest.copy(id = 0, rate = STANDARD_RATE) else slowest,
    highest = modes.maxBy { it.rate },
  )
}

fun Context.screenRates(): ScreenRates {
  val display = ContextCompat.getDisplayOrDefault(this)
  fun modeOf(mode: android.view.Display.Mode) =
    ScreenMode(mode.modeId, mode.physicalWidth, mode.physicalHeight, mode.refreshRate)
  return screenRates(
    modeOf(display.mode),
    display.supportedModes.map(::modeOf),
    canSkipFrames = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
  )
}

/** Asks Android for this speed. It can still go slower, such as in battery saver. */
fun Window.setFrameRate(rate: FrameRate, rates: ScreenRates = context.screenRates()) {
  val mode = rates.modeFor(rate)
  attributes = attributes.apply {
    preferredDisplayModeId = if (rates.canChoose) mode.id else 0
    // Some screens stay at 60 unless an app asks for more, even when they have a single mode.
    preferredRefreshRate = mode.rate
  }
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
    // Newer screens change speed all the time, faster for touches and slower to save power.
    setFrameRateBoostOnTouchEnabled(rate == FrameRate.Highest)
    isFrameRatePowerSavingsBalanced = rate == FrameRate.Standard
  }
}
