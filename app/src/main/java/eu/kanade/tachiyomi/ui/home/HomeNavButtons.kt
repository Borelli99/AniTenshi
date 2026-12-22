package eu.kanade.tachiyomi.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults.rememberTooltipPositionProvider
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.zIndex
import androidx.navigation3.runtime.NavKey
import eu.kanade.presentation.components.LocalLaunchAnimationShowing
import eu.kanade.presentation.theme.AniTenshiPalette
import eu.kanade.tachiyomi.R
import mihon.presentation.core.util.isTabletUi
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.FocusHaloOnly

/**
 * Room taken by the round buttons floating at the bottom of the main screens (0 when they are hidden).
 * Main screens lift their floating buttons by this much, so nothing ends up under the round buttons.
 */
val LocalBottomNavPadding = compositionLocalOf { 0.dp }

private val RingWidth = 3.dp
private val RingGap = 4.dp

// AniTenshi: the round button in focus (remote control or keyboard), as in the Android TV preview
private const val FOCUS_SCALE = 1.1f
private val FocusedNavy = Color(0xFF352C72)
private val FocusRingWidth = 2.dp
private val FocusRingGap = 3.dp

// Outside the gold ring of the section in use
private val FocusRingGapSelected = 2.5.dp
private val FocusLabelHeight = 32.dp
private val FocusLabelBackground = Color(0xFF241B57)
private val FocusLabelBorder = Color(0xFF6B6399)

// From the edge of the button's box, which is 7 dp wider than the button on each side
private val FocusLabelDistance = 6.dp

/** Button sizes: a little larger on tablets, where the update badge is a little bigger too. */
private class NavSizes(
    val side: Dp,
    val home: Dp,
    val sideIcon: Dp,
    val homeIcon: Dp,
    /** Smallest width and height of the gold update badge. */
    val badge: Dp,
)

private val PhoneSizes = NavSizes(side = 60.dp, home = 80.dp, sideIcon = 26.dp, homeIcon = 44.dp, badge = 16.dp)
private val TabletSizes = NavSizes(side = 72.dp, home = 96.dp, sideIcon = 31.dp, homeIcon = 53.dp, badge = 20.dp)

/** How far the update badge sits in from the corner of its button's box, which puts it on the button's rim. */
private val BadgeInset = 2.dp

/** How far the side buttons slide under the Home button, as in the AniTenshi sketch. */
private val SideOverlap = 8.dp

/**
 * AniTenshi's main buttons, in place of a bottom bar: Anime, Home (bigger, with the logo) and Manga.
 * They are night blue circles; the one in use wears the gold ring of the halo.
 * Holding a button shows its name.
 */
@Composable
internal fun HomeNavButtons(
    current: NavKey,
    animeBadge: Int,
    mangaBadge: Int,
    onClick: (TopLevelRoute) -> Unit,
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
    // AniTenshi: false while the arrows up and down of a remote control move inside the page beside the buttons
    canTakeFocus: () -> Boolean = { true },
) {
    val sizes = if (isTabletUi()) TabletSizes else PhoneSizes
    val animeSelected = current == TopLevelRoute.AnimeLibrary
    val homeSelected = current == TopLevelRoute.Home
    val mangaSelected = current == TopLevelRoute.MangaLibrary
    // The side buttons sit inside boxes as large as their ring: move them in until the circles overlap
    val sideShift = RingWidth + RingGap + RingWidth + RingGap + SideOverlap
    // In a row the side buttons slide sideways towards Home; in a column (tablet held sideways) they slide vertically
    val firstShift = if (vertical) Modifier.offset(y = sideShift) else Modifier.offset(x = sideShift)
    val lastShift = if (vertical) Modifier.offset(y = -sideShift) else Modifier.offset(x = -sideShift)
    // AniTenshi: the update badges sit on the outer rim of the side buttons, away from Home, which is drawn over
    // them and used to cover part of the Anime one. In a row: top outer corners. In a column: top of the first
    // button and bottom of the last, on the side of the content.
    val animeBadgeAlignment = if (vertical) Alignment.TopEnd else Alignment.TopStart
    val mangaBadgeAlignment = if (vertical) Alignment.BottomEnd else Alignment.TopEnd

    val buttons: @Composable () -> Unit = {
        NavCircle(
            selected = animeSelected,
            diameter = sizes.side,
            label = stringResource(AYMR.strings.label_anime_library),
            badge = animeBadge,
            badgeSize = sizes.badge,
            badgeAlignment = animeBadgeAlignment,
            onClick = { onClick(TopLevelRoute.AnimeLibrary) },
            zIndex = if (animeSelected) 3f else 1f,
            vertical = vertical,
            canTakeFocus = canTakeFocus,
            modifier = firstShift,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_nav_anime),
                contentDescription = null,
                tint = if (animeSelected) AniTenshiPalette.Ivory else AniTenshiPalette.Lavender,
                modifier = Modifier.size(sizes.sideIcon),
            )
        }
        NavCircle(
            selected = homeSelected,
            diameter = sizes.home,
            label = stringResource(MR.strings.label_home),
            badge = 0,
            badgeSize = sizes.badge,
            badgeAlignment = Alignment.TopEnd,
            onClick = { onClick(TopLevelRoute.Home) },
            zIndex = if (homeSelected) 3f else 2f,
            vertical = vertical,
            canTakeFocus = canTakeFocus,
        ) {
            Image(
                painter = painterResource(
                    if (homeSelected) R.drawable.ic_nav_home_on else R.drawable.ic_nav_home_off,
                ),
                contentDescription = null,
                modifier = Modifier.size(sizes.homeIcon),
            )
        }
        NavCircle(
            selected = mangaSelected,
            diameter = sizes.side,
            label = stringResource(AYMR.strings.label_manga_library),
            badge = mangaBadge,
            badgeSize = sizes.badge,
            badgeAlignment = mangaBadgeAlignment,
            onClick = { onClick(TopLevelRoute.MangaLibrary) },
            zIndex = if (mangaSelected) 3f else 1f,
            vertical = vertical,
            canTakeFocus = canTakeFocus,
            modifier = lastShift,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_nav_manga),
                contentDescription = null,
                tint = if (mangaSelected) AniTenshiPalette.Ivory else AniTenshiPalette.Lavender,
                modifier = Modifier.size(sizes.sideIcon),
            )
        }
    }

    if (vertical) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) { buttons() }
    } else {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) { buttons() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NavCircle(
    selected: Boolean,
    diameter: Dp,
    label: String,
    badge: Int,
    badgeSize: Dp,
    badgeAlignment: Alignment,
    onClick: () -> Unit,
    zIndex: Float,
    vertical: Boolean,
    canTakeFocus: () -> Boolean,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
) {
    // AniTenshi: with a remote control or a keyboard the button in focus grows a little, gets lighter,
    // wears an ivory halo and shows its name beside it. Touch never gives these buttons the focus,
    // so on phones and tablets nothing changes.
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val focused = isFocused && LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val scale by animateFloatAsState(if (focused) FOCUS_SCALE else 1f, label = "navFocusScale")
    Box(
        modifier = modifier
            // The button in focus is drawn over its neighbours, which it overlaps once enlarged
            .zIndex(if (focused) 4f else zIndex)
            .size(diameter + (RingWidth + RingGap) * 2),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .drawWithContent {
                    drawContent()
                    if (focused) {
                        // The ivory halo: around the gold ring of the section in use, or around the button
                        val radius = if (selected) {
                            size.minDimension / 2 + FocusRingGapSelected.toPx()
                        } else {
                            diameter.toPx() / 2 + FocusRingGap.toPx()
                        } + FocusRingWidth.toPx() / 2
                        drawCircle(
                            color = AniTenshiPalette.Ivory,
                            radius = radius,
                            style = Stroke(width = FocusRingWidth.toPx()),
                        )
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                // The halo: a gold ring, separated from the button by a gap in the background color
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(MaterialTheme.colorScheme.background, CircleShape)
                        .border(RingWidth, AniTenshiPalette.Gold, CircleShape),
                )
            }
            TooltipBox(
                positionProvider = rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                tooltip = { PlainTooltip { Text(label) } },
                state = rememberTooltipState(),
                focusable = false,
                // AniTenshi: with a remote control or a keyboard the name shows beside the button (NavFocusLabel),
                // so the tooltip above would only repeat it
                enableUserInput = LocalInputModeManager.current.inputMode != InputMode.Keyboard,
            ) {
                FocusHaloOnly {
                    Surface(
                        onClick = onClick,
                        shape = CircleShape,
                        color = if (focused) FocusedNavy else AniTenshiPalette.Navy,
                        contentColor = AniTenshiPalette.Ivory,
                        border = if (selected || focused) null else BorderStroke(1.dp, AniTenshiPalette.NavyLine),
                        shadowElevation = 6.dp,
                        interactionSource = interactionSource,
                        modifier = Modifier
                            .focusProperties { if (!canTakeFocus()) canFocus = false }
                            .size(diameter)
                            .semantics {
                                contentDescription = label
                                this.selected = selected
                            },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            icon()
                        }
                    }
                }
            }
            if (badge > 0) {
                // In from the corner it is aligned to, so it sits on the rim of the circle
                val insetX = if (badgeAlignment == Alignment.TopStart) BadgeInset else -BadgeInset
                val insetY = if (badgeAlignment == Alignment.BottomEnd) -BadgeInset else BadgeInset
                val large = badgeSize > PhoneSizes.badge
                Badge(
                    containerColor = AniTenshiPalette.Gold,
                    contentColor = AniTenshiPalette.Navy,
                    modifier = Modifier
                        .align(badgeAlignment)
                        .offset(x = insetX, y = insetY)
                        .defaultMinSize(minWidth = badgeSize, minHeight = badgeSize),
                ) {
                    if (large) {
                        Text(text = badge.toString(), style = MaterialTheme.typography.labelMedium)
                    } else {
                        Text(text = badge.toString())
                    }
                }
            }
        }
        // Not over the launch animation: the button can be selected while it still plays
        if (focused && !LocalLaunchAnimationShowing.current) {
            NavFocusLabel(label = label, vertical = vertical)
        }
    }
}

/**
 * AniTenshi: the name of the round button in focus, beside it: on the content side in a column, above it in a row.
 * It is a popup that never takes the focus, so it is drawn over the content without being cut and the remote
 * keeps moving between the buttons.
 */
@Composable
private fun NavFocusLabel(label: String, vertical: Boolean) {
    val distance = with(LocalDensity.current) { FocusLabelDistance.roundToPx() }
    val positionProvider = remember(vertical, distance) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset = if (vertical) {
                val x = if (layoutDirection == LayoutDirection.Ltr) {
                    anchorBounds.right + distance
                } else {
                    anchorBounds.left - distance - popupContentSize.width
                }
                IntOffset(x, anchorBounds.center.y - popupContentSize.height / 2)
            } else {
                IntOffset(
                    anchorBounds.center.x - popupContentSize.width / 2,
                    anchorBounds.top - distance - popupContentSize.height,
                )
            }
        }
    }
    Popup(
        popupPositionProvider = positionProvider,
        properties = PopupProperties(focusable = false),
    ) {
        Box(
            modifier = Modifier
                .height(FocusLabelHeight)
                .background(FocusLabelBackground, CircleShape)
                .border(1.dp, FocusLabelBorder, CircleShape)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = AniTenshiPalette.Ivory,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}
