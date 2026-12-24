package com.kotoyomi.app.ui.reader

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.kotoyomi.app.R
import com.kotoyomi.app.data.library.Chapter
import com.kotoyomi.app.data.settings.ReaderSettings
import com.kotoyomi.app.ui.components.BackButton
import com.kotoyomi.app.ui.components.EmptyScreen
import com.kotoyomi.app.ui.components.TitledScaffold
import com.kotoyomi.app.ui.components.percent
import org.readium.r2.shared.publication.Locator

@Composable
fun ReaderScreen(viewModel: ReaderViewModel, settings: ReaderSettings, onClose: () -> Unit) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  when (val state = state) {
    ReaderState.Loading ->
      Box(
        Modifier.fillMaxSize().background(Color(settings.paper.background)),
        contentAlignment = Alignment.Center,
      ) {
        CircularProgressIndicator(color = Color(settings.paper.text))
      }
    ReaderState.Failed ->
      TitledScaffold(title = "", navigationIcon = { BackButton(onClose) }) { padding ->
        EmptyScreen(
          icon = R.drawable.ic_library,
          title = stringResource(R.string.open_failed_title),
          message = stringResource(R.string.open_failed_message),
          modifier = Modifier.padding(padding),
        )
      }
    is ReaderState.Ready -> OpenBook(viewModel, state, settings, onClose)
  }
}

private enum class Panel {
  Contents,
  Settings,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OpenBook(
  viewModel: ReaderViewModel,
  ready: ReaderState.Ready,
  settings: ReaderSettings,
  onClose: () -> Unit,
) {
  val activity = LocalActivity.current as FragmentActivity
  val resources = LocalResources.current
  var menu by rememberSaveable { mutableStateOf(false) }
  var panel by rememberSaveable { mutableStateOf<Panel?>(null) }
  val trail by viewModel.trail.collectAsStateWithLifecycle()
  val pages = remember {
    BookPages(
      activity,
      viewModel,
      ready,
      settings,
      onTapMiddle = { menu = !menu },
      footerOf = { page, count -> resources.getString(R.string.page_of, page, count) },
    )
  }

  val currentSettings by rememberUpdatedState(settings)
  val readAloud = remember {
    ReadAloud(
      context = activity.applicationContext,
      scope = activity.lifecycleScope,
      publication = ready.publication,
      pages = pages,
      speed = { currentSettings.speechSpeed / 100f },
      onNoVoice = { Toast.makeText(activity, R.string.no_voice, Toast.LENGTH_LONG).show() },
    )
  }

  DisposableEffect(pages) {
    pages.attach()
    pages.onPageChanged = readAloud::onPageChanged
    onDispose {
      readAloud.release()
      pages.detach()
    }
  }
  // Without a page on screen there is nothing to follow along with.
  LifecycleStartEffect(readAloud) { onStopOrDispose { readAloud.pause() } }
  LaunchedEffect(settings) { pages.update(settings) }
  LaunchedEffect(settings.speechSpeed) { readAloud.restartSentence() }
  val ribbons by viewModel.ribbons.collectAsStateWithLifecycle()
  LaunchedEffect(ribbons) { pages.showRibbons(ribbons) }
  SystemBars(activity, visible = menu)
  BackHandler(enabled = trail.isNotEmpty()) { pages.goBack() }
  BackHandler(enabled = menu) { menu = false }

  // The bars come and go with the menu, but the text must not move with them.
  val insets = WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout)
  val density = LocalDensity.current
  val direction = LocalLayoutDirection.current
  val footerSpace = with(density) { 20.dp.roundToPx() }
  val margin = with(density) { settings.margins.topAndBottom.roundToPx() }
  Box(Modifier.fillMaxSize()) {
    AndroidView(
      factory = { pages.view },
      modifier = Modifier.fillMaxSize(),
      update = {
        it.setPageInsets(
          left = insets.getLeft(density, direction),
          topInset = insets.getTop(density),
          right = insets.getRight(density, direction),
          bottomInset = insets.getBottom(density) + footerSpace,
          margin = margin,
        )
        it.keepScreenOn = true
      },
    )
    AnimatedVisibility(
      menu,
      Modifier.align(Alignment.TopCenter),
      enter = slideInVertically { -it },
      exit = slideOutVertically { -it },
    ) {
      ReaderTopBar(
        title = ready.book.title,
        hasRibbon = pages.ribbonsHere.isNotEmpty(),
        onClose = onClose,
        onToggleRibbon = pages::toggleRibbon,
        isReadingAloud = readAloud.state != ReadAloud.State.Off,
        onToggleReadAloud = {
          if (readAloud.state == ReadAloud.State.Off) readAloud.play() else readAloud.stop()
        },
        onOpenSettings = { panel = Panel.Settings },
      )
    }
    AnimatedVisibility(
      menu,
      Modifier.align(Alignment.BottomCenter),
      enter = slideInVertically { it },
      exit = slideOutVertically { it },
    ) {
      Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column {
          if (readAloud.state != ReadAloud.State.Off) {
            ReadAloudControls(
              isPlaying = readAloud.state == ReadAloud.State.Playing,
              speed = settings.speechSpeed,
              onPlay = readAloud::play,
              onPause = readAloud::pause,
              onSkip = readAloud::skip,
              onSpeed = { speed -> viewModel.updateReader { it.copy(speechSpeed = speed) } },
            )
          }
          ReaderBottomBar(
            location = pages.location,
            chapter = pages.chapter,
            onSeek = pages::goToProgress,
            onOpenContents = { panel = Panel.Contents },
          )
        }
      }
    }
  }

  val speaker = remember { Speaker(activity.applicationContext) }
  DisposableEffect(speaker) { onDispose { speaker.release() } }
  val heldWord by viewModel.heldWord.collectAsStateWithLifecycle()
  LaunchedEffect(heldWord != null) { if (heldWord != null) readAloud.pause() }
  heldWord?.let { held ->
    WordPanel(
      held = held,
      source = settings.lookupSource,
      onSourceChange = viewModel::setLookupSource,
      onRetry = viewModel::lookUp,
      onToggleSaved = viewModel::toggleSavedWord,
      onPronounce = { audioUrl -> speaker.pronounce(held.word, audioUrl) },
      onDismiss = {
        viewModel.letGo()
        pages.clearSelection()
      },
    )
  }

  when (panel) {
    Panel.Contents ->
      ContentsSheet(
        chapters = ready.chapters,
        current = pages.chapter,
        onSelect = {
          panel = null
          menu = false
          pages.goToChapter(it.href)
        },
        onDismiss = { panel = null },
      )
    Panel.Settings ->
      ReaderSettingsSheet(settings, viewModel::updateReader, onDismiss = { panel = null })
    null -> Unit
  }
}

@Composable
private fun SystemBars(activity: FragmentActivity, visible: Boolean) {
  LaunchedEffect(visible) {
    val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
    controller.systemBarsBehavior =
      WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    val bars = WindowInsetsCompat.Type.systemBars()
    if (visible) controller.show(bars) else controller.hide(bars)
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderTopBar(
  title: String,
  hasRibbon: Boolean,
  onClose: () -> Unit,
  onToggleRibbon: () -> Unit,
  isReadingAloud: Boolean,
  onToggleReadAloud: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  TopAppBar(
    title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    navigationIcon = { BackButton(onClose) },
    actions = {
      IconButton(onToggleRibbon) {
        if (hasRibbon) {
          Icon(
            painterResource(R.drawable.ic_ribbon),
            stringResource(R.string.remove_ribbon),
            tint = MaterialTheme.colorScheme.primary,
          )
        } else {
          Icon(painterResource(R.drawable.ic_ribbon_outline), stringResource(R.string.add_ribbon))
        }
      }
      IconButton(onToggleReadAloud) {
        if (isReadingAloud) {
          Icon(
            painterResource(R.drawable.ic_read_aloud),
            stringResource(R.string.stop_reading_aloud),
            tint = MaterialTheme.colorScheme.primary,
          )
        } else {
          Icon(painterResource(R.drawable.ic_read_aloud), stringResource(R.string.read_aloud))
        }
      }
      IconButton(onOpenSettings) {
        Icon(painterResource(R.drawable.ic_text_size), stringResource(R.string.reading_settings))
      }
    },
    colors =
      TopAppBarDefaults.topAppBarColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer
      ),
  )
}

private val SPEEDS = listOf(75, 100, 125, 150, 200)

@Composable
private fun ReadAloudControls(
  isPlaying: Boolean,
  speed: Int,
  onPlay: () -> Unit,
  onPause: () -> Unit,
  onSkip: (forward: Boolean) -> Unit,
  onSpeed: (Int) -> Unit,
) {
  Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
    Row(Modifier.align(Alignment.Center)) {
      IconButton({ onSkip(false) }) {
        Icon(painterResource(R.drawable.ic_previous), stringResource(R.string.previous_sentence))
      }
      if (isPlaying) {
        IconButton(onPause) {
          Icon(painterResource(R.drawable.ic_pause), stringResource(R.string.pause))
        }
      } else {
        IconButton(onPlay) {
          Icon(painterResource(R.drawable.ic_play), stringResource(R.string.play))
        }
      }
      IconButton({ onSkip(true) }) {
        Icon(painterResource(R.drawable.ic_next), stringResource(R.string.next_sentence))
      }
    }
    val description = stringResource(R.string.reading_speed)
    TextButton(
      onClick = { onSpeed(SPEEDS[(SPEEDS.indexOf(speed) + 1) % SPEEDS.size]) },
      modifier =
        Modifier.align(Alignment.CenterEnd).semantics { contentDescription = description },
    ) {
      Text(stringResource(R.string.percent, speed))
    }
  }
}

@Composable
private fun ReaderBottomBar(
  location: Locator?,
  chapter: Chapter?,
  onSeek: (Float) -> Unit,
  onOpenContents: () -> Unit,
) {
  val progress = location?.locations?.totalProgression?.toFloat() ?: 0f
  // Follows the finger while dragging, and the book otherwise.
  var dragged by remember(progress) { mutableStateOf<Float?>(null) }
  val shown = dragged ?: progress
  val label = stringResource(R.string.book_progress)
  Row(
    Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(Modifier.weight(1f).padding(top = 12.dp)) {
      Row {
        Text(
          chapter?.title.orEmpty(),
          modifier = Modifier.weight(1f),
          style = MaterialTheme.typography.bodyMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          percent(shown),
          modifier = Modifier.padding(start = 12.dp),
          style = MaterialTheme.typography.bodyMedium,
        )
      }
      Slider(
        value = shown,
        onValueChange = { dragged = it },
        onValueChangeFinished = { dragged?.let(onSeek) },
        modifier = Modifier.semantics { contentDescription = label },
      )
    }
    IconButton(onOpenContents) {
      Icon(painterResource(R.drawable.ic_contents), stringResource(R.string.contents))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContentsSheet(
  chapters: List<Chapter>,
  current: Chapter?,
  onSelect: (Chapter) -> Unit,
  onDismiss: () -> Unit,
) {
  val start = chapters.indexOf(current).coerceAtLeast(0)
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Text(
      stringResource(if (chapters.isEmpty()) R.string.no_contents else R.string.contents),
      modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
      style = MaterialTheme.typography.titleLarge,
    )
    LazyColumn(state = rememberLazyListState(initialFirstVisibleItemIndex = start)) {
      items(chapters) { chapter ->
        val here = chapter == current
        Text(
          chapter.title,
          modifier =
            Modifier.fillMaxWidth()
              .clickable { onSelect(chapter) }
              .padding(
                start = 24.dp + 16.dp * chapter.depth.coerceAtMost(3),
                top = 14.dp,
                end = 24.dp,
                bottom = 14.dp,
              ),
          color =
            if (here) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
          fontWeight = if (here) FontWeight.Bold else null,
        )
      }
    }
  }
}
