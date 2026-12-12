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

package eu.kanade.presentation.player.components

import android.content.res.Configuration.ORIENTATION_LANDSCAPE
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import eu.kanade.presentation.theme.colorscheme.AniTenshiColorScheme
import eu.kanade.tachiyomi.util.system.rememberIsTelevision
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import mihon.presentation.core.util.isTabletUi
import kotlin.math.roundToInt

private val sheetAnimationSpec = tween<Float>(350)

/** AniTenshi: width of the panel on the right with the screen sideways (choice 1A of the preview). */
private val SIDE_PANEL_WIDTH = 400.dp
private val SIDE_PANEL_WIDTH_TABLET = 420.dp

/** AniTenshi: the panel from the bottom with the screen upright: as wide as the reader's, at most 60% high. */
private val BOTTOM_SHEET_MAX_WIDTH = 560.dp
private const val BOTTOM_SHEET_MAX_HEIGHT_FRACTION = 0.6f

/**
 * AniTenshi: the player's panels are always night blue with gold, whatever the app's theme, like the player's
 * pills. Inside it the reader's settings pieces (cards, pills, switches) look the same as in the reader.
 */
@Composable
fun PlayerSheetTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AniTenshiColorScheme.darkScheme,
        content = content,
    )
}

/**
 * The container of the player's sheets (More, speed, tracks, qualities, chapters, screenshot).
 *
 * AniTenshi: with the screen sideways it is a panel on the right as high as the screen, so the video stays in
 * sight on the left; it slides in from the right and a swipe to the right closes it. With the screen upright it
 * comes up from the bottom, with a handle, at most 60% high. Approved with the preview "AniTenshi – Pannelli del
 * player" (2 December 2026). The video is dimmed as before; a tap on it closes the panel.
 *
 * AniTenshi: with [portraitSideWidthFraction] the panel stays on the right with the screen upright too, as high
 * as the screen and that fraction of its width (the episode list, choice 3A of the preview "Episodi nel player").
 */
@Composable
fun PlayerSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    dismissEvent: Boolean = false,
    portraitSideWidthFraction: Float? = null,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val latestOnDismissRequest by rememberUpdatedState(onDismissRequest)
    val configuration = LocalConfiguration.current
    val landscape = configuration.orientation == ORIENTATION_LANDSCAPE
    val onSide = landscape || portraitSideWidthFraction != null
    val sidePanelWidth = min(
        if (isTabletUi()) SIDE_PANEL_WIDTH_TABLET else SIDE_PANEL_WIDTH,
        configuration.screenWidthDp.dp * (if (landscape) 0.7f else portraitSideWidthFraction ?: 0.7f),
    )
    val maxHeight = configuration.screenHeightDp.dp * BOTTOM_SHEET_MAX_HEIGHT_FRACTION

    val isTelevision = rememberIsTelevision()
    val contentFocus = remember { FocusRequester() }
    val initialFocus = remember { SheetInitialFocus() }

    var backgroundAlpha by remember { mutableFloatStateOf(0f) }
    val alpha by animateFloatAsState(
        backgroundAlpha,
        animationSpec = sheetAnimationSpec,
        label = "alpha",
    )

    val anchoredDraggableState = remember {
        AnchoredDraggableState(
            initialValue = 1,
        )
    }

    LaunchedEffect(dismissEvent) {
        if (dismissEvent) {
            backgroundAlpha = 0f
            anchoredDraggableState.animateTo(1)
            onDismissRequest()
        }
    }

    val internalOnDismissRequest = {
        if (anchoredDraggableState.currentValue == 0) {
            scope.launch {
                backgroundAlpha = 0f
                anchoredDraggableState.animateTo(1)
            }
        }
    }
    PlayerSheetTheme {
        Box(
            modifier = Modifier
                // AniTenshi: the dark backdrop closes the panel on a tap, but never takes the focus of a remote
                .focusProperties { canFocus = false }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = internalOnDismissRequest,
                )
                .fillMaxSize()
                .background(Color.Black.copy(alpha))
                .onSizeChanged {
                    // AniTenshi: the panel slides out sideways on the right, or down at the bottom
                    val hiddenAt = if (onSide) it.width.toFloat() else it.height.toFloat()
                    val anchors = DraggableAnchors {
                        0 at 0f
                        1 at hiddenAt
                    }
                    anchoredDraggableState.updateAnchors(anchors)
                },
            contentAlignment = if (onSide) Alignment.CenterEnd else Alignment.BottomCenter,
        ) {
            val draggedOffset = {
                anchoredDraggableState.offset
                    .takeIf { it.isFinite() }
                    ?.roundToInt()
                    ?: 0
            }
            Surface(
                modifier = Modifier
                    .then(
                        if (onSide) {
                            Modifier
                                .fillMaxHeight()
                                .width(sidePanelWidth)
                        } else {
                            Modifier
                                .widthIn(max = BOTTOM_SHEET_MAX_WIDTH)
                                .fillMaxWidth()
                                .heightIn(max = maxHeight)
                        },
                    )
                    // AniTenshi: only there to stop taps reaching the backdrop: not a stop for the remote
                    .focusProperties { canFocus = false }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .then(
                        if (onSide) {
                            Modifier
                        } else {
                            Modifier.nestedScroll(
                                remember(anchoredDraggableState) {
                                    anchoredDraggableState.preUpPostDownNestedScrollConnection {
                                        scope.launch { anchoredDraggableState.settle(sheetAnimationSpec) }
                                    }
                                },
                            )
                        },
                    )
                    .then(modifier)
                    .offset {
                        if (onSide) IntOffset(draggedOffset(), 0) else IntOffset(0, draggedOffset())
                    }
                    .anchoredDraggable(
                        state = anchoredDraggableState,
                        orientation = if (onSide) Orientation.Horizontal else Orientation.Vertical,
                    )
                    .windowInsetsPadding(
                        WindowInsets.systemBars
                            .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                    ),
                shape = if (onSide) {
                    RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp)
                } else {
                    RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                },
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                content = {
                    BackHandler(
                        enabled = anchoredDraggableState.targetValue == 0,
                        onBack = internalOnDismissRequest,
                    )
                    Column(
                        modifier = Modifier
                            .focusRequester(contentFocus)
                            .focusGroup(),
                    ) {
                        if (!onSide) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .padding(top = 10.dp, bottom = 2.dp)
                                    .size(width = 32.dp, height = 4.dp)
                                    .background(MaterialTheme.colorScheme.outline, RoundedCornerShape(2.dp)),
                            )
                        }
                        CompositionLocalProvider(LocalSheetInitialFocus provides initialFocus) {
                            content()
                        }
                    }
                },
            )

            // AniTenshi: on a TV the panel opens with the focus on the item in use, or else on its first item
            if (isTelevision) {
                LaunchedEffect(Unit) {
                    repeat(INITIAL_FOCUS_TRIES) {
                        withFrameNanos { }
                        val focused = runCatching { initialFocus.requester.requestFocus(FocusDirection.Enter) }
                            .getOrDefault(false) ||
                            runCatching { contentFocus.requestFocus(FocusDirection.Enter) }.getOrDefault(false)
                        if (focused) return@LaunchedEffect
                    }
                }
            }

            LaunchedEffect(true) {
                backgroundAlpha = 0.5f
            }

            LaunchedEffect(anchoredDraggableState) {
                scope.launch { anchoredDraggableState.animateTo(0) }
                snapshotFlow { anchoredDraggableState.currentValue }
                    .drop(1)
                    .filter { it == 1 }
                    .collectLatest { latestOnDismissRequest() }
            }
        }
    }
}

private fun <T> AnchoredDraggableState<T>.preUpPostDownNestedScrollConnection(
    onFling: suspend (velocity: Float) -> Unit,
) = object : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        val delta = available.toFloat()
        return if (delta < 0 && source == NestedScrollSource.UserInput) {
            dispatchRawDelta(delta).toOffset()
        } else {
            Offset.Zero
        }
    }

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        return if (source == NestedScrollSource.UserInput) {
            dispatchRawDelta(available.toFloat()).toOffset()
        } else {
            Offset.Zero
        }
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        val toFling = available.toFloat()
        return if (toFling < 0 && offset > 0f) {
            onFling(toFling)
            available
        } else {
            Velocity.Zero
        }
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        onFling(available.toFloat())
        return if (targetValue != settledValue) {
            available
        } else {
            Velocity.Zero
        }
    }

    private fun Float.toOffset(): Offset = Offset(0f, this)

    @JvmName("velocityToFloat")
    private fun Velocity.toFloat() = y

    private fun Offset.toFloat(): Float = y
}

/**
 * AniTenshi: on a TV a player panel opens with the focus on the item in use. The first selected row of the panel
 * claims [requester] (see PlayerSheetRow); with none, the focus goes to the first item.
 */
@Stable
class SheetInitialFocus {
    val requester = FocusRequester()
    private var claimed = false

    /** True for the first row that asks: that row takes the focus when the panel opens. */
    fun claim(): Boolean {
        if (claimed) return false
        claimed = true
        return true
    }
}

@Suppress("CompositionLocalAllowlist")
val LocalSheetInitialFocus = staticCompositionLocalOf<SheetInitialFocus?> { null }

private const val INITIAL_FOCUS_TRIES = 6
