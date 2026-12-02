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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreTime
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.ui.player.PlayerViewModel.VideoTrack
import kotlinx.collections.immutable.ImmutableList
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * AniTenshi: the subtitle tracks in a card, then "Add external subtitles" and the note about the second track.
 * Up to two tracks at once: the chosen ones are gold, with 1 (main) or 2 (second). "Style" (was "Palette") opens
 * the subtitle settings, "Delay" the subtitle delay, as before.
 */
@Composable
fun SubtitlesSheet(
    tracks: ImmutableList<VideoTrack>,
    selectedTracks: ImmutableList<Int>,
    onSelect: (Int) -> Unit,
    onAddSubtitle: () -> Unit,
    onOpenSubtitleSettings: () -> Unit,
    onOpenSubtitleDelay: () -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GenericTracksSheet(
        tracks = tracks,
        onDismissRequest = onDismissRequest,
        header = {
            TrackSheetTitle(
                title = stringResource(AYMR.strings.pref_player_subtitle),
                actions = {
                    PlayerSheetPillButton(
                        icon = Icons.Outlined.Palette,
                        text = stringResource(TLMR.strings.anitenshi_player_sheets_subtitle_style),
                        onClick = onOpenSubtitleSettings,
                    )
                    PlayerSheetPillButton(
                        icon = Icons.Outlined.MoreTime,
                        text = stringResource(AYMR.strings.player_sheets_track_delay),
                        onClick = onOpenSubtitleDelay,
                    )
                },
            )
        },
        track = { track ->
            SubtitleTrackRow(
                title = getTrackTitle(track),
                selected = selectedTracks.indexOf(track.id),
                onClick = { onSelect(track.id) },
            )
        },
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AddTrackRow(
                    title = stringResource(AYMR.strings.player_sheets_add_ext_sub),
                    onClick = onAddSubtitle,
                )
                PlayerSheetNote(
                    text = stringResource(AYMR.strings.player_sheets_subtitles_footer_secondary_sid_no_styles),
                )
            }
        },
        modifier = modifier,
    )
}

@Composable
fun SubtitleTrackRow(
    title: String,
    selected: Int, // -1 unselected, otherwise return 0 and 1 for the selected indices
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PlayerSheetRow(
        title = title,
        selected = selected > -1,
        onClick = onClick,
        modifier = modifier,
        role = Role.Checkbox,
        trailing = {
            if (selected > -1) {
                PlayerSheetBadge(text = (selected + 1).toString())
            }
        },
    )
}
