package eu.kanade.presentation.browse

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.home.AddRepoSheet
import eu.kanade.tachiyomi.ui.home.NoSourcesReason
import eu.kanade.tachiyomi.ui.home.NoSourcesViewModel
import mihon.core.navigation.AnimeBrowseRoute
import mihon.core.navigation.AnimeSourcesFilterRoute
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MangaBrowseRoute
import mihon.core.navigation.MangaSourcesFilterRoute
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource

/** AniTenshi: the line and the gold button under "No sources to search". */
@Immutable
data class NoSourcesHelp(
    val text: String,
    val buttonText: String,
    val buttonIcon: ImageVector,
    val onClick: () -> Unit,
)

/**
 * AniTenshi: a search without sources says what is missing and takes there (Angelo, 22 December 2026: choice 4A): a
 * repo, added in a panel over the search; an extension, from Browse; or, when the extensions are there, one of their
 * sources to turn on. [message] is drawn once it is known which.
 */
@Composable
fun NoSourcesHelp(
    isManga: Boolean,
    message: @Composable (NoSourcesHelp) -> Unit,
) {
    val navigator = LocalNavigator.current
    val viewModel = metroViewModel<NoSourcesViewModel>()
    val reason by remember(viewModel, isManga) { viewModel.reasonFor(isManga) }.collectAsStateWithLifecycle()
    var addingRepo by rememberSaveable { mutableStateOf(false) }

    val help = when (reason) {
        null -> null

        NoSourcesReason.NoRepo -> NoSourcesHelp(
            text = stringResource(TLMR.strings.anitenshi_no_sources_add_repo),
            buttonText = stringResource(TLMR.strings.anitenshi_add_repo),
            buttonIcon = Icons.Outlined.Add,
            onClick = { addingRepo = true },
        )

        NoSourcesReason.NoExtension -> NoSourcesHelp(
            text = stringResource(TLMR.strings.anitenshi_no_sources_pick_extension),
            buttonText = stringResource(TLMR.strings.anitenshi_pick_extension),
            buttonIcon = Icons.Outlined.Extension,
            onClick = { navigator.push(if (isManga) MangaBrowseRoute() else AnimeBrowseRoute()) },
        )

        NoSourcesReason.TurnedOff -> NoSourcesHelp(
            text = stringResource(TLMR.strings.anitenshi_no_sources_turned_off),
            buttonText = stringResource(TLMR.strings.anitenshi_no_sources_turn_on),
            buttonIcon = Icons.Outlined.FilterList,
            onClick = { navigator.push(if (isManga) MangaSourcesFilterRoute else AnimeSourcesFilterRoute) },
        )
    }
    // Drawn from one place: the button stays the same one, and keeps the selection of a remote control, when a repo
    // is added and an extension is what is missing next
    if (help != null) message(help)

    if (addingRepo) {
        AddRepoSheet(isManga = isManga, onDismissRequest = { addingRepo = false })
    }
}
