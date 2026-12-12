package eu.kanade.tachiyomi.util.system

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability

/**
 * AniTenshi: Google Play services are on this device, even if they want an update. Without them (Fire OS, phones
 * sold without Google) there is no Google Drive sign-in and no Cast, so their buttons are hidden. Where they are,
 * nothing changes.
 */
fun Context.hasGooglePlayServices(): Boolean {
    return try {
        when (GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(this)) {
            ConnectionResult.SUCCESS,
            ConnectionResult.SERVICE_VERSION_UPDATE_REQUIRED,
            ConnectionResult.SERVICE_UPDATING,
            -> true

            else -> false
        }
    } catch (_: Throwable) {
        false
    }
}

/** AniTenshi: Compose helper for [hasGooglePlayServices], asked once per screen. */
@Composable
fun rememberHasGooglePlayServices(): Boolean {
    val context = LocalContext.current
    return remember(context) { context.hasGooglePlayServices() }
}
