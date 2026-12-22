package com.kotoyomi.app.data.settings

enum class Paper {
  White,
  Sepia,
  Night,
}

enum class PageTurn {
  /** The page curls over and follows the finger. */
  Curl,
  Slide,
}

enum class BookFont {
  /** Whatever the book asks for. */
  Original,
  Serif,
  SansSerif,
  OpenDyslexic,
}

enum class PageMargins {
  Narrow,
  Normal,
  Wide,
}

enum class LineSpacing {
  /** Whatever the book asks for. */
  Original,
  Tight,
  Normal,
  Loose,
}

/** Where to look up a held word. Both need a connection. */
enum class LookupSource {
  Dictionary,
  Google,
}

data class ReaderSettings(
  val paper: Paper = Paper.Sepia,
  val pageTurn: PageTurn = PageTurn.Curl,
  /** Percent of the book's own text size. */
  val textSize: Int = 100,
  val font: BookFont = BookFont.Original,
  val margins: PageMargins = PageMargins.Normal,
  val lineSpacing: LineSpacing = LineSpacing.Original,
  val lookupSource: LookupSource = LookupSource.Dictionary,
  /** Speed of reading aloud, in percent. */
  val speechSpeed: Int = 100,
) {
  companion object {
    val TEXT_SIZES = 70..250
    const val TEXT_SIZE_STEP = 10
  }
}
