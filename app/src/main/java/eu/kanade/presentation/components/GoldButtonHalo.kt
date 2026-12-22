package eu.kanade.presentation.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import tachiyomi.presentation.core.util.FocusHaloDefaults
import tachiyomi.presentation.core.util.focusHalo

/**
 * AniTenshi: the selection of a remote control or a keyboard on a filled gold button: an ivory ring, since a gold one
 * could hardly be told from it (gold on the themes where these buttons are dark). The button goes in a
 * [tachiyomi.presentation.core.util.FocusHaloOnly], or it would have two rings.
 */
@Composable
fun Modifier.goldButtonHalo(shape: Shape, scale: Float = FocusHaloDefaults.SCALE): Modifier = focusHalo(
    shape = shape,
    color = if (MaterialTheme.colorScheme.secondary.luminance() > 0.5f) {
        FocusHaloDefaults.Ivory
    } else {
        FocusHaloDefaults.Gold
    },
    scale = scale,
)
