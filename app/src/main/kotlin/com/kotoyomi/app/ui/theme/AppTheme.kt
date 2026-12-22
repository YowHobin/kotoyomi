package com.kotoyomi.app.ui.theme

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.kotoyomi.app.data.settings.AppearanceSettings
import com.kotoyomi.app.data.settings.ThemeMode

/**
 * The theme and frame rate chosen in the settings, with status and navigation bar icons that stay
 * readable.
 */
@Composable
fun ComponentActivity.AppTheme(settings: AppearanceSettings, content: @Composable () -> Unit) {
  val darkTheme =
    when (settings.themeMode) {
      ThemeMode.System -> isSystemInDarkTheme()
      ThemeMode.Light -> false
      ThemeMode.Dark -> true
    }
  LaunchedEffect(darkTheme) {
    val barStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme }
    enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
  }
  LaunchedEffect(settings.frameRate) { window.setFrameRate(settings.frameRate) }
  KotoyomiTheme(
    darkTheme = darkTheme,
    pureBlack = settings.pureBlack,
    dynamicColor = settings.dynamicColor,
    content = content,
  )
}
