package com.kotoyomi.app.data.library

import android.content.Context
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.isRestricted
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.format.Specification
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.shared.util.toUrl
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser

/** Opens EPUB files with Readium. */
class EpubOpener(context: Context) {
  private val httpClient = DefaultHttpClient()
  private val assetRetriever = AssetRetriever(context.contentResolver, httpClient)
  private val publicationOpener =
    PublicationOpener(
      DefaultPublicationParser(context, httpClient, assetRetriever, pdfFactory = null)
    )

  sealed interface Result {
    /** The caller must close [publication]. */
    class Opened(val publication: Publication) : Result

    data object NotEpub : Result

    data object Damaged : Result

    /** Copy protected, for example with Adobe DRM. */
    data object Locked : Result
  }

  suspend fun open(file: File): Result {
    val asset =
      assetRetriever.retrieve(file.toUrl(isDirectory = false)).getOrElse {
        return whyUnreadable(file)
      }
    if (!asset.format.conformsTo(Specification.Epub)) {
      asset.close()
      return Result.NotEpub
    }
    val publication =
      publicationOpener
        .open(asset, allowUserInteraction = false, onCreatePublication = { evenMargins() })
        .getOrElse {
          asset.close()
          return whyUnreadable(file)
        }
    val problem =
      when {
        publication.isRestricted -> Result.Locked
        publication.readingOrder.isEmpty() -> Result.Damaged
        publication.get(publication.readingOrder.first())?.read()?.isSuccess != true ->
          Result.Damaged
        else -> null
      }
    if (problem != null) {
      publication.close()
      return problem
    }
    return Result.Opened(publication)
  }

  /**
   * Tells a broken EPUB from another kind of file by its content, because Readium trusts the file
   * extension. An EPUB is a zip that always has a container.xml.
   */
  private fun whyUnreadable(file: File): Result {
    val startsLikeZip = file.inputStream().use { it.read() == 'P'.code && it.read() == 'K'.code }
    if (!startsLikeZip) return Result.NotEpub
    return try {
      val isEpub = ZipFile(file).use { it.getEntry("META-INF/container.xml") != null }
      if (isEpub) Result.Damaged else Result.NotEpub
    } catch (_: IOException) {
      Result.Damaged // Cut short, so the zip has lost its index.
    }
  }
}
