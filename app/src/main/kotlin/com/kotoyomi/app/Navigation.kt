package com.kotoyomi.app

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.kotoyomi.app.data.catalog.Catalog
import com.kotoyomi.app.data.settings.AppearanceSettings
import com.kotoyomi.app.ui.about.AboutScreen
import com.kotoyomi.app.ui.appearance.AppearanceScreen
import com.kotoyomi.app.ui.backup.BackupScreen
import com.kotoyomi.app.ui.book.BookScreen
import com.kotoyomi.app.ui.book.BookViewModel
import com.kotoyomi.app.ui.browse.BrowseScreen
import com.kotoyomi.app.ui.browse.BrowseViewModel
import com.kotoyomi.app.ui.categories.CategoriesScreen
import com.kotoyomi.app.ui.categories.CategoriesViewModel
import com.kotoyomi.app.ui.history.HistoryScreen
import com.kotoyomi.app.ui.history.HistoryViewModel
import com.kotoyomi.app.ui.library.LibraryScreen
import com.kotoyomi.app.ui.library.LibraryViewModel
import com.kotoyomi.app.ui.more.MoreScreen
import com.kotoyomi.app.ui.reader.StartAt
import com.kotoyomi.app.ui.site.SiteChips
import com.kotoyomi.app.ui.site.SiteScreen
import com.kotoyomi.app.ui.site.SiteViewModel
import com.kotoyomi.app.ui.statistics.StatisticsScreen
import com.kotoyomi.app.ui.statistics.StatisticsViewModel
import com.kotoyomi.app.ui.words.WordsScreen
import com.kotoyomi.app.ui.words.WordsViewModel

@Composable
fun MainNavigation(
  appearance: AppearanceSettings,
  onUpdateAppearance: ((AppearanceSettings) -> AppearanceSettings) -> Unit,
  graph: AppGraph,
  onRead: (bookId: Long, startAt: StartAt) -> Unit,
) {
  val backStack = rememberNavBackStack(Library)
  val current = backStack.lastOrNull()

  Scaffold(
    contentWindowInsets = WindowInsets(),
    bottomBar = {
      if (Tab.entries.any { it.key == current }) {
        TabBar(current = current, onSelect = backStack::selectTab)
      }
    },
  ) { padding ->
    NavDisplay(
      backStack = backStack,
      modifier = Modifier.padding(padding).consumeWindowInsets(padding),
      onBack = { backStack.removeLastOrNull() },
      entryDecorators =
        listOf(
          rememberSaveableStateHolderNavEntryDecorator(),
          // Gives each screen its own view models, cleared when it closes.
          rememberViewModelStoreNavEntryDecorator(),
        ),
      transitionSpec = { fadeIn() togetherWith fadeOut() },
      popTransitionSpec = { fadeIn() togetherWith fadeOut() },
      predictivePopTransitionSpec = { fadeIn() togetherWith fadeOut() },
      entryProvider =
        entryProvider {
          entry<Library> {
            LibraryScreen(
              viewModel = viewModel { LibraryViewModel(graph) },
              onOpenBook = { backStack.open(BookPage(it)) },
              onResume = { onRead(it, StartAt.LastPlace) },
            )
          }
          entry<BookPage> { page ->
            BookScreen(
              viewModel = viewModel { BookViewModel(page.bookId, graph) },
              onBack = { backStack.close(page) },
              onRead = { startAt -> onRead(page.bookId, startAt) },
            )
          }
          entry<History> {
            HistoryScreen(
              viewModel = viewModel { HistoryViewModel(graph) },
              onRead = { onRead(it, StartAt.LastPlace) },
            )
          }
          entry<Browse> {
            BrowseScreen(
              title = stringResource(R.string.tab_browse),
              viewModel = viewModel { BrowseViewModel(Catalog.START, graph) },
              onOpen = { title, url -> backStack.open(CatalogPage(title, url)) },
              onOpenBook = { backStack.open(BookPage(it)) },
              onSearch = { backStack.open(CatalogPage(it, Catalog.searchUrl(it))) },
              sites = { SiteChips(graph.settings, onOpen = { backStack.open(SitePage(it)) }) },
            )
          }
          entry<SitePage> { page ->
            SiteScreen(
              site = page.site,
              viewModel = viewModel { SiteViewModel(page.site, graph) },
              onBack = { backStack.close(page) },
              onOpenBook = { backStack.open(BookPage(it)) },
            )
          }
          entry<CatalogPage> { page ->
            BrowseScreen(
              title = page.title,
              viewModel = viewModel { BrowseViewModel(page.url, graph) },
              onOpen = { title, url -> backStack.open(CatalogPage(title, url)) },
              onOpenBook = { backStack.open(BookPage(it)) },
              onBack = { backStack.close(page) },
            )
          }
          entry<Words> {
            WordsScreen(
              viewModel = viewModel { WordsViewModel(graph) },
              onOpen = { bookId, place -> onRead(bookId, StartAt.Word(place)) },
            )
          }
          entry<More> { MoreScreen(onOpen = backStack::open) }
          entry<Categories> {
            CategoriesScreen(
              viewModel = viewModel { CategoriesViewModel(graph) },
              onBack = { backStack.close(Categories) },
            )
          }
          entry<Statistics> {
            StatisticsScreen(
              viewModel = viewModel { StatisticsViewModel(graph) },
              onBack = { backStack.close(Statistics) },
            )
          }
          entry<Backup> { BackupScreen(graph.backup, onBack = { backStack.close(Backup) }) }
          entry<About> { AboutScreen(onBack = { backStack.close(About) }) }
          entry<Appearance> {
            AppearanceScreen(
              settings = appearance,
              onUpdate = onUpdateAppearance,
              onBack = { backStack.close(Appearance) },
            )
          }
        },
    )
  }
}

// Both ignore the second half of a double tap, which would open a screen twice or also close the one
// below.
private fun MutableList<NavKey>.open(key: NavKey) {
  if (lastOrNull() != key) add(key)
}

private fun MutableList<NavKey>.close(key: NavKey) {
  if (lastOrNull() == key) removeAt(lastIndex)
}

/** Library always stays at the bottom, so Back returns to it before leaving the app. */
private fun MutableList<NavKey>.selectTab(key: NavKey) {
  if (lastOrNull() == key) return
  while (size > 1) removeAt(lastIndex)
  if (key != Library) add(key)
}

@Composable
private fun TabBar(current: NavKey?, onSelect: (NavKey) -> Unit) {
  NavigationBar {
    Tab.entries.forEach { tab ->
      NavigationBarItem(
        selected = tab.key == current,
        onClick = { onSelect(tab.key) },
        icon = { Icon(painterResource(tab.icon), contentDescription = null) },
        label = { Text(stringResource(tab.label)) },
      )
    }
  }
}
