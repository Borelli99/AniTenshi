package eu.kanade.presentation.more.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import eu.kanade.domain.connections.service.ConnectionsPreferences
import eu.kanade.presentation.more.settings.widget.ConnectionsPreferenceWidget
import eu.kanade.presentation.more.settings.widget.EditTextPreferenceWidget
import eu.kanade.presentation.more.settings.widget.InfoWidget
import eu.kanade.presentation.more.settings.widget.ListPreferenceWidget
import eu.kanade.presentation.more.settings.widget.MultiSelectListPreferenceWidget
import eu.kanade.presentation.more.settings.widget.PrefsHorizontalPadding
import eu.kanade.presentation.more.settings.widget.PrefsVerticalPadding
import eu.kanade.presentation.more.settings.widget.SwitchPreferenceWidget
import eu.kanade.presentation.more.settings.widget.TextPreferenceWidget
import eu.kanade.presentation.more.settings.widget.TitleFontSize
import eu.kanade.presentation.more.settings.widget.TrackingPreferenceWidget
import eu.kanade.tachiyomi.data.track.RefreshResult
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import mihon.app.di.appGraph
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.BaseSliderItem
import tachiyomi.presentation.core.util.collectAsState

val LocalPreferenceHighlighted = compositionLocalOf(structuralEqualityPolicy()) { false }
val LocalPreferenceMinHeight = compositionLocalOf(structuralEqualityPolicy()) { 56.dp }

// AniTenshi: the subtitle a list setting has when nothing else is asked for: its text is the choice made
// and nothing more, so it can be shown as a value. A subtitle written by hand is a description.
private const val ValueOnlySubtitle = "%s"

// AniTenshi: the style of the title of a setting; null is the usual one (the app's title font at [TitleFontSize]).
// The settings pages set it to the style used on the first page of the settings.
val LocalPreferenceTitleStyle = compositionLocalOf<TextStyle?> { null }

@Composable
fun StatusWrapper(
    item: Preference.PreferenceItem<*>,
    highlightKey: String?,
    content: @Composable () -> Unit,
) {
    // AniTenshi: isShown, so that a switch that can't be used now but says why stays in sight
    val visible = item.isShown
    val highlighted = item.title == highlightKey
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        content = {
            CompositionLocalProvider(
                LocalPreferenceHighlighted provides highlighted,
                content = content,
            )
        },
    )
}

@Composable
internal fun PreferenceItem(
    item: Preference.PreferenceItem<*>,
    highlightKey: String?,
) {
    val scope = rememberCoroutineScope()
    StatusWrapper(
        item = item,
        highlightKey = highlightKey,
    ) {
        when (item) {
            is Preference.PreferenceItem.SwitchPreference -> {
                val value by item.preference.collectAsState()
                // AniTenshi: shown while not enabled only when it says why (see isShown): grayed out, reason below
                val reason = item.disabledReason.takeUnless { item.enabled }
                Column {
                    SwitchPreferenceWidget(
                        title = item.title,
                        subtitle = item.subtitle,
                        icon = item.icon,
                        checked = value,
                        enabled = item.enabled,
                        onCheckedChanged = { newValue ->
                            scope.launch {
                                if (item.onValueChanged(newValue)) {
                                    item.preference.set(newValue)
                                }
                            }
                        },
                    )
                    if (reason != null) {
                        DisabledReason(reason)
                    }
                }
            }

            is Preference.PreferenceItem.SliderPreference -> {
                BaseSliderItem(
                    label = item.title,
                    value = item.value,
                    valueRange = item.valueRange,
                    valueText = item.subtitle.takeUnless { it.isNullOrEmpty() } ?: item.value.toString(),
                    steps = item.steps,
                    labelStyle = LocalPreferenceTitleStyle.current
                        ?: MaterialTheme.typography.titleLarge.copy(fontSize = TitleFontSize),
                    // AniTenshi: what the slider changes, under its title
                    summary = item.summary,
                    onChange = {
                        scope.launch {
                            item.onValueChanged(it)
                        }
                    },
                    modifier = Modifier.padding(
                        horizontal = PrefsHorizontalPadding,
                        vertical = PrefsVerticalPadding,
                    ),
                )
            }

            is Preference.PreferenceItem.ListPreference<*> -> {
                val value by item.preference.collectAsState()
                ListPreferenceWidget(
                    value = value,
                    title = item.title,
                    subtitle = item.internalSubtitleProvider(value, item.entries),
                    subtitleIsValue = item.subtitle == ValueOnlySubtitle,
                    icon = item.icon,
                    entries = item.entries,
                    onValueChange = { newValue ->
                        scope.launch {
                            if (item.internalOnValueChanged(newValue!!)) {
                                item.internalSet(newValue)
                            }
                        }
                    },
                )
            }

            is Preference.PreferenceItem.BasicListPreference -> {
                ListPreferenceWidget(
                    value = item.value,
                    title = item.title,
                    subtitle = item.subtitleProvider(item.value, item.entries),
                    subtitleIsValue = item.subtitle == ValueOnlySubtitle,
                    icon = item.icon,
                    entries = item.entries,
                    onValueChange = { scope.launch { item.onValueChanged(it) } },
                )
            }

            is Preference.PreferenceItem.MultiSelectListPreference<*> -> {
                val values by item.preference.collectAsState()
                MultiSelectListPreferenceWidget(
                    values = values,
                    title = item.title,
                    subtitle = item.internalSubtitleProvider(values, item.entries),
                    subtitleIsValue = item.subtitle == ValueOnlySubtitle,
                    icon = item.icon,
                    entries = item.entries,
                    onValuesChange = { newValues ->
                        scope.launch {
                            if (item.internalOnValueChanged(newValues)) {
                                item.internalSet(newValues)
                            }
                        }
                    },
                )
            }

            is Preference.PreferenceItem.TextPreference -> {
                // AniTenshi: shown while not enabled only when it says why (see isShown): grayed out, reason below
                val reason = item.disabledReason.takeUnless { item.enabled }
                Column {
                    TextPreferenceWidget(
                        title = item.title,
                        subtitle = item.subtitle,
                        subtitleColor = item.subtitleColor,
                        icon = item.icon,
                        widget = item.widget,
                        enabled = item.enabled,
                        onPreferenceClick = item.onClick,
                        value = item.value,
                    )
                    if (reason != null) {
                        DisabledReason(reason)
                    }
                }
            }

            is Preference.PreferenceItem.EditTextPreference -> {
                val values by item.preference.collectAsState()
                EditTextPreferenceWidget(
                    title = item.title,
                    subtitle = item.subtitle,
                    icon = item.icon,
                    value = values,
                    onConfirm = {
                        val accepted = item.onValueChanged(it)
                        if (accepted) item.preference.set(it)
                        accepted
                    },
                )
            }

            is Preference.PreferenceItem.MultiLineEditTextPreference -> {
                val values by item.preference.collectAsState()
                EditTextPreferenceWidget(
                    title = item.title,
                    subtitle = item.subtitle,
                    icon = item.icon,
                    value = values,
                    onConfirm = {
                        val accepted = item.onValueChanged(it)
                        if (accepted) item.preference.set(it)
                        accepted
                    },
                    singleLine = false,
                    canBeBlank = item.canBeBlank,
                )
            }

            is Preference.PreferenceItem.MPVConfPreference -> {
                val values by item.preference.collectAsState()
                EditTextPreferenceWidget(
                    title = item.title,
                    subtitle = item.subtitle,
                    icon = item.icon,
                    value = values,
                    onConfirm = {
                        val accepted = item.onValueChanged(it)
                        if (accepted) item.preference.set(it)
                        accepted
                    },
                    singleLine = false,
                    canBeBlank = item.canBeBlank,
                    formatSubtitle = false,
                )
            }

            is Preference.PreferenceItem.EditTextInfoPreference -> {
                val values by item.preference.collectAsState()
                EditTextPreferenceWidget(
                    title = item.title,
                    subtitle = item.subtitle,
                    dialogSubtitle = item.dialogSubtitle,
                    icon = item.icon,
                    value = values,
                    onConfirm = {
                        val accepted = item.onValueChanged(it)
                        if (accepted) item.preference.set(it)
                        accepted
                    },
                    singleLine = true,
                    canBeBlank = true,
                    validate = item.validate,
                    errorMessage = item.errorMessage,
                    keyboardOptions = item.keyboardOptions,
                )
            }

            is Preference.PreferenceItem.TrackerPreference -> {
                val context = LocalContext.current
                LaunchedEffect(item.tracker) {
                    item.tracker.refreshResultFlow.collect {
                        when (it) {
                            RefreshResult.Success -> context.toast(
                                context.stringResource(MR.strings.refresh_tracker_success, item.tracker.name),
                            )

                            is RefreshResult.Error -> context.toast(
                                context.stringResource(MR.strings.refresh_tracker_error, item.tracker.name, it.msg),
                            )
                        }
                    }
                }
                val isLoggedIn by item.tracker.let { tracker ->
                    tracker.isLoggedInFlow.collectAsState(tracker.isLoggedIn)
                }
                val isRefreshing by item.tracker.isRefreshingFlow.collectAsState()
                TrackingPreferenceWidget(
                    tracker = item.tracker,
                    isLoggedIn = isLoggedIn,
                    isRefreshing = isRefreshing,
                    onClick = { if (isLoggedIn) item.logout() else item.login() },
                )
            }

            // AM (CONNECTIONS) -->
            is Preference.PreferenceItem.ConnectionsPreference -> {
                val uName by LocalContext.current.appGraph.preferenceStore
                    .getString(ConnectionsPreferences.connectionsUsername(item.service.id))
                    .collectAsState()
                item.service.run {
                    ConnectionsPreferenceWidget(
                        service = this,
                        checked = uName.isNotEmpty(),
                        onClick = { if (isLogged) item.openSettings() else item.login() },
                    )
                }
            }

            // <-- AM (CONNECTIONS)
            is Preference.PreferenceItem.InfoPreference -> {
                InfoWidget(text = item.title)
            }

            is Preference.PreferenceItem.CustomPreference -> {
                item.content()
            }
        }
    }
}

/**
 * AniTenshi: the line under a setting that can't be used now, saying why (for example "Only with tap zones on").
 * It sits just under the grayed-out setting and keeps its own color, so it can be read.
 */
@Composable
private fun DisabledReason(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                // Up into the bottom padding of the setting above, so the line belongs to it
                val placeable = measurable.measure(constraints)
                val pull = (PrefsVerticalPadding - 4.dp).roundToPx()
                layout(placeable.width, (placeable.height - pull).coerceAtLeast(0)) {
                    placeable.place(0, -pull)
                }
            }
            .padding(start = PrefsHorizontalPadding, end = PrefsHorizontalPadding, bottom = PrefsVerticalPadding),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
            modifier = Modifier
                .padding(top = 1.dp)
                .size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
