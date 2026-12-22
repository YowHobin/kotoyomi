package com.kotoyomi.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.kotoyomi.app.ui.reader.ReaderActivity
import com.kotoyomi.app.ui.theme.AppTheme

class MainActivity : ComponentActivity() {
  private val app
    get() = application as KotoyomiApplication

  private val viewModel: MainViewModel by viewModels {
    viewModelFactory { initializer { MainViewModel(app.graph.settings) } }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val settings = viewModel.appearance.collectAsStateWithLifecycle().value ?: return@setContent
      AppTheme(settings) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
          MainNavigation(
            appearance = settings,
            onUpdateAppearance = viewModel::updateAppearance,
            graph = app.graph,
            onRead = { bookId, startAt ->
              startActivity(ReaderActivity.intent(this, bookId, startAt))
            },
          )
        }
      }
    }
  }
}
