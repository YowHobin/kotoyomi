package com.kotoyomi.app.data

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** The server answered, but not with what was asked for. */
class HttpException(val code: Int) : IOException("HTTP $code")

/** Both throw an [IOException] when there is no connection. */
interface Http {
  suspend fun bytes(url: String): ByteArray

  /** [headersFor] says what else to send to each address, as a download can be passed on to others. */
  suspend fun download(
    url: String,
    file: File,
    headersFor: (url: String) -> Map<String, String> = { emptyMap() },
  )
}

suspend fun Http.text(url: String): String = bytes(url).decodeToString()

object WebHttp : Http {
  override suspend fun bytes(url: String): ByteArray =
    withContext(Dispatchers.IO) { open(url) { it.inputStream.use(InputStream::readBytes) } }

  override suspend fun download(
    url: String,
    file: File,
    headersFor: (url: String) -> Map<String, String>,
  ) =
    withContext(Dispatchers.IO) {
      open(url, headersFor) { connection ->
        connection.inputStream.use { input ->
          file.outputStream().use { output ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
              ensureActive()
              val count = input.read(buffer)
              if (count < 0) break
              output.write(buffer, 0, count)
            }
          }
        }
      }
    }

  private inline fun <T> open(
    url: String,
    headersFor: (url: String) -> Map<String, String> = { emptyMap() },
    read: (HttpURLConnection) -> T,
  ): T {
    var address = URL(url)
    repeat(MOST_REDIRECTS) {
      if (address.protocol != "https") throw IOException("Not a secure address: $address")
      val connection = address.openConnection() as HttpURLConnection
      connection.connectTimeout = TIMEOUT
      connection.readTimeout = TIMEOUT
      // Following these here keeps one site's cookies from being sent to the next.
      connection.instanceFollowRedirects = false
      headersFor(address.toString()).forEach(connection::setRequestProperty)
      try {
        val code = connection.responseCode
        if (code == HttpURLConnection.HTTP_OK) return read(connection)
        val next = connection.getHeaderField("Location")
        if (code !in REDIRECTS || next == null) throw HttpException(code)
        address = URL(address, next)
      } finally {
        connection.disconnect()
      }
    }
    throw IOException("Too many redirects: $url")
  }

  private val REDIRECTS = setOf(301, 302, 303, 307, 308)
  private const val MOST_REDIRECTS = 10

  private const val TIMEOUT = 15_000
}
