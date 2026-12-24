package com.kotoyomi.app.data.library

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EvenMarginsTest {
  @Test
  fun `the script goes at the end and leaves the text alone`() {
    val page = "<html><body><p>Café “naïve” 言葉</p></BODY></html>"
    listOf(Charsets.UTF_8, charset("Shift_JIS")).forEach { charset ->
      val result = withEvenMargins(page.toByteArray(charset)).toString(charset)
      val original = page.toByteArray(charset).toString(charset)
      assertTrue(result.startsWith(original.substringBefore("</BODY")))
      assertTrue(result.endsWith("</script></BODY></html>"))
      assertEquals(original, result.replace(Regex("<script.*</script>", RegexOption.DOT_MATCHES_ALL), ""))
    }
  }

  @Test
  fun `a page without an end stays as it is`() {
    val page = "<svg/>".toByteArray()
    assertArrayEquals(page, withEvenMargins(page))
  }
}
