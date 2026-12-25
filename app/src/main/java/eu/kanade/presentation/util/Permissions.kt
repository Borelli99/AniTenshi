package eu.kanade.presentation.util

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import eu.kanade.tachiyomi.util.system.isFireTv
import eu.kanade.tachiyomi.util.system.launchRequestPackageInstallsPermission
import kotlinx.coroutines.delay
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.time.Duration.Companion.seconds

@Composable
fun rememberRequestPackageInstallsPermissionState(initialValue: Boolean = false): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // AniTenshi: the screen's own lifecycle doesn't always report coming back from the system settings, so the
    // activity's lifecycle is followed too
    val activityLifecycle = (LocalActivity.current as? ComponentActivity)?.lifecycle

    // AniTenshi: kept while another page is open, so that going back the card that asks for it is there from the start
    // and doesn't push the list down
    var installGranted by rememberSaveable { mutableStateOf(initialValue) }

    DisposableEffect(lifecycleOwner.lifecycle, activityLifecycle) {
        val observer = object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) {
                installGranted = context.packageManager.canRequestPackageInstalls()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        activityLifecycle?.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            activityLifecycle?.removeObserver(observer)
        }
    }

    // AniTenshi: and until it is granted, look again every second. On some phones the answer arrives a moment
    // after the app is back, or the settings open in a window on top and the app never notices it is back; the
    // permission was given but the screen kept asking for it.
    LaunchedEffect(installGranted) {
        while (!installGranted) {
            delay(1.seconds)
            installGranted = context.packageManager.canRequestPackageInstalls()
        }
    }

    return installGranted
}

/**
 * AniTenshi: asks for the permission to install the extensions. On Fire TV the settings open on My Fire TV ›
 * Developer options, two steps away from the switch of the app, and it wasn't clear what to do there: a window first
 * tells the steps, then its button opens the settings. Elsewhere the settings open on the switch, as before.
 */
@Composable
fun rememberRequestPackageInstallsPermission(): () -> Unit {
    val context = LocalContext.current
    val fireTv = remember(context) { context.isFireTv() }
    var showSteps by remember { mutableStateOf(false) }

    if (showSteps) {
        FireTvInstallPermissionDialog(
            onOpenSettings = {
                showSteps = false
                context.launchRequestPackageInstallsPermission()
            },
            onDismissRequest = { showSteps = false },
        )
    }

    return remember(context, fireTv) {
        {
            if (fireTv) showSteps = true else context.launchRequestPackageInstallsPermission()
        }
    }
}

@Composable
private fun FireTvInstallPermissionDialog(
    onOpenSettings: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    val appName = remember(context) { context.applicationInfo.loadLabel(context.packageManager).toString() }
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(text = stringResource(TLMR.strings.anitenshi_firetv_install_permission_title)) },
        text = { Text(text = stringResource(TLMR.strings.anitenshi_firetv_install_permission_steps, appName)) },
        confirmButton = {
            val openSettingsFocus = remember { FocusRequester() }
            val keyboardMode = LocalInputModeManager.current.inputMode == InputMode.Keyboard
            TextButton(
                onClick = onOpenSettings,
                modifier = Modifier.focusRequester(openSettingsFocus),
            ) {
                Text(text = stringResource(TLMR.strings.anitenshi_firetv_open_settings))
            }
            // With the remote control the button is already selected, ready to be pressed
            LaunchedEffect(keyboardMode) {
                if (keyboardMode) openSettingsFocus.requestFocus()
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
    )
}
