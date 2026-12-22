package com.kotoyomi.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.kotoyomi.app.data.settings.AppearanceSettings
import com.kotoyomi.app.data.settings.FrameRate
import com.kotoyomi.app.ui.appearance.AppearanceScreen
import com.kotoyomi.app.ui.theme.AppTheme
import com.kotoyomi.app.ui.theme.ScreenMode
import com.kotoyomi.app.ui.theme.ScreenRates
import com.kotoyomi.app.ui.theme.screenRates
import com.kotoyomi.app.ui.theme.setFrameRate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FrameRateTest {
  @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

  private var settings by mutableStateOf(AppearanceSettings())

  private fun show(rates: ScreenRates) =
    rule.setContent {
      rule.activity.AppTheme(settings) {
        AppearanceScreen(
          settings,
          onUpdate = { settings = it(settings) },
          onBack = {},
          screenRates = rates,
        )
      }
    }

  @Test
  fun aFastScreenOffersBothSpeeds() {
    show(ScreenRates(ScreenMode(1, 1080, 2400, 60f), ScreenMode(2, 1080, 2400, 120f)))
    rule.onNodeWithText("120 fps").performScrollTo().assertIsSelected()
    rule.onNodeWithText("60 fps").performClick().assertIsSelected()
    assertEquals(FrameRate.Standard, settings.frameRate)
  }

  @Test
  fun aScreenWithOneSpeedSaysSo() {
    show(ScreenMode(1, 1080, 2400, 60f).let { ScreenRates(it, it) })
    rule.onNodeWithText("Your phone’s screen always runs at 60 fps.").assertExists()
    rule.onNodeWithText("60 fps").assertDoesNotExist()
  }

  @Test
  fun eachChoiceAsksForItsOwnMode() {
    val rates = ScreenRates(ScreenMode(7, 1080, 2400, 60f), ScreenMode(8, 1080, 2400, 120f))
    rule.runOnUiThread {
      val window = rule.activity.window
      window.setFrameRate(FrameRate.Standard, rates)
      assertEquals(7, window.attributes.preferredDisplayModeId)
      window.setFrameRate(FrameRate.Highest, rates)
      assertEquals(8, window.attributes.preferredDisplayModeId)
    }
  }

  @Test
  fun asksThisScreenForItsOwnSpeeds() {
    val rates = rule.activity.screenRates()
    show(rates)
    for (rate in FrameRate.entries) {
      settings = settings.copy(frameRate = rate)
      rule.waitForIdle()
      val asked = rule.runOnUiThread { rule.activity.window.attributes }
      assertEquals(if (rates.canChoose) rates.modeFor(rate).id else 0, asked.preferredDisplayModeId)
      assertEquals(rates.modeFor(rate).rate, asked.preferredRefreshRate)
    }
  }
}
