package eu.kanade.tachiyomi.ui.player.controls.components.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CropOriginal
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.player.components.PlayerSheet
import eu.kanade.presentation.reader.settings.ReaderSettingsCard
import eu.kanade.presentation.reader.settings.ReaderSwitchRow
import eu.kanade.tachiyomi.ui.player.ArtType
import eu.kanade.tachiyomi.ui.player.controls.components.dialogs.PlayerDialog
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import java.io.InputStream

/** AniTenshi: one action of the screenshot sheet. */
private data class ScreenshotAction(
    val icon: ImageVector,
    val title: String,
    val onClick: () -> Unit,
)

/**
 * The sheet after a long press on the video (the video pauses).
 *
 * AniTenshi: the actions in tiles on two columns and the subtitles switch in a card, as in the preview "AniTenshi –
 * Pannelli del player" (2 December 2026). The question before setting the picture names what it becomes: cover,
 * background or thumbnail (before, it always said cover).
 */
@Composable
fun ScreenshotSheet(
    isLocalSource: Boolean,
    hasSubTracks: Boolean,
    showSubtitles: Boolean,
    onToggleShowSubtitles: (Boolean) -> Unit,

    cachePath: String,
    onSetAsArt: (ArtType, (() -> InputStream)) -> Unit,
    onShare: (() -> InputStream) -> Unit,
    onSave: (() -> InputStream) -> Unit,
    takeScreenshot: (String, Boolean) -> InputStream?,

    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var setArtTypeAs: ArtType? by remember { mutableStateOf(null) }

    val actions = buildList {
        add(
            ScreenshotAction(Icons.Outlined.Photo, stringResource(MR.strings.set_as_cover)) {
                setArtTypeAs = ArtType.Cover
            },
        )
        add(
            ScreenshotAction(Icons.Outlined.Wallpaper, stringResource(AYMR.strings.set_as_background)) {
                setArtTypeAs = ArtType.Background
            },
        )
        if (isLocalSource) {
            add(
                ScreenshotAction(Icons.Outlined.CropOriginal, stringResource(AYMR.strings.set_as_thumbnail)) {
                    setArtTypeAs = ArtType.Thumbnail
                },
            )
        }
        add(
            ScreenshotAction(Icons.Outlined.Share, stringResource(MR.strings.action_share)) {
                onShare { takeScreenshot(cachePath, showSubtitles)!! }
            },
        )
        add(
            ScreenshotAction(Icons.Outlined.Save, stringResource(MR.strings.action_save)) {
                onSave { takeScreenshot(cachePath, showSubtitles)!! }
            },
        )
    }

    PlayerSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
    ) {
        Column {
            PlayerSheetBody(modifier = Modifier.padding(top = 16.dp)) {
                actions.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pair.forEach { action ->
                            PlayerSheetTile(
                                icon = action.icon,
                                text = action.title,
                                onClick = action.onClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            )
                        }
                        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }

                if (hasSubTracks) {
                    ReaderSettingsCard {
                        ReaderSwitchRow(
                            label = stringResource(AYMR.strings.screenshot_show_subs),
                            checked = showSubtitles,
                            onCheckedChange = onToggleShowSubtitles,
                        )
                    }
                }
            }
        }
    }

    val artType = setArtTypeAs
    if (artType != null) {
        PlayerDialog(
            // AniTenshi: the question names what the picture becomes (it always said "cover")
            title = stringResource(
                when (artType) {
                    ArtType.Cover -> MR.strings.confirm_set_image_as_cover
                    ArtType.Background -> TLMR.strings.anitenshi_player_confirm_set_as_background
                    ArtType.Thumbnail -> TLMR.strings.anitenshi_player_confirm_set_as_thumbnail
                },
            ),
            modifier = Modifier.fillMaxWidth(fraction = 0.6F).padding(MaterialTheme.padding.medium),
            onConfirmRequest = {
                onSetAsArt(artType) {
                    takeScreenshot(
                        cachePath,
                        showSubtitles,
                    )!!
                }
            },
            onDismissRequest = { setArtTypeAs = null },
        )
    }
}
