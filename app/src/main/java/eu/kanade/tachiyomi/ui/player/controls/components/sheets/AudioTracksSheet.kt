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

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreTime
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import eu.kanade.tachiyomi.ui.player.PlayerViewModel.VideoTrack
import kotlinx.collections.immutable.ImmutableList
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource

/** AniTenshi: the audio tracks in a card (the one in use gold, with a tick), then "Add external audio tracks". */
@Composable
fun AudioTracksSheet(
    tracks: ImmutableList<VideoTrack>,
    selectedId: Int,
    onSelect: (Int) -> Unit,
    onAddAudioTrack: () -> Unit,
    onOpenDelayPanel: () -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GenericTracksSheet(
        tracks = tracks,
        onDismissRequest = onDismissRequest,
        header = {
            TrackSheetTitle(
                title = stringResource(AYMR.strings.pref_player_audio),
                actions = {
                    PlayerSheetPillButton(
                        icon = Icons.Outlined.MoreTime,
                        text = stringResource(AYMR.strings.player_sheets_track_delay),
                        onClick = onOpenDelayPanel,
                    )
                },
            )
        },
        track = {
            AudioTrackRow(
                title = getTrackTitle(it),
                isSelected = selectedId == it.id,
                onClick = { onSelect(it.id) },
            )
        },
        footer = {
            AddTrackRow(
                title = stringResource(AYMR.strings.player_sheets_add_ext_audio),
                onClick = onAddAudioTrack,
            )
        },
        modifier = modifier,
    )
}

@Composable
fun AudioTrackRow(
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PlayerSheetRow(
        title = title,
        selected = isSelected,
        onClick = onClick,
        modifier = modifier,
    )
}
