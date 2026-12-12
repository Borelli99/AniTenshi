package eu.kanade.presentation.more.settings.screen.data

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import eu.kanade.tachiyomi.data.sync.service.GoogleDriveSignIn

/**
 * AniTenshi: the "connect Google Drive" action for a screen (settings, first launch). Calling it starts the
 * sign-in; when Google has to show its own screen (account choice and permission) it opens on top of the app and
 * its answer finishes the sign-in.
 *
 * Without Google Play services (Fire OS) it opens instead the window of the sign-in through the browser
 * ([GoogleDriveBrowserDialog]), when the build has the "Desktop app" client. The window stays open if the activity
 * is recreated while the browser is in front.
 */
@Composable
@Suppress("TooGenericExceptionCaught", "SwallowedException")
fun rememberGoogleDriveSignIn(): () -> Unit {
    val context = LocalContext.current
    val withBrowser = remember(context) { GoogleDriveSignIn.usesBrowser(context) }
    var showBrowser by rememberSaveable { mutableStateOf(false) }
    if (showBrowser) {
        GoogleDriveBrowserDialog(onDismissRequest = { showBrowser = false })
    }

    val googleScreen = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        GoogleDriveSignIn.finish(context, allowed = result.resultCode == Activity.RESULT_OK, data = result.data)
    }

    return remember(context, googleScreen, withBrowser) {
        {
            if (withBrowser) {
                showBrowser = true
            } else {
                GoogleDriveSignIn.start(context) { screen ->
                    try {
                        googleScreen.launch(IntentSenderRequest.Builder(screen.intentSender).build())
                    } catch (_: Exception) {
                        // The person left this screen before Google answered: nothing to open its screen from.
                        // Tapping "connect" again starts over.
                    }
                }
            }
        }
    }
}

/**
 * AniTenshi: Google Drive can be connected on this device: through Google Play services, or through the browser
 * where they are missing and the build has the "Desktop app" client. Otherwise (Fire OS with a local build or a
 * fork) it stays hidden.
 */
@Composable
fun rememberGoogleDriveOffered(): Boolean {
    val context = LocalContext.current
    return remember(context) { GoogleDriveSignIn.isOffered(context) }
}
