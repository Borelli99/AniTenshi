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
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import eu.kanade.presentation.updates.updatesRowPlaces
import eu.kanade.tachiyomi.core.common.Constants
import eu.kanade.tachiyomi.data.airing.AiringEntry
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate
import mihon.core.navigation.LocalNavigator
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
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * AniTenshi: the calendar with the real air dates (AniList) of the library: on phones a strip of the next seven days
 * (the whole month folds out from its title), then one card per day; on tablets the month on the left and the days on
 * the right.
 */
@Composable
fun UpcomingAnimeScreenContent(
    state: UpcomingAnimeViewModel.State,
    releaseCheck: Boolean,
    setSelectedYearMonth: (YearMonth) -> Unit,
    onClickUpcoming: (anime: Anime) -> Unit,
    onWatch: (entry: AiringEntry) -> Unit,
    onClickFilter: () -> Unit,
    hasActiveFilters: Boolean,
    modifier: Modifier = Modifier,
    // AniTenshi: a day to start on (epoch day), from "This week" in Home
    initialDay: Long? = null,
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
                paddingValues = paddingValues,
                setSelectedYearMonth = setSelectedYearMonth,
                onClickDay = { onClickDay(it, 0) },
                onClickUpcoming = onClickUpcoming,
                onWatch = onWatch,
            )
        } else {
            UpcomingAnimeScreenSmallImpl(
                listState = listState,
                state = state,
                releaseCheck = releaseCheck,
                paddingValues = paddingValues,
                setSelectedYearMonth = setSelectedYearMonth,
                onClickDay = { onClickDay(it, LEADING_ITEMS) },
                onClickToday = { scope.launch { listState.animateScrollToItem(0) } },
                onClickUpcoming = onClickUpcoming,
                onWatch = onWatch,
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

/** A day of the list: its name in gold ("Today · Monday 30") and how many episodes. */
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
                color = MaterialTheme.colorScheme.secondary,
            )
            Text(
                text = " · " + pluralStringResource(TLMR.plurals.anitenshi_upcoming_episodes, animeCount, animeCount),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The days and their episodes, each day in one card, then the line on where the times come from. */
private fun LazyListScope.upcomingDays(
    items: List<UpcomingAnimeUIModel>,
    releaseCheck: Boolean,
    onClickUpcoming: (anime: Anime) -> Unit,
    onWatch: (entry: AiringEntry) -> Unit,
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
        return
    }
    val places = updatesRowPlaces(items) { it is UpcomingAnimeUIModel.Header }
    itemsIndexed(
        items = items,
        key = { _, it ->
            when (it) {
                is UpcomingAnimeUIModel.Header -> "upcoming-day-${it.date}"
                is UpcomingAnimeUIModel.Item -> "upcoming-${it.entry.anime.id}-${it.entry.airingAt}"
            }
        },
        contentType = { _, it ->
            when (it) {
                is UpcomingAnimeUIModel.Header -> "header"
                is UpcomingAnimeUIModel.Item -> "item"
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
        }
    }
    item(key = "upcoming-hint") {
        UpdatesColumnItem {
            Text(
                text = stringResource(TLMR.strings.anitenshi_upcoming_hint),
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
    paddingValues: PaddingValues,
    setSelectedYearMonth: (YearMonth) -> Unit,
    onClickDay: (LocalDate) -> Unit,
    onClickToday: () -> Unit,
    onClickUpcoming: (anime: Anime) -> Unit,
    onWatch: (entry: AiringEntry) -> Unit,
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
            }
        }
        upcomingDays(
            items = state.items,
            releaseCheck = releaseCheck,
            onClickUpcoming = onClickUpcoming,
            onWatch = onWatch,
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
                color = colors.secondary,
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
                    filled = if (isToday) colors.onSecondary else colors.secondary,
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
    paddingValues: PaddingValues,
    setSelectedYearMonth: (YearMonth) -> Unit,
    onClickDay: (LocalDate) -> Unit,
    onClickUpcoming: (anime: Anime) -> Unit,
    onWatch: (entry: AiringEntry) -> Unit,
) {
    TwoPanelBox(
        modifier = Modifier.padding(paddingValues),
        startContent = {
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
        },
        endContent = {
            FastScrollLazyColumn(state = listState) {
                upcomingDays(
                    items = state.items,
                    releaseCheck = releaseCheck,
                    onClickUpcoming = onClickUpcoming,
                    onWatch = onWatch,
                )
            }
        },
    )
}
