package eu.kanade.presentation.reader.settings

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import eu.kanade.tachiyomi.ui.reader.setting.ReaderSettingsViewModel
import kotlinx.coroutines.launch
import mihon.presentation.core.util.isTabletUi
import tachiyomi.presentation.core.components.AdaptiveSheet
import tachiyomi.presentation.core.util.TelevisionPanelFocus
import tachiyomi.presentation.core.util.rememberIsTelevisionDevice
import tachiyomi.presentation.core.util.skipFocus

/**
 * AniTenshi: the reader's settings in the AniTenshi look (preview approved on 2 December 2026, choices 1A, 2B, 3A,
 * 4A). Three pills at the top instead of tabs; on phones and on tablets held upright the panel comes up from the
 * bottom (at most 560 dp wide), on tablets held sideways it sits on the right at full height so the page stays in
 * sight. As before, on the Colors page the page is not dimmed and the reader's menus hide, so the effect shows at
 * once; that page also stops lower down. [eu.kanade.presentation.components.TabbedDialog] is left as it was for the
 * other windows.
 */
@Composable
fun ReaderSettingsDialog(
    onDismissRequest: () -> Unit,
    onShowMenus: () -> Unit,
    onHideMenus: () -> Unit,
    viewModel: ReaderSettingsViewModel,
) {
    val pagerState = rememberPagerState { 3 }
    val configuration = LocalConfiguration.current
    val onSide = isTabletUi() && configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val dismiss = {
        onDismissRequest()
        onShowMenus()
    }

    BoxWithConstraints {
        val screenHeight = maxHeight
        Dialog(
            onDismissRequest = dismiss,
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = true,
            ),
        ) {
            val window = (LocalView.current.parent as? DialogWindowProvider)?.window
            val onColorsPage = pagerState.currentPage == READER_SETTINGS_COLORS_PAGE

            LaunchedEffect(onColorsPage) {
                if (onColorsPage) {
                    window?.setDimAmount(0f)
                    onHideMenus()
                } else {
                    window?.setDimAmount(0.5f)
                    onShowMenus()
                }
            }

            if (onSide) {
                ReaderSettingsSidePanel(onDismissRequest = dismiss) {
                    ReaderSettingsContent(pagerState = pagerState, viewModel = viewModel, showHandle = false)
                }
            } else {
                val heightFraction by animateFloatAsState(
                    targetValue = if (onColorsPage) 0.6f else 0.75f,
                    label = "readerSettingsHeight",
                )
                AdaptiveSheet(
                    isTabletUi = false,
                    enableImplicitDismiss = true,
                    onDismissRequest = dismiss,
                    modifier = Modifier.heightIn(max = screenHeight * heightFraction),
                    sheetMaxWidth = 560.dp,
                    containerColor = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    ReaderSettingsContent(pagerState = pagerState, viewModel = viewModel, showHandle = true)
                }
            }
        }
    }
}

@Composable
private fun ReaderSettingsContent(
    pagerState: PagerState,
    viewModel: ReaderSettingsViewModel,
    showHandle: Boolean,
) {
    val scope = rememberCoroutineScope()
    Column {
        if (showHandle) {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp)
                    .align(Alignment.CenterHorizontally)
                    .size(width = 32.dp, height = 4.dp)
                    .background(MaterialTheme.colorScheme.outline, CircleShape),
            )
        }
        ReaderSettingsTabs(
            selected = pagerState.targetPage,
            onSelect = { scope.launch { pagerState.animateScrollToPage(it) } },
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = if (showHandle) 12.dp else 16.dp, bottom = 12.dp),
        )
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.animateContentSize(),
            verticalAlignment = Alignment.Top,
        ) { page ->
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (page) {
                    0 -> ReadingModePage(viewModel)
                    1 -> GeneralPage(viewModel)
                    READER_SETTINGS_COLORS_PAGE -> ColorFilterPage(viewModel)
                }
            }
        }
    }
}

/** Tablets held sideways: the panel on the right, as tall as the screen. Tapping the page closes it. */
@Composable
private fun ReaderSettingsSidePanel(
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    val visibleState = remember { MutableTransitionState(false).apply { targetState = true } }
    val isTelevision = rememberIsTelevisionDevice()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .skipFocus(isTelevision)
            .clickable(interactionSource = null, indication = null, onClick = onDismissRequest),
        contentAlignment = Alignment.CenterEnd,
    ) {
        AnimatedVisibility(
            visibleState = visibleState,
            enter = slideInHorizontally { it / 3 } + fadeIn(),
        ) {
            Surface(
                modifier = Modifier
                    .systemBarsPadding()
                    .padding(16.dp)
                    .width(420.dp)
                    .fillMaxHeight()
                    .skipFocus(isTelevision)
                    .clickable(interactionSource = null, indication = null, onClick = {}),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                TelevisionPanelFocus(content)
            }
        }
    }
}
