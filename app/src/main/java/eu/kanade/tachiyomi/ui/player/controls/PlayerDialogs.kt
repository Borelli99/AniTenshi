package eu.kanade.tachiyomi.ui.player.controls

import androidx.compose.runtime.Composable
import eu.kanade.tachiyomi.data.database.models.anime.Episode
import eu.kanade.tachiyomi.ui.player.Dialogs
import eu.kanade.tachiyomi.ui.player.controls.components.dialogs.IntegerPickerDialog
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.EpisodeListSheet

@Composable
fun PlayerDialogs(
    dialogShown: Dialogs,

    // Episode list
    episodeDisplayMode: Long?,
    currentEpisodeId: Long?,
    currentEpisodeProgress: () -> Float,
    episodeList: List<Episode>,
    isEpisodeDownloaded: (Episode) -> Boolean,
    onBookmarkClicked: (Long?, Boolean) -> Unit,
    onFillermarkClicked: (Long?, Boolean) -> Unit,
    onEpisodeClicked: (Long?) -> Unit,

    onDismissRequest: () -> Unit,
) {
    when (dialogShown) {
        Dialogs.None -> {}

        // AniTenshi: the episode list is a panel on the right now, no longer a window (preview "Episodi nel player")
        Dialogs.EpisodeList -> {
            EpisodeListSheet(
                displayMode = episodeDisplayMode,
                currentEpisodeId = currentEpisodeId,
                currentEpisodeProgress = currentEpisodeProgress,
                episodeList = episodeList,
                isEpisodeDownloaded = isEpisodeDownloaded,
                onBookmarkClicked = onBookmarkClicked,
                onFillermarkClicked = onFillermarkClicked,
                onEpisodeClicked = onEpisodeClicked,
                onDismissRequest = onDismissRequest,
            )
        }

        is Dialogs.IntegerPicker -> {
            IntegerPickerDialog(
                defaultValue = dialogShown.defaultValue,
                minValue = dialogShown.minValue,
                maxValue = dialogShown.maxValue,
                step = dialogShown.step,
                nameFormat = dialogShown.nameFormat,
                title = dialogShown.title,
                onChange = dialogShown.onChange,
                onDismissRequest = dialogShown.onDismissRequest,
            )
        }
    }
}
