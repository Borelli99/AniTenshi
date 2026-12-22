package tachiyomi.presentation.core.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import tachiyomi.presentation.core.util.FocusHaloDefaults

val ColorScheme.active: Color
    @Composable
    get() {
        // AniTenshi: as light as the gold, so it needs the same care on ivory
        if (isGoldOnLight) return DarkGold
        return if (isSystemInDarkTheme()) Color(255, 235, 59) else Color(255, 193, 7)
    }

/**
 * AniTenshi: the halo gold darkened until it can be read on every light surface of the AniTenshi theme
 * (contrast 4.8 or more, against 1.5 of the gold itself).
 */
private val DarkGold = Color(0xFF805600)

/**
 * AniTenshi: `secondary` for what is drawn straight on the background: text, thin icons, the outline of a button.
 * In the light AniTenshi theme it's a darker gold; everywhere else it's `secondary` itself. Whatever is filled with
 * gold and has `onSecondary` on top (buttons, badges, sliders, bars) keeps `secondary`.
 */
val ColorScheme.secondaryInk: Color
    get() = if (isGoldOnLight) DarkGold else secondary

private val ColorScheme.isGoldOnLight: Boolean
    get() = secondary == FocusHaloDefaults.Gold && surface.luminance() > 0.5f
