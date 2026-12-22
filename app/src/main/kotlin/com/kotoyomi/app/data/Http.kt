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

  suspend fun download(url: String, file: File)
}

suspend fun Http.text(url: String): String = bytes(url).decodeToString()

object WebHttp : Http {
  override suspend fun bytes(url: String): ByteArray =
    withContext(Dispatchers.IO) { open(url) { it.inputStream.use(InputStream::readBytes) } }

  override suspend fun download(url: String, file: File) =
    withContext(Dispatchers.IO) {
      open(url) { connection ->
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

  private inline fun <T> open(url: String, read: (HttpURLConnection) -> T): T {
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.connectTimeout = TIMEOUT
    connection.readTimeout = TIMEOUT
    try {
      if (connection.responseCode != HttpURLConnection.HTTP_OK) {
        throw HttpException(connection.responseCode)
      }
      return read(connection)
    } finally {
      connection.disconnect()
    }
  }

  private const val TIMEOUT = 15_000
}
