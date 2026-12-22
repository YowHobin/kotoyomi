package com.kotoyomi.app.data.settings

enum class ThemeMode {
  System,
  Light,
  Dark,
}

/** How often the screen is redrawn while something moves. */
enum class FrameRate {
  /** The fastest the phone can do, such as 120 times a second. */
  Highest,
  /** 60 times a second, which uses less battery. */
  Standard,
}

data class AppearanceSettings(
  val themeMode: ThemeMode = ThemeMode.System,
  val pureBlack: Boolean = false,
  val dynamicColor: Boolean = false,
  val frameRate: FrameRate = FrameRate.Highest,
)
