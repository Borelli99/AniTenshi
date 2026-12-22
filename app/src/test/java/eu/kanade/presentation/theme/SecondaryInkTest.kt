package eu.kanade.presentation.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import eu.kanade.presentation.theme.colorscheme.AniTenshiColorScheme
import eu.kanade.presentation.theme.colorscheme.LavenderColorScheme
import eu.kanade.presentation.theme.colorscheme.NordColorScheme
import eu.kanade.presentation.theme.colorscheme.StrawberryColorScheme
import eu.kanade.presentation.theme.colorscheme.TachiyomiColorScheme
import eu.kanade.presentation.theme.colorscheme.TakoColorScheme
import eu.kanade.presentation.theme.colorscheme.YotsubaColorScheme
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.presentation.core.theme.secondaryInk

class SecondaryInkTest {

    @Test
    fun `gold text can be read on every light surface`() {
        val light = AniTenshiColorScheme.lightScheme
        val surfaces = mapOf(
            "background" to light.background,
            "surface" to light.surface,
            "surfaceVariant" to light.surfaceVariant,
            "lowest" to light.surfaceContainerLowest,
            "low" to light.surfaceContainerLow,
            "container" to light.surfaceContainer,
            "high" to light.surfaceContainerHigh,
            "highest" to light.surfaceContainerHighest,
            "selected" to light.secondaryContainer,
        )
        surfaces.forEach { (name, color) ->
            val contrast = contrast(light.secondaryInk, color)
            assertTrue(contrast >= 4.5f, "$name: $contrast")
        }
    }

    @Test
    fun `what is filled with gold keeps the gold`() {
        assertEquals(AniTenshiPalette.Gold, AniTenshiColorScheme.lightScheme.secondary)
    }

    @Test
    fun `the dark theme keeps the gold, black background too`() {
        assertEquals(AniTenshiPalette.Gold, AniTenshiColorScheme.darkScheme.secondaryInk)
        val black = AniTenshiColorScheme.getColorScheme(
            isDark = true,
            isAmoled = true,
            overrideDarkSurfaceContainers = true,
        )
        assertEquals(AniTenshiPalette.Gold, black.secondaryInk)
    }

    @Test
    fun `the other themes keep their own color`() {
        listOf(
            TachiyomiColorScheme,
            LavenderColorScheme,
            NordColorScheme,
            StrawberryColorScheme,
            TakoColorScheme,
            YotsubaColorScheme,
        ).forEach {
            assertEquals(it.lightScheme.secondary, it.lightScheme.secondaryInk)
            assertEquals(it.darkScheme.secondary, it.darkScheme.secondaryInk)
        }
    }

    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }
}
