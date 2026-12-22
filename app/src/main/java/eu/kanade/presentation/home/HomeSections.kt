package eu.kanade.presentation.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.goldButtonHalo
import eu.kanade.presentation.entries.components.ItemCover
import eu.kanade.presentation.theme.AniTenshiPalette
import eu.kanade.tachiyomi.ui.home.WeekDay
import kotlinx.datetime.toJavaLocalDate
import mihon.presentation.core.util.isTabletUi
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.secondaryInk
import tachiyomi.presentation.core.util.FocusHaloOnly
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/*
 * AniTenshi: the pieces of the new Home (Angelo, 4 December 2026: proposal A, choices 1–6 A): the welcome card of
 * an empty library and "This week". The card on top and "New episodes" are gone (5 December 2026: choices 19–21 A).
 * With no extension either, the welcome card gives way to the first steps (22 December 2026: choices 1A 2A 3A).
 */

/** True in the light AniTenshi theme, where the primary color is night blue (gold in the dark one). */
@Composable
internal fun isLightHome(): Boolean = MaterialTheme.colorScheme.primary == AniTenshiPalette.Navy

/** AniTenshi: the card on top of an empty Home (the welcome, the first steps): its title, then [content]. */
@Composable
private fun HomeCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(colors.surfaceContainer)
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(24.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colors.onSurface,
        )
        content()
    }
}

/** The gold button of a card on top of Home. */
@Composable
private fun HomeCardButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(22.dp)
    FocusHaloOnly {
        Button(
            onClick = onClick,
            modifier = modifier
                .heightIn(min = 44.dp)
                .goldButtonHalo(shape),
            shape = shape,
            colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.onSecondary),
            contentPadding = if (icon == null) {
                ButtonDefaults.ContentPadding
            } else {
                PaddingValues(start = 16.dp, end = 20.dp, top = 8.dp, bottom = 8.dp)
            },
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(20.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/**
 * An empty library: a welcome on top of Home, with "Find an anime" (Anime › Browse).
 *
 * @param isManga only manga extensions are installed: "Find a manga", since an anime could not be found.
 */
@Composable
internal fun WelcomeCard(
    isManga: Boolean,
    onFind: () -> Unit,
    modifier: Modifier = Modifier,
) {
    HomeCard(title = stringResource(TLMR.strings.anitenshi_home_empty_title), modifier = modifier) {
        Text(
            text = stringResource(TLMR.strings.anitenshi_home_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HomeCardButton(
            text = stringResource(
                if (isManga) {
                    TLMR.strings.anitenshi_home_empty_action_manga
                } else {
                    TLMR.strings.anitenshi_home_empty_action
                },
            ),
            onClick = onFind,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** From this width the two steps can stand side by side, where the app has the tablet look. */
private val FirstStepsWideWidth = 480.dp
private val StepNumberSize = 30.dp

/**
 * AniTenshi: the guide of a new user, in place of the welcome card (Angelo, 22 December 2026: choice 1A): add a repo,
 * then install an extension. Both steps are in sight and the second lights up once there is a repo, so only one gold
 * button shows at a time. With an extension the guide goes away by itself. On tablets and TVs the steps stand side
 * by side.
 */
@Composable
internal fun FirstStepsCard(
    hasRepo: Boolean,
    onAddRepo: () -> Unit,
    onPickExtension: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tablet = isTabletUi()
    // With a remote control or a keyboard, the selection goes from the button of the first step to the one of the
    // second: the first goes away once the repo is added, and the selection would jump to the top of Home
    val inputModeManager = LocalInputModeManager.current
    val extensionFocus = remember { FocusRequester() }
    var addRepoChosen by remember { mutableStateOf(false) }
    LaunchedEffect(hasRepo) {
        if (hasRepo && addRepoChosen && inputModeManager.inputMode == InputMode.Keyboard) {
            extensionFocus.requestFocus()
        }
        addRepoChosen = false
    }
    val repoStep: @Composable (Boolean, Modifier) -> Unit = { linked, stepModifier ->
        if (hasRepo) {
            FirstStep(
                number = 1,
                state = FirstStepState.Done,
                title = stringResource(TLMR.strings.anitenshi_first_steps_repo_done),
                linked = linked,
                modifier = stepModifier,
            )
        } else {
            FirstStep(
                number = 1,
                state = FirstStepState.Now,
                title = stringResource(TLMR.strings.anitenshi_add_repo),
                text = stringResource(TLMR.strings.anitenshi_first_steps_repo_text),
                linked = linked,
                modifier = stepModifier,
            ) {
                HomeCardButton(
                    text = stringResource(TLMR.strings.anitenshi_add_repo),
                    onClick = {
                        addRepoChosen = true
                        onAddRepo()
                    },
                    icon = Icons.Outlined.Add,
                )
            }
        }
    }
    val extensionStep: @Composable (Modifier) -> Unit = { stepModifier ->
        FirstStep(
            number = 2,
            state = if (hasRepo) FirstStepState.Now else FirstStepState.Later,
            title = stringResource(TLMR.strings.anitenshi_home_install_extension),
            text = stringResource(TLMR.strings.anitenshi_first_steps_extension_text),
            modifier = stepModifier,
            button = if (hasRepo) {
                {
                    HomeCardButton(
                        text = stringResource(TLMR.strings.anitenshi_pick_extension),
                        onClick = onPickExtension,
                        modifier = Modifier.focusRequester(extensionFocus),
                        icon = Icons.Outlined.Extension,
                    )
                }
            } else {
                null
            },
        )
    }

    HomeCard(title = stringResource(TLMR.strings.anitenshi_first_steps_title), modifier = modifier) {
        BoxWithConstraints(modifier = Modifier.padding(top = 4.dp)) {
            if (tablet && maxWidth >= FirstStepsWideWidth) {
                Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                    repoStep(false, Modifier.weight(1f))
                    extensionStep(Modifier.weight(1f))
                }
            } else {
                Column {
                    repoStep(true, Modifier)
                    extensionStep(Modifier)
                }
            }
        }
    }
}

private enum class FirstStepState { Done, Now, Later }

/**
 * A step of the guide: its number (a tick once done), what to do and why, and its button.
 *
 * @param linked a line goes down from the number to the next step.
 */
@Composable
private fun FirstStep(
    number: Int,
    state: FirstStepState,
    title: String,
    modifier: Modifier = Modifier,
    text: String? = null,
    linked: Boolean = false,
    button: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val later = colors.onSurfaceVariant.copy(alpha = 0.75f)
    Row(
        modifier = modifier.height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(StepNumberSize)
                    .then(
                        when (state) {
                            FirstStepState.Done -> Modifier.border(2.dp, colors.secondaryInk, CircleShape)

                            FirstStepState.Now -> Modifier.background(colors.secondary, CircleShape)

                            FirstStepState.Later ->
                                Modifier
                                    .background(colors.surfaceContainerHigh, CircleShape)
                                    .border(1.5.dp, colors.outline.copy(alpha = 0.6f), CircleShape)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (state == FirstStepState.Done) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        // Gold in the dark theme, night blue in the light one, where gold alone could hardly be seen
                        tint = colors.primary,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Text(
                        text = number.toString(),
                        // As large as its circle, whatever the size of the system font
                        fontSize = with(LocalDensity.current) { 15.dp.toSp() },
                        lineHeight = with(LocalDensity.current) { 20.dp.toSp() },
                        fontWeight = FontWeight.Bold,
                        color = if (state == FirstStepState.Now) colors.onSecondary else later,
                    )
                }
            }
            if (linked) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .weight(1f)
                        .background(colors.outlineVariant),
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(top = 4.dp, bottom = if (linked) 18.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, lineHeight = 22.sp),
                fontWeight = if (state == FirstStepState.Done) FontWeight.Medium else FontWeight.Bold,
                color = when (state) {
                    FirstStepState.Done -> colors.onSurfaceVariant
                    FirstStepState.Now -> colors.onSurface
                    FirstStepState.Later -> later
                },
            )
            if (text != null) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (state == FirstStepState.Later) later else colors.onSurfaceVariant,
                )
            }
            if (button != null) {
                Box(modifier = Modifier.padding(top = 10.dp)) {
                    button()
                }
            }
        }
    }
}

/**
 * "This week" (choice 4 A): the library's next 7 days, today in gold, up to two covers a day and "+N" for the
 * rest. A tap on a day opens "Upcoming" on that day. A week with nothing airing keeps its empty days and says so.
 */
@Composable
internal fun WeekSection(
    week: List<WeekDay>,
    onClickUpcoming: () -> Unit,
    onClickDay: (WeekDay) -> Unit,
) {
    SectionTitle(
        text = stringResource(TLMR.strings.anitenshi_home_this_week),
        action = stringResource(MR.strings.label_upcoming),
        onClickAction = onClickUpcoming,
    )
    val colors = MaterialTheme.colorScheme
    val light = isLightHome()
    val locale = Locale.getDefault()
    val longDay = remember(locale) { DateTimeFormatter.ofPattern("EEEE d", locale) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        week.forEachIndexed { index, day ->
            val isToday = index == 0
            val date = day.date.toJavaLocalDate()
            val accent = if (isToday) AniTenshiPalette.Gold else colors.onSurfaceVariant
            val dayDescription = pluralStringResource(
                TLMR.plurals.anitenshi_home_week_day,
                count = day.count,
                longDay.format(date).replaceFirstChar { it.titlecase(locale) },
                day.count,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        when {
                            !isToday -> colors.surfaceContainer
                            light -> AniTenshiPalette.Navy
                            else -> Color(0xFF352C72)
                        },
                    )
                    .then(
                        if (isToday) {
                            Modifier.border(1.5.dp, AniTenshiPalette.Gold, RoundedCornerShape(14.dp))
                        } else {
                            Modifier
                        },
                    )
                    .clickable { onClickDay(day) }
                    .clearAndSetSemantics {
                        contentDescription = dayDescription
                        role = Role.Button
                    }
                    .padding(top = 6.dp, bottom = 8.dp, start = 4.dp, end = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).trimEnd('.')
                        .replaceFirstChar { it.titlecase(locale) },
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    maxLines = 1,
                )
                Text(
                    text = date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isToday) AniTenshiPalette.Gold else colors.onSurface,
                    maxLines = 1,
                )
                if (day.covers.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .padding(top = 14.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(colors.outlineVariant),
                    )
                } else {
                    day.covers.forEach { cover ->
                        ItemCover.Book(
                            data = cover,
                            modifier = Modifier.fillMaxWidth(0.82f),
                            shape = RoundedCornerShape(6.dp),
                        )
                    }
                    val more = day.count - day.covers.size
                    if (more > 0) {
                        Text(
                            text = stringResource(TLMR.strings.anitenshi_home_week_more, more),
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
    if (week.all { it.count == 0 }) {
        SectionHint(stringResource(TLMR.strings.anitenshi_home_week_empty))
    }
}
