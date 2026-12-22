package com.kotoyomi.app.ui.theme

import com.kotoyomi.app.data.settings.FrameRate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenRatesTest {
  private fun modes(vararg rates: Float) =
    rates.mapIndexed { index, rate -> ScreenMode(index + 1, 1080, 2400, rate) }

  private fun fps(vararg rates: Float): Pair<Int, Int> {
    val rates = modes(*rates).let { screenRates(it.first(), it, canSkipFrames = false) }
    return rates.modeFor(FrameRate.Standard).fps to rates.modeFor(FrameRate.Highest).fps
  }

  @Test
  fun `offers what the screen can do`() {
    assertEquals(60 to 120, fps(120.00001f, 90f, 60.000004f))
    assertEquals(60 to 90, fps(60f, 90f))
    assertEquals(60 to 144, fps(48f, 60f, 144f))
  }

  @Test
  fun `a screen with one speed leaves nothing to choose`() {
    val only60 = modes(60.000004f)
    assertFalse(screenRates(only60.first(), only60, canSkipFrames = true).canChoose)
    val nearly60 = modes(59.94f, 60f)
    assertFalse(screenRates(nearly60.first(), nearly60, canSkipFrames = true).canChoose)
  }

  @Test
  fun `a screen that only lists 120 can skip frames for 60`() {
    val only120 = modes(120.00001f)
    val rates = screenRates(only120.first(), only120, canSkipFrames = true)
    assertEquals(60, rates.standard.fps)
    assertEquals(0, rates.standard.id)
    assertEquals(120, rates.highest.fps)
    assertFalse(screenRates(only120.first(), only120, canSkipFrames = false).canChoose)
    val only90 = modes(90f)
    assertFalse(screenRates(only90.first(), only90, canSkipFrames = true).canChoose)
  }

  @Test
  fun `never changes the resolution`() {
    val current = ScreenMode(1, 1080, 2400, 60f)
    val sharper = ScreenMode(2, 1440, 3200, 120f)
    assertFalse(screenRates(current, listOf(current, sharper), canSkipFrames = true).canChoose)
    val fast = ScreenMode(3, 1080, 2400, 120f)
    val rates = screenRates(current, listOf(current, sharper, fast), canSkipFrames = true)
    assertTrue(rates.canChoose)
    assertEquals(3, rates.highest.id)
  }
}
