package com.kotoyomi.app

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.navigation3.runtime.NavKey
import com.kotoyomi.app.data.catalog.Site
import kotlinx.serialization.Serializable

@Serializable data object Library : NavKey

@Serializable data object History : NavKey

@Serializable data object Browse : NavKey

@Serializable data object Words : NavKey

@Serializable data object More : NavKey

@Serializable data object Appearance : NavKey

@Serializable data object Categories : NavKey

@Serializable data object Statistics : NavKey

@Serializable data object Backup : NavKey

@Serializable data object About : NavKey

/** A page of the online catalog below the first one. */
@Serializable data class CatalogPage(val title: String, val url: String) : NavKey

/** A website that the reader added. */
@Serializable data class SitePage(val site: Site) : NavKey

@Serializable data class BookPage(val bookId: Long) : NavKey

/** The bottom bar tabs, in display order. */
enum class Tab(val key: NavKey, @param:StringRes val label: Int, @param:DrawableRes val icon: Int) {
  LibraryTab(Library, R.string.tab_library, R.drawable.ic_library),
  HistoryTab(History, R.string.tab_history, R.drawable.ic_history),
  BrowseTab(Browse, R.string.tab_browse, R.drawable.ic_browse),
  WordsTab(Words, R.string.tab_words, R.drawable.ic_words),
  MoreTab(More, R.string.tab_more, R.drawable.ic_more),
}
