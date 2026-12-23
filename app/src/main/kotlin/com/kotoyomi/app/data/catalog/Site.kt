package com.kotoyomi.app.data.catalog

import java.net.URI
import java.net.URISyntaxException
import kotlinx.serialization.Serializable

/** A website that the reader added, to look for books there. */
@Serializable data class Site(val name: String, val url: String)

/** The address someone typed as a full https address, or null when it cannot be one. */
fun siteUrl(typed: String): String? {
  val text = typed.trim()
  val address =
    when {
      text.startsWith("https://", ignoreCase = true) -> text
      // Android blocks unencrypted pages, and nearly every site has a secure one.
      text.startsWith("http://", ignoreCase = true) -> "https" + text.drop("http".length)
      "://" in text -> return null
      else -> "https://$text"
    }
  val uri =
    try {
      URI(address)
    } catch (_: URISyntaxException) {
      return null
    }
  return uri.toASCIIString().takeIf { uri.userInfo == null && '.' in uri.host.orEmpty().trim('.') }
}

/** The part of the address that says whose site it is. */
fun hostOf(url: String): String =
  try {
    URI(url).host.orEmpty().removePrefix("www.")
  } catch (_: URISyntaxException) {
    ""
  }
