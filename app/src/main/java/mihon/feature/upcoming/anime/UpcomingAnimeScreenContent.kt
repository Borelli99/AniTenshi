package mihon.feature.upcoming.anime

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.airing.airingDayTitle
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.updates.UpdatesCardRow
import eu.kanade.presentation.updates.UpdatesColumnItem
import eu.kanade.presentation.updates.UpdatesRowPlace
import eu.kanade.tachiyomi.core.common.Constants
import eu.kanade.tachiyomi.data.airing.AiringEntry
import eu.kanade.tachiyomi.data.season.SeasonMedia
import eu.kanade.tachiyomi.data.season.SeasonProblem
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate
import mihon.core.navigation.LocalNavigator
import mihon.feature.upcoming.anime.components.SeasonUpcomingItem
import mihon.feature.upcoming.anime.components.UpcomingItem
import mihon.feature.upcoming.components.calendar.Calendar
import mihon.presentation.core.util.isTabletUi
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.components.FastScrollLazyColumn
import tachiyomi.presentation.core.components.TwoPanelBox
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.active
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import tachiyomi.presentation.core.theme.secondaryInk

/**
 * AniTenshi: the calendar with the real air dates (AniList) of the library: on phones a strip of the next seven days
 * (the whole month folds out from its title), then one card per day; on tablets the month on the left and the days on
 * the right. With the seasonal anime turned on, each day also has a card of the anime airing that aren't in the library
 * (AniList, choices 22–28 A).
 */
@Composable
fun UpcomingAnimeScreenContent(
    state: UpcomingAnimeViewModel.State,
    releaseCheck: Boolean,
    showEstimates: Boolean,
    setSelectedYearMonth: (YearMonth) -> Unit,
    onClickUpcoming: (anime: Anime) -> Unit,
    onWatch: (entry: AiringEntry) -> Unit,
    onClickFilter: () -> Unit,
    hasActiveFilters: Boolean,
    modifier: Modifier = Modifier,
    // AniTenshi: a day to start on (epoch day), from "This week" in Home
    initialDay: Long? = null,
    // AniTenshi: a seasonal anime opens its panel; a day shows all its seasonal anime or a few; retry AniList
    onClickSeason: (SeasonMedia) -> Unit = {},
    onToggleSeasonDay: (LocalDate) -> Unit = {},
    onRetrySeason: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val onClickDay: (LocalDate, Int) -> Unit = { date, offset ->
        state.headerIndexes[date]?.let {
            scope.launch {
                listState.animateScrollToItem(it + offset)
            }
        }
    }
    val isTablet = isTabletUi()
    // AniTenshi: once the days are loaded, the list goes to the day tapped in Home (if it has episodes)
    var initialDayShown by rememberSaveable { mutableStateOf(initialDay == null) }
    LaunchedEffect(state.headerIndexes) {
        if (initialDayShown || initialDay == null || state.headerIndexes.isEmpty()) return@LaunchedEffect
        initialDayShown = true
        val date = java.time.LocalDate.ofEpochDay(initialDay).toKotlinLocalDate()
        state.headerIndexes[date]?.let { listState.scrollToItem(it + if (isTablet) 0 else LEADING_ITEMS) }
    }
    Scaffold(
        topBar = {
            UpcomingToolbar(
                hasFilters = hasActiveFilters,
                onClickFilter = onClickFilter,
            )
        },
        modifier = modifier,
    ) { paddingValues ->
        if (isTabletUi()) {
            UpcomingAnimeScreenLargeImpl(
                listState = listState,
                state = state,
                releaseCheck = releaseCheck,
                showEstimates = showEstimates,
                paddingValues = paddingValues,
                setSelectedYearMonth = setSelectedYearMonth,
                onClickDay = { onClickDay(it, 0) },
                onClickUpcoming = onClickUpcoming,
                onWatch = onWatch,
                onClickSeason = onClickSeason,
                onToggleSeasonDay = onToggleSeasonDay,
                onRetrySeason = onRetrySeason,
            )
        } else {
            UpcomingAnimeScreenSmallImpl(
                listState = listState,
                state = state,
                releaseCheck = releaseCheck,
                showEstimates = showEstimates,
                paddingValues = paddingValues,
                setSelectedYearMonth = setSelectedYearMonth,
                onClickDay = { onClickDay(it, LEADING_ITEMS) },
                onClickToday = { scope.launch { listState.animateScrollToItem(0) } },
                onClickUpcoming = onClickUpcoming,
                onWatch = onWatch,
                onClickSeason = onClickSeason,
                onToggleSeasonDay = onToggleSeasonDay,
                onRetrySeason = onRetrySeason,
            )
        }
    }
}

// The week header and the strip (or the month) come before the days in the phone list
private const val LEADING_ITEMS = 2

@Composable
private fun UpcomingToolbar(
    hasFilters: Boolean,
    onClickFilter: () -> Unit,
) {
    val navigator = LocalNavigator.current
    val uriHandler = LocalUriHandler.current

    AppBar(
        title = stringResource(MR.strings.label_upcoming),
        navigateUp = navigator::pop,
        actions = {
            AppBarActions(
                listOf(
                    AppBar.Action(
                        title = stringResource(MR.strings.action_filter),
                        icon = Icons.Outlined.FilterList,
                        iconTint = if (hasFilters) MaterialTheme.colorScheme.active else LocalContentColor.current,
                        onClick = onClickFilter,
                    ),
                    AppBar.Action(
                        title = stringResource(MR.strings.upcoming_guide),
                        icon = Icons.AutoMirrored.Outlined.HelpOutline,
                        onClick = { uriHandler.openUri(Constants.URL_HELP_UPCOMING) },
                    ),
                ),
            )
        },
    )
}

/** A day of the list: its name in gold ("Today · Monday 30") and how many episodes (none said for 0). */
@Composable
private fun DateHeading(
    date: LocalDate,
    animeCount: Int,
) {
    UpdatesColumnItem {
        Row(
            modifier = Modifier
                .padding(start = 12.dp, end = 12.dp, top = 18.dp, bottom = 8.dp)
                .semantics(mergeDescendants = true) { heading() },
        ) {
            Text(
                text = airingDayTitle(date),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.secondaryInk,
            )
            if (animeCount > 0) {
                Text(
                    text = " · " +
                        pluralStringResource(TLMR.plurals.anitenshi_upcoming_episodes, animeCount, animeCount),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * The days and their episodes, each day in one card (and its seasonal anime in a second one), then the line on where
 * the times come from.
 */
/**
 * AniTenshi: where each row sits in its card: a day's library episodes are one card, its seasonal anime another
 * (from their title down). Null for the day headers.
 */
private fun upcomingRowPlaces(items: List<UpcomingAnimeUIModel>): List<UpdatesRowPlace?> {
    return items.mapIndexed { index, item ->
        if (item is UpcomingAnimeUIModel.Header) return@mapIndexed null
        val previous = items.getOrNull(index - 1)
        val next = items.getOrNull(index + 1)
        UpdatesRowPlace(
            isFirst = previous == null || previous is UpcomingAnimeUIModel.Header ||
                item is UpcomingAnimeUIModel.SeasonHeader,
            isLast = next == null || next is UpcomingAnimeUIModel.Header || next is UpcomingAnimeUIModel.SeasonHeader,
        )
    }
}

/** AniTenshi: the title of a day's seasonal anime: "Seasonal anime · 27". */
@Composable
private fun SeasonHeading(count: Int) {
    Row(
        modifier = Modifier
            .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 2.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Text(
            text = stringResource(TLMR.strings.anitenshi_home_season),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = " · $count",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** AniTenshi: "Show 2 more" under the most followed seasonal anime of a day, or "Show less" once opened. */
@Composable
private fun SeasonMoreRow(hidden: Int, expanded: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .heightIn(min = 44.dp)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = if (expanded) {
                stringResource(TLMR.strings.anitenshi_upcoming_season_less)
            } else {
                pluralStringResource(TLMR.plurals.anitenshi_upcoming_season_more, hidden, hidden)
            },
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.secondaryInk,
        )
        Icon(
            imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
            contentDescription = null,
            tint = colors.secondaryInk,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * AniTenshi: the seasonal anime can't be updated (offline, or AniList not answering): the saved ones are shown with
 * the time they came, or none are saved (choice 28 A). "Retry" asks AniList again.
 */
@Composable
private fun SeasonNoticeLine(notice: SeasonNotice, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val offline = notice.problem == SeasonProblem.NO_NETWORK
    val text = when {
        notice.fetchedAt != null -> stringResource(
            if (offline) {
                TLMR.strings.anitenshi_upcoming_season_offline
            } else {
                TLMR.strings.anitenshi_upcoming_season_error
            },
            fetchedText(notice.fetchedAt),
        )
        offline -> stringResource(TLMR.strings.anitenshi_home_season_no_network)
        else -> stringResource(TLMR.strings.anitenshi_home_season_error)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceContainer, RoundedCornerShape(14.dp))
            .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = if (offline) Icons.Outlined.WifiOff else Icons.Outlined.ErrorOutline,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurface,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 6.dp),
        )
        TextButton(onClick = onRetry) {
            Text(text = stringResource(MR.strings.action_retry), fontWeight = FontWeight.Bold)
        }
    }
}

/** AniTenshi: the time the saved seasonal anime came ("14:10"), with the day when it wasn't today. */
private fun fetchedText(fetchedAt: Long): String {
    val zone = ZoneId.systemDefault()
    val at = Instant.ofEpochMilli(fetchedAt).atZone(zone)
    val formatter = if (at.toLocalDate() == java.time.LocalDate.now(zone)) {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    } else {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
    }
    return formatter.withLocale(Locale.getDefault()).format(at)
}

private fun LazyListScope.upcomingDays(
    items: List<UpcomingAnimeUIModel>,
    releaseCheck: Boolean,
    showEstimates: Boolean,
    onClickUpcoming: (anime: Anime) -> Unit,
    onWatch: (entry: AiringEntry) -> Unit,
    onClickSeason: (SeasonMedia) -> Unit,
    onToggleSeasonDay: (LocalDate) -> Unit,
) {
    if (items.isEmpty()) {
        item(key = "upcoming-empty") {
            UpdatesColumnItem {
                Text(
                    text = stringResource(TLMR.strings.anitenshi_upcoming_empty),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 24.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // AniTenshi: it can be empty because the guessed days are off
        if (!showEstimates) upcomingHint(showEstimates = false)
        return
    }
    val places = upcomingRowPlaces(items)
    itemsIndexed(
        items = items,
        key = { _, it ->
            when (it) {
                is UpcomingAnimeUIModel.Header -> "upcoming-day-${it.date}"
                is UpcomingAnimeUIModel.Item -> "upcoming-${it.entry.anime.id}-${it.entry.airingAt}"
                is UpcomingAnimeUIModel.SeasonHeader -> "upcoming-season-${it.date}"
                is UpcomingAnimeUIModel.SeasonItem -> "upcoming-season-${it.airing.media.id}-${it.airing.episode}"
                is UpcomingAnimeUIModel.SeasonMore -> "upcoming-season-more-${it.date}"
            }
        },
        contentType = { _, it ->
            when (it) {
                is UpcomingAnimeUIModel.Header -> "header"
                is UpcomingAnimeUIModel.Item -> "item"
                is UpcomingAnimeUIModel.SeasonHeader -> "season-header"
                is UpcomingAnimeUIModel.SeasonItem -> "season-item"
                is UpcomingAnimeUIModel.SeasonMore -> "season-more"
            }
        },
    ) { index, item ->
        when (item) {
            is UpcomingAnimeUIModel.Item -> {
                val place = places[index] ?: return@itemsIndexed
                UpdatesCardRow(place = place) {
                    UpcomingItem(
                        entry = item.entry,
                        releaseCheck = releaseCheck,
                        onClick = { onClickUpcoming(item.entry.anime) },
                        onWatch = { onWatch(item.entry) },
                    )
                }
            }

            is UpcomingAnimeUIModel.Header -> {
                DateHeading(
                    date = item.date,
                    animeCount = item.animeCount,
                )
            }

            is UpcomingAnimeUIModel.SeasonHeader -> {
                val place = places[index] ?: return@itemsIndexed
                // A gap from the library's card above, when the day has one
                val afterLibrary = items.getOrNull(index - 1) !is UpcomingAnimeUIModel.Header
                UpdatesCardRow(
                    place = place,
                    modifier = if (afterLibrary) Modifier.padding(top = 8.dp) else Modifier,
                ) {
                    SeasonHeading(count = item.count)
                }
            }

            is UpcomingAnimeUIModel.SeasonItem -> {
                val place = places[index] ?: return@itemsIndexed
                UpdatesCardRow(place = place) {
                    SeasonUpcomingItem(
                        airing = item.airing,
                        onClick = { onClickSeason(item.airing.media) },
                    )
                }
            }

            is UpcomingAnimeUIModel.SeasonMore -> {
                val place = places[index] ?: return@itemsIndexed
                UpdatesCardRow(place = place) {
                    SeasonMoreRow(
                        hidden = item.hidden,
                        expanded = item.expanded,
                        onClick = { onToggleSeasonDay(item.date) },
                    )
                }
            }
        }
    }
    upcomingHint(showEstimates)
}

/** AniTenshi: where the times come from, and what "about" means or that the guessed days are off. */
private fun LazyListScope.upcomingHint(showEstimates: Boolean) {
    item(key = "upcoming-hint") {
        UpdatesColumnItem {
            Text(
                text = stringResource(
                    if (showEstimates) {
                        TLMR.strings.anitenshi_upcoming_hint
                    } else {
                        TLMR.strings.anitenshi_upcoming_hint_no_estimates
                    },
                ),
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 24.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun UpcomingAnimeScreenSmallImpl(
    listState: LazyListState,
    state: UpcomingAnimeViewModel.State,
    releaseCheck: Boolean,
    showEstimates: Boolean,
    paddingValues: PaddingValues,
    setSelectedYearMonth: (YearMonth) -> Unit,
    onClickDay: (LocalDate) -> Unit,
    onClickToday: () -> Unit,
    onClickUpcoming: (anime: Anime) -> Unit,
    onWatch: (entry: AiringEntry) -> Unit,
    onClickSeason: (SeasonMedia) -> Unit,
    onToggleSeasonDay: (LocalDate) -> Unit,
    onRetrySeason: () -> Unit,
) {
    var showMonth by rememberSaveable { mutableStateOf(false) }
    val week = remember {
        val today = java.time.LocalDate.now()
        (0L until 7L).map { today.plusDays(it).toKotlinLocalDate() }
    }
    FastScrollLazyColumn(
        contentPadding = paddingValues,
        state = listState,
    ) {
        item(key = "upcoming-week-header") {
            WeekHeader(
                week = week,
                showMonth = showMonth,
                onToggleMonth = { showMonth = !showMonth },
                onClickToday = {
                    showMonth = false
                    onClickToday()
                },
            )
        }
        item(key = "upcoming-calendar") {
            Column {
                if (showMonth) {
                    Calendar(
                        selectedYearMonth = state.selectedYearMonth,
                        events = state.events,
                        setSelectedYearMonth = setSelectedYearMonth,
                        onClickDay = onClickDay,
                    )
                } else {
                    WeekStrip(week = week, dots = state.dots, onClickDay = onClickDay)
                }
                HorizontalDivider(modifier = Modifier.padding(top = 8.dp))
                // AniTenshi: in the same item as the strip, so the days keep their place in the list
                state.seasonNotice?.let {
                    SeasonNoticeLine(
                        notice = it,
                        onRetry = onRetrySeason,
                        modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp),
                    )
                }
            }
        }
        upcomingDays(
            items = state.items,
            releaseCheck = releaseCheck,
            showEstimates = showEstimates,
            onClickUpcoming = onClickUpcoming,
            onWatch = onWatch,
            onClickSeason = onClickSeason,
            onToggleSeasonDay = onToggleSeasonDay,
        )
    }
}

/** The months of the strip ("November – December 2026"), which folds the whole month out, and "Today". */
@Composable
private fun WeekHeader(
    week: List<LocalDate>,
    showMonth: Boolean,
    onToggleMonth: () -> Unit,
    onClickToday: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onToggleMonth)
                .heightIn(min = 44.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = monthsOf(week),
                style = MaterialTheme.typography.titleMedium,
            )
            Icon(
                imageVector = if (showMonth) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = stringResource(
                    if (showMonth) TLMR.strings.anitenshi_upcoming_show_week else TLMR.strings.anitenshi_upcoming_show_month,
                ),
                tint = colors.onSurfaceVariant,
            )
        }
        OutlinedButton(
            onClick = onClickToday,
            shape = CircleShape,
            border = BorderStroke(1.dp, colors.outline),
        ) {
            Text(
                text = stringResource(TLMR.strings.anitenshi_upcoming_today),
                color = colors.secondaryInk,
            )
        }
    }
}

/** The next seven days, today in gold; gold dots for episodes with an AniList date, rings for guessed ones. */
@Composable
private fun WeekStrip(
    week: List<LocalDate>,
    dots: Map<LocalDate, UpcomingDayDots>,
    onClickDay: (LocalDate) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val weekdayFormat = remember { DateTimeFormatter.ofPattern("EEE", Locale.getDefault()) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        week.forEachIndexed { index, day ->
            val isToday = index == 0
            val dayDots = dots[day]
            val foreground = if (isToday) colors.onSecondary else colors.onSurface
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isToday) colors.secondary else colors.surfaceContainer)
                    .clickable { onClickDay(day) }
                    .padding(top = 8.dp, bottom = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = weekdayFormat.format(day.toJavaLocalDate()).trimEnd('.'),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isToday) colors.onSecondary else colors.onSurfaceVariant,
                    maxLines = 1,
                )
                Text(
                    text = day.toJavaLocalDate().dayOfMonth.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                    color = foreground,
                )
                DayDots(
                    dots = dayDots,
                    filled = if (isToday) colors.onSecondary else colors.secondaryInk,
                    ring = if (isToday) colors.onSecondary else colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DayDots(dots: UpcomingDayDots?, filled: Color, ring: Color) {
    val real = (dots?.real ?: 0).coerceAtMost(MAX_DOTS)
    val estimated = (dots?.estimated ?: 0).coerceAtMost(MAX_DOTS - real)
    Row(
        modifier = Modifier.height(6.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        repeat(real) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(filled),
            )
        }
        repeat(estimated) {
            Surface(
                modifier = Modifier.size(6.dp),
                shape = CircleShape,
                color = Color.Transparent,
                border = BorderStroke(1.5.dp, ring),
            ) {}
        }
    }
}

private const val MAX_DOTS = 3

/** "December 2026", or "November – December 2026" when the week spans two months. */
private fun monthsOf(week: List<LocalDate>): String {
    val locale = Locale.getDefault()
    val first = week.first().toJavaLocalDate()
    val last = week.last().toJavaLocalDate()
    val monthYear = DateTimeFormatter.ofPattern("LLLL yyyy", locale)
    val text = when {
        first.month == last.month -> monthYear.format(first)
        first.year == last.year -> DateTimeFormatter.ofPattern("LLLL", locale).format(first) + " – " +
            monthYear.format(last)
        else -> monthYear.format(first) + " – " + monthYear.format(last)
    }
    return text.replaceFirstChar { it.titlecase(locale) }
}

@Composable
private fun UpcomingAnimeScreenLargeImpl(
    listState: LazyListState,
    state: UpcomingAnimeViewModel.State,
    releaseCheck: Boolean,
    showEstimates: Boolean,
    paddingValues: PaddingValues,
    setSelectedYearMonth: (YearMonth) -> Unit,
    onClickDay: (LocalDate) -> Unit,
    onClickUpcoming: (anime: Anime) -> Unit,
    onWatch: (entry: AiringEntry) -> Unit,
    onClickSeason: (SeasonMedia) -> Unit,
    onToggleSeasonDay: (LocalDate) -> Unit,
    onRetrySeason: () -> Unit,
) {
    TwoPanelBox(
        modifier = Modifier.padding(paddingValues),
        startContent = {
            Column {
                Surface(
                    modifier = Modifier.padding(16.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Calendar(
                        selectedYearMonth = state.selectedYearMonth,
                        events = state.events,
                        setSelectedYearMonth = setSelectedYearMonth,
                        onClickDay = onClickDay,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
                // AniTenshi: under the month, so the list on the right keeps its places
                state.seasonNotice?.let {
                    SeasonNoticeLine(
                        notice = it,
                        onRetry = onRetrySeason,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        },
        endContent = {
            FastScrollLazyColumn(state = listState) {
                upcomingDays(
                    items = state.items,
                    releaseCheck = releaseCheck,
                    showEstimates = showEstimates,
                    onClickUpcoming = onClickUpcoming,
                    onWatch = onWatch,
                    onClickSeason = onClickSeason,
                    onToggleSeasonDay = onToggleSeasonDay,
                )
            }
        },
    )
}
