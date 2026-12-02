/*
 * Copyright 2024 Abdallah Mehiz
 * https://github.com/abdallahmehiz/mpvKt
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package eu.kanade.tachiyomi.ui.player.controls.components.sheets

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import eu.kanade.presentation.player.components.PlayerSheet
import eu.kanade.presentation.reader.settings.ReaderSettingsCard
import eu.kanade.tachiyomi.ui.player.PlayerViewModel.VideoTrack
import kotlinx.collections.immutable.ImmutableList
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * A sheet with a list: the subtitle and audio tracks, the chapters.
 *
 * AniTenshi: the list sits in one rounded card under the [header]; the [footer] (add a track, a note) comes under
 * the card. Look of the preview "AniTenshi – Pannelli del player" (2 December 2026).
 */
@Composable
fun <T> GenericTracksSheet(
    tracks: ImmutableList<T>,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    dismissEvent: Boolean = false,
    header: @Composable () -> Unit = {},
    track: @Composable (T) -> Unit = {},
    footer: @Composable () -> Unit = {},
) {
    PlayerSheet(onDismissRequest, dismissEvent = dismissEvent) {
        Column(modifier) {
            header()
            PlayerSheetBody {
                if (tracks.isNotEmpty()) {
                    ReaderSettingsCard {
                        tracks.forEach { track(it) }
                    }
                }
                footer()
            }
        }
    }
}

/** AniTenshi: the row that adds an external track, with a dashed border, under the list. */
@Composable
fun AddTrackRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PlayerSheetAddRow(
        text = title,
        onClick = onClick,
        modifier = modifier,
    )
}

@Composable
fun getTrackTitle(track: VideoTrack): String {
    return when {
        track.id == -1 -> {
            track.name
        }

        track.language.isNullOrBlank() && track.name.isNotBlank() -> {
            stringResource(AYMR.strings.player_sheets_track_title_wo_lang, track.id, track.name)
        }

        !track.language.isNullOrBlank() && track.name.isNotBlank() -> {
            stringResource(AYMR.strings.player_sheets_track_title_w_lang, track.id, track.name, track.language)
        }

        !track.language.isNullOrBlank() && track.name.isBlank() -> {
            stringResource(AYMR.strings.player_sheets_track_lang_wo_title, track.id, track.language)
        }

        else -> stringResource(AYMR.strings.player_sheets_track_title_wo_lang, track.id, track.name)
    }
}

/** AniTenshi: the title of a list sheet, with its buttons on the right (see [PlayerSheetHeader]). */
@Composable
fun TrackSheetTitle(
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    PlayerSheetHeader(
        title = title,
        modifier = modifier,
        actions = actions,
    )
}
