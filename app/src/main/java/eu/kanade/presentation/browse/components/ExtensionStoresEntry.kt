package eu.kanade.presentation.browse.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.Flow
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.components.AniTenshiMark
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.secondaryInk

/**
 * The number of extension repos, null until it is known. The last one is kept while another page is open: otherwise,
 * going back, the list would start without the card below, take its second row as the first and move down by a row
 * every time.
 */
@Composable
fun rememberRepoCount(subscribe: () -> Flow<Long>): Int? {
    var repoCount by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit) {
        subscribe().collect { repoCount = it.toInt() }
    }
    return repoCount
}

/**
 * Always-visible entry at the top of the Extensions tab that leads to the extension repos.
 */
@Composable
fun ExtensionStoresCard(
    repoCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val subtitle = if (repoCount > 0) {
        pluralStringResource(TLMR.plurals.anitenshi_repos_count, count = repoCount, repoCount) +
            " · " + stringResource(TLMR.strings.anitenshi_repos_manage)
    } else {
        stringResource(TLMR.strings.anitenshi_repos_none_add)
    }

    EntryCard(
        icon = Icons.Outlined.Layers,
        title = stringResource(MR.strings.extensionStores),
        subtitle = subtitle,
        onClick = onClick,
        modifier = modifier,
    )
}

/**
 * Shown above the extensions while Android doesn't let AniTenshi install them; a tap leads to the permission.
 * It has a gold edge: without the permission nothing can be installed. It replaces the pink banner of Aniyomi.
 */
@Composable
fun InstallPermissionCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    EntryCard(
        icon = Icons.Outlined.Key,
        title = stringResource(TLMR.strings.anitenshi_install_permission_title),
        subtitle = stringResource(TLMR.strings.anitenshi_install_permission_body),
        onClick = onClick,
        modifier = modifier,
        borderColor = MaterialTheme.colorScheme.secondary,
    )
}

@Composable
private fun EntryCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = MaterialTheme.padding.medium, vertical = MaterialTheme.padding.small),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .heightIn(min = 72.dp)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondaryInk,
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Shown in the Extensions tab when no repo has been added and nothing is installed yet.
 */
@Composable
fun NoExtensionStoresScreen(
    onAddRepo: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding),
    ) {
        NoExtensionStoresBlock(onAddRepo = onAddRepo)
    }
}

/** The logo, "No repos", a short explanation and the gold "Add a repo" button (no scrolling of its own). */
@Composable
fun NoExtensionStoresBlock(
    onAddRepo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 36.dp, vertical = 24.dp),
    ) {
        AniTenshiMark()
        Text(
            text = stringResource(TLMR.strings.anitenshi_no_repos_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(TLMR.strings.anitenshi_no_repos_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 360.dp),
        )
        Button(
            onClick = onAddRepo,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
            ),
            contentPadding = PaddingValues(start = 18.dp, end = 24.dp),
            modifier = Modifier
                .padding(top = 8.dp)
                .heightIn(min = 52.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text(
                text = stringResource(TLMR.strings.anitenshi_add_repo),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
