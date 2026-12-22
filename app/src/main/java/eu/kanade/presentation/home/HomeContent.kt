package eu.kanade.presentation.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.browse.components.FilterPill
import eu.kanade.presentation.components.AniTenshiSheet
import eu.kanade.presentation.components.AniTenshiSheetRow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.components.CardSearchBar
import eu.kanade.presentation.entries.components.ItemCover
import eu.kanade.presentation.library.components.SlidingSearchField
import eu.kanade.presentation.theme.AniTenshiPalette
import eu.kanade.presentation.updates.UpdatesProgress
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.presentation.util.formatEpisodeNumber
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.home.LatestProblem
import eu.kanade.tachiyomi.data.season.SeasonMedia
import eu.kanade.tachiyomi.ui.home.ContinueEntry
import eu.kanade.tachiyomi.ui.home.HomeState
import eu.kanade.tachiyomi.ui.home.HomeTopCard
import eu.kanade.tachiyomi.ui.home.LatestRow
import eu.kanade.tachiyomi.ui.home.LocalBottomNavPadding
import eu.kanade.tachiyomi.ui.home.WeekDay
import kotlinx.collections.immutable.persistentListOf
import mihon.presentation.core.util.isTabletUi
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.asAnimeCover
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.secondaryInk
import tachiyomi.presentation.core.util.FocusHaloDefaults
import tachiyomi.presentation.core.util.FocusHaloOnly
import tachiyomi.presentation.core.util.FocusHaloRipple
import tachiyomi.presentation.core.util.focusHalo

/** AniTenshi: the width of the covers of the rows of Home (continue, seasonal anime). */
internal val HomeCoverWidth = 108.dp
private val ContinueCoverWidth = HomeCoverWidth

/** AniTenshi: from this width the search field sits in the bar, beside the title (tablets), as in the libraries. */
private val HomeWideWidth = 840.dp

// The gold pill on those covers: its paddings, icon and gap, and what they leave for the label
private val ContinuePillMargin = 6.dp
private val ContinuePillPadding = 9.dp
private val ContinuePillIconSize = 15.dp
private val ContinuePillGap = 4.dp
private val ContinuePillLabelMaxWidth = ContinueCoverWidth -
    ContinuePillMargin * 2 - ContinuePillPadding * 2 - ContinuePillIconSize - ContinuePillGap

// The pill label shrinks down to this to fit a long number
private val ContinuePillMinFontSize = 9.sp
private val ContinuePillMaxFontSize = 12.sp
private val LatestCoverWidth = 96.dp

/**
 * AniTenshi Home ("Aureola" look): continue watching, continue reading, latest anime and latest manga
 * from the pinned sources. On tablets anime and manga stand side by side.
 * The button at the bottom right opens More.
 *
 * AniTenshi: the new Home (Angelo, 4 December 2026: proposal A with choices 1–6 A, then choices 8–15 A). Under the
 * bar, the field "Search anime and manga" (it slides away while Home scrolls down, as in the libraries; from 840 dp
 * it sits in the bar). Then the two continue rows, "This week", "Seasonal anime" from AniList and the latest of the
 * pinned sources, one source at a time behind pills. On tablets the continue rows stand side by side on top, then
 * anime on the left (the week first) and manga on the right, with "Trending manga" of its own.
 *
 * AniTenshi: the card on top and "New episodes" are gone (Angelo, 5 December 2026: choices 19–21 A).
 */
@Composable
fun HomeContent(
    state: HomeState,
    snackbarHostState: SnackbarHostState,
    getAnime: @Composable (Anime) -> State<Anime>,
    getManga: @Composable (Manga) -> State<Manga>,
    onClickContinueAnime: (ContinueEntry) -> Unit,
    onOpenAnime: (Long) -> Unit,
    onHideAnime: (Long) -> Unit,
    onShowAnime: (Long) -> Unit,
    onClickContinueManga: (ContinueEntry) -> Unit,
    onOpenManga: (Long) -> Unit,
    onHideManga: (Long) -> Unit,
    onShowManga: (Long) -> Unit,
    onClickAnimeSource: (LatestRow<Anime>) -> Unit,
    onClickMangaSource: (LatestRow<Manga>) -> Unit,
    onClickAnime: (Anime) -> Unit,
    onClickManga: (Manga) -> Unit,
    onClickRefresh: () -> Unit,
    onClickMore: () -> Unit,
    // AniTenshi: the "Upcoming" calendar, from the top bar
    onClickCalendar: () -> Unit,
    // AniTenshi: the new Home
    onClickSearch: () -> Unit,
    onClickWeekDay: (WeekDay) -> Unit,
    // AniTenshi: the welcome card: Browse of the anime, or of the manga with manga extensions only
    onFindAnime: () -> Unit,
    onFindManga: () -> Unit,
    // AniTenshi: "Latest anime" / "Latest manga" without a pinned source open the sources page of that kind
    onPickAnimeSource: () -> Unit,
    onPickMangaSource: () -> Unit,
    onSelectAnimeSource: (Long) -> Unit,
    onSelectMangaSource: (Long) -> Unit,
    // AniTenshi: "Retry" under a latest section that didn't load (choices 34–35 A)
    onRetryLatestAnime: () -> Unit,
    onRetryLatestManga: () -> Unit,
    onRetrySeason: () -> Unit,
    loadSeasonDescription: suspend (Long) -> String?,
    onSearchExtensions: (SeasonMedia) -> Unit,
) {
    var dialog by remember { mutableStateOf<HomeDialog?>(null) }
    // AniTenshi: the "Add a repo" panel of the guide; it stays, with what was typed, when the screen is turned
    var addingRepo by rememberSaveable { mutableStateOf(false) }
    val tablet = isTabletUi()

    // AniTenshi: the search field under the bar slides away while Home scrolls down and comes back when it scrolls up
    val searchFieldScrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(
        state = rememberTopAppBarState(initialHeightOffsetLimit = 0f),
    )

    // AniTenshi: with a remote control or a keyboard, the arrow towards the edge of the screen reaches the floating
    // "More" button when nothing else is that way: it was reached only from the bottom of the page
    val focusManager = LocalFocusManager.current
    val moreFocus = remember { FocusRequester() }
    var moreFocused by remember { mutableStateOf(false) }
    // The page is drawn under the top bar too, so it does not count as below it: the arrow down went to "More"
    val pageFocus = remember { FocusRequester() }
    val endKey = if (LocalLayoutDirection.current == LayoutDirection.Ltr) Key.DirectionRight else Key.DirectionLeft

    Scaffold(
        modifier = Modifier
            .nestedScroll(searchFieldScrollBehavior.nestedScrollConnection)
            .onKeyEvent { event ->
                if (!tablet || event.type != KeyEventType.KeyDown || event.key != endKey) return@onKeyEvent false
                val direction = if (endKey == Key.DirectionRight) FocusDirection.Right else FocusDirection.Left
                // Past "More" there is nothing: the icons of the top bar, a little further out, don't count
                moreFocused || focusManager.moveFocus(direction) || moreFocus.requestFocus()
            },
        topBar = { scrollBehavior ->
            val placeholder = stringResource(TLMR.strings.anitenshi_home_search_hint)
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val wide = maxWidth >= HomeWideWidth
                Column(modifier = Modifier.background(MaterialTheme.colorScheme.surface)) {
                    AppBar(
                        titleContent = {
                            if (wide) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    HomeTitle()
                                    CardSearchBar(
                                        text = placeholder,
                                        onClick = onClickSearch,
                                        modifier = Modifier
                                            .focusProperties { down = pageFocus }
                                            .weight(1f, fill = false)
                                            .widthIn(max = 520.dp),
                                    )
                                }
                            } else {
                                HomeTitle()
                            }
                        },
                        actions = {
                            AppBarActions(
                                persistentListOf(
                                    // AniTenshi: "Upcoming", with how many episodes air today until it's opened today
                                    AppBar.Action(
                                        title = stringResource(MR.strings.label_upcoming),
                                        icon = Icons.Outlined.CalendarMonth,
                                        onClick = onClickCalendar,
                                        badge = state.calendarBadge,
                                    ),
                                    AppBar.Action(
                                        title = stringResource(MR.strings.action_webview_refresh),
                                        icon = Icons.Outlined.Refresh,
                                        onClick = onClickRefresh,
                                    ),
                                ),
                            )
                            // AniTenshi: on phones "More" is a labelled pill up here, so nothing covers the covers
                            if (!tablet) {
                                MorePill(onClick = onClickMore)
                            }
                        },
                        // On phones the bar keeps one color with the field under it while Home scrolls
                        scrollBehavior = scrollBehavior.takeIf { wide },
                    )
                    if (!wide) {
                        SlidingSearchField(scrollBehavior = searchFieldScrollBehavior) {
                            CardSearchBar(
                                text = placeholder,
                                onClick = onClickSearch,
                                modifier = Modifier
                                    .focusProperties { down = pageFocus }
                                    .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 8.dp),
                            )
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            // On tablets there is room: "More" stays the floating button at the bottom right
            if (tablet) {
                // Gold in the dark theme, night blue (with gold dots) in the light one
                val colors = MaterialTheme.colorScheme
                FocusHaloOnly {
                    ExtendedFloatingActionButton(
                        // Above the round buttons of the main screens
                        modifier = Modifier
                            .padding(bottom = LocalBottomNavPadding.current)
                            .focusRequester(moreFocus)
                            .onFocusChanged { moreFocused = it.hasFocus }
                            // AniTenshi: the focus halo (remote control, keyboard): ivory on the gold button
                            .focusHalo(
                                shape = FloatingActionButtonDefaults.extendedFabShape,
                                color = if (colors.primary == AniTenshiPalette.Navy) {
                                    FocusHaloDefaults.Gold
                                } else {
                                    FocusHaloDefaults.Ivory
                                },
                            ),
                        text = { Text(text = stringResource(MR.strings.label_more), fontWeight = FontWeight.Bold) },
                        icon = {
                            Icon(
                                imageVector = Icons.Outlined.MoreHoriz,
                                contentDescription = null,
                                tint = if (colors.primary ==
                                    AniTenshiPalette.Navy
                                ) {
                                    AniTenshiPalette.Gold
                                } else {
                                    colors.onPrimary
                                },
                            )
                        },
                        onClick = onClickMore,
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary,
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { contentPadding ->
        // AniTenshi: on top, the first steps of who has no extension yet, or the welcome of an empty library
        val topCard = state.topCard
        val firstSteps: @Composable () -> Unit = {
            if (topCard.isGuide) {
                FirstStepsCard(
                    hasRepo = topCard != HomeTopCard.AddRepo,
                    onAddRepo = { addingRepo = true },
                    onPickExtension = if (topCard == HomeTopCard.PickMangaExtension) {
                        onPickMangaSource
                    } else {
                        onPickAnimeSource
                    },
                )
            }
        }
        val welcome: @Composable () -> Unit = {
            if (topCard == HomeTopCard.FindAnime || topCard == HomeTopCard.FindManga) {
                val isManga = topCard == HomeTopCard.FindManga
                WelcomeCard(isManga = isManga, onFind = if (isManga) onFindManga else onFindAnime)
            }
        }
        // AniTenshi: an empty continue row is hidden, title included, unless titles were hidden by hand: its
        // "Hidden (N)" brings them back (Angelo, 5 December 2026: choice 21 A)
        val showContinueAnime = state.continueAnime.isNotEmpty() || state.hiddenAnime.isNotEmpty()
        val showContinueManga = state.continueManga.isNotEmpty() || state.hiddenManga.isNotEmpty()
        val week: @Composable () -> Unit = {
            val days = state.week
            // Not with an empty anime library, where there is nothing to air
            if (state.hasAnimeLibrary == true && days != null) {
                WeekSection(week = days, onClickUpcoming = onClickCalendar, onClickDay = onClickWeekDay)
            }
        }
        val season: @Composable () -> Unit = {
            SeasonSection(
                season = state.season,
                showMangaPill = !tablet,
                onClickMedia = { dialog = HomeDialog.Season(it) },
                onRetry = onRetrySeason,
            )
        }
        val mangaTrend: @Composable () -> Unit = {
            MangaTrendSection(
                season = state.season,
                onClickMedia = { dialog = HomeDialog.Season(it) },
                onRetry = onRetrySeason,
            )
        }
        val continueAnime: @Composable () -> Unit = {
            if (showContinueAnime) {
                ContinueSection(
                    title = stringResource(TLMR.strings.anitenshi_continue_watching),
                    emptyText = stringResource(TLMR.strings.anitenshi_nothing_to_continue_anime),
                    entries = state.continueAnime,
                    hiddenCount = state.hiddenAnime.size,
                    isAnime = true,
                    onClickHidden = { dialog = HomeDialog.Hidden(anime = true) },
                    onClick = onClickContinueAnime,
                    onLongClick = { dialog = HomeDialog.Actions(entry = it, anime = true) },
                )
            }
        }
        val continueManga: @Composable () -> Unit = {
            if (showContinueManga) {
                ContinueSection(
                    title = stringResource(TLMR.strings.anitenshi_continue_reading),
                    emptyText = stringResource(TLMR.strings.anitenshi_nothing_to_continue_manga),
                    entries = state.continueManga,
                    hiddenCount = state.hiddenManga.size,
                    isAnime = false,
                    onClickHidden = { dialog = HomeDialog.Hidden(anime = false) },
                    onClick = onClickContinueManga,
                    onLongClick = { dialog = HomeDialog.Actions(entry = it, anime = false) },
                )
            }
        }
        val latestAnime: @Composable () -> Unit = latest@{
            if (!state.showLatest) return@latest
            val hasAnimeSources = state.hasAnimeSources != false
            LatestSection(
                title = stringResource(TLMR.strings.anitenshi_latest_anime),
                noSourceText = stringResource(
                    if (hasAnimeSources) {
                        TLMR.strings.anitenshi_home_pin_hint
                    } else {
                        TLMR.strings.anitenshi_home_no_anime_extensions
                    },
                ),
                hasSources = hasAnimeSources,
                onPickSource = onPickAnimeSource,
                rows = state.latestAnime,
                selectedSourceId = state.selectedAnimeSource,
                onSelectSource = onSelectAnimeSource,
                onClickSource = onClickAnimeSource,
                onRetry = onRetryLatestAnime,
            ) { titles ->
                LatestRowCovers(titles) { item ->
                    // AniTenshi: another source (or a refresh) puts other titles in the same places of the row;
                    // without the key each place kept the title it showed before (see LatestSection)
                    key(item.source, item.url) {
                        val anime by getAnime(item)
                        LatestCard(
                            title = anime.title,
                            cover = anime.asAnimeCover(),
                            onClick = { onClickAnime(anime) },
                        )
                    }
                }
            }
        }
        val latestManga: @Composable () -> Unit = latest@{
            if (!state.showLatest) return@latest
            val hasMangaSources = state.hasMangaSources != false
            LatestSection(
                title = stringResource(TLMR.strings.anitenshi_latest_manga),
                noSourceText = stringResource(
                    if (hasMangaSources) {
                        TLMR.strings.anitenshi_home_pin_hint
                    } else {
                        TLMR.strings.anitenshi_home_no_manga_extensions
                    },
                ),
                hasSources = hasMangaSources,
                onPickSource = onPickMangaSource,
                rows = state.latestManga,
                selectedSourceId = state.selectedMangaSource,
                onSelectSource = onSelectMangaSource,
                onClickSource = onClickMangaSource,
                onRetry = onRetryLatestManga,
            ) { titles ->
                LatestRowCovers(titles) { item ->
                    // AniTenshi: as for the anime, one place per title
                    key(item.source, item.url) {
                        val manga by getManga(item)
                        LatestCard(
                            title = manga.title,
                            cover = manga.asMangaCover(),
                            onClick = { onClickManga(manga) },
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .focusRequester(pageFocus)
                .focusGroup()
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(contentPadding)
                // Room for the round buttons floating at the bottom
                .padding(bottom = LocalBottomNavPadding.current + MaterialTheme.padding.medium),
        ) {
            if (tablet) {
                // The two steps side by side take the whole width, as the continue rows that would be here
                firstSteps()
                // Tablet (choice 20 A): the two continue rows side by side on top; alone, one takes the whole width
                if (showContinueAnime && showContinueManga) {
                    Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.large)) {
                        Column(modifier = Modifier.weight(1f)) {
                            continueAnime()
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            continueManga()
                        }
                    }
                } else {
                    continueAnime()
                    continueManga()
                }
                // Then anime on the left, with the week as wide as the column, and manga on the right
                Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.large)) {
                    Column(modifier = Modifier.weight(1f)) {
                        welcome()
                        week()
                        season()
                        latestAnime()
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        mangaTrend()
                        latestManga()
                    }
                }
            } else {
                firstSteps()
                welcome()
                // Choice 19 A: anime before manga, both above the week
                continueAnime()
                continueManga()
                week()
                // Choice 10 A: after "Continue reading", before "Latest anime"
                season()
                latestAnime()
                latestManga()
            }
        }
    }

    if (addingRepo) {
        AddRepoSheet(isManga = false, onDismissRequest = { addingRepo = false })
    }

    when (val current = dialog) {
        null -> {}

        is HomeDialog.Actions -> ContinueActionsSheet(
            entry = current.entry,
            isAnime = current.anime,
            onResume = {
                dialog = null
                if (current.anime) onClickContinueAnime(current.entry) else onClickContinueManga(current.entry)
            },
            onOpen = {
                dialog = null
                if (current.anime) onOpenAnime(current.entry.id) else onOpenManga(current.entry.id)
            },
            onHide = {
                dialog = null
                if (current.anime) onHideAnime(current.entry.id) else onHideManga(current.entry.id)
            },
            onDismissRequest = { dialog = null },
        )

        is HomeDialog.Hidden -> {
            val entries = if (current.anime) state.hiddenAnime else state.hiddenManga
            LaunchedEffect(entries.isEmpty()) {
                if (entries.isEmpty()) dialog = null
            }
            HiddenEntriesSheet(
                title = stringResource(
                    if (current.anime) {
                        TLMR.strings.anitenshi_continue_hidden_anime_title
                    } else {
                        TLMR.strings.anitenshi_continue_hidden_manga_title
                    },
                ),
                entries = entries,
                onShow = { if (current.anime) onShowAnime(it.id) else onShowManga(it.id) },
                onDismissRequest = { dialog = null },
            )
        }

        // AniTenshi: a title of "Seasonal anime"
        is HomeDialog.Season -> SeasonSheet(
            media = current.media,
            loadDescription = loadSeasonDescription,
            onSearchExtensions = {
                dialog = null
                onSearchExtensions(it)
            },
            onDismissRequest = { dialog = null },
        )
    }
}

/** The logo (A in the text color, halo in gold) and the app name. */
@Composable
private fun HomeTitle() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(30.dp)) {
            Image(
                painter = painterResource(R.drawable.ic_logo_halo_back),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
            Icon(
                painter = painterResource(R.drawable.ic_logo_a),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.fillMaxSize(),
            )
            Image(
                painter = painterResource(R.drawable.ic_logo_halo_front),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = stringResource(MR.strings.app_name),
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
        )
    }
}

@Composable
internal fun SectionTitle(
    text: String,
    hiddenCount: Int = 0,
    onClickHidden: (() -> Unit)? = null,
    // AniTenshi: a link at the end of the title ("Upcoming ›")
    action: String? = null,
    onClickAction: (() -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(
                start = MaterialTheme.padding.medium,
                end = MaterialTheme.padding.small,
                top = MaterialTheme.padding.small,
            ),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
            modifier = Modifier.weight(1f),
        )
        if (hiddenCount > 0 && onClickHidden != null) {
            TextButton(onClick = onClickHidden) {
                Text(
                    text = stringResource(TLMR.strings.anitenshi_continue_hidden_count, hiddenCount),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (action != null && onClickAction != null) {
            TextButton(
                onClick = onClickAction,
                contentPadding = PaddingValues(start = 12.dp, end = 4.dp),
            ) {
                Text(
                    text = action,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** AniTenshi: "More" in the Home top bar on phones, as an outlined pill with its name. */
@Composable
private fun MorePill(onClick: () -> Unit) {
    // Gold in the dark theme, night blue in the light one
    val color = MaterialTheme.colorScheme.primary
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.Transparent,
        contentColor = color,
        border = BorderStroke(1.5.dp, color),
        modifier = Modifier.padding(start = 4.dp, end = 8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .heightIn(min = 40.dp)
                .padding(start = 10.dp, end = 14.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.MoreHoriz,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(MR.strings.label_more),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
internal fun SectionHint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(
            horizontal = MaterialTheme.padding.medium,
            vertical = MaterialTheme.padding.small,
        ),
    )
}

@Composable
private fun ContinueSection(
    title: String,
    emptyText: String,
    entries: List<ContinueEntry>,
    hiddenCount: Int,
    isAnime: Boolean,
    onClickHidden: () -> Unit,
    onClick: (ContinueEntry) -> Unit,
    onLongClick: (ContinueEntry) -> Unit,
) {
    SectionTitle(text = title, hiddenCount = hiddenCount, onClickHidden = onClickHidden)
    // AniTenshi: only with titles hidden by hand: HomeContent hides an empty row otherwise (choice 21 A)
    if (entries.isEmpty()) {
        SectionHint(emptyText)
        return
    }
    LazyRow(
        contentPadding = PaddingValues(horizontal = MaterialTheme.padding.medium, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(entries, key = { it.id }) { entry ->
            ContinueCard(
                entry = entry,
                isAnime = isAnime,
                onClick = { onClick(entry) },
                onLongClick = { onLongClick(entry) },
            )
        }
    }
}

/** A title to continue: cover with the gold play (or book) button, name, and how much is left. */
@Composable
private fun ContinueCard(
    entry: ContinueEntry,
    isAnime: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val remaining = entry.remaining.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    Column(
        modifier = Modifier
            .width(ContinueCoverWidth)
            .combinedClickableCard(onClick = onClick, onLongClick = onLongClick),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box {
            ItemCover.Book(
                data = entry.cover,
                modifier = Modifier.width(ContinueCoverWidth),
                shape = RoundedCornerShape(12.dp),
            )
            // Gold line along the bottom of the cover: how far into the next episode you got
            entry.progress?.let { progress ->
                Box(
                    contentAlignment = Alignment.BottomStart,
                    modifier = Modifier
                        .matchParentSize()
                        .clip(RoundedCornerShape(12.dp)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(AniTenshiPalette.Night.copy(alpha = 0.6f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .fillMaxHeight()
                                .background(AniTenshiPalette.Gold),
                        )
                    }
                }
            }
            // Gold pill: play (or book) and the episode / chapter that a tap opens
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ContinuePillGap),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(ContinuePillMargin)
                    .heightIn(min = 30.dp)
                    .background(AniTenshiPalette.Gold, CircleShape)
                    .padding(horizontal = ContinuePillPadding, vertical = 6.dp),
            ) {
                Icon(
                    painter = painterResource(if (isAnime) R.drawable.ic_nav_anime else R.drawable.ic_nav_manga),
                    contentDescription = null,
                    tint = AniTenshiPalette.Navy,
                    modifier = Modifier.size(ContinuePillIconSize),
                )
                entry.nextNumber?.let { number ->
                    val numberText = if (isAnime) formatEpisodeNumber(number) else formatChapterNumber(number)
                    val label = stringResource(
                        if (isAnime) TLMR.strings.anitenshi_episode_short else TLMR.strings.anitenshi_chapter_short,
                        numberText,
                    )
                    val style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = AniTenshiPalette.Navy,
                    )
                    // AniTenshi: a four-digit number ("Cap. 1165") was too wide for the pill: the text wrapped and
                    // only "Cap." showed. The label now stays on one line and shrinks a little to fit. When it
                    // wouldn't fit even at its smallest (big system fonts), the number shows alone: the icon
                    // already says what it is, and a number cut short would be a wrong number.
                    val textMeasurer = rememberTextMeasurer()
                    val density = LocalDensity.current
                    val labelFits = remember(label, style, density) {
                        val smallest = textMeasurer.measure(
                            text = label,
                            style = style.copy(fontSize = ContinuePillMinFontSize),
                            softWrap = false,
                            maxLines = 1,
                        )
                        smallest.size.width <= with(density) { ContinuePillLabelMaxWidth.roundToPx() }
                    }
                    BasicText(
                        text = if (labelFits) label else numberText,
                        style = style,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = ContinuePillMinFontSize,
                            maxFontSize = ContinuePillMaxFontSize,
                        ),
                    )
                }
            }
        }
        Text(
            text = entry.title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
        Text(
            text = pluralStringResource(
                if (isAnime) TLMR.plurals.anitenshi_episodes_left else TLMR.plurals.anitenshi_chapters_left,
                count = remaining,
                remaining,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * AniTenshi: the latest of the pinned sources, one pill per source (choice 5 A): only the chosen one shows (and
 * loads), then "Open …" goes to the source. A single source has no pill. Without a pinned source, [noSourceText] and
 * a button to the sources page ([PickSourceButton]).
 *
 * AniTenshi: offline it shows the titles saved the last time, with the time they came, or a line with "Retry"; with
 * the site not working, a line that names the source and says what to do (Angelo, 5 December 2026: choices 34–37 A).
 *
 * @param hasSources whether an extension of this kind is installed.
 */
@Composable
private fun <T> LatestSection(
    title: String,
    noSourceText: String,
    hasSources: Boolean,
    onPickSource: () -> Unit,
    rows: List<LatestRow<T>>?,
    selectedSourceId: Long?,
    onSelectSource: (Long) -> Unit,
    onClickSource: (LatestRow<T>) -> Unit,
    onRetry: () -> Unit,
    covers: @Composable (List<T>) -> Unit,
) {
    SectionTitle(text = title)
    when {
        rows == null -> LoadingRow()

        rows.isEmpty() -> {
            SectionHint(noSourceText)
            PickSourceButton(hasSources = hasSources, onClick = onPickSource)
        }

        else -> {
            val row = rows.firstOrNull { it.sourceId == selectedSourceId } ?: rows.first()
            if (rows.size > 1) {
                // Two sources with the same name: the language tells them apart
                val sameName = rows.groupingBy { it.name }.eachCount()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rows.forEach { source ->
                        FilterPill(
                            text = if ((sameName[source.name] ?: 0) > 1) {
                                "${source.name} · ${source.language}"
                            } else {
                                source.name
                            },
                            selected = source.sourceId == row.sourceId,
                            onClick = { onSelectSource(source.sourceId) },
                        )
                    }
                }
            }
            val titles = row.items
            val problem = row.problem
            when {
                titles == null -> LoadingRow()

                // Offline with titles saved the last time (choice 34 A)
                problem == LatestProblem.NO_NETWORK && titles.isNotEmpty() -> {
                    key(row.sourceId) { covers(titles) }
                    row.savedAt?.let { OfflineLine(fetchedAt = it) }
                }

                problem != null -> LatestProblemRow(problem = problem, name = row.name, onRetry = onRetry)

                titles.isEmpty() -> SectionHint(stringResource(MR.strings.no_results_found))

                // AniTenshi: a new row for each source, so it starts from its first title. Before, after a
                // pill the row kept the places, and the titles, of the other source until it was scrolled
                // (getAnime / getManga keep their first title), and the two sources could look mixed.
                else -> key(row.sourceId) { covers(titles) }
            }
            // Offline the source would only open on another error (choice 36 A); with the site not working it stays,
            // for its WebView
            if (problem != LatestProblem.NO_NETWORK) {
                OpenSourceLink(
                    name = row.name,
                    language = row.language,
                    onClick = { onClickSource(row) },
                )
            }
        }
    }
}

/** AniTenshi: why a latest section didn't load, in a short line that names the source, with "Retry" (choice 35 A). */
@Composable
private fun LatestProblemRow(problem: LatestProblem, name: String, onRetry: () -> Unit) {
    HomeProblemRow(
        icon = when (problem) {
            LatestProblem.NO_NETWORK -> Icons.Outlined.WifiOff
            LatestProblem.VERIFY -> Icons.Outlined.VerifiedUser
            LatestProblem.NOT_ANSWERING, LatestProblem.OTHER -> Icons.Outlined.ErrorOutline
        },
        text = when (problem) {
            LatestProblem.NO_NETWORK -> stringResource(TLMR.strings.anitenshi_home_latest_offline, name)

            LatestProblem.NOT_ANSWERING -> stringResource(TLMR.strings.anitenshi_home_latest_not_answering, name)

            LatestProblem.VERIFY -> stringResource(
                TLMR.strings.anitenshi_home_latest_verify,
                name,
                stringResource(MR.strings.action_open_in_web_view),
            )

            LatestProblem.OTHER -> stringResource(TLMR.strings.anitenshi_home_latest_error, name)
        },
        onRetry = onRetry,
    )
}

/**
 * AniTenshi: the shortcut of "Latest anime" / "Latest manga" without a pinned source (Angelo, 5 December 2026:
 * choices 29–31 A). "Choose a source" opens the sources page of the + of the library, where every installed source
 * has its pin; back on Home, the pinned source loads by itself. Without any extension of that kind, "Install an
 * extension" opens the same page, with the extensions to install (or the button to add a repo).
 */
@Composable
private fun PickSourceButton(hasSources: Boolean, onClick: () -> Unit) {
    LatestSectionButton(
        onClick = onClick,
        modifier = Modifier.padding(start = MaterialTheme.padding.medium, bottom = MaterialTheme.padding.small),
        contentPadding = PaddingValues(start = 12.dp, end = 16.dp),
    ) {
        Icon(
            imageVector = if (hasSources) Icons.Outlined.PushPin else Icons.Outlined.Extension,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = stringResource(
                if (hasSources) {
                    TLMR.strings.anitenshi_home_pick_source
                } else {
                    TLMR.strings.anitenshi_home_install_extension
                },
            ),
            modifier = Modifier.padding(start = 8.dp),
            fontWeight = FontWeight.Bold,
        )
    }
}

/**
 * AniTenshi: "Open AnimeLuna ›" under the covers of the chosen source (with more sources, the one of the gold pill).
 * A button like "Choose a source", with the language of the source next to it, small and grey (Angelo, 5 December
 * 2026: choices 32 A and 33 A; before, a line of plain text that read like a caption).
 */
@Composable
private fun OpenSourceLink(
    name: String,
    language: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = MaterialTheme.padding.medium,
                end = MaterialTheme.padding.medium,
                bottom = MaterialTheme.padding.small,
            ),
    ) {
        // A long name shrinks the button, the language stays
        LatestSectionButton(
            onClick = onClick,
            modifier = Modifier.weight(1f, fill = false),
            contentPadding = PaddingValues(start = 16.dp, end = 8.dp),
        ) {
            Text(
                text = stringResource(TLMR.strings.anitenshi_home_open_source, name),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            text = language,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}

/**
 * AniTenshi: the outlined pill of "Latest anime" / "Latest manga" ("Choose a source", "Open AnimeLuna ›"), at least
 * 44 dp high. Colored like "More" in the top bar: gold in the dark theme, night blue in the light one (gold on ivory
 * could hardly be read).
 */
@Composable
private fun LatestSectionButton(
    onClick: () -> Unit,
    modifier: Modifier,
    contentPadding: PaddingValues,
    content: @Composable RowScope.() -> Unit,
) {
    val color = MaterialTheme.colorScheme.primary
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 44.dp),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.5.dp, color),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
        contentPadding = contentPadding,
        content = content,
    )
}

@Composable
private fun <T> LatestRowCovers(
    titles: List<T>,
    card: @Composable (T) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = MaterialTheme.padding.medium, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(titles) { item -> card(item) }
    }
}

@Composable
private fun LatestCard(
    title: String,
    cover: Any,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(LatestCoverWidth)
            .combinedClickableCard(onClick = onClick, onLongClick = onClick, coverShape = RoundedCornerShape(10.dp)),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ItemCover.Book(
            data = cover,
            modifier = Modifier.width(LatestCoverWidth),
            shape = RoundedCornerShape(10.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 16.sp),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun LoadingRow() {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = MaterialTheme.padding.medium),
    ) {
        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
    }
}

private sealed interface HomeDialog {
    /** Long press on a title of a continue row. */
    data class Actions(val entry: ContinueEntry, val anime: Boolean) : HomeDialog

    /** The titles hidden from a continue row. */
    data class Hidden(val anime: Boolean) : HomeDialog

    /** AniTenshi: a title of "Seasonal anime". */
    data class Season(val media: SeasonMedia) : HomeDialog
}

/*
 * AniTenshi: what a long press on a title to continue opens, and the list of hidden titles: panels that come up
 * from the bottom (`AniTenshiSheet`).
 */

/**
 * The title and where you are, the gold button that goes on as a tap does, then "Open the page" and "Hide", with
 * where hidden titles end up.
 */
@Composable
private fun ContinueActionsSheet(
    entry: ContinueEntry,
    isAnime: Boolean,
    onResume: () -> Unit,
    onOpen: () -> Unit,
    onHide: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val remaining = entry.remaining.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    val numberLabel = entry.nextNumber?.let { number ->
        if (isAnime) {
            stringResource(TLMR.strings.anitenshi_episode_short, formatEpisodeNumber(number))
        } else {
            stringResource(TLMR.strings.anitenshi_chapter_short, formatChapterNumber(number))
        }
    }
    val remainingText = pluralStringResource(
        if (isAnime) TLMR.plurals.anitenshi_episodes_left else TLMR.plurals.anitenshi_chapters_left,
        count = remaining,
        remaining,
    )
    val buttonText = when {
        numberLabel == null && isAnime -> stringResource(TLMR.strings.anitenshi_continue_go_on_anime)
        numberLabel == null -> stringResource(TLMR.strings.anitenshi_continue_go_on_manga)
        !isAnime -> stringResource(TLMR.strings.anitenshi_continue_resume_manga, numberLabel)
        entry.progress != null -> stringResource(TLMR.strings.anitenshi_continue_resume_anime, numberLabel)
        else -> stringResource(TLMR.strings.anitenshi_continue_watch_anime, numberLabel)
    }
    AniTenshiSheet(onDismissRequest = onDismissRequest) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ItemCover.Book(
                data = entry.cover,
                modifier = Modifier.width(64.dp),
                shape = RoundedCornerShape(12.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOfNotNull(numberLabel, remainingText).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                entry.progress?.let { progress ->
                    UpdatesProgress(
                        fraction = progress,
                        text = null,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
        Button(
            onClick = onResume,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 10.dp)
                .heightIn(min = 52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.secondary,
                contentColor = colors.onSecondary,
            ),
        ) {
            Icon(
                painter = painterResource(if (isAnime) R.drawable.ic_nav_anime else R.drawable.ic_nav_manga),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = buttonText,
                modifier = Modifier.padding(start = 10.dp),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
        AniTenshiSheetRow(
            icon = Icons.Outlined.Info,
            label = stringResource(TLMR.strings.anitenshi_continue_open_entry),
            hint = null,
            onClick = onOpen,
            showArrow = true,
        )
        AniTenshiSheetRow(
            icon = Icons.Outlined.VisibilityOff,
            label = stringResource(
                if (isAnime) TLMR.strings.anitenshi_continue_hide_anime else TLMR.strings.anitenshi_continue_hide_manga,
            ),
            hint = stringResource(TLMR.strings.anitenshi_continue_hide_hint),
            onClick = onHide,
        )
    }
}

/** The titles hidden from a continue row, each with its cover and a button to show it again. */
@Composable
private fun HiddenEntriesSheet(
    title: String,
    entries: List<ContinueEntry>,
    onShow: (ContinueEntry) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    AniTenshiSheet(onDismissRequest = onDismissRequest) {
        Text(
            text = title,
            modifier = Modifier.padding(horizontal = 20.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface,
        )
        Text(
            text = stringResource(TLMR.strings.anitenshi_continue_hidden_hint),
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        // A plain scrolling column: lazy lists are not safe inside sheets that measure their content
        Column(
            modifier = Modifier
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            entries.forEach { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 72.dp)
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    ItemCover.Book(
                        data = entry.cover,
                        modifier = Modifier.width(40.dp),
                        shape = RoundedCornerShape(8.dp),
                    )
                    Text(
                        text = entry.title,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    OutlinedButton(
                        onClick = { onShow(entry) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.secondaryInk),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.secondaryInk),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(TLMR.strings.anitenshi_continue_show_again),
                            modifier = Modifier.padding(start = 8.dp),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Tap and long press on a whole card, with the ripple clipped to the card's corners.
 *
 * AniTenshi: with a remote control or a keyboard, the card in focus wears the gold halo around its cover
 * ([coverShape], at the top of the card) and grows a little (Android TV).
 */
internal fun Modifier.combinedClickableCard(
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    coverShape: Shape = RoundedCornerShape(12.dp),
): Modifier = this
    .focusHalo(shape = coverShape, coverRatio = ItemCover.Book.ratio)
    .clip(RoundedCornerShape(12.dp))
    .combinedClickable(
        interactionSource = null,
        // AniTenshi: no grey layer over the card in focus, the halo shows it
        indication = FocusHaloRipple,
        onClick = onClick,
        onLongClick = onLongClick,
    )
