package eu.kanade.tachiyomi.util.system

import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

fun isTvBox(context: Context): Boolean {
    val pm: PackageManager = context.packageManager

    // TV for sure
    if (
        context.getSystemService(UiModeManager::class.java)
            .getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION
    ) {
        return true
    }

    // Missing Files app (DocumentsUI) means box (some boxes still have non functional app or stub)
    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
    intent.addCategory(Intent.CATEGORY_OPENABLE)
    intent.setType("video/*")
    if (intent.resolveActivity(pm) == null) {
        return true
    }

    // Legacy storage no longer works on Android 11 (level 30)
    if (Build.VERSION.SDK_INT < 30) {
        // (Some boxes still report touchscreen feature)
        if (!pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)) {
            return true
        }
        if (pm.hasSystemFeature("android.hardware.hdmi.cec")) {
            return true
        }
        if (Build.MANUFACTURER.equals("zidoo", ignoreCase = true)) {
            return true
        }
    }

    // Default: No TV - use SAF
    return false
}

// AniTenshi: strict TV check (Android TV, Google TV, Fire TV), used for the remote-control layout.
// Unlike isTvBox() above (which also flags boxes without a Files app, for storage), this only
// matches a TV ui mode, the leanback feature or Amazon's Fire TV feature, so phones and tablets
// never match. Nothing here needs Google services: Fire OS has none.
fun Context.isTelevision(): Boolean {
    val uiModeType = resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
    return uiModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
        packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
        packageManager.hasSystemFeature(FIRE_TV_FEATURE)
}

// AniTenshi: Amazon Fire TV, where some settings screens of the system don't open where Android's do
fun Context.isFireTv(): Boolean = packageManager.hasSystemFeature(FIRE_TV_FEATURE)

private const val FIRE_TV_FEATURE = "amazon.hardware.fire_tv"

// AniTenshi: Compose helper for isTelevision(); the answer cannot change while the app runs.
@Composable
fun rememberIsTelevision(): Boolean {
    val context = LocalContext.current
    return remember(context) { context.isTelevision() }
}
