package eu.kanade.presentation.more.settings.screen.browse.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * AniTenshi: under the field, when the pasted repo is of the other kind. It was not added: one tap adds it to the
 * right list, or, when that list has it already, the notice only says so. Used in the first launch and in the
 * "Add a repo" panel.
 *
 * @param containerColor to be told from what is behind it.
 */
@Composable
fun ExtensionStoreWrongListNotice(
    wrongList: ExtensionStoreWrongList,
    onAddToOtherList: () -> Unit,
    onDismiss: () -> Unit,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(start = 14.dp, top = 14.dp, end = 8.dp, bottom = 6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 6.dp),
                ) {
                    if (wrongList.alreadyAdded) {
                        Text(
                            text = stringResource(
                                if (wrongList.isMangaRepo) {
                                    TLMR.strings.anitenshi_repo_already_in_manga
                                } else {
                                    TLMR.strings.anitenshi_repo_already_in_anime
                                },
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    } else {
                        Text(
                            text = stringResource(
                                if (wrongList.isMangaRepo) {
                                    TLMR.strings.anitenshi_repo_is_manga
                                } else {
                                    TLMR.strings.anitenshi_repo_is_anime
                                },
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = stringResource(
                                if (wrongList.isMangaRepo) {
                                    TLMR.strings.anitenshi_repo_only_manga
                                } else {
                                    TLMR.strings.anitenshi_repo_only_anime
                                },
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            ) {
                if (wrongList.alreadyAdded) {
                    TextButton(onClick = onDismiss) {
                        Text(text = stringResource(MR.strings.action_ok))
                    }
                } else {
                    TextButton(onClick = onDismiss) {
                        Text(text = stringResource(MR.strings.action_cancel))
                    }
                    // Outlined: the screen has its one filled gold button already ("Next", or "Add")
                    OutlinedButton(
                        onClick = onAddToOtherList,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    ) {
                        Text(text = stringResource(wrongList.addToOtherListLabel()))
                    }
                }
            }
        }
    }
}
