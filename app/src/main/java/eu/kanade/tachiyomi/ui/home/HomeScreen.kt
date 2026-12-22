package eu.kanade.tachiyomi.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.graphics.ExperimentalAnimationGraphicsApi
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.result.LocalResultEventBus
import androidx.navigation3.runtime.result.ResultEffect
import eu.kanade.presentation.util.rememberAnimatedVectorPainter
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.library.anime.AnimeLibrarySearchEvent
import eu.kanade.tachiyomi.ui.library.anime.AnimeLibraryTab
import eu.kanade.tachiyomi.ui.library.manga.MangaLibrarySearchEvent
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryTab
import eu.kanade.tachiyomi.ui.player.CastManager
import eu.kanade.tachiyomi.ui.player.cast.CastMiniController
import eu.kanade.tachiyomi.util.system.rememberIsTelevision
import kotlinx.serialization.Serializable
import mihon.app.di.appGraph
import mihon.core.navigation.AnimeBrowseRoute
import mihon.core.navigation.AnimeRoute
import mihon.core.navigation.AnimeUpdatesRoute
import mihon.core.navigation.DownloadQueueRoute
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MangaBrowseRoute
import mihon.core.navigation.MangaRoute
import mihon.core.navigation.MangaUpdatesRoute
import mihon.core.navigation.NavigatorDisplay
import mihon.core.navigation.rememberNavigator
import mihon.presentation.core.util.isTabletUi
import soup.compose.material.motion.animation.materialFadeThroughIn
import soup.compose.material.motion.animation.materialFadeThroughOut
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState as collectPreferenceAsState

sealed interface TopLevelRoute : NavKey {

    val reselectEventKey: String
        get() = "TabReselectEvent:$this"

    @Composable
    fun isEnabled(): Boolean = true

    @Composable
    fun options(isSelected: Boolean): TabOptions

    @Serializable
    data object Home : TopLevelRoute {
        @Composable
        override fun options(isSelected: Boolean): TabOptions {
            return TabOptions(
                title = stringResource(MR.strings.label_home),
                icon = rememberVectorPainter(Icons.Outlined.Home),
            )
        }
    }

    @Serializable
    data object AnimeLibrary : TopLevelRoute {
        @OptIn(ExperimentalAnimationGraphicsApi::class)
        @Composable
        override fun options(isSelected: Boolean): TabOptions {
            val image = AnimatedImageVector.animatedVectorResource(R.drawable.anim_animelibrary_leave)
            return TabOptions(
                title = stringResource(AYMR.strings.label_anime_library),
                icon = rememberAnimatedVectorPainter(image, isSelected),
            )
        }
    }

    @Serializable
    data object MangaLibrary : TopLevelRoute {
        @OptIn(ExperimentalAnimationGraphicsApi::class)
        @Composable
        override fun options(isSelected: Boolean): TabOptions {
            val image = AnimatedImageVector.animatedVectorResource(R.drawable.anim_library_enter)
            return TabOptions(
                title = stringResource(AYMR.strings.label_manga_library),
                icon = rememberAnimatedVectorPainter(image, isSelected),
            )
        }
    }

    @Serializable
    data object Updates : TopLevelRoute {
        @Composable
        override fun options(isSelected: Boolean): TabOptions {
            val image = AnimatedImageVector.animatedVectorResource(R.drawable.anim_updates_enter)
            return TabOptions(
                title = stringResource(MR.strings.label_recent_updates),
                icon = rememberAnimatedVectorPainter(image, isSelected),
            )
        }
    }

    @Serializable
    data object History : TopLevelRoute {
        @Composable
        override fun options(isSelected: Boolean): TabOptions {
            val image = AnimatedImageVector.animatedVectorResource(R.drawable.anim_history_enter)
            return TabOptions(
                title = stringResource(MR.strings.history),
                icon = rememberAnimatedVectorPainter(image, isSelected),
            )
        }
    }

    @Serializable
    data object Browse : TopLevelRoute {
        @Composable
        override fun options(isSelected: Boolean): TabOptions {
            val image = AnimatedImageVector.animatedVectorResource(R.drawable.anim_browse_enter)
            return TabOptions(
                title = stringResource(MR.strings.browse),
                icon = rememberAnimatedVectorPainter(image, isSelected),
            )
        }
    }

    @Serializable
    data object More : TopLevelRoute {
        @Composable
        override fun options(isSelected: Boolean): TabOptions {
            val enter = AnimatedImageVector.animatedVectorResource(R.drawable.anim_more_enter)
            val exit = AnimatedImageVector.animatedVectorResource(R.drawable.animated_more_exit)
            return TabOptions(
                title = stringResource(MR.strings.label_more),
                icon = rememberAnimatedVectorPainter(enter, exit, isSelected),
            )
        }
    }
}

@Composable
fun HomeScreen() {
    val context = LocalContext.current
    val appGraph = remember(context) { context.appGraph }
    val uiPreferences = appGraph.uiPreferences
    val navigator = LocalNavigator.current
    val resultEventBus = LocalResultEventBus.current

    val activity = context as? ComponentActivity
    val preferences = appGraph.preferenceStore
    val castManager = remember { CastManager(activity!!, preferences) }

    LaunchedEffect(Unit) {
        castManager.startDeviceDiscovery()
        castManager.reconnect()
    }

    // AniTenshi: the bottom bar is always Home, Anime and Manga.
    // Everything else opens from Home (More button) or from the libraries (+ and bell).
    val startScreenPref by uiPreferences.startScreen.collectPreferenceAsState()
    // New episodes / chapters of the library, shown on the Anime and Manga buttons
    val libraryPreferences = remember { appGraph.libraryPreferences }
    val showUpdatesCount by libraryPreferences.newShowUpdatesCount.collectPreferenceAsState()
    val newAnimeUpdates by libraryPreferences.newAnimeUpdatesCount.collectPreferenceAsState()
    val newMangaUpdates by libraryPreferences.newMangaUpdatesCount.collectPreferenceAsState()
    val effectiveStartTab = remember(startScreenPref) { startScreenPref.tab }

    // The start tab is the root: back from another tab comes back to it
    val tabNavigator = rememberNavigator(effectiveStartTab)
    var bottomNavVisible by remember { mutableStateOf(true) }

    ResultEffect<ShowBottomNavEvent> {
        bottomNavVisible = it.visible
    }

    val onClickNav: (TopLevelRoute) -> Unit = { tab ->
        if (tabNavigator.current == tab) {
            resultEventBus.sendResult(resultKey = tab.reselectEventKey, result = Unit)
        } else {
            tabNavigator.replaceAll(tab)
        }
    }

    // AniTenshi: the three round buttons float over the content, with nothing behind them.
    // The screens get the room they take through LocalBottomNavPadding.
    // On a tablet held sideways they stand in a column on the left instead, beside the content.
    var navAreaHeight by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current
    val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val configuration = LocalConfiguration.current
    val sideButtons = isTabletUi() && configuration.screenWidthDp > configuration.screenHeightDp
    val isTelevision = rememberIsTelevision()
    // AniTenshi: with a remote control or a keyboard, up and down stay in the page beside the buttons. A list drawn
    // under its top bar does not count as below it, so from the search bar the arrow down went to a round button.
    // Without them it finds nothing, and MainActivity.dispatchKeyEvent goes on to the first element of the list.
    var movingInPage by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        if (sideButtons) {
            AnimatedVisibility(
                visible = bottomNavVisible,
                enter = expandHorizontally(),
                exit = shrinkHorizontally(),
            ) {
                HomeNavButtons(
                    current = tabNavigator.current,
                    animeBadge = if (showUpdatesCount) newAnimeUpdates else 0,
                    mangaBadge = if (showUpdatesCount) newMangaUpdates else 0,
                    onClick = onClickNav,
                    vertical = true,
                    canTakeFocus = { !movingInPage },
                    modifier = Modifier
                        .fillMaxHeight()
                        .windowInsetsPadding(
                            WindowInsets.navigationBars
                                .union(WindowInsets.displayCutout)
                                .only(WindowInsetsSides.Start),
                        )
                        // AniTenshi: on TV a little more room, so the enlarged Home button in focus,
                        // with its ivory halo, is not cut at the edges of the column
                        .padding(horizontal = if (isTelevision) 12.dp else 8.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .onPreviewKeyEvent {
                    movingInPage = it.type == KeyEventType.KeyDown &&
                        (it.key == Key.DirectionUp || it.key == Key.DirectionDown)
                    false
                },
        ) {
            CompositionLocalProvider(
                LocalBottomNavPadding provides if (sideButtons) {
                    navAreaHeight
                } else {
                    (navAreaHeight - navBarInset).coerceAtLeast(0.dp)
                },
            ) {
                val tabStateHolder = rememberSaveableStateHolder()
                NavigatorDisplay(
                    navigator = tabNavigator,
                    entryDecorators = listOf(
                        remember(tabStateHolder) {
                            NavEntryDecorator<NavKey> { entry ->
                                tabStateHolder.SaveableStateProvider(entry.contentKey) { entry.Content() }
                            }
                        },
                    ),
                    transitionSpec = { spec },
                    popTransitionSpec = { spec },
                    predictivePopTransitionSpec = { spec },
                    entryProvider = entryProvider {
                        entry<TopLevelRoute.Home> {
                            HomeTab()
                        }
                        entry<TopLevelRoute.AnimeLibrary> {
                            AnimeLibraryTab()
                        }
                        entry<TopLevelRoute.MangaLibrary> {
                            MangaLibraryTab()
                        }
                    },
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged { navAreaHeight = with(density) { it.height.toDp() } },
            ) {
                val isConnected =
                    castManager.castState.collectAsState().value == CastManager.CastState.CONNECTED
                AnimatedVisibility(
                    visible = isConnected,
                    enter = expandVertically(),
                    exit = shrinkVertically(),
                ) {
                    CastMiniController(
                        castManager = castManager,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                }

                if (!sideButtons) {
                    AnimatedVisibility(
                        visible = bottomNavVisible,
                        enter = expandVertically(),
                        exit = shrinkVertically(),
                    ) {
                        HomeNavButtons(
                            current = tabNavigator.current,
                            animeBadge = if (showUpdatesCount) newAnimeUpdates else 0,
                            mangaBadge = if (showUpdatesCount) newMangaUpdates else 0,
                            onClick = onClickNav,
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(top = 4.dp, bottom = 8.dp),
                        )
                    }
                }
            }
        }
    }

    // AniTenshi: Updates, History, Browse, More and the downloads open as screens of their own over the
    // tab they belong to (the library of their kind, or Home)
    ResultEffect<TabEvent> {
        when (it) {
            is TabEvent.Home -> tabNavigator.replaceAll(TopLevelRoute.Home)

            is TabEvent.AnimeLibrary -> {
                if (it.query != null) resultEventBus.sendResult(AnimeLibrarySearchEvent(it.query))
                tabNavigator.replaceAll(TopLevelRoute.AnimeLibrary)
                it.animeIdToOpen?.let { id -> navigator.push(AnimeRoute(id)) }
            }

            is TabEvent.MangaLibrary -> {
                if (it.query != null) resultEventBus.sendResult(MangaLibrarySearchEvent(it.query))
                tabNavigator.replaceAll(TopLevelRoute.MangaLibrary)
                it.mangaIdToOpen?.let { id -> navigator.push(MangaRoute(id)) }
            }

            is TabEvent.Updates -> {
                tabNavigator.replaceAll(if (it.anime) TopLevelRoute.AnimeLibrary else TopLevelRoute.MangaLibrary)
                navigator.push(if (it.anime) AnimeUpdatesRoute else MangaUpdatesRoute)
            }

            TabEvent.History -> {
                tabNavigator.replaceAll(TopLevelRoute.Home)
                navigator.push(TopLevelRoute.History)
            }

            is TabEvent.Browse -> {
                tabNavigator.replaceAll(if (it.anime) TopLevelRoute.AnimeLibrary else TopLevelRoute.MangaLibrary)
                navigator.push(
                    if (it.anime) {
                        AnimeBrowseRoute(toExtensions = it.toExtensions)
                    } else {
                        MangaBrowseRoute(toExtensions = it.toExtensions)
                    },
                )
            }

            is TabEvent.More -> {
                tabNavigator.replaceAll(TopLevelRoute.Home)
                navigator.push(if (it.toDownloads) DownloadQueueRoute else TopLevelRoute.More)
            }
        }
    }
}

sealed interface TabEvent {
    data object Home : TabEvent
    data class AnimeLibrary(val animeIdToOpen: Long? = null, val query: String? = null) : TabEvent
    data class MangaLibrary(val mangaIdToOpen: Long? = null, val query: String? = null) : TabEvent

    // AniTenshi: the updates of the anime library or of the manga one
    data class Updates(val anime: Boolean = true) : TabEvent
    data object History : TabEvent
    data class Browse(val toExtensions: Boolean = false, val anime: Boolean = false) : TabEvent
    data class More(val toDownloads: Boolean) : TabEvent
}

data class ShowBottomNavEvent(val visible: Boolean)

data class TabOptions(
    val title: String,
    val icon: Painter,
)

private const val TAB_FADE_DURATION = 200

private val spec = materialFadeThroughIn(
    initialScale = 1f,
    durationMillis = TAB_FADE_DURATION,
) togetherWith materialFadeThroughOut(durationMillis = TAB_FADE_DURATION)
