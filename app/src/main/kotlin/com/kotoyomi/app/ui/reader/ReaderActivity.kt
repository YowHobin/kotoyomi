package com.kotoyomi.app.ui.reader

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.commitNow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.kotoyomi.app.KotoyomiApplication
import com.kotoyomi.app.R
import com.kotoyomi.app.ui.theme.AppTheme
import org.readium.r2.navigator.epub.EpubNavigatorFragment

/** Reads one book, full screen. */
class ReaderActivity : FragmentActivity() {
  private val viewModel: ReaderViewModel by viewModels {
    viewModelFactory {
      initializer {
        val app = application as KotoyomiApplication
        ReaderViewModel(
          bookId = intent.getLongExtra(BOOK_ID, 0),
          startAt =
            intent.getStringExtra(CHAPTER)?.let(StartAt::Chapter)
              ?: intent.getStringExtra(PLACE)?.let(StartAt::Place)
              ?: intent.getStringExtra(WORD)?.let(StartAt::Word)
              ?: StartAt.LastPlace,
          graph = app.graph,
          saved = createSavedStateHandle(),
        )
      }
    }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    // Android wants to bring back the old pages by itself, but they need the opened book. Let it
    // make empty ones, remove those, and add real ones at the saved place once the book is open.
    supportFragmentManager.fragmentFactory = EpubNavigatorFragment.createDummyFactory()
    super.onCreate(savedInstanceState)
    supportFragmentManager.findFragmentById(R.id.reader_pages)?.let { leftover ->
      supportFragmentManager.commitNow { remove(leftover) }
    }

    enableEdgeToEdge()
    setContent {
      val look = viewModel.look.collectAsStateWithLifecycle().value ?: return@setContent
      AppTheme(look.appearance) { ReaderScreen(viewModel, look.reader, onClose = ::finish) }
    }
  }

  override fun onResume() {
    super.onResume()
    viewModel.onResume()
  }

  override fun onPause() {
    viewModel.onPause()
    super.onPause()
  }

  companion object {
    private const val BOOK_ID = "book"
    private const val CHAPTER = "chapter"
    private const val PLACE = "place"
    private const val WORD = "word"

    fun intent(context: Context, bookId: Long, startAt: StartAt): Intent =
      Intent(context, ReaderActivity::class.java)
        .putExtra(BOOK_ID, bookId)
        .putExtra(CHAPTER, (startAt as? StartAt.Chapter)?.href)
        .putExtra(PLACE, (startAt as? StartAt.Place)?.locator)
        .putExtra(WORD, (startAt as? StartAt.Word)?.locator)
  }
}
