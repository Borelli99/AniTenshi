package tachiyomi.presentation.core.util

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * AniTenshi: strict TV check (Android TV, Google TV, Fire TV): a TV ui mode, the leanback feature or Amazon's Fire TV
 * feature, so phones and tablets never match. Nothing here needs Google services: Fire OS has none. Here so the
 * shared components can use it too; the app's isTelevision() is this same check.
 */
fun Context.isTelevisionDevice(): Boolean {
    val uiModeType = resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
    return uiModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
        packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
        packageManager.hasSystemFeature(FIRE_TV_FEATURE)
}

/** Amazon's system feature of every Fire TV. */
const val FIRE_TV_FEATURE = "amazon.hardware.fire_tv"

/** AniTenshi: Compose helper for [isTelevisionDevice]; the answer cannot change while the app runs. */
@Composable
fun rememberIsTelevisionDevice(): Boolean {
    val context = LocalContext.current
    return remember(context) { context.isTelevisionDevice() }
}
